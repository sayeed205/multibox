package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

private const val QUEUE_SCRIM_MAX_ALPHA = 0.45f
private const val QUEUE_OCCLUDES_PLAYER_FRACTION = 0.08f

internal data class SheetOverlayState(
    val internalIsKeyboardVisible: Boolean,
    val actuallyShowSheetContent: Boolean,
    val isQueueVisible: Boolean,
    val queueVisualOpenFractionProvider: () -> Float,
    val queueScrimAlphaProvider: () -> Float,
    val showQueueScrim: Boolean,
    val isQueueOccludingPlayer: Boolean
)

internal fun computeQueueVisualOpenFraction(
    isQueueShown: Boolean,
    queueSheetOffsetPx: Float,
    queueHiddenOffsetPx: Float,
    predictiveBackProgress: Float
): Float {
    if (!isQueueShown || queueHiddenOffsetPx <= 0f) return 0f
    val dragFraction = (1f - queueSheetOffsetPx / queueHiddenOffsetPx).coerceIn(0f, 1f)
    return dragFraction * (1f - predictiveBackProgress.coerceIn(0f, 1f))
}

internal fun computeShouldRenderQueueHost(
    isKeyboardVisible: Boolean,
    isQueueShown: Boolean,
    isSongInfoShown: Boolean
): Boolean = !isKeyboardVisible || isQueueShown || isSongInfoShown

@Composable
internal fun rememberSheetOverlayState(
    density: Density,
    showPlayerContentArea: Boolean,
    hideMiniPlayer: Boolean,
    showQueueSheet: Boolean,
    queueHiddenOffsetPx: Float,
    screenHeightPx: Float,
    queueSheetOffset: Animatable<Float, AnimationVector1D>,
    queuePredictiveBackProgress: Animatable<Float, AnimationVector1D>
): SheetOverlayState {
    var internalIsKeyboardVisible by remember { mutableStateOf(false) }

    val imeInsets = WindowInsets.ime
    LaunchedEffect(imeInsets, density) {
        snapshotFlow { imeInsets.getBottom(density) > 0 }
            .distinctUntilChanged()
            .collectLatest { isVisible ->
                if (internalIsKeyboardVisible != isVisible) {
                    internalIsKeyboardVisible = isVisible
                }
            }
    }

    val shouldShowSheet by remember(showPlayerContentArea, hideMiniPlayer) {
        derivedStateOf { showPlayerContentArea && !hideMiniPlayer }
    }

    val actuallyShowSheetContent by remember(shouldShowSheet) {
        derivedStateOf { shouldShowSheet }
    }

    val isQueueVisible by remember(showQueueSheet, queueHiddenOffsetPx, screenHeightPx) {
        derivedStateOf {
            showQueueSheet &&
                queueHiddenOffsetPx > 0f &&
                screenHeightPx > 0f
        }
    }

    val latestShowQueueSheet = rememberUpdatedState(showQueueSheet)
    val latestQueueHiddenOffsetPx = rememberUpdatedState(queueHiddenOffsetPx)
    val queueVisualOpenFraction = remember(queueSheetOffset, queuePredictiveBackProgress) {
        derivedStateOf {
            computeQueueVisualOpenFraction(
                isQueueShown = latestShowQueueSheet.value,
                queueSheetOffsetPx = queueSheetOffset.value,
                queueHiddenOffsetPx = latestQueueHiddenOffsetPx.value,
                predictiveBackProgress = queuePredictiveBackProgress.value
            )
        }
    }
    val queueVisualOpenFractionProvider = remember(queueVisualOpenFraction) {
        { queueVisualOpenFraction.value }
    }
    val queueScrimAlphaProvider = remember(queueVisualOpenFraction) {
        { queueVisualOpenFraction.value * QUEUE_SCRIM_MAX_ALPHA }
    }
    val showQueueScrim by remember(queueVisualOpenFraction) {
        derivedStateOf { queueVisualOpenFraction.value > 0f }
    }
    val isQueueOccludingPlayer by remember(queueVisualOpenFraction) {
        derivedStateOf { queueVisualOpenFraction.value >= QUEUE_OCCLUDES_PLAYER_FRACTION }
    }

    return SheetOverlayState(
        internalIsKeyboardVisible = internalIsKeyboardVisible,
        actuallyShowSheetContent = actuallyShowSheetContent,
        isQueueVisible = isQueueVisible,
        queueVisualOpenFractionProvider = queueVisualOpenFractionProvider,
        queueScrimAlphaProvider = queueScrimAlphaProvider,
        showQueueScrim = showQueueScrim,
        isQueueOccludingPlayer = isQueueOccludingPlayer
    )
}
