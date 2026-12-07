package com.hitarashi.multibox.data.applemusic

import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.model.telegram.TelegramProfileAudioGateway
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class TelegramAudioTrackRef(
    val chatId: Long,
    val messageId: Long,
    val fileId: Int
)

/**
 * Syncs the actively playing Telegram track to the user's Telegram profile audio status via
 * TDLib (`addProfileAudio` while playing, `removeProfileAudio` on pause, skip to local track,
 * playback stop, or opt-out). Never touches profile audio entries that Multibox did not pin.
 */
@Singleton
class TelegramProfileMusicCoordinator internal constructor(
    private val fileStreamGateway: TelegramFileStreamGateway,
    private val profileAudioGateway: TelegramProfileAudioGateway,
    private val authStateFlow: Flow<TelegramAuthState>,
    private val liveSyncEnabledFlow: Flow<Boolean>,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS
) {
    @Inject
    constructor(
        fileStreamGateway: TelegramFileStreamGateway,
        profileAudioGateway: TelegramProfileAudioGateway,
        telegramAuthGateway: TelegramAuthGateway,
        userPreferencesRepository: UserPreferencesRepository
    ) : this(
        fileStreamGateway = fileStreamGateway,
        profileAudioGateway = profileAudioGateway,
        authStateFlow = telegramAuthGateway.authState,
        liveSyncEnabledFlow = userPreferencesRepository.telegramLiveProfileMusicEnabledFlow
    )

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val mutex = Mutex()

    @Volatile
    private var attached = false

    @Volatile
    private var latestEnabled = false

    @Volatile
    private var latestAuthReady = false

    @Volatile
    private var currentTrackRef: TelegramAudioTrackRef? = null

    @Volatile
    private var currentIsPlaying = false

    @Volatile
    private var pinnedFileId: Int? = null

    private var syncJob: Job? = null

    fun attach() {
        if (attached) return
        attached = true
        scope.launch {
            combine(authStateFlow, liveSyncEnabledFlow) { auth, enabled ->
                (auth is TelegramAuthState.Ready) to enabled
            }.collectLatest { (authReady, enabled) ->
                latestAuthReady = authReady
                latestEnabled = enabled
                scheduleReconcile(immediate = !enabled || !authReady)
            }
        }
    }

    fun onPlaybackChanged(trackRef: TelegramAudioTrackRef?, isPlaying: Boolean) {
        currentTrackRef = trackRef
        currentIsPlaying = isPlaying
        scheduleReconcile(immediate = false)
    }

    fun clearPinnedNow(externalScope: CoroutineScope? = null) {
        syncJob?.cancel()
        currentTrackRef = null
        currentIsPlaying = false
        val targetScope = externalScope ?: scope
        targetScope.launch(ioDispatcher) {
            mutex.withLock {
                unpinCurrentLocked()
            }
        }
    }

    internal suspend fun reconcileNow() {
        mutex.withLock {
            reconcileLocked()
        }
    }

    private fun scheduleReconcile(immediate: Boolean) {
        syncJob?.cancel()
        syncJob = scope.launch {
            if (!immediate && debounceMs > 0L) {
                delay(debounceMs)
            }
            mutex.withLock {
                reconcileLocked()
            }
        }
    }

    private suspend fun reconcileLocked() {
        val track = currentTrackRef
        val shouldPin = latestEnabled && latestAuthReady && currentIsPlaying && track != null
        if (!shouldPin || track == null) {
            unpinCurrentLocked()
            return
        }

        val resolvedFileId = runCatching {
            fileStreamGateway.resolvePlayableFileId(
                fileId = track.fileId,
                chatId = track.chatId,
                messageId = track.messageId
            ).getOrThrow()
        }.getOrElse { error ->
            Timber.tag(TAG).w(error, "Unable to resolve Telegram fileId for profile music sync")
            unpinCurrentLocked()
            return
        }

        if (pinnedFileId == resolvedFileId) return
        unpinCurrentLocked()

        profileAudioGateway.addProfileAudio(resolvedFileId)
            .onSuccess {
                pinnedFileId = resolvedFileId
                Timber.tag(TAG).d("Pinned Telegram profile audio fileId=%d", resolvedFileId)
            }
            .onFailure { error ->
                Timber.tag(TAG).w(error, "Failed to pin Telegram profile audio fileId=%d", resolvedFileId)
            }
    }

    private suspend fun unpinCurrentLocked() {
        val activeId = pinnedFileId ?: return
        pinnedFileId = null
        profileAudioGateway.removeProfileAudio(activeId)
            .onSuccess {
                Timber.tag(TAG).d("Removed Telegram profile audio fileId=%d", activeId)
            }
            .onFailure { error ->
                Timber.tag(TAG).w(error, "Failed to remove Telegram profile audio fileId=%d", activeId)
            }
    }

    companion object {
        private const val TAG = "TelegramProfileMusic"
        private const val DEFAULT_DEBOUNCE_MS = 350L
        private val TG_URI_REGEX = Regex("""^tg://chat/(-?\d+)/msg/(\d+)(?:\?.*?\bfile=(\d+))?""")

        fun parseTelegramAudioUri(uriString: String?): TelegramAudioTrackRef? {
            val raw = uriString?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val match = TG_URI_REGEX.find(raw) ?: return null
            val chatId = match.groupValues[1].toLongOrNull() ?: return null
            val messageId = match.groupValues[2].toLongOrNull() ?: return null
            val fileId = match.groupValues.getOrNull(3)?.toIntOrNull() ?: 0
            return TelegramAudioTrackRef(chatId = chatId, messageId = messageId, fileId = fileId)
        }
    }
}
