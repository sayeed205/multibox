package com.hitarashi.multibox.data.listenbrainz

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.database.ListenBrainzDao
import com.hitarashi.multibox.data.database.ListenBrainzPendingListenEntity
import com.hitarashi.multibox.data.database.ListenBrainzSource
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.database.SongEntity
import com.hitarashi.multibox.data.preferences.ListenBrainzPreferencesRepository
import com.hitarashi.multibox.utils.PlatformLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.TimeSource

/**
 * Bridges finalized listening sessions to the ListenBrainz submission queue.
 */
class ScrobbleManager(
    private val musicDao: MusicDao,
    private val listenBrainzDao: ListenBrainzDao,
    private val listenBrainzRepository: ListenBrainzRepository,
    private val listenBrainzPreferences: ListenBrainzPreferencesRepository,
    private val scope: CoroutineScope,
    private val startMark: TimeSource.Monotonic.ValueTimeMark = TimeSource.Monotonic.markNow()
) {
    private val log = Logger.withTag("ScrobbleManager")
    private val debounceLock = PlatformLock()
    private var lastPlayingNowSongId: String? = null
    private var lastPlayingNowRealtimeMs: Long = 0L

    init {
        // Flush listens left queued by a previous process (e.g. killed while offline).
        scope.launch {
            runCatching {
                if (listenBrainzRepository.isAuthorized() && listenBrainzDao.count() > 0) {
                    listenBrainzRepository.scheduleFlush()
                }
            }.onFailure { log.e(it) { "Failed to schedule startup scrobble flush" } }
        }
    }

    fun onSessionFinalized(
        songId: String,
        startedAtEpochMs: Long,
        listenedMs: Long,
        trackDurationMs: Long
    ) {
        if (!listenBrainzRepository.hasToken()) return
        if (!meetsListenThreshold(listenedMs, trackDurationMs)) return
        scope.launch {
            runCatching { enqueueListen(songId, startedAtEpochMs) }
                .onFailure { log.e(it) { "Failed to enqueue ListenBrainz listen for song=$songId" } }
        }
    }

    fun onPlayingNow(songId: String) {
        if (!listenBrainzRepository.isAuthorized()) return
        val now = startMark.elapsedNow().inWholeMilliseconds
        val shouldSkip = debounceLock.withLock {
            if (songId == lastPlayingNowSongId && now - lastPlayingNowRealtimeMs < PLAYING_NOW_DEBOUNCE_MS) {
                true
            } else {
                lastPlayingNowSongId = songId
                lastPlayingNowRealtimeMs = now
                false
            }
        }
        if (shouldSkip) return
        scope.launch {
            runCatching {
                val song = resolveAdmittedSong(songId) ?: return@launch
                listenBrainzRepository.submitPlayingNow(
                    trackName = song.title,
                    artistName = song.artistName,
                    releaseName = song.albumName.takeIf { it.isNotBlank() },
                    durationMs = song.duration.takeIf { it > 0 },
                    recordingMbid = song.mbRecordingId
                )
            }.onFailure { log.d(it) { "ListenBrainz playing-now failed for song=$songId" } }
        }
    }

    private suspend fun enqueueListen(songId: String, startedAtEpochMs: Long) {
        val song = resolveAdmittedSong(songId) ?: return
        val inserted = listenBrainzRepository.enqueueListen(
            ListenBrainzPendingListenEntity(
                listenedAtMs = startedAtEpochMs,
                trackName = song.title,
                artistName = song.artistName,
                releaseName = song.albumName.takeIf { it.isNotBlank() },
                durationMs = song.duration.takeIf { it > 0 },
                recordingMbid = song.mbRecordingId,
                source = ListenBrainzSource.fromSourceType(song.sourceType),
                createdAtMs = Clock.System.now().toEpochMilliseconds()
            )
        )
        // While the token is known-invalid, listens keep queueing but flushing waits for reconnect.
        if (inserted && listenBrainzRepository.isAuthorized()) {
            listenBrainzRepository.scheduleFlush()
        }
    }

    private suspend fun resolveAdmittedSong(songId: String): SongEntity? {
        val id = songId.toLongOrNull() ?: return null
        val song = musicDao.getSongByIdOnce(id) ?: return null
        if (song.title.isBlank() || song.artistName.isBlank()) return null
        val source = ListenBrainzSource.fromSourceType(song.sourceType)
        if (!listenBrainzPreferences.isSourceEnabled(source)) return null
        return song
    }

    companion object {
        private const val PLAYING_NOW_DEBOUNCE_MS = 30_000L
        private const val FOUR_MINUTES_MS = 4L * 60_000L

        /**
         * ListenBrainz listen rule: 4 minutes or half the track, whichever is lower;
         * plain 4-minute rule when the duration is unknown.
         */
        fun meetsListenThreshold(listenedMs: Long, trackDurationMs: Long): Boolean {
            val required = if (trackDurationMs > 0) {
                minOf(FOUR_MINUTES_MS, trackDurationMs / 2)
            } else {
                FOUR_MINUTES_MS
            }
            return listenedMs >= required
        }
    }
}
