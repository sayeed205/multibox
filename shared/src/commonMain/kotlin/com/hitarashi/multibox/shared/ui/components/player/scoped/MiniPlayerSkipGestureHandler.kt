package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

private const val SKIP_COMMIT_DISTANCE_FRACTION = 0.22f
private const val SKIP_DRAG_TRAVEL_FRACTION = 0.5f
private const val SKIP_FLING_VELOCITY = 620f
private const val SKIP_FLING_MIN_DISTANCE_FRACTION = 0.05f
private const val SKIP_EXIT_DISTANCE_FRACTION = 0.34f
private const val SKIP_ENTER_DISTANCE_FRACTION = 0.26f
private const val SKIP_EXIT_DURATION_MS = 130
private const val SKIP_EXIT_FADE_DURATION_MS = 110
private const val SKIP_ENTER_FADE_DURATION_MS = 190

internal class MiniPlayerSkipGestureHandler(
    private val scope: CoroutineScope,
    private val hapticFeedback: HapticFeedback,
    private val translationXAnimatable: Animatable<Float, AnimationVector1D>,
    private val contentAlphaAnimatable: Animatable<Float, AnimationVector1D>,
    private val screenWidthPx: Float,
    private val onSkipToNext: () -> Unit,
    private val onSkipToPrevious: () -> Unit
) {
    private val velocityTracker = VelocityTracker()
    private var accumulatedDragX = 0f
    private var pastCommitThreshold = false
    private var animationJob: Job? = null
    private var swapInFlight = false

    private val dragTravelPx: Float
        get() = (screenWidthPx * SKIP_DRAG_TRAVEL_FRACTION).coerceAtLeast(1f)

    private val commitDistancePx: Float
        get() = screenWidthPx * SKIP_COMMIT_DISTANCE_FRACTION

    fun onDragStart() {
        if (swapInFlight) return
        accumulatedDragX = 0f
        pastCommitThreshold = false
        velocityTracker.resetTracking()
        animationJob?.cancel()
        animationJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            translationXAnimatable.stop()
        }
    }

    fun onHorizontalDrag(uptimeMillis: Long, dragAmount: Float) {
        if (swapInFlight) return
        accumulatedDragX += dragAmount
        velocityTracker.addPosition(uptimeMillis, Offset(accumulatedDragX, 0f))

        val travel = dragTravelPx
        val visualOffset = travel * tanh(accumulatedDragX / travel)
        animationJob?.cancel()
        animationJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            translationXAnimatable.snapTo(visualOffset)
        }

        val past = abs(accumulatedDragX) >= commitDistancePx
        if (past != pastCommitThreshold) {
            pastCommitThreshold = past
            if (past) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    fun onDragEnd() {
        if (swapInFlight) return
        val dragX = accumulatedDragX
        accumulatedDragX = 0f
        pastCommitThreshold = false

        val velocityX = velocityTracker.calculateVelocity().x
        val flungFarEnough = abs(dragX) > screenWidthPx * SKIP_FLING_MIN_DISTANCE_FRACTION
        val direction = when {
            abs(dragX) >= commitDistancePx -> dragX.sign
            abs(velocityX) >= SKIP_FLING_VELOCITY &&
                flungFarEnough &&
                velocityX.sign == dragX.sign -> velocityX.sign
            else -> 0f
        }

        animationJob?.cancel()
        if (direction == 0f) {
            animationJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                translationXAnimatable.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            return
        }
        animateSwap(direction)
    }

    fun onDragCancel() {
        if (swapInFlight) return
        accumulatedDragX = 0f
        pastCommitThreshold = false
        animationJob?.cancel()
        animationJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            translationXAnimatable.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    private fun animateSwap(direction: Float) {
        swapInFlight = true
        animationJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                coroutineScope {
                    launch {
                        translationXAnimatable.animateTo(
                            targetValue = direction * screenWidthPx * SKIP_EXIT_DISTANCE_FRACTION,
                            animationSpec = tween(
                                durationMillis = SKIP_EXIT_DURATION_MS,
                                easing = FastOutLinearInEasing
                            )
                        )
                    }
                    launch {
                        contentAlphaAnimatable.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = SKIP_EXIT_FADE_DURATION_MS,
                                easing = LinearEasing
                            )
                        )
                    }
                }

                if (direction < 0f) onSkipToNext() else onSkipToPrevious()

                translationXAnimatable.snapTo(
                    -direction * screenWidthPx * SKIP_ENTER_DISTANCE_FRACTION
                )
                coroutineScope {
                    launch {
                        translationXAnimatable.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                    launch {
                        contentAlphaAnimatable.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = SKIP_ENTER_FADE_DURATION_MS,
                                easing = LinearOutSlowInEasing
                            )
                        )
                    }
                }
            } finally {
                swapInFlight = false
            }
        }
    }
}

@Composable
internal fun rememberMiniPlayerSkipGestureHandler(
    scope: CoroutineScope,
    hapticFeedback: HapticFeedback,
    translationXAnimatable: Animatable<Float, AnimationVector1D>,
    contentAlphaAnimatable: Animatable<Float, AnimationVector1D>,
    screenWidthPx: Float,
    onSkipToNext: () -> Unit,
    onSkipToPrevious: () -> Unit
): MiniPlayerSkipGestureHandler {
    val onSkipToNextState = rememberUpdatedState(onSkipToNext)
    val onSkipToPreviousState = rememberUpdatedState(onSkipToPrevious)
    return remember(
        scope,
        hapticFeedback,
        translationXAnimatable,
        contentAlphaAnimatable,
        screenWidthPx
    ) {
        MiniPlayerSkipGestureHandler(
            scope = scope,
            hapticFeedback = hapticFeedback,
            translationXAnimatable = translationXAnimatable,
            contentAlphaAnimatable = contentAlphaAnimatable,
            screenWidthPx = screenWidthPx,
            onSkipToNext = { onSkipToNextState.value() },
            onSkipToPrevious = { onSkipToPreviousState.value() }
        )
    }
}
