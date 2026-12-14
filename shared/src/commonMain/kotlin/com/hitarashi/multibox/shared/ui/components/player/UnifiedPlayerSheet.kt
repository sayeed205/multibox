package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hitarashi.multibox.presentation.viewmodel.PlayerSheetState
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.player.scoped.LocalPlayerArtworkMorphState
import com.hitarashi.multibox.shared.ui.components.player.scoped.PlayerAlbumNavigationEffect
import com.hitarashi.multibox.shared.ui.components.player.scoped.PlayerArtistNavigationEffect
import com.hitarashi.multibox.shared.ui.components.player.scoped.PlayerArtworkMorphOverlay
import com.hitarashi.multibox.shared.ui.components.player.scoped.PlayerControlsMorphOverlay
import com.hitarashi.multibox.shared.ui.components.player.scoped.PlayerMetaMorphOverlay
import com.hitarashi.multibox.shared.ui.components.player.scoped.PlayerSheetPredictiveBackHandler
import com.hitarashi.multibox.shared.ui.components.player.scoped.QueuePredictiveBackHandler
import com.hitarashi.multibox.shared.ui.components.player.scoped.QueueSheetRuntimeEffects
import com.hitarashi.multibox.shared.ui.components.player.scoped.SheetMotionController
import com.hitarashi.multibox.shared.ui.components.player.scoped.computeShouldRenderQueueHost
import com.hitarashi.multibox.shared.ui.components.player.scoped.miniPlayerHorizontalGesture
import com.hitarashi.multibox.shared.ui.components.player.scoped.playerContentOffsetXPx
import com.hitarashi.multibox.shared.ui.components.player.scoped.playerContentWidthPx
import com.hitarashi.multibox.shared.ui.components.player.scoped.playerSheetVerticalDragGesture
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberFullPlayerCompositionPolicy
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberFullPlayerVisualState
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberMiniPlayerDismissGestureHandler
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberMiniPlayerSkipGestureHandler
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberPlayerArtworkMorphState
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberPrewarmFullPlayer
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberQueueSheetState
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberSheetActionHandlers
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberSheetBackAndDragState
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberSheetInteractionState
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberSheetModalOverlayController
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberSheetOverlayState
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberSheetThemeState
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberSheetVisualState
import com.hitarashi.multibox.shared.ui.components.player.scoped.sheetHorizontalPaddingPx
import com.hitarashi.multibox.shared.ui.components.rememberCreateFilePickerLauncher
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxAmoledTheme
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_player_sheet_collapsed
import multibox.shared.generated.resources.cd_player_sheet_collapsed_no_track
import multibox.shared.generated.resources.cd_player_sheet_expanded
import multibox.shared.generated.resources.cd_player_sheet_expanded_no_track
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PLAYER_SHEET_COLLAPSED_TEST_TAG = "player_sheet_collapsed"
private const val PLAYER_SHEET_EXPANDED_TEST_TAG = "player_sheet_expanded"

internal fun playerSheetTestTag(state: PlayerSheetState): String =
    when (state) {
        PlayerSheetState.COLLAPSED -> PLAYER_SHEET_COLLAPSED_TEST_TAG
        PlayerSheetState.EXPANDED -> PLAYER_SHEET_EXPANDED_TEST_TAG
    }

@Composable
private fun rememberPlayerSheetContentDescription(
    state: PlayerSheetState,
    songTitle: String?
): String {
    val title = songTitle?.takeIf { it.isNotBlank() }
    return when (state) {
        PlayerSheetState.COLLAPSED ->
            if (title != null) {
                stringResource(Res.string.cd_player_sheet_collapsed, title)
            } else {
                stringResource(Res.string.cd_player_sheet_collapsed_no_track)
            }
        PlayerSheetState.EXPANDED ->
            if (title != null) {
                stringResource(Res.string.cd_player_sheet_expanded, title)
            } else {
                stringResource(Res.string.cd_player_sheet_expanded_no_track)
            }
    }
}

private data class PlayerUiSheetSlice(
    val currentQueueSourceName: String = "",
    val preparingSongId: String? = null
)

@Composable
fun UnifiedPlayerSheet(
    playerViewModel: SharedPlayerViewModel,
    sheetCollapsedTargetY: Float,
    containerHeight: Dp,
    onNavigateToAlbumId: (Long, String?) -> Unit,
    onNavigateToArtistId: (Long) -> Unit,
    onNavigateToGenreId: (String) -> Unit,
    routeKey: Any? = Unit,
    collapsedStateHorizontalPadding: Dp = 12.dp,
    collapsedStateHorizontalPaddingStart: Dp = collapsedStateHorizontalPadding,
    collapsedStateHorizontalPaddingEnd: Dp = collapsedStateHorizontalPadding,
    hideMiniPlayer: Boolean = false,
    containerWidth: Dp = Dp.Unspecified,
    playerContentExpansionFraction: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) }
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    var pendingLyricsExport by remember { mutableStateOf<SharedPlayerViewModel.LyricsExportRequest?>(null) }
    val lyricsExportLauncher = rememberCreateFilePickerLauncher(
        mimeType = "application/octet-stream",
        suggestedName = pendingLyricsExport?.suggestedFileName ?: "lyrics.lrc",
        onPicked = { uri ->
            val pending = pendingLyricsExport
            pendingLyricsExport = null
            if (uri != null && pending != null) {
                playerViewModel.writeLyricsExportToUri(uri, pending.content)
            }
        }
    )

    LaunchedEffect(pendingLyricsExport) {
        if (pendingLyricsExport != null) {
            lyricsExportLauncher()
        }
    }

    LaunchedEffect(playerViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            playerViewModel.lyricsExportRequest.collect { request ->
                pendingLyricsExport = request
            }
        }
    }

    val infrequentPlayerStateReference = playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val infrequentPlayerState = infrequentPlayerStateReference.value

    val currentPositionState = playerViewModel.currentPlaybackPosition.collectAsStateWithLifecycle()
    val positionToDisplayProvider = remember(currentPositionState) {
        { currentPositionState.value }
    }

    val isFavorite by playerViewModel.isCurrentSongFavorite.collectAsStateWithLifecycle()

    val playerUiSheetSlice by remember {
        playerViewModel.playerUiState
            .map { state ->
                PlayerUiSheetSlice(
                    currentQueueSourceName = state.currentQueueSourceName,
                    preparingSongId = state.preparingSongId
                )
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = PlayerUiSheetSlice())
    val currentQueueSourceName = playerUiSheetSlice.currentQueueSourceName
    val preparingSongId = playerUiSheetSlice.preparingSongId

    val currentSheetContentState by playerViewModel.sheetState.collectAsStateWithLifecycle()
    val predictiveBackCollapseProgress by playerViewModel.predictiveBackCollapseFraction.collectAsStateWithLifecycle()
    val predictiveBackSwipeEdge by playerViewModel.predictiveBackSwipeEdge.collectAsStateWithLifecycle()
    val prewarmFullPlayer = rememberPrewarmFullPlayer(infrequentPlayerState.currentSong != null)

    val playerConfig by playerViewModel.playerConfigSlice.collectAsStateWithLifecycle()
    val carouselStyle = playerConfig.carouselStyle
    val fullPlayerLoadingTweaks = playerConfig.fullPlayerLoadingTweaks
    val tapBackgroundClosesPlayer = playerConfig.tapBackgroundClosesPlayer
    val useSmoothCorners = playerConfig.useSmoothCorners
    val playerThemePreference = playerConfig.playerThemePreference
    val miniPlayerSwipeToSkip = playerConfig.miniPlayerSwipeToSkip

    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val windowWidthDp = with(density) { containerSize.width.toDp() }
    val windowHeightDp = with(density) { containerSize.height.toDp() }
    val scope = rememberCoroutineScope()

    val offsetAnimatable = remember { Animatable(0f) }
    val screenWidthPx = remember(containerWidth, containerSize.width, density) {
        if (containerWidth != Dp.Unspecified && containerWidth > 0.dp) {
            with(density) { containerWidth.toPx() }
        } else {
            containerSize.width.toFloat().coerceAtLeast(1f)
        }
    }
    val dismissThresholdPx = remember(screenWidthPx) { screenWidthPx * 0.4f }

    val skipOffsetX = remember { Animatable(0f) }
    val skipContentAlpha = remember { Animatable(1f) }
    val collapsedDismissOffsetY = remember { Animatable(0f) }
    val collapsedDismissTravelPx = remember(containerHeight, sheetCollapsedTargetY, density) {
        with(density) {
            (containerHeight.toPx() - sheetCollapsedTargetY + 24.dp.toPx())
                .coerceAtLeast(MiniPlayerHeight.toPx())
        }
    }

    val swipeDismissProgress by remember(dismissThresholdPx, collapsedDismissTravelPx) {
        derivedStateOf {
            val horizontal =
                if (dismissThresholdPx == 0f) 0f
                else abs(offsetAnimatable.value) / dismissThresholdPx
            val vertical = collapsedDismissOffsetY.value / collapsedDismissTravelPx
            maxOf(horizontal, vertical).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(miniPlayerSwipeToSkip) {
        if (skipOffsetX.value != 0f) skipOffsetX.snapTo(0f)
        if (skipContentAlpha.value != 1f) skipContentAlpha.snapTo(1f)
        if (collapsedDismissOffsetY.value != 0f) collapsedDismissOffsetY.snapTo(0f)
        if (offsetAnimatable.value != 0f) offsetAnimatable.snapTo(0f)
    }

    val screenHeightPx = remember(containerSize.height) {
        containerSize.height.toFloat().coerceAtLeast(1f)
    }
    val miniPlayerContentHeightPx = remember(density) { with(density) { MiniPlayerHeight.toPx() } }

    val isOutputConnecting = false
    val showPlayerContentArea by remember(infrequentPlayerState.currentSong) {
        derivedStateOf { infrequentPlayerState.currentSong != null }
    }

    val visualOvershootScaleY = remember { Animatable(1f) }
    val initialFullPlayerOffsetY = remember(density) { with(density) { 24.dp.toPx() } }
    val sheetAnimationSpec = remember {
        tween<Float>(durationMillis = ANIMATION_DURATION_MS, easing = FastOutSlowInEasing)
    }
    val sheetAnimationMutex = remember { MutatorMutex() }
    val sheetExpandedTargetY = 0f
    val initialY =
        if (currentSheetContentState == PlayerSheetState.COLLAPSED) sheetCollapsedTargetY
        else sheetExpandedTargetY
    val currentSheetTranslationY = remember { Animatable(initialY) }
    val sheetMotionController = remember(
        currentSheetTranslationY,
        playerContentExpansionFraction,
        sheetAnimationMutex,
        sheetAnimationSpec
    ) {
        SheetMotionController(
            translationY = currentSheetTranslationY,
            expansionFraction = playerContentExpansionFraction,
            mutex = sheetAnimationMutex,
            defaultAnimationSpec = sheetAnimationSpec,
            expandedY = sheetExpandedTargetY
        )
    }

    PlayerArtistNavigationEffect(
        onNavigateToArtist = onNavigateToArtistId,
        sheetCollapsedTargetY = sheetCollapsedTargetY,
        sheetMotionController = sheetMotionController,
        playerViewModel = playerViewModel
    )
    PlayerAlbumNavigationEffect(
        onNavigateToAlbum = onNavigateToAlbumId,
        sheetCollapsedTargetY = sheetCollapsedTargetY,
        sheetMotionController = sheetMotionController,
        playerViewModel = playerViewModel
    )

    val fullPlayerVisualState = rememberFullPlayerVisualState(
        expansionFraction = playerContentExpansionFraction,
        initialOffsetY = initialFullPlayerOffsetY
    )
    val fullPlayerCompositionPolicy = rememberFullPlayerCompositionPolicy(
        currentSongId = infrequentPlayerState.currentSong?.id,
        currentSheetState = currentSheetContentState,
        expansionFraction = playerContentExpansionFraction
    )
    val shouldRenderFullPlayer = fullPlayerCompositionPolicy.shouldRenderFullPlayer

    DisposableEffect(shouldRenderFullPlayer) {
        playerViewModel.setSliderUiMounted(shouldRenderFullPlayer)
        onDispose { playerViewModel.setSliderUiMounted(false) }
    }

    suspend fun animatePlayerSheet(
        targetExpanded: Boolean,
        animationSpec: AnimationSpec<Float> = sheetAnimationSpec,
        initialVelocity: Float = 0f
    ) {
        sheetMotionController.animateTo(
            targetExpanded = targetExpanded,
            canExpand = showPlayerContentArea,
            collapsedY = sheetCollapsedTargetY,
            animationSpec = animationSpec,
            initialVelocity = initialVelocity
        )
    }

    LaunchedEffect(sheetCollapsedTargetY, sheetMotionController) {
        sheetMotionController.syncToExpansion(sheetCollapsedTargetY)
    }

    var previousSheetState by remember { mutableStateOf(currentSheetContentState) }
    LaunchedEffect(showPlayerContentArea, currentSheetContentState) {
        val targetExpanded = showPlayerContentArea && currentSheetContentState == PlayerSheetState.EXPANDED
        val shouldBounceCollapse =
            showPlayerContentArea &&
                previousSheetState == PlayerSheetState.EXPANDED &&
                currentSheetContentState == PlayerSheetState.COLLAPSED

        previousSheetState = currentSheetContentState
        animatePlayerSheet(targetExpanded = targetExpanded)

        if (showPlayerContentArea) {
            scope.launch {
                visualOvershootScaleY.snapTo(1f)
                if (targetExpanded) {
                    visualOvershootScaleY.animateTo(
                        targetValue = 1f,
                        animationSpec = keyframes {
                            durationMillis = 50
                            1.0f at 0
                            1.05f at 125
                            1.0f at 250
                        }
                    )
                } else if (shouldBounceCollapse) {
                    visualOvershootScaleY.snapTo(0.96f)
                    visualOvershootScaleY.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        )
                    )
                } else {
                    visualOvershootScaleY.snapTo(1f)
                }
            }
        } else {
            scope.launch { visualOvershootScaleY.snapTo(1f) }
        }
    }

    val sheetVisualState = rememberSheetVisualState(
        showPlayerContentArea = showPlayerContentArea,
        collapsedStateHorizontalPadding = collapsedStateHorizontalPadding,
        collapsedStateHorizontalPaddingStart = collapsedStateHorizontalPaddingStart,
        collapsedStateHorizontalPaddingEnd = collapsedStateHorizontalPaddingEnd,
        predictiveBackCollapseProgress = predictiveBackCollapseProgress,
        playerContentExpansionFraction = playerContentExpansionFraction,
        containerHeight = containerHeight,
        currentSheetTranslationY = currentSheetTranslationY,
        sheetCollapsedTargetY = sheetCollapsedTargetY
    )
    val currentBottomPadding = sheetVisualState.currentBottomPadding
    val playerContentAreaHeightPxProvider = sheetVisualState.playerContentAreaHeightPxProvider
    val visualSheetTranslationYProvider = sheetVisualState.visualSheetTranslationYProvider
    val overallSheetTopCornerRadiusProvider = sheetVisualState.overallSheetTopCornerRadiusProvider
    val playerContentActualBottomRadiusProvider = sheetVisualState.playerContentActualBottomRadiusProvider
    val currentHorizontalPaddingStartPxProvider = sheetVisualState.currentHorizontalPaddingStartPxProvider
    val currentHorizontalPaddingEndPxProvider = sheetVisualState.currentHorizontalPaddingEndPxProvider

    val isMediumOrExpandedWidth = windowWidthDp >= 600.dp
    val isCompactHeight = windowHeightDp < 480.dp
    val canFitTwoPanes = windowWidthDp >= 660.dp
    val isFoldableTwoPane = isMediumOrExpandedWidth && !isCompactHeight && canFitTwoPanes

    val queueSheetState = rememberQueueSheetState(
        scope = scope,
        screenHeightPx = screenHeightPx,
        density = density,
        currentBottomPadding = currentBottomPadding,
        showPlayerContentArea = showPlayerContentArea,
        currentSheetContentState = currentSheetContentState
    )
    val showQueueSheet = queueSheetState.showQueueSheet
    val allowQueueSheetInteraction = queueSheetState.allowQueueSheetInteraction
    val queueSheetOffset = queueSheetState.queueSheetOffset
    val queueSheetHeightPx = queueSheetState.queueSheetHeightPx
    val queueHiddenOffsetPx = queueSheetState.queueHiddenOffsetPx
    val queueSheetController = queueSheetState.queueSheetController

    LaunchedEffect(isFoldableTwoPane) {
        if (isFoldableTwoPane && showQueueSheet) {
            queueSheetController.animateTo(false)
        }
    }
    val onQueueSheetHeightPxChange = queueSheetState.onQueueSheetHeightPxChange

    val sheetBackAndDragState = rememberSheetBackAndDragState(
        showPlayerContentArea = showPlayerContentArea,
        currentSheetContentState = currentSheetContentState
    )
    val canHandlePlayerBack by remember(
        sheetBackAndDragState.predictiveBackEnabled,
        showQueueSheet,
        isFoldableTwoPane
    ) {
        derivedStateOf {
            sheetBackAndDragState.predictiveBackEnabled &&
                (!showQueueSheet || isFoldableTwoPane)
        }
    }
    val velocityTracker = remember { VelocityTracker() }
    val sheetModalOverlayController = rememberSheetModalOverlayController(
        scope = scope,
        queueSheetController = queueSheetController,
        animationDurationMs = ANIMATION_DURATION_MS,
        onCollapsePlayerSheet = { playerViewModel.collapsePlayerSheet() }
    )
    val pendingSaveQueueOverlay = sheetModalOverlayController.pendingSaveQueueOverlay
    val selectedSongForInfo = sheetModalOverlayController.selectedSongForInfo
    val sheetActionHandlers = rememberSheetActionHandlers(
        scope = scope,
        onNavigateToAlbumId = onNavigateToAlbumId,
        onNavigateToArtistId = onNavigateToArtistId,
        onNavigateToGenreId = onNavigateToGenreId,
        playerViewModel = playerViewModel,
        sheetMotionController = sheetMotionController,
        queueSheetController = queueSheetController,
        sheetModalOverlayController = sheetModalOverlayController,
        sheetCollapsedTargetY = sheetCollapsedTargetY
    )

    val hapticFeedback = LocalHapticFeedback.current
    val miniDismissGestureHandler = rememberMiniPlayerDismissGestureHandler(
        scope = scope,
        density = density,
        hapticFeedback = hapticFeedback,
        offsetAnimatable = offsetAnimatable,
        screenWidthPx = screenWidthPx,
        onDismissPlaylistAndShowUndo = { playerViewModel.dismissPlaylistAndShowUndo() },
        onDismissStarted = { playerViewModel.setMiniPlayerDismissing(true) },
        onPrevious = { playerViewModel.previousSong() },
        onNext = { playerViewModel.nextSong() }
    )
    val miniSkipGestureHandler = rememberMiniPlayerSkipGestureHandler(
        scope = scope,
        hapticFeedback = hapticFeedback,
        translationXAnimatable = skipOffsetX,
        contentAlphaAnimatable = skipContentAlpha,
        screenWidthPx = screenWidthPx,
        onSkipToNext = { playerViewModel.nextSong() },
        onSkipToPrevious = { playerViewModel.forcePreviousSong() }
    )

    QueueSheetRuntimeEffects(
        queueSheetController = queueSheetController,
        queueSheetOffset = queueSheetOffset,
        queueHiddenOffsetPx = queueHiddenOffsetPx,
        showQueueSheet = showQueueSheet,
        allowQueueSheetInteraction = allowQueueSheetInteraction,
        onTopEdgeReached = {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    )

    PlayerSheetPredictiveBackHandler(
        enabled = canHandlePlayerBack,
        playerViewModel = playerViewModel,
        sheetCollapsedTargetY = sheetCollapsedTargetY,
        sheetExpandedTargetY = sheetExpandedTargetY,
        sheetMotionController = sheetMotionController,
        animationDurationMs = ANIMATION_DURATION_MS,
        onSwipeEdgeChanged = { playerViewModel.updatePredictiveBackSwipeEdge(it) },
        registrationKey = routeKey
    )

    val queuePredictiveBackProgress = remember { Animatable(0f) }
    val sheetOverlayState = rememberSheetOverlayState(
        density = density,
        showPlayerContentArea = showPlayerContentArea,
        hideMiniPlayer = hideMiniPlayer,
        showQueueSheet = showQueueSheet,
        queueHiddenOffsetPx = queueHiddenOffsetPx,
        screenHeightPx = screenHeightPx,
        queueSheetOffset = queueSheetOffset,
        queuePredictiveBackProgress = queuePredictiveBackProgress
    )
    val internalIsKeyboardVisible = sheetOverlayState.internalIsKeyboardVisible
    val actuallyShowSheetContent = sheetOverlayState.actuallyShowSheetContent
    val isQueueVisible = sheetOverlayState.isQueueVisible
    val queueVisualOpenFractionProvider = sheetOverlayState.queueVisualOpenFractionProvider
    val queueScrimAlphaProvider = sheetOverlayState.queueScrimAlphaProvider
    val showQueueScrim = sheetOverlayState.showQueueScrim
    val isQueueOccludingPlayer = sheetOverlayState.isQueueOccludingPlayer
    val shouldRenderQueueHost = computeShouldRenderQueueHost(
        isKeyboardVisible = internalIsKeyboardVisible,
        isQueueShown = showQueueSheet,
        isSongInfoShown = selectedSongForInfo != null
    )
    val isQueueTelemetryActive = showQueueSheet

    LaunchedEffect(showQueueSheet) {
        playerViewModel.updateQueueSheetVisibility(showQueueSheet)
    }
    val isPlayerSheetHandlingBack = canHandlePlayerBack || (!isFoldableTwoPane && isQueueVisible && !internalIsKeyboardVisible)
    SideEffect {
        playerViewModel.playerSheetBackCoordinator.updatePlayerSheetHandlingBack(isPlayerSheetHandlingBack)
    }
    DisposableEffect(playerViewModel) {
        onDispose {
            playerViewModel.updateQueueSheetVisibility(false)
            playerViewModel.playerSheetBackCoordinator.updatePlayerSheetHandlingBack(false)
        }
    }

    val activePlayerSchemePair by playerViewModel.activePlayerColorSchemePair.collectAsStateWithLifecycle()
    val themedAlbumArtUri by playerViewModel.currentThemedAlbumArtUri.collectAsStateWithLifecycle()
    val isDarkTheme = LocalMultiboxDarkTheme.current
    val currentSong = infrequentPlayerState.currentSong
    val sheetThemeState = rememberSheetThemeState(
        activePlayerSchemePair = activePlayerSchemePair,
        isDarkTheme = isDarkTheme,
        playerThemePreference = playerThemePreference,
        currentSong = currentSong,
        themedAlbumArtUri = themedAlbumArtUri,
        preparingSongId = preparingSongId,
        systemColorScheme = MaterialTheme.colorScheme,
        isAmoledTheme = LocalMultiboxAmoledTheme.current
    )
    val albumColorScheme = sheetThemeState.albumColorScheme
    val miniPlayerScheme = sheetThemeState.miniPlayerScheme
    val isPreparingPlayback = sheetThemeState.isPreparingPlayback
    val miniReadyAlpha = sheetThemeState.miniReadyAlpha
    val miniAppearScale = sheetThemeState.miniAppearScale
    val playerAreaBackground = sheetThemeState.playerAreaBackground

    val isDragging = sheetBackAndDragState.isDragging
    val visualCardShadowElevation by remember(showQueueSheet, miniReadyAlpha, isDragging) {
        derivedStateOf {
            if (
                showQueueSheet ||
                isDragging ||
                playerContentExpansionFraction.isRunning ||
                playerContentExpansionFraction.value > 0.18f
            ) {
                0.dp
            } else {
                (3f * miniReadyAlpha).dp
            }
        }
    }

    val sheetInteractionState = rememberSheetInteractionState(
        scope = scope,
        velocityTracker = velocityTracker,
        sheetMotionController = sheetMotionController,
        playerContentExpansionFraction = playerContentExpansionFraction,
        currentSheetTranslationY = currentSheetTranslationY,
        visualOvershootScaleY = visualOvershootScaleY,
        sheetCollapsedTargetY = sheetCollapsedTargetY,
        sheetExpandedTargetY = sheetExpandedTargetY,
        miniPlayerContentHeightPx = miniPlayerContentHeightPx,
        currentSheetContentState = currentSheetContentState,
        showPlayerContentArea = showPlayerContentArea,
        overallSheetTopCornerRadiusProvider = overallSheetTopCornerRadiusProvider,
        playerContentActualBottomRadiusProvider = playerContentActualBottomRadiusProvider,
        useSmoothCorners = useSmoothCorners,
        isDragging = sheetBackAndDragState.isDragging,
        collapsedDismissOffsetY = collapsedDismissOffsetY,
        collapsedDismissEnabled = miniPlayerSwipeToSkip,
        collapsedDismissTravelPx = collapsedDismissTravelPx,
        onAnimateSheet = { targetExpanded, animationSpec, initialVelocity ->
            if (animationSpec == null) {
                animatePlayerSheet(targetExpanded = targetExpanded)
            } else {
                animatePlayerSheet(
                    targetExpanded = targetExpanded,
                    animationSpec = animationSpec,
                    initialVelocity = initialVelocity
                )
            }
        },
        onExpandSheetState = { playerViewModel.expandPlayerSheet() },
        onCollapseSheetState = { playerViewModel.collapsePlayerSheet() },
        onDraggingChange = sheetBackAndDragState.onDraggingChange,
        onDraggingPlayerAreaChange = sheetBackAndDragState.onDraggingPlayerAreaChange,
        onCollapsedDismissStarted = { playerViewModel.setMiniPlayerDismissing(true) },
        onCollapsedDismissCommitted = { playerViewModel.dismissPlaylistAndShowUndo() }
    )

    if (!actuallyShowSheetContent) return

    val playerSheetSemanticsDescription = rememberPlayerSheetContentDescription(
        state = currentSheetContentState,
        songTitle = infrequentPlayerState.currentSong?.title
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(0, visualSheetTranslationYProvider().roundToInt()) }
            .height(containerHeight),
        shadowElevation = 0.dp,
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = currentBottomPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (showPlayerContentArea) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = offsetAnimatable.value + skipOffsetX.value
                                translationY = collapsedDismissOffsetY.value
                                scaleX = miniAppearScale
                                scaleY = visualOvershootScaleY.value * miniAppearScale
                                alpha = miniReadyAlpha * skipContentAlpha.value
                                transformOrigin = TransformOrigin(0.5f, 1f)
                            }
                            .layout { measurable, constraints ->
                                val targetHeightPx = playerContentAreaHeightPxProvider()
                                    .toInt().coerceAtLeast(0)
                                val startPaddingPx = currentHorizontalPaddingStartPxProvider()
                                    .toInt().coerceAtLeast(0)
                                val endPaddingPx = currentHorizontalPaddingEndPxProvider()
                                    .toInt().coerceAtLeast(0)
                                val innerWidth = (constraints.maxWidth - startPaddingPx - endPaddingPx)
                                    .coerceAtLeast(0)

                                val placeable = measurable.measure(
                                    constraints.copy(
                                        minWidth = innerWidth,
                                        maxWidth = innerWidth,
                                        minHeight = targetHeightPx,
                                        maxHeight = targetHeightPx
                                    )
                                )
                                layout(constraints.maxWidth, targetHeightPx) {
                                    placeable.placeRelative(startPaddingPx, 0)
                                }
                            }
                            .shadow(
                                elevation = visualCardShadowElevation,
                                shape = sheetInteractionState.playerShadowShape,
                                clip = false
                            )
                            .background(
                                color = playerAreaBackground,
                                shape = sheetInteractionState.playerShadowShape
                            )
                            .clip(sheetInteractionState.playerShadowShape)
                            .miniPlayerHorizontalGesture(
                                enabled = currentSheetContentState == PlayerSheetState.COLLAPSED,
                                skipMode = miniPlayerSwipeToSkip,
                                dismissHandler = miniDismissGestureHandler,
                                skipHandler = miniSkipGestureHandler
                            )
                            .playerSheetVerticalDragGesture(
                                enabled = sheetInteractionState.canDragSheet,
                                handler = sheetInteractionState.sheetVerticalDragGestureHandler
                            )
                            .clickable(
                                enabled = tapBackgroundClosesPlayer || currentSheetContentState == PlayerSheetState.COLLAPSED,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                playerViewModel.togglePlayerSheetState()
                            }
                            .semantics {
                                contentDescription = playerSheetSemanticsDescription
                                testTag = playerSheetTestTag(currentSheetContentState)
                            }
                    ) {
                    val artworkMorphState = rememberPlayerArtworkMorphState()
                    CompositionLocalProvider(LocalPlayerArtworkMorphState provides artworkMorphState) {
                        Box(
                            modifier = Modifier.layout { measurable, constraints ->
                                val targetContentHeightPx = containerHeight.roundToPx()
                                val fraction = playerContentExpansionFraction.value
                                val startPaddingPx =
                                    sheetHorizontalPaddingPx(currentHorizontalPaddingStartPxProvider())
                                val endPaddingPx =
                                    sheetHorizontalPaddingPx(currentHorizontalPaddingEndPxProvider())
                                val contentWidthPx = playerContentWidthPx(
                                    cardInnerWidthPx = constraints.maxWidth,
                                    startPaddingPx = startPaddingPx,
                                    endPaddingPx = endPaddingPx,
                                    expansionFraction = fraction
                                )
                                val placeable = measurable.measure(
                                    Constraints.fixed(contentWidthPx, targetContentHeightPx)
                                )
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.placeRelative(
                                        playerContentOffsetXPx(startPaddingPx, fraction),
                                        0
                                    )
                                }
                            }
                        ) {
                            UnifiedPlayerMiniAndFullLayers(
                                currentSong = infrequentPlayerState.currentSong,
                                miniPlayerScheme = miniPlayerScheme,
                                overallSheetTopCornerRadiusProvider = overallSheetTopCornerRadiusProvider,
                                infrequentPlayerState = infrequentPlayerState,
                                isOutputConnecting = isOutputConnecting,
                                isPreparingPlayback = isPreparingPlayback,
                                playerContentExpansionFraction = playerContentExpansionFraction,
                                albumColorScheme = albumColorScheme,
                                bottomSheetOpenFractionProvider = queueVisualOpenFractionProvider,
                                isQueueOccludingPlayer = isQueueOccludingPlayer,
                                fullPlayerVisualState = fullPlayerVisualState,
                                containerHeight = containerHeight,
                                currentQueueSourceName = currentQueueSourceName,
                                currentSheetContentState = currentSheetContentState,
                                carouselStyle = carouselStyle,
                                fullPlayerLoadingTweaks = fullPlayerLoadingTweaks,
                                isSheetDragGestureActive = sheetBackAndDragState.isDraggingPlayerArea,
                                playerViewModel = playerViewModel,
                                currentPositionProvider = positionToDisplayProvider,
                                isFavorite = isFavorite,
                                shouldRenderFullPlayer = shouldRenderFullPlayer,
                                currentHorizontalPaddingStartPxProvider = currentHorizontalPaddingStartPxProvider,
                                currentHorizontalPaddingEndPxProvider = currentHorizontalPaddingEndPxProvider,
                                onShowQueueClicked = sheetActionHandlers.openQueueSheet,
                                onQueueDragStart = sheetActionHandlers.beginQueueDrag,
                                onQueueDrag = sheetActionHandlers.dragQueueBy,
                                onQueueRelease = sheetActionHandlers.endQueueDrag,
                                onSongInfoClick = { song -> sheetActionHandlers.onSelectedSongForInfoChange(song) }
                            )
                        }
                        PlayerArtworkMorphOverlay(
                            song = infrequentPlayerState.currentSong,
                            expansionFraction = playerContentExpansionFraction,
                            morphState = artworkMorphState,
                            containerWidthPx = with(density) { containerWidth.toPx() },
                            containerHeightPx = screenHeightPx
                        )
                        val morphWidthPx = with(density) { containerWidth.toPx() }
                        val morphControlsEnabled = !isOutputConnecting && !isPreparingPlayback
                        val morphIsLoading =
                            (!infrequentPlayerState.isPlaying && (infrequentPlayerState.isBuffering || isPreparingPlayback)) ||
                                isOutputConnecting
                        CompositionLocalProvider(
                            LocalMaterialTheme provides miniPlayerScheme
                        ) {
                            PlayerMetaMorphOverlay(
                                song = infrequentPlayerState.currentSong,
                                isOutputConnecting = isOutputConnecting,
                                isPreparingPlayback = isPreparingPlayback,
                                expansionFraction = playerContentExpansionFraction,
                                morphState = artworkMorphState,
                                containerWidthPx = morphWidthPx,
                                containerHeightPx = screenHeightPx
                            )
                            PlayerControlsMorphOverlay(
                                expansionFraction = playerContentExpansionFraction,
                                morphState = artworkMorphState,
                                containerWidthPx = morphWidthPx,
                                containerHeightPx = screenHeightPx,
                                isPlayingProvider = { infrequentPlayerState.isPlaying },
                                isLoadingProvider = { morphIsLoading },
                                controlsEnabled = morphControlsEnabled,
                                onPrevious = { playerViewModel.previousSong() },
                                onPlayPause = { playerViewModel.playPause() },
                                onNext = { playerViewModel.nextSong() }
                            )
                        }
                    }
                    }
                }

                UnifiedPlayerPrewarmLayer(
                    prewarmFullPlayer = prewarmFullPlayer && !shouldRenderFullPlayer,
                    currentSong = infrequentPlayerState.currentSong,
                    containerHeight = containerHeight,
                    albumColorScheme = albumColorScheme,
                    currentQueueSourceName = currentQueueSourceName,
                    infrequentPlayerState = infrequentPlayerState,
                    carouselStyle = carouselStyle,
                    fullPlayerLoadingTweaks = fullPlayerLoadingTweaks,
                    playerViewModel = playerViewModel,
                    currentPositionProvider = positionToDisplayProvider,
                    isOutputConnecting = isOutputConnecting,
                    isFavorite = isFavorite,
                    onShowQueueClicked = sheetActionHandlers.openQueueSheet,
                    onQueueDragStart = sheetActionHandlers.beginQueueDrag,
                    onQueueDrag = sheetActionHandlers.dragQueueBy,
                    onQueueRelease = sheetActionHandlers.endQueueDrag
                )
            }

            QueuePredictiveBackHandler(
                enabled = !isFoldableTwoPane && isQueueVisible && !internalIsKeyboardVisible,
                progress = queuePredictiveBackProgress,
                animationDurationMs = ANIMATION_DURATION_MS,
                scope = scope
            ) {
                queueSheetController.animateTo(false)
            }

            UnifiedPlayerQueueAndSongInfoHost(
                shouldRenderHost = shouldRenderQueueHost,
                keepQueueSheetWarm = currentSheetContentState == PlayerSheetState.EXPANDED &&
                    !internalIsKeyboardVisible,
                isQueueTelemetryActive = isQueueTelemetryActive,
                albumColorScheme = albumColorScheme,
                queueScrimAlphaProvider = queueScrimAlphaProvider,
                showQueueScrim = showQueueScrim && !isFoldableTwoPane,
                showQueueSheet = showQueueSheet && !isFoldableTwoPane,
                queueHiddenOffsetPx = queueHiddenOffsetPx,
                queueSheetOffset = queueSheetOffset,
                queuePredictiveBackProgress = queuePredictiveBackProgress,
                queueSheetHeightPx = queueSheetHeightPx,
                onQueueSheetHeightPxChange = onQueueSheetHeightPxChange,
                configurationResetKey = containerSize,
                currentQueueSourceName = currentQueueSourceName,
                infrequentPlayerState = infrequentPlayerState,
                playerViewModel = playerViewModel,
                selectedSongForInfo = selectedSongForInfo,
                onSelectedSongForInfoChange = sheetActionHandlers.onSelectedSongForInfoChange,
                onAnimateQueueSheet = sheetActionHandlers.animateQueueSheet,
                onBeginQueueDrag = sheetActionHandlers.beginQueueDrag,
                onDragQueueBy = sheetActionHandlers.dragQueueBy,
                onEndQueueDrag = sheetActionHandlers.endQueueDrag,
                onLaunchSaveQueueOverlay = sheetActionHandlers.onLaunchSaveQueueOverlay,
                onNavigateToAlbum = sheetActionHandlers.onNavigateToAlbum,
                onNavigateToArtist = sheetActionHandlers.onNavigateToArtist,
                onNavigateToGenre = sheetActionHandlers.onNavigateToGenre
            )
        }
    }

    UnifiedPlayerSaveQueueLayer(
        pendingOverlay = pendingSaveQueueOverlay,
        onDismissOverlay = { sheetModalOverlayController.dismissSaveQueueOverlay() }
    )
}
