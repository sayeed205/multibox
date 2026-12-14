package com.hitarashi.multibox.shared.ui.components.player.scoped

import com.hitarashi.multibox.presentation.viewmodel.PlayerSheetState
import kotlin.math.abs

internal data class SheetVerticalDragFrame(
    val translationY: Float,
    val expansionFraction: Float
)

internal fun computeSheetVerticalDragFrame(
    currentTranslationY: Float,
    dragAmount: Float,
    expandedY: Float,
    collapsedY: Float,
    miniHeightPx: Float,
    initialFractionOnDragStart: Float,
    initialYOnDragStart: Float
): SheetVerticalDragFrame {
    val newTranslationY = (currentTranslationY + dragAmount)
        .coerceIn(expandedY - miniHeightPx * 0.2f, collapsedY + miniHeightPx * 0.2f)
    val rawFraction = if (abs(collapsedY - expandedY) < 0.01f) {
        initialFractionOnDragStart
    } else {
        1f - ((newTranslationY - expandedY) / (collapsedY - expandedY))
    }
    val nextFraction = if (
        initialYOnDragStart <= expandedY + 1f &&
        newTranslationY < expandedY
    ) {
        1f
    } else {
        rawFraction.coerceIn(0f, 1f)
    }
    return SheetVerticalDragFrame(
        translationY = newTranslationY,
        expansionFraction = nextFraction
    )
}

internal fun resolveVerticalSheetTargetState(
    currentSheetContentState: PlayerSheetState,
    accumulatedDragY: Float,
    minDragThresholdPx: Float,
    minFlingDistancePx: Float = minDragThresholdPx * 0.2f,
    verticalVelocity: Float,
    velocityThreshold: Float,
    currentFraction: Float
): PlayerSheetState {
    val significantDragUp = accumulatedDragY < -minDragThresholdPx
    val significantDragDown = accumulatedDragY > minDragThresholdPx
    val significantFlingUp =
        verticalVelocity < -velocityThreshold && accumulatedDragY < -minFlingDistancePx
    val significantFlingDown =
        verticalVelocity > velocityThreshold && accumulatedDragY > minFlingDistancePx

    return when {
        significantFlingDown -> PlayerSheetState.COLLAPSED
        significantFlingUp -> PlayerSheetState.EXPANDED
        currentSheetContentState == PlayerSheetState.COLLAPSED -> {
            if (significantDragUp || currentFraction > 0.35f) {
                PlayerSheetState.EXPANDED
            } else {
                PlayerSheetState.COLLAPSED
            }
        }
        else -> {
            if (significantDragDown || currentFraction < 0.65f) {
                PlayerSheetState.COLLAPSED
            } else {
                PlayerSheetState.EXPANDED
            }
        }
    }
}

internal fun collapseSpringDampingForFraction(currentFraction: Float): Float =
    lerp(0.8f, 0.72f, currentFraction)

internal fun collapseInitialSquashForFraction(currentFraction: Float): Float =
    lerp(0.97f, 0.94f, currentFraction)
