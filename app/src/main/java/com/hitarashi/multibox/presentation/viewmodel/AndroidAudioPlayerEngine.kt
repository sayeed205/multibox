package com.hitarashi.multibox.presentation.viewmodel

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import com.hitarashi.multibox.core.playback.AudioPlaybackSnapshot
import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.core.playback.PlaybackRepeatMode
import com.hitarashi.multibox.data.model.PlaybackQueueSnapshot
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.windowAroundIndex
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.service.player.DualPlayerEngine
import com.hitarashi.multibox.utils.MediaItemBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
internal class AndroidAudioPlayerEngine(
    private val playbackStateHolder: PlaybackStateHolder,
    private val dualPlayerEngine: DualPlayerEngine,
    private val musicRepository: MusicRepository
) : AudioPlayerEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queueFlow = MutableStateFlow<List<Song>>(emptyList())
    private var playRequestToken: Long = 0L
    private var pendingQueueAttachJob: Job? = null
    private var restoredQueueJob: Job? = null

    init {
        scope.launch {
            dualPlayerEngine.activeMediaItem.collect { snapshot ->
                if (snapshot?.mediaItem == null) return@collect
                if (queueFlow.value.isNotEmpty() || restoredQueueJob?.isActive == true) return@collect
                val master = dualPlayerEngine.masterPlayer
                val mediaIds = if (dualPlayerEngine.isUsingWindowedQueue()) {
                    dualPlayerEngine.getFullQueue().map { it.mediaId }
                } else {
                    (0 until master.mediaItemCount).map { master.getMediaItemAt(it).mediaId }
                }
                if (mediaIds.isEmpty()) return@collect
                restoredQueueJob = launch {
                    val songsById = withContext(Dispatchers.IO) {
                        musicRepository.getSongsByIdsOnce(mediaIds).associateBy { it.id }
                    }
                    val restoredSongs = mediaIds.mapNotNull { songsById[it] }
                    if (queueFlow.value.isEmpty() && restoredSongs.isNotEmpty()) {
                        queueFlow.value = restoredSongs
                    }
                }
            }
        }
    }

    private fun pcmEncodingToBitDepth(pcmEncoding: Int): Int? = when (pcmEncoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT,
        C.ENCODING_PCM_32BIT_BIG_ENDIAN,
        C.ENCODING_PCM_FLOAT,
        C.ENCODING_PCM_FLOAT_BIG_ENDIAN -> 32
        else -> null
    }

    private fun isLocalSong(song: Song): Boolean {
        if (song.isOfflineDownloaded) return true
        val scheme = MediaItemBuilder.playbackUri(song).scheme?.lowercase()
        return scheme != "tg" && scheme != "http" && scheme != "https"
    }

    override val currentPositionMs: StateFlow<Long>
        get() = playbackStateHolder.currentPosition

    override val state: StateFlow<AudioPlaybackSnapshot> = combine(
        playbackStateHolder.stablePlayerState,
        queueFlow,
        dualPlayerEngine.activeAudioFormat
    ) { stable, queue, formatSnapshot ->
        val matchingFormat = formatSnapshot?.takeIf {
            it.mediaId == null || it.mediaId == stable.currentSong?.id
        }
        AudioPlaybackSnapshot(
            currentSong = stable.currentSong,
            currentQueueIndex = stable.currentMediaItemIndex,
            queue = queue,
            isPlaying = stable.isPlaying,
            playWhenReady = stable.playWhenReady,
            totalDurationMs = stable.totalDuration,
            isShuffleEnabled = stable.isShuffleEnabled,
            repeatMode = PlaybackRepeatMode.fromCode(stable.repeatMode),
            isBuffering = stable.isBuffering,
            audioMimeType = matchingFormat?.sampleMimeType?.takeIf { it.isNotBlank() },
            audioBitrate = matchingFormat?.bitrate?.takeIf { it > 0 },
            audioSampleRate = matchingFormat?.sampleRate?.takeIf { it > 0 },
            audioBitDepth = matchingFormat?.pcmEncoding?.let(::pcmEncodingToBitDepth)
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AudioPlaybackSnapshot()
    )

    override fun playSongs(
        songs: List<Song>,
        startIndex: Int,
        playImmediately: Boolean,
        startPositionMs: Long
    ) {
        val requestToken = ++playRequestToken
        pendingQueueAttachJob?.cancel()

        if (songs.isEmpty()) {
            queueFlow.value = emptyList()
            stop()
            return
        }

        val clampedIndex = startIndex.coerceIn(0, songs.lastIndex)
        val (boundedSongs, safeIndex) = songs.windowAroundIndex(
            targetIndex = clampedIndex,
            maxItems = PlaybackQueueSnapshot.MAX_ACTIVE_TIMELINE_ITEMS
        )
        val selected = boundedSongs[safeIndex]
        val clampedStartMs = startPositionMs.coerceAtLeast(0L)
        val isBufferingNow = playImmediately && !isLocalSong(selected)

        // Update state immediately so slow remote tracks don't keep showing the prior song.
        playbackStateHolder.clearCurrentPositionHints(selected.id)
        playbackStateHolder.setCurrentPosition(clampedStartMs)
        playbackStateHolder.updateStablePlayerState { current ->
            val songChanged = current.currentSong?.id != selected.id
            current.copy(
                currentSong = selected,
                currentMediaItemIndex = safeIndex,
                isPlaying = false,
                playWhenReady = playImmediately,
                isBuffering = isBufferingNow,
                totalDuration = selected.duration.coerceAtLeast(0L),
                lyrics = if (songChanged) null else current.lyrics,
                isLoadingLyrics = if (songChanged) true else current.isLoadingLyrics
            )
        }
        queueFlow.value = boundedSongs

        val controller = playbackStateHolder.mediaController ?: return
        if (controller.isPlaying || controller.playWhenReady) {
            controller.pause()
        }
        val startMediaItem = MediaItemBuilder.build(selected)
        controller.setMediaItem(startMediaItem, clampedStartMs)
        controller.prepare()
        if (playImmediately) {
            controller.play()
        }

        if (boundedSongs.size > 1) {
            pendingQueueAttachJob = scope.launch {
                val (before, after) = withContext(Dispatchers.Default) {
                    val beforeItems = if (safeIndex > 0) {
                        boundedSongs.subList(0, safeIndex).map(MediaItemBuilder::build)
                    } else {
                        emptyList()
                    }
                    val afterItems = if (safeIndex < boundedSongs.lastIndex) {
                        boundedSongs.subList(safeIndex + 1, boundedSongs.size).map(MediaItemBuilder::build)
                    } else {
                        emptyList()
                    }
                    beforeItems to afterItems
                }
                delay(120L)
                if (requestToken != playRequestToken) return@launch
                val activeController = playbackStateHolder.mediaController ?: return@launch
                if (activeController.currentMediaItem?.mediaId != selected.id ||
                    activeController.mediaItemCount != 1
                ) {
                    return@launch
                }
                if (after.isNotEmpty()) {
                    activeController.addMediaItems(1, after)
                }
                if (before.isNotEmpty()) {
                    activeController.addMediaItems(0, before)
                }
            }
        }
    }

    override fun playPause() { scope.launch { playbackStateHolder.playPause() } }
    override fun play() { scope.launch { playbackStateHolder.mediaController?.play() } }
    override fun pause() { scope.launch { playbackStateHolder.mediaController?.pause() } }
    override fun next() { scope.launch { playbackStateHolder.nextSong() } }
    override fun previous() { scope.launch { playbackStateHolder.previousSong() } }
    override fun seekTo(positionMs: Long) { scope.launch { playbackStateHolder.seekTo(positionMs) } }

    override fun skipToQueueItem(index: Int) {
        val selected = queueFlow.value.getOrNull(index)
        if (selected != null) {
            val isBufferingNow = !isLocalSong(selected)
            playbackStateHolder.clearCurrentPositionHints(selected.id)
            playbackStateHolder.setCurrentPosition(0L)
            playbackStateHolder.updateStablePlayerState { current ->
                val songChanged = current.currentSong?.id != selected.id
                current.copy(
                    currentSong = selected,
                    currentMediaItemIndex = index,
                    isPlaying = false,
                    playWhenReady = true,
                    isBuffering = isBufferingNow,
                    totalDuration = selected.duration.coerceAtLeast(0L),
                    lyrics = if (songChanged) null else current.lyrics,
                    isLoadingLyrics = if (songChanged) true else current.isLoadingLyrics
                )
            }
        }
        scope.launch {
            val controller = playbackStateHolder.mediaController ?: return@launch
            if (index in 0 until controller.mediaItemCount) {
                if (controller.isPlaying || controller.playWhenReady) {
                    controller.pause()
                }
                controller.seekToDefaultPosition(index)
                controller.prepare()
                controller.play()
            }
        }
    }

    override fun setRepeatMode(mode: PlaybackRepeatMode) {
        scope.launch { playbackStateHolder.setRepeatMode(mode.code) }
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        scope.launch {
            val stable = playbackStateHolder.stablePlayerState.value
            if (stable.isShuffleEnabled != enabled && queueFlow.value.isNotEmpty()) {
                playbackStateHolder.toggleShuffle(
                    currentSongs = queueFlow.value,
                    currentSong = stable.currentSong,
                    updateQueueCallback = { queueFlow.value = it }
                )
            }
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        scope.launch { playbackStateHolder.mediaController?.setPlaybackSpeed(speed) }
    }

    override fun setFastProgressUpdatesEnabled(enabled: Boolean) {
        playbackStateHolder.setSliderUiMounted(enabled)
    }

    override fun setQueue(songs: List<Song>) {
        queueFlow.value = songs
    }

    override fun removeQueueItem(index: Int) {
        scope.launch {
            playbackStateHolder.mediaController?.removeMediaItem(index)
            val updated = queueFlow.value.toMutableList()
            if (index in updated.indices) {
                updated.removeAt(index)
                queueFlow.value = updated
            }
        }
    }

    override fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        scope.launch {
            playbackStateHolder.mediaController?.moveMediaItem(fromIndex, toIndex)
            val updated = queueFlow.value.toMutableList()
            if (fromIndex in updated.indices && toIndex in updated.indices) {
                val item = updated.removeAt(fromIndex)
                updated.add(toIndex, item)
                queueFlow.value = updated
            }
        }
    }

    override fun stop() { scope.launch { playbackStateHolder.mediaController?.stop() } }
    override fun release() = Unit
}
