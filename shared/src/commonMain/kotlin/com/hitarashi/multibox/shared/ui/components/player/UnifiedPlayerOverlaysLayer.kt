package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.presentation.viewmodel.StablePlayerState
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSongOptionsSheet
import com.hitarashi.multibox.shared.ui.components.player.scoped.SaveQueueOverlayData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

private val overlaysLogger = Logger.withTag("UnifiedPlayerOverlays")

@Composable
internal fun UnifiedPlayerQueueLayer(
    shouldRenderLayer: Boolean,
    keepQueueSheetWarm: Boolean,
    albumColorScheme: ColorScheme,
    queueScrimAlphaProvider: () -> Float,
    showQueueScrim: Boolean,
    showQueueSheet: Boolean,
    @Suppress("UNUSED_PARAMETER") queueHiddenOffsetPx: Float,
    queueSheetOffset: Animatable<Float, AnimationVector1D>,
    queuePredictiveBackProgress: Animatable<Float, AnimationVector1D>,
    queueSheetHeightPx: Float,
    onQueueSheetHeightPxChange: (Float) -> Unit,
    configurationResetKey: Any,
    currentPlaybackQueue: ImmutableList<Song>,
    currentQueueSourceName: String,
    currentMediaItemIndex: Int,
    infrequentPlayerState: StablePlayerState,
    activeTimerValueDisplay: State<String?>,
    activeTimerDurationMinutes: State<Int?>,
    playCount: State<Float>,
    isEndOfTrackTimerActive: State<Boolean>,
    onDismissQueue: () -> Unit,
    onSongInfoClick: (Song) -> Unit,
    onPlaySong: (Song, Int) -> Unit,
    onRemoveSong: (String) -> Unit,
    onReorder: (Int, Int) -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onClearQueue: () -> Unit,
    onSetPredefinedTimer: (Int) -> Unit,
    onSetEndOfTrackTimer: (Boolean) -> Unit,
    onOpenCustomTimePicker: () -> Unit,
    onCancelTimer: () -> Unit,
    onCancelCountedPlay: () -> Unit,
    onPlayCounter: (Int) -> Unit,
    onRequestSaveAsPlaylist: (ImmutableList<Song>, String, (String, Set<String>) -> Unit) -> Unit,
    onQueueDragStart: () -> Unit,
    onQueueDrag: (Float) -> Unit,
    onQueueRelease: (Float, Float) -> Unit
) {
    if (!shouldRenderLayer) return

    LaunchedEffect(configurationResetKey) {
        onQueueSheetHeightPxChange(0f)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (showQueueScrim) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .zIndex(0f)
                    .graphicsLayer { alpha = queueScrimAlphaProvider() }
                    .background(MaterialTheme.colorScheme.scrim)
            )
        }

        val shouldRenderQueueSheet = remember(showQueueSheet, keepQueueSheetWarm) {
            showQueueSheet || keepQueueSheetWarm
        }

        if (shouldRenderQueueSheet) {
            MaterialTheme(
                colorScheme = albumColorScheme,
                typography = MaterialTheme.typography,
                shapes = MaterialTheme.shapes
            ) {
                QueueBottomSheet(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(0, queueSheetOffset.value.roundToInt()) }
                        .graphicsLayer {
                            alpha = if (showQueueSheet) 1f else 0f
                        }
                        .onGloballyPositioned { coordinates ->
                            val measuredHeight = coordinates.size.height.toFloat()
                            if (queueSheetHeightPx != measuredHeight) {
                                onQueueSheetHeightPxChange(measuredHeight)
                            }
                        },
                    queue = currentPlaybackQueue,
                    currentQueueSourceName = currentQueueSourceName,
                    currentSongId = infrequentPlayerState.currentSong?.id,
                    currentMediaItemIndex = currentMediaItemIndex,
                    isVisible = showQueueSheet,
                    isPlaying = infrequentPlayerState.isPlaying,
                    onDismiss = onDismissQueue,
                    onSongInfoClick = onSongInfoClick,
                    onPlaySong = onPlaySong,
                    onRemoveSong = onRemoveSong,
                    onReorder = onReorder,
                    repeatMode = infrequentPlayerState.repeatMode,
                    isShuffleOn = infrequentPlayerState.isShuffleEnabled,
                    onToggleRepeat = onToggleRepeat,
                    onToggleShuffle = onToggleShuffle,
                    onClearQueue = onClearQueue,
                    activeTimerValueDisplay = activeTimerValueDisplay,
                    activeTimerDurationMinutes = activeTimerDurationMinutes,
                    playCount = playCount,
                    isEndOfTrackTimerActive = isEndOfTrackTimerActive,
                    onSetPredefinedTimer = onSetPredefinedTimer,
                    onSetEndOfTrackTimer = onSetEndOfTrackTimer,
                    onOpenCustomTimePicker = onOpenCustomTimePicker,
                    onCancelTimer = onCancelTimer,
                    onCancelCountedPlay = onCancelCountedPlay,
                    onPlayCounter = onPlayCounter,
                    onRequestSaveAsPlaylist = onRequestSaveAsPlaylist,
                    onQueueDragStart = onQueueStartDragWrapper(onQueueDragStart),
                    onQueueDrag = onQueueDrag,
                    onQueueRelease = onQueueRelease,
                    queueSheetOffset = queueSheetOffset,
                    predictiveBackProgress = queuePredictiveBackProgress
                )
            }
        }
    }
}

private fun onQueueStartDragWrapper(block: () -> Unit): () -> Unit = block

@Composable
internal fun UnifiedPlayerSongInfoLayer(
    selectedSongForInfo: Song?,
    albumColorScheme: ColorScheme,
    playerViewModel: SharedPlayerViewModel,
    currentPlaybackQueueProvider: () -> ImmutableList<Song>,
    currentQueueSourceNameProvider: () -> String,
    onDismissSongInfo: () -> Unit,
    onNavigateToAlbum: (Song) -> Unit,
    onNavigateToArtist: (Song) -> Unit,
    onNavigateToGenre: (Song) -> Unit
) {
    selectedSongForInfo?.let { staticSong ->
        val liveSongState by remember(playerViewModel, staticSong.id) {
            playerViewModel.observeSong(staticSong.id).map { it ?: staticSong }
        }.collectAsStateWithLifecycle(initialValue = staticSong)

        val liveSong = liveSongState

        MaterialTheme(
            colorScheme = albumColorScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            RecentlyPlayedSongOptionsSheet(
                song = liveSong,
                queueSongs = currentPlaybackQueueProvider(),
                queueName = currentQueueSourceNameProvider(),
                playerViewModel = playerViewModel,
                onDismiss = onDismissSongInfo,
                onNavigateToAlbum = onNavigateToAlbum,
                onNavigateToArtist = { artistIdStr ->
                    val targetArtistId = artistIdStr.toLongOrNull() ?: liveSong.artistId
                    onNavigateToArtist(liveSong.copy(artistId = targetArtistId))
                },
                onNavigateToGenre = onNavigateToGenre,
                onRemoveFromQueue = {
                    playerViewModel.removeSongFromQueue(liveSong.id)
                }
            )
        }
    }
}

@Composable
internal fun UnifiedPlayerQueueAndSongInfoHost(
    shouldRenderHost: Boolean,
    keepQueueSheetWarm: Boolean,
    isQueueTelemetryActive: Boolean,
    albumColorScheme: ColorScheme,
    queueScrimAlphaProvider: () -> Float,
    showQueueScrim: Boolean,
    showQueueSheet: Boolean,
    queueHiddenOffsetPx: Float,
    queueSheetOffset: Animatable<Float, AnimationVector1D>,
    queuePredictiveBackProgress: Animatable<Float, AnimationVector1D>,
    queueSheetHeightPx: Float,
    onQueueSheetHeightPxChange: (Float) -> Unit,
    configurationResetKey: Any,
    currentQueueSourceName: String,
    infrequentPlayerState: StablePlayerState,
    playerViewModel: SharedPlayerViewModel,
    selectedSongForInfo: Song?,
    onSelectedSongForInfoChange: (Song?) -> Unit,
    onAnimateQueueSheet: (Boolean) -> Unit,
    onBeginQueueDrag: () -> Unit,
    onDragQueueBy: (Float) -> Unit,
    onEndQueueDrag: (Float, Float) -> Unit,
    onLaunchSaveQueueOverlay: (ImmutableList<Song>, String, (String, Set<String>) -> Unit) -> Unit,
    onNavigateToAlbum: (Song) -> Unit,
    onNavigateToArtist: (Song) -> Unit,
    onNavigateToGenre: (Song) -> Unit
) {
    if (!shouldRenderHost) return

    val currentPlaybackQueue by playerViewModel.queueFlow.collectAsStateWithLifecycle()
    val latestPlaybackQueue = rememberUpdatedState(currentPlaybackQueue)
    val latestQueueSourceName = rememberUpdatedState(currentQueueSourceName)
    val inactiveTimerValueDisplayState = rememberUpdatedState<String?>(null)
    val inactiveTimerDurationMinutesState = rememberUpdatedState<Int?>(null)
    val inactivePlayCountState = rememberUpdatedState(0f)
    val inactiveEndOfTrackTimerActiveState = rememberUpdatedState(false)
    val activeTimerValueDisplay: State<String?> =
        if (isQueueTelemetryActive) {
            playerViewModel.activeTimerValueDisplay.collectAsStateWithLifecycle()
        } else {
            inactiveTimerValueDisplayState
        }
    val activeTimerDurationMinutes: State<Int?> =
        if (isQueueTelemetryActive) {
            playerViewModel.activeTimerDurationMinutes.collectAsStateWithLifecycle()
        } else {
            inactiveTimerDurationMinutesState
        }
    val playCount: State<Float> =
        if (isQueueTelemetryActive) {
            playerViewModel.playCount.collectAsStateWithLifecycle()
        } else {
            inactivePlayCountState
        }
    val isEndOfTrackTimerActive: State<Boolean> =
        if (isQueueTelemetryActive) {
            playerViewModel.isEndOfTrackTimerActive.collectAsStateWithLifecycle()
        } else {
            inactiveEndOfTrackTimerActiveState
        }

    CompositionLocalProvider(
        LocalMaterialTheme provides albumColorScheme
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val onDismissQueueRequest = remember(onAnimateQueueSheet) { { onAnimateQueueSheet(false) } }
            val onQueueSongInfoClick = remember(onSelectedSongForInfoChange) {
                { song: Song -> onSelectedSongForInfoChange(song) }
            }
            val onPlayQueueSong = remember(playerViewModel) {
                { song: Song, index: Int ->
                    playerViewModel.showAndPlaySong(
                        song = song,
                        queue = latestPlaybackQueue.value,
                        sourceName = latestQueueSourceName.value,
                        indexInQueue = index
                    )
                }
            }
            val onRemoveQueueSong = remember(playerViewModel) {
                { id: String -> playerViewModel.removeSongFromQueue(id) }
            }
            val onReorderQueue = remember(playerViewModel) {
                { from: Int, to: Int -> playerViewModel.reorderQueueItem(from, to) }
            }
            val onToggleRepeat = remember(playerViewModel) { { playerViewModel.cycleRepeatMode() } }
            val onToggleShuffle = remember(playerViewModel) { { playerViewModel.toggleShuffle() } }
            val onClearQueue = remember(playerViewModel) { { playerViewModel.clearQueueExceptCurrent() } }
            val onSetPredefinedTimer = remember(playerViewModel) {
                { minutes: Int -> playerViewModel.setSleepTimer(minutes) }
            }
            val onSetEndOfTrackTimer = remember(playerViewModel) {
                { enable: Boolean -> playerViewModel.setEndOfTrackTimer(enable) }
            }
            val onOpenCustomTimePicker: () -> Unit = remember {
                { overlaysLogger.d { "OpenCustomTimePicker clicked" } }
            }
            val onCancelTimer = remember(playerViewModel) { { playerViewModel.cancelSleepTimer() } }
            val onCancelCountedPlay = remember(playerViewModel) { playerViewModel::cancelCountedPlay }
            val onPlayCounter = remember(playerViewModel) { playerViewModel::playCounted }
            val onRequestSavePlaylist = remember(onLaunchSaveQueueOverlay) {
                { songs: ImmutableList<Song>, defName: String, onConf: (String, Set<String>) -> Unit ->
                    onLaunchSaveQueueOverlay(songs, defName, onConf)
                }
            }
            val onQueueStartDrag = remember(onBeginQueueDrag) { { onBeginQueueDrag() } }
            val onQueueDrag = remember(onDragQueueBy) { { drag: Float -> onDragQueueBy(drag) } }
            val onQueueRelease = remember(onEndQueueDrag) {
                { drag: Float, vel: Float -> onEndQueueDrag(drag, vel) }
            }
            val playbackQueueProvider = remember { { latestPlaybackQueue.value } }
            val queueSourceNameProvider = remember { { latestQueueSourceName.value } }

            UnifiedPlayerQueueLayer(
                shouldRenderLayer = true,
                keepQueueSheetWarm = keepQueueSheetWarm,
                albumColorScheme = albumColorScheme,
                queueScrimAlphaProvider = queueScrimAlphaProvider,
                showQueueScrim = showQueueScrim,
                showQueueSheet = showQueueSheet,
                queueHiddenOffsetPx = queueHiddenOffsetPx,
                queueSheetOffset = queueSheetOffset,
                queuePredictiveBackProgress = queuePredictiveBackProgress,
                queueSheetHeightPx = queueSheetHeightPx,
                onQueueSheetHeightPxChange = onQueueSheetHeightPxChange,
                configurationResetKey = configurationResetKey,
                currentPlaybackQueue = currentPlaybackQueue,
                currentQueueSourceName = currentQueueSourceName,
                currentMediaItemIndex = infrequentPlayerState.currentMediaItemIndex,
                infrequentPlayerState = infrequentPlayerState,
                activeTimerValueDisplay = activeTimerValueDisplay,
                activeTimerDurationMinutes = activeTimerDurationMinutes,
                playCount = playCount,
                isEndOfTrackTimerActive = isEndOfTrackTimerActive,
                onDismissQueue = onDismissQueueRequest,
                onSongInfoClick = onQueueSongInfoClick,
                onPlaySong = onPlayQueueSong,
                onRemoveSong = onRemoveQueueSong,
                onReorder = onReorderQueue,
                onToggleRepeat = onToggleRepeat,
                onToggleShuffle = onToggleShuffle,
                onClearQueue = onClearQueue,
                onSetPredefinedTimer = onSetPredefinedTimer,
                onSetEndOfTrackTimer = onSetEndOfTrackTimer,
                onOpenCustomTimePicker = onOpenCustomTimePicker,
                onCancelTimer = onCancelTimer,
                onCancelCountedPlay = onCancelCountedPlay,
                onPlayCounter = onPlayCounter,
                onRequestSaveAsPlaylist = onRequestSavePlaylist,
                onQueueDragStart = onQueueStartDrag,
                onQueueDrag = onQueueDrag,
                onQueueRelease = onQueueRelease
            )

            UnifiedPlayerSongInfoLayer(
                selectedSongForInfo = selectedSongForInfo,
                albumColorScheme = albumColorScheme,
                playerViewModel = playerViewModel,
                currentPlaybackQueueProvider = playbackQueueProvider,
                currentQueueSourceNameProvider = queueSourceNameProvider,
                onDismissSongInfo = { onSelectedSongForInfoChange(null) },
                onNavigateToAlbum = onNavigateToAlbum,
                onNavigateToArtist = onNavigateToArtist,
                onNavigateToGenre = onNavigateToGenre
            )
        }
    }
}

@Composable
internal fun UnifiedPlayerSaveQueueLayer(
    pendingOverlay: SaveQueueOverlayData?,
    onDismissOverlay: () -> Unit
) {
    pendingOverlay?.let { overlay ->
        SaveQueueAsPlaylistSheet(
            songs = overlay.songs,
            defaultName = overlay.defaultName,
            onDismiss = onDismissOverlay,
            onConfirm = { name, selectedIds ->
                overlay.onConfirm(name, selectedIds)
                onDismissOverlay()
            }
        )
    }
}
