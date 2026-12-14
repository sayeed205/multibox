package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hitarashi.multibox.presentation.viewmodel.PlayerSheetState

@Stable
internal class FullPlayerCompositionPolicy(
    val shouldRenderFullPlayer: Boolean,
    val shouldRenderPrewarmLayer: Boolean
)

internal fun computeShouldRenderFullPlayer(
    hasCurrentSong: Boolean,
    hasShownFullPlayerOnce: Boolean,
    currentSheetState: PlayerSheetState,
    expansionFraction: Float
): Boolean {
    if (!hasCurrentSong) return false
    return hasShownFullPlayerOnce ||
        currentSheetState == PlayerSheetState.EXPANDED ||
        expansionFraction > 0.01f
}

internal fun computeShouldRenderPrewarmLayer(
    prewarmFullPlayer: Boolean,
    shouldRenderFullPlayer: Boolean,
    hasCurrentSong: Boolean
): Boolean {
    return prewarmFullPlayer && !shouldRenderFullPlayer && hasCurrentSong
}

@Composable
internal fun rememberFullPlayerCompositionPolicy(
    currentSongId: String?,
    currentSheetState: PlayerSheetState,
    expansionFraction: Animatable<Float, AnimationVector1D>,
    prewarmFullPlayer: Boolean = false
): FullPlayerCompositionPolicy {
    var hasShownFullPlayerOnce by remember(currentSongId) { mutableStateOf(false) }

    val shouldRenderFullPlayer by remember(currentSongId, currentSheetState) {
        derivedStateOf {
            computeShouldRenderFullPlayer(
                hasCurrentSong = currentSongId != null,
                hasShownFullPlayerOnce = hasShownFullPlayerOnce,
                currentSheetState = currentSheetState,
                expansionFraction = expansionFraction.value
            )
        }
    }

    if (shouldRenderFullPlayer && !hasShownFullPlayerOnce) {
        hasShownFullPlayerOnce = true
    }

    val shouldRenderPrewarmLayer = computeShouldRenderPrewarmLayer(
        prewarmFullPlayer = prewarmFullPlayer,
        shouldRenderFullPlayer = shouldRenderFullPlayer,
        hasCurrentSong = currentSongId != null
    )

    return remember(shouldRenderFullPlayer, shouldRenderPrewarmLayer) {
        FullPlayerCompositionPolicy(
            shouldRenderFullPlayer = shouldRenderFullPlayer,
            shouldRenderPrewarmLayer = shouldRenderPrewarmLayer
        )
    }
}
