package com.hitarashi.multibox.presentation.viewmodel

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Trace
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.data.media.MediaControllerFactory
import com.hitarashi.multibox.data.media.MediaMapper
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.service.MusicNotificationProvider
import com.hitarashi.multibox.data.service.player.DualPlayerEngine
import com.hitarashi.multibox.data.usb.UsbDirectDacManager
import com.hitarashi.multibox.data.worker.SyncManager
import com.hitarashi.multibox.di.DispatcherProvider
import com.hitarashi.multibox.shared.ui.navigation.MultiboxDeepLinkBus
import com.hitarashi.multibox.utils.MediaItemBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * Coordinates Android-only session concerns ([MediaController] <-> [PlaybackStateHolder],
 * [ThemeStateHolder] album palette extraction, intent/tile playback entry points, external URIs,
 * and [UsbDirectDacManager]) while leaving shared library/player state to `SharedPlayerViewModel`.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class AndroidPlaybackSessionCoordinator(
    private val context: Context,
    private val musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val syncManager: SyncManager,
    private val dualPlayerEngine: DualPlayerEngine,
    private val listeningStatsTracker: ListeningStatsTracker,
    private val dailyMixStateHolder: DailyMixStateHolder,
    private val playbackStateHolder: PlaybackStateHolder,
    private val connectivityStateHolder: ConnectivityStateHolder,
    private val sleepTimerStateHolder: SleepTimerStateHolder,
    private val searchStateHolder: SearchStateHolder,
    private val libraryStateHolder: LibraryStateHolder,
    private val externalMediaStateHolder: ExternalMediaStateHolder,
    val themeStateHolder: ThemeStateHolder,
    val usbDirectDacManager: UsbDirectDacManager,
    private val audioPlayerEngine: AudioPlayerEngine,
    private val sessionToken: SessionToken,
    private val mediaControllerFactory: MediaControllerFactory,
    private val dispatchers: DispatcherProvider,
    private val mediaMapper: MediaMapper = MediaMapper(context)
) {
    companion object {
        private const val TAG = "AndroidSessionCoord"
        private const val SHUFFLE_ALL_SONG_LIMIT = 10_000
    }

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)

    val stablePlayerState: StateFlow<StablePlayerState> = playbackStateHolder.stablePlayerState
    val currentPlaybackPosition: StateFlow<Long> = playbackStateHolder.currentPosition
    val activePlayerColorSchemePair: StateFlow<ColorSchemePair?> =
        themeStateHolder.activePlayerColorSchemePair
    val currentThemedAlbumArtUri: StateFlow<String?> =
        themeStateHolder.currentAlbumArtUri
    val navBarCornerRadius: StateFlow<Int> =
        userPreferencesRepository.navBarCornerRadiusFlow
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), 28)

    private var mediaController: MediaController? = null
    private var mediaControllerPlaybackListener: Player.Listener? = null
    private val _isMediaControllerReady = MutableStateFlow(false)
    val isMediaControllerReady: StateFlow<Boolean> = _isMediaControllerReady.asStateFlow()

    private var bufferingDebounceJob: Job? = null
    private var artworkThemeJob: Job? = null
    private var initialDataLoaded = false
    @Volatile
    private var isSyncingNow = false

    private val mediaControllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            Timber.tag(TAG).w("MediaController disconnected")
            mediaControllerPlaybackListener?.let(controller::removeListener)
            if (mediaController === controller) {
                mediaController = null
                _isMediaControllerReady.value = false
            }
            playbackStateHolder.clearMediaController(controller)
        }

        override fun onCustomCommand(
            controller: MediaController,
            command: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (command.customAction == MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE) {
                val enabled = args.getBoolean(
                    MusicNotificationProvider.EXTRA_SHUFFLE_ENABLED,
                    false
                )
                audioPlayerEngine.setShuffleEnabled(enabled)
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }
    }

    private var mediaControllerFuture: ListenableFuture<MediaController> =
        mediaControllerFactory.create(context, sessionToken, mediaControllerListener)

    init {
        listeningStatsTracker.initialize(scope)
        dailyMixStateHolder.initialize(scope)
        playbackStateHolder.initialize(coroutineScope = scope)
        themeStateHolder.initialize(scope)
        connectivityStateHolder.initialize(scope)
        sleepTimerStateHolder.initialize(
            scope = scope,
            toastEmitter = {},
            mediaControllerProvider = { mediaController },
            songTitleResolver = { songId -> libraryStateHolder.allSongsById.value[songId]?.title }
        )
        searchStateHolder.initialize(scope)
        libraryStateHolder.initialize(scope)

        scope.launch {
            val isPersistent = userPreferencesRepository.persistentShuffleEnabledFlow.first()
            if (isPersistent) {
                val savedShuffle = userPreferencesRepository.isShuffleOnFlow.first()
                playbackStateHolder.updateStablePlayerState { it.copy(isShuffleEnabled = savedShuffle) }
            }
        }

        scope.launch {
            playbackStateHolder.stablePlayerState
                .map { it.currentSong }
                .distinctUntilChanged()
                .collect { song ->
                    artworkThemeJob?.cancel()
                    if (song == null) return@collect
                    artworkThemeJob = launch {
                        val artUri = song.albumArtUriString?.toUri()
                        themeStateHolder.extractAndGenerateColorScheme(artUri, song.albumArtUriString)
                    }
                }
        }

        scope.launch {
            var wasSyncing = false
            syncManager.isSyncing.collect { isSyncing ->
                isSyncingNow = isSyncing
                if (wasSyncing && !isSyncing) {
                    loadInitialLibraryData()
                }
                wasSyncing = isSyncing
            }
        }

        attachMediaControllerFuture(mediaControllerFuture)
    }

    fun onMainActivityStart() {
        Trace.beginSection("AndroidSessionCoord.onMainActivityStart")
        try {
            ensureMediaControllerConnected()
            if (!initialDataLoaded && !isSyncingNow && libraryStateHolder.allSongs.value.isEmpty()) {
                loadInitialLibraryData()
            }
            dailyMixStateHolder.checkAndUpdateIfNeeded(musicRepository.getFavoriteSongIdsFlow())
        } finally {
            Trace.endSection()
        }
    }

    fun playPause() = audioPlayerEngine.playPause()
    fun nextSong() = audioPlayerEngine.next()
    fun previousSong() = audioPlayerEngine.previous()
    fun seekTo(positionMs: Long) = audioPlayerEngine.seekTo(positionMs)

    fun performSearch(query: String) {
        searchStateHolder.performSearch(query)
    }

    fun showPlayer() {
        if (stablePlayerState.value.currentSong != null) {
            scope.launch {
                MultiboxDeepLinkBus.emit(MultiboxDeepLinkBus.Command.ExpandPlayer)
            }
        }
    }

    fun playSongById(songId: String, showPlayerSheet: Boolean) {
        scope.launch {
            val song = withContext(dispatchers.io) {
                musicRepository.getSongsByIdsOnce(listOf(songId)).firstOrNull()
            } ?: return@launch
            awaitMediaControllerConnected()
            audioPlayerEngine.playSongs(listOf(song), startIndex = 0, playImmediately = true)
            if (showPlayerSheet) {
                MultiboxDeepLinkBus.emit(MultiboxDeepLinkBus.Command.ExpandPlayer)
            }
        }
    }

    fun playExternalUri(uri: Uri) {
        scope.launch {
            val externalResult = externalMediaStateHolder.buildExternalSongFromUri(uri)
            if (externalResult == null) {
                Timber.tag(TAG).w("Unable to resolve external playback URI: %s", uri)
                return@launch
            }
            val queueSongs = externalMediaStateHolder.buildExternalQueue(externalResult, uri)
            awaitMediaControllerConnected()
            playbackStateHolder.setCurrentPosition(0L)
            audioPlayerEngine.playSongs(queueSongs, startIndex = 0, playImmediately = true)
            MultiboxDeepLinkBus.emit(MultiboxDeepLinkBus.Command.ExpandPlayer)
        }
    }

    fun triggerShuffleAllFromTile() {
        scope.launch {
            awaitMediaControllerConnected()
            var songs = withContext(dispatchers.io) {
                musicRepository.getRandomSongs(limit = SHUFFLE_ALL_SONG_LIMIT)
            }
            if (songs.isEmpty()) {
                syncManager.sync()
                songs = withTimeoutOrNull(30_000L) {
                    var resolved = emptyList<Song>()
                    while (resolved.isEmpty()) {
                        resolved = withContext(dispatchers.io) {
                            musicRepository.getRandomSongs(limit = SHUFFLE_ALL_SONG_LIMIT)
                        }
                        if (resolved.isEmpty()) delay(500L)
                    }
                    resolved
                }.orEmpty()
            }
            if (songs.isNotEmpty()) {
                audioPlayerEngine.setShuffleEnabled(true)
                audioPlayerEngine.playSongs(songs.shuffled(), startIndex = 0, playImmediately = true)
            }
        }
    }

    fun prepareBenchmarkPlayerFromLibrary() {
        scope.launch {
            repeat(90) { attempt ->
                val controllerReady = mediaController != null
                val songs = withContext(dispatchers.io) {
                    musicRepository.getAllSongsOnce()
                }
                Timber.tag("MultiboxBenchmark").i(
                    "prepare player attempt=$attempt controllerReady=$controllerReady songs=${songs.size}"
                )
                if (controllerReady && songs.isNotEmpty()) {
                    audioPlayerEngine.playSongs(songs, startIndex = 0, playImmediately = true)
                    delay(700L)
                    return@launch
                }
                delay(500L)
            }
            Timber.tag("MultiboxBenchmark").w("Unable to prepare benchmark player from library")
        }
    }

    private fun loadInitialLibraryData() {
        initialDataLoaded = true
        libraryStateHolder.loadSongsFromRepository()
        libraryStateHolder.loadAlbumsFromRepository()
        libraryStateHolder.loadArtistsFromRepository()
        libraryStateHolder.loadFoldersFromRepository()
    }

    private suspend fun awaitMediaControllerConnected(timeoutMs: Long = 5_000L) {
        ensureMediaControllerConnected()
        if (mediaController?.isConnected == true) return
        withTimeoutOrNull(timeoutMs) {
            isMediaControllerReady.first { it }
        }
    }

    private fun ensureMediaControllerConnected() {
        val current = mediaController
        if (current != null && current.isConnected) return
        if (!mediaControllerFuture.isDone) return
        Timber.tag(TAG).d("Reconnecting MediaController to MusicService")
        val freshFuture = mediaControllerFactory.create(context, sessionToken, mediaControllerListener)
        mediaControllerFuture = freshFuture
        attachMediaControllerFuture(freshFuture)
    }

    private fun attachMediaControllerFuture(future: ListenableFuture<MediaController>) {
        future.addListener({
            try {
                if (future.isCancelled) return@addListener
                val controller = future.get()
                mediaController = controller
                playbackStateHolder.setMediaController(controller)
                _isMediaControllerReady.value = true
                setupMediaControllerListeners(controller)
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error setting up MediaController")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun setupMediaControllerListeners(playerCtrl: MediaController) {
        playbackStateHolder.updateStablePlayerState {
            it.copy(
                repeatMode = playerCtrl.repeatMode,
                isPlaying = playerCtrl.isPlaying,
                playWhenReady = playerCtrl.playWhenReady
            )
        }

        playerCtrl.currentMediaItem?.let { mediaItem ->
            playbackStateHolder.ensureCurrentPlaybackOccurrence(mediaItem.mediaId)
            val song = resolveSongFromMediaItem(mediaItem)
            if (song != null) {
                val initialPosition = playerCtrl.currentPosition.coerceAtLeast(0L)
                val resolvedDuration = playbackStateHolder.resolveDurationForPlaybackState(
                    reportedDurationMs = playerCtrl.duration,
                    songDurationHintMs = song.duration.coerceAtLeast(0L),
                    currentPositionMs = initialPosition
                )
                playbackStateHolder.updateStablePlayerState { current ->
                    val targetChanged = current.currentSong?.id != song.id
                    current.copy(
                        currentSong = song,
                        totalDuration = resolvedDuration,
                        lyrics = if (targetChanged) null else current.lyrics
                    )
                }
                playbackStateHolder.syncCurrentPositionFromPlayer(
                    mediaId = mediaItem.mediaId,
                    reportedPositionMs = initialPosition
                )
                if (playerCtrl.isPlaying) {
                    playbackStateHolder.startProgressUpdates()
                }
            }
        }

        mediaControllerPlaybackListener?.let(playerCtrl::removeListener)
        mediaControllerPlaybackListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Timber.tag(TAG).w(error, "Playback error on MediaController")
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playbackStateHolder.updateStablePlayerState {
                    it.copy(
                        isPlaying = isPlaying,
                        playWhenReady = playerCtrl.playWhenReady
                    )
                }
                val shouldKeepSampling = playerCtrl.playWhenReady &&
                    playerCtrl.playbackState != Player.STATE_IDLE &&
                    playerCtrl.playbackState != Player.STATE_ENDED
                if (isPlaying || shouldKeepSampling) {
                    playbackStateHolder.startProgressUpdates()
                } else {
                    playbackStateHolder.stopProgressUpdates()
                    val master = dualPlayerEngine.masterPlayer
                    val activeMediaId = playerCtrl.currentMediaItem?.mediaId ?: master.currentMediaItem?.mediaId
                    val ctrlPos = playerCtrl.currentPosition.coerceAtLeast(0L)
                    val masterPos = if (master.currentMediaItem?.mediaId == activeMediaId) {
                        master.currentPosition.coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    val reportedPos = maxOf(ctrlPos, masterPos)
                    val pausedPos = if (reportedPos > 0L) reportedPos else playbackStateHolder.currentPosition.value
                    playbackStateHolder.syncCurrentPositionFromPlayer(activeMediaId, pausedPos)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playbackStateHolder.updateStablePlayerState { it.copy(playWhenReady = playWhenReady) }
                if (playWhenReady &&
                    playerCtrl.playbackState != Player.STATE_IDLE &&
                    playerCtrl.playbackState != Player.STATE_ENDED
                ) {
                    playbackStateHolder.startProgressUpdates()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                playbackStateHolder.onPlaybackOccurrenceTransition(mediaItem?.mediaId)
                if (mediaItem == null) {
                    playbackStateHolder.updateStablePlayerState {
                        it.copy(
                            currentSong = null,
                            isPlaying = false,
                            playWhenReady = false,
                            lyrics = null,
                            isLoadingLyrics = false,
                            totalDuration = 0L
                        )
                    }
                    playbackStateHolder.clearCurrentPositionHints()
                    return
                }
                val song = resolveSongFromMediaItem(mediaItem)
                val position = playerCtrl.currentPosition.coerceAtLeast(0L)
                val resolvedDuration = if (song != null) {
                    playbackStateHolder.resolveDurationForPlaybackState(
                        reportedDurationMs = playerCtrl.duration,
                        songDurationHintMs = song.duration.coerceAtLeast(0L),
                        currentPositionMs = position
                    )
                } else {
                    0L
                }
                val targetIndex = if (dualPlayerEngine.isUsingWindowedQueue()) {
                    dualPlayerEngine.getCurrentAbsoluteIndex()
                } else {
                    playerCtrl.currentMediaItemIndex
                }
                playbackStateHolder.updateStablePlayerState { current ->
                    val songChanged = current.currentSong?.id != song?.id
                    current.copy(
                        currentSong = song,
                        currentMediaItemIndex = targetIndex,
                        totalDuration = resolvedDuration,
                        lyrics = if (songChanged) null else current.lyrics,
                        playWhenReady = playerCtrl.playWhenReady
                    )
                }
                playbackStateHolder.syncCurrentPositionFromPlayer(mediaItem.mediaId, position)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                syncDisplayedMediaItemIfChanged(playerCtrl)
                bufferingDebounceJob?.cancel()
                if (playbackState == Player.STATE_BUFFERING) {
                    val activeSong = playbackStateHolder.stablePlayerState.value.currentSong
                    val isImmediateRemoteBuffering = !playerCtrl.isPlaying &&
                        activeSong != null &&
                        !isLocalSong(activeSong)
                    if (isImmediateRemoteBuffering) {
                        playbackStateHolder.updateStablePlayerState { it.copy(isBuffering = true) }
                    } else {
                        bufferingDebounceJob = scope.launch {
                            delay(500L)
                            playbackStateHolder.updateStablePlayerState { it.copy(isBuffering = true) }
                        }
                    }
                } else {
                    playbackStateHolder.updateStablePlayerState { it.copy(isBuffering = false) }
                }

                when (playbackState) {
                    Player.STATE_READY -> {
                        val readyPos = playerCtrl.currentPosition.coerceAtLeast(0L)
                        val hint = playbackStateHolder.stablePlayerState.value.currentSong?.duration ?: 0L
                        val resolvedDuration = playbackStateHolder.resolveDurationForPlaybackState(
                            reportedDurationMs = playerCtrl.duration,
                            songDurationHintMs = hint,
                            currentPositionMs = readyPos
                        )
                        playbackStateHolder.syncCurrentPositionFromPlayer(
                            playerCtrl.currentMediaItem?.mediaId,
                            readyPos
                        )
                        playbackStateHolder.updateStablePlayerState {
                            it.copy(
                                totalDuration = resolvedDuration,
                                isPlaying = playerCtrl.isPlaying,
                                playWhenReady = playerCtrl.playWhenReady
                            )
                        }
                        playbackStateHolder.startProgressUpdates()
                    }
                    Player.STATE_ENDED -> {
                        playbackStateHolder.stopProgressUpdates()
                        playbackStateHolder.updateStablePlayerState {
                            it.copy(isPlaying = false, playWhenReady = false)
                        }
                    }
                    Player.STATE_IDLE -> {
                        if (playerCtrl.mediaItemCount == 0) {
                            playbackStateHolder.updateStablePlayerState {
                                it.copy(
                                    currentSong = null,
                                    isPlaying = false,
                                    playWhenReady = false,
                                    lyrics = null,
                                    isLoadingLyrics = false,
                                    totalDuration = 0L
                                )
                            }
                            playbackStateHolder.clearCurrentPositionHints()
                            playbackStateHolder.setCurrentPosition(0L)
                        }
                    }
                }
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                syncDisplayedMediaItemIfChanged(playerCtrl)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (shuffleModeEnabled) {
                    playerCtrl.shuffleModeEnabled = false
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                playbackStateHolder.updateStablePlayerState { it.copy(repeatMode = repeatMode) }
                scope.launch { userPreferencesRepository.setRepeatMode(repeatMode) }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                syncDisplayedMediaItemIfChanged(playerCtrl)
                if (dualPlayerEngine.isTransitionRunning()) return
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED ||
                    reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE
                ) {
                    dualPlayerEngine.triggerAdjacentPreResolution()
                }
            }
        }
        playerCtrl.addListener(checkNotNull(mediaControllerPlaybackListener))
    }

    private fun isLocalSong(song: Song): Boolean {
        if (song.isOfflineDownloaded) return true
        val scheme = MediaItemBuilder.playbackUri(song).scheme?.lowercase()
        return scheme != "tg" && scheme != "http" && scheme != "https"
    }

    private fun syncDisplayedMediaItemIfChanged(player: Player) {
        val currentMediaItem = player.currentMediaItem ?: return
        val currentSong = playbackStateHolder.stablePlayerState.value.currentSong
        if (currentSong != null && currentSong.id == currentMediaItem.mediaId) return
        val song = resolveSongFromMediaItem(currentMediaItem) ?: return
        val position = player.currentPosition.coerceAtLeast(0L)
        val resolvedDuration = playbackStateHolder.resolveDurationForPlaybackState(
            reportedDurationMs = player.duration,
            songDurationHintMs = song.duration.coerceAtLeast(0L),
            currentPositionMs = position
        )
        playbackStateHolder.updateStablePlayerState { current ->
            val songChanged = current.currentSong?.id != song.id
            current.copy(
                currentSong = song,
                currentMediaItemIndex = player.currentMediaItemIndex.takeIf { it != C.INDEX_UNSET }
                    ?: current.currentMediaItemIndex,
                totalDuration = resolvedDuration,
                lyrics = if (songChanged) null else current.lyrics
            )
        }
    }

    private fun resolveSongFromMediaItem(mediaItem: MediaItem): Song? {
        val resolved = libraryStateHolder.allSongsById.value[mediaItem.mediaId]
            ?: mediaMapper.resolveSongFromMediaItem(mediaItem)
            ?: return null
        val metadataArtwork =
            mediaItem.mediaMetadata.artworkUri?.toString()?.takeIf { it.isNotBlank() }
                ?: mediaItem.mediaMetadata.extras
                    ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART)
                    ?.takeIf { it.isNotBlank() }
        return when {
            metadataArtwork == null && resolved.albumArtUriString != null ->
                resolved.copy(albumArtUriString = null)
            metadataArtwork != null && resolved.albumArtUriString != metadataArtwork ->
                resolved.copy(albumArtUriString = metadataArtwork)
            else -> resolved
        }
    }
}
