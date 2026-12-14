package com.hitarashi.multibox.shared.ui.components.player.scoped

import com.hitarashi.multibox.presentation.viewmodel.PlayerSheetState
import kotlin.test.Test
import kotlin.test.assertEquals

class SheetVerticalDragMathTest {

    @Test
    fun resolveVerticalSheetTargetState_expandsFromMiniPlayerOnFlickOrModestDragUp() {
        assertEquals(
            PlayerSheetState.EXPANDED,
            resolveVerticalSheetTargetState(
                currentSheetContentState = PlayerSheetState.COLLAPSED,
                accumulatedDragY = -45f,
                minDragThresholdPx = 180f,
                minFlingDistancePx = 28f,
                verticalVelocity = -900f,
                velocityThreshold = 750f,
                currentFraction = 0.03f
            )
        )
        assertEquals(
            PlayerSheetState.EXPANDED,
            resolveVerticalSheetTargetState(
                currentSheetContentState = PlayerSheetState.COLLAPSED,
                accumulatedDragY = -190f,
                minDragThresholdPx = 180f,
                minFlingDistancePx = 28f,
                verticalVelocity = 0f,
                velocityThreshold = 750f,
                currentFraction = 0.1f
            )
        )
        assertEquals(
            PlayerSheetState.COLLAPSED,
            resolveVerticalSheetTargetState(
                currentSheetContentState = PlayerSheetState.COLLAPSED,
                accumulatedDragY = -50f,
                minDragThresholdPx = 180f,
                minFlingDistancePx = 28f,
                verticalVelocity = 0f,
                velocityThreshold = 750f,
                currentFraction = 0.03f
            )
        )
    }

    @Test
    fun resolveVerticalSheetTargetState_collapsesFromFullPlayerOnFlickOrModestDragDown() {
        assertEquals(
            PlayerSheetState.COLLAPSED,
            resolveVerticalSheetTargetState(
                currentSheetContentState = PlayerSheetState.EXPANDED,
                accumulatedDragY = 45f,
                minDragThresholdPx = 180f,
                minFlingDistancePx = 28f,
                verticalVelocity = 900f,
                velocityThreshold = 750f,
                currentFraction = 0.97f
            )
        )
        assertEquals(
            PlayerSheetState.COLLAPSED,
            resolveVerticalSheetTargetState(
                currentSheetContentState = PlayerSheetState.EXPANDED,
                accumulatedDragY = 190f,
                minDragThresholdPx = 180f,
                minFlingDistancePx = 28f,
                verticalVelocity = 0f,
                velocityThreshold = 750f,
                currentFraction = 0.9f
            )
        )
        assertEquals(
            PlayerSheetState.EXPANDED,
            resolveVerticalSheetTargetState(
                currentSheetContentState = PlayerSheetState.EXPANDED,
                accumulatedDragY = 50f,
                minDragThresholdPx = 180f,
                minFlingDistancePx = 28f,
                verticalVelocity = 0f,
                velocityThreshold = 750f,
                currentFraction = 0.97f
            )
        )
    }
}
