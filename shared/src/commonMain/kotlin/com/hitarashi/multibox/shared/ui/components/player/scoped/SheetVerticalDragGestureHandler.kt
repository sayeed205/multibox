package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.presentation.viewmodel.PlayerSheetState
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val COLLAPSED_DISMISS_COMMIT_FRACTION = 0.38f
private const val COLLAPSED_DISMISS_FLING_VELOCITY = 900f

internal class SheetVerticalDragGestureHandler(
    private val scope: CoroutineScope,
    private val velocityTracker: VelocityTracker,
    private val densityProvider: () -> Density,
    private val sheetMotionController: SheetMotionController,
    private val playerContentExpansionFraction: Animatable<Float, AnimationVector1D>,
    private val currentSheetTranslationY: Animatable<Float, AnimationVector1D>,
    private val expandedYProvider: () -> Float,
    private val collapsedYProvider: () -> Float,
    private val miniHeightPxProvider: () -> Float,
    private val currentSheetStateProvider: () -> PlayerSheetState,
    private val visualOvershootScaleY: Animatable<Float, AnimationVector1D>,
    private val onDraggingChange: (Boolean) -> Unit,
    private val onDraggingPlayerAreaChange: (Boolean) -> Unit,
    private val onAnimateSheet: suspend (
        targetExpanded: Boolean,
        animationSpec: AnimationSpec<Float>?,
        initialVelocity: Float
    ) -> Unit,
    private val onExpandSheetState: () -> Unit,
    private val onCollapseSheetState: () -> Unit,
    private val dismissOffsetY: Animatable<Float, AnimationVector1D>,
    private val collapsedDismissEnabledProvider: () -> Boolean,
    private val collapsedDismissTravelPxProvider: () -> Float,
    private val onCollapsedDismissStarted: () -> Unit,
    private val onCollapsedDismissCommitted: () -> Unit
) {
    private var initialFractionOnDragStart = 0f
    private var initialYOnDragStart = 0f
    private var containerRootY = 0f
    private var startScreenY = 0f
    private var accumulatedDragYSinceStart = 0f
    private var dragSnapJob: Job? = null
    private var collapsedDismissCandidate = false
    private var collapsedDismissActive = false
    private var dismissJob: Job? = null

    fun updateContainerRootY(rootY: Float) {
        containerRootY = rootY
    }

    fun onDragStart(localStartY: Float = 0f) {
        dragSnapJob?.cancel()
        dragSnapJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            sheetMotionController.stop()
        }
        onDraggingChange(true)
        onDraggingPlayerAreaChange(true)
        velocityTracker.resetTracking()
        initialFractionOnDragStart = playerContentExpansionFraction.value
        initialYOnDragStart = currentSheetTranslationY.value
        startScreenY = containerRootY + localStartY
        accumulatedDragYSinceStart = 0f
        collapsedDismissCandidate = collapsedDismissEnabledProvider() &&
            currentSheetStateProvider() == PlayerSheetState.COLLAPSED &&
            playerContentExpansionFraction.value < 0.01f
        collapsedDismissActive = false
        if (collapsedDismissCandidate) {
            dismissJob?.cancel()
            dismissJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                dismissOffsetY.stop()
            }
        }
    }

    fun onVerticalDrag(
        uptimeMillis: Long,
        position: Offset,
        dragAmount: Float,
        useContainerRootY: Boolean = false
    ) {
        accumulatedDragYSinceStart = if (useContainerRootY) {
            (containerRootY + position.y) - startScreenY
        } else {
            accumulatedDragYSinceStart + dragAmount
        }

        if (collapsedDismissCandidate) {
            onCollapsedCandidateDrag(uptimeMillis, position)
            return
        }

        val dragFrame = computeSheetVerticalDragFrame(
            currentTranslationY = initialYOnDragStart,
            dragAmount = accumulatedDragYSinceStart,
            expandedY = expandedYProvider(),
            collapsedY = collapsedYProvider(),
            miniHeightPx = miniHeightPxProvider(),
            initialFractionOnDragStart = initialFractionOnDragStart,
            initialYOnDragStart = initialYOnDragStart
        )
        dragSnapJob?.cancel()
        dragSnapJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            sheetMotionController.snapTo(
                translationYValue = dragFrame.translationY,
                expansionFractionValue = dragFrame.expansionFraction
            )
        }
        // Track window-space displacement instead of local `position` because the sheet container
        // shifts with the finger, which otherwise zeroes or inverts local velocity samples.
        velocityTracker.addPosition(uptimeMillis, Offset(position.x, accumulatedDragYSinceStart))
    }

    private fun onCollapsedCandidateDrag(uptimeMillis: Long, position: Offset) {
        val accumulated = accumulatedDragYSinceStart

        if (accumulated > 0f) {
            if (!collapsedDismissActive) {
                collapsedDismissActive = true
                dragSnapJob?.cancel()
                dragSnapJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    sheetMotionController.snapTo(
                        translationYValue = collapsedYProvider(),
                        expansionFractionValue = 0f
                    )
                }
            }
            val travel = collapsedDismissTravelPxProvider()
            dismissJob?.cancel()
            dismissJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                dismissOffsetY.snapTo(accumulated.coerceAtMost(travel))
            }
        } else {
            if (collapsedDismissActive) {
                collapsedDismissActive = false
                dismissJob?.cancel()
                dismissJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    dismissOffsetY.snapTo(0f)
                }
            }
            val dragFrame = computeSheetVerticalDragFrame(
                currentTranslationY = initialYOnDragStart,
                dragAmount = accumulated,
                expandedY = expandedYProvider(),
                collapsedY = collapsedYProvider(),
                miniHeightPx = miniHeightPxProvider(),
                initialFractionOnDragStart = initialFractionOnDragStart,
                initialYOnDragStart = initialYOnDragStart
            )
            dragSnapJob?.cancel()
            dragSnapJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                sheetMotionController.snapTo(
                    translationYValue = dragFrame.translationY,
                    expansionFractionValue = dragFrame.expansionFraction
                )
            }
        }

        velocityTracker.addPosition(uptimeMillis, Offset(position.x, accumulated))
    }

    fun onDragEnd() = settleDrag(cancelled = false)
    fun onDragCancel() = settleDrag(cancelled = true)

    private fun settleDrag(cancelled: Boolean) {
        val accumulatedDragY = accumulatedDragYSinceStart
        accumulatedDragYSinceStart = 0f
        val dismissWasActive = collapsedDismissActive
        collapsedDismissCandidate = false
        collapsedDismissActive = false

        dragSnapJob?.cancel()
        dragSnapJob = null
        onDraggingChange(false)
        onDraggingPlayerAreaChange(false)

        val verticalVelocity = velocityTracker.calculateVelocity().y

        if (dismissWasActive) {
            finishCollapsedDismiss(accumulatedDragY, verticalVelocity, cancelled)
            return
        }

        val currentFraction = playerContentExpansionFraction.value
        val density = densityProvider()
        val sheetTravelPx = abs(collapsedYProvider() - expandedYProvider()).coerceAtLeast(1f)
        val minDragThresholdPx = minOf(with(density) { 64.dp.toPx() }, sheetTravelPx * 0.22f)
        val minFlingDistancePx = with(density) { 10.dp.toPx() }
        val velocityThreshold = with(density) { 260.dp.toPx() }

        val targetState = resolveVerticalSheetTargetState(
            currentSheetContentState = currentSheetStateProvider(),
            accumulatedDragY = accumulatedDragY,
            minDragThresholdPx = minDragThresholdPx,
            minFlingDistancePx = minFlingDistancePx,
            verticalVelocity = verticalVelocity,
            velocityThreshold = velocityThreshold,
            currentFraction = currentFraction
        )

        scope.launch {
            if (targetState == PlayerSheetState.EXPANDED) {
                launch {
                    onAnimateSheet(
                        true,
                        spring(
                            dampingRatio = 0.88f,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        verticalVelocity
                    )
                }
                onExpandSheetState()
            } else {
                val dynamicDamping = collapseSpringDampingForFraction(currentFraction)
                launch {
                    val initialSquash = collapseInitialSquashForFraction(currentFraction)
                    visualOvershootScaleY.snapTo(initialSquash)
                    visualOvershootScaleY.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessVeryLow
                        )
                    )
                }
                launch {
                    onAnimateSheet(
                        false,
                        spring(
                            dampingRatio = dynamicDamping,
                            stiffness = Spring.StiffnessLow
                        ),
                        verticalVelocity
                    )
                }
                onCollapseSheetState()
            }
        }
    }

    private fun finishCollapsedDismiss(
        accumulatedDragY: Float,
        verticalVelocity: Float,
        cancelled: Boolean
    ) {
        val travel = collapsedDismissTravelPxProvider().coerceAtLeast(1f)
        val minFlingDistancePx = with(densityProvider()) { 12.dp.toPx() }
        val shouldDismiss = !cancelled &&
            (accumulatedDragY > travel * COLLAPSED_DISMISS_COMMIT_FRACTION ||
                (verticalVelocity > COLLAPSED_DISMISS_FLING_VELOCITY &&
                    accumulatedDragY > minFlingDistancePx))

        dismissJob?.cancel()
        dismissJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (shouldDismiss) {
                onCollapsedDismissStarted()
                dismissOffsetY.animateTo(
                    targetValue = travel,
                    animationSpec = tween(
                        durationMillis = 200,
                        easing = FastOutSlowInEasing
                    )
                )
                onCollapsedDismissCommitted()
                dismissOffsetY.snapTo(0f)
            } else {
                dismissOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        }
    }
}

internal fun Modifier.playerSheetVerticalDragGesture(
    enabled: Boolean,
    handler: SheetVerticalDragGestureHandler
): Modifier {
    if (!enabled) return this
    return this
        .onGloballyPositioned { coords ->
            handler.updateContainerRootY(coords.positionInRoot().y)
        }
        .pointerInput(enabled, handler) {
            detectVerticalDragGestures(
                onDragStart = { startOffset ->
                    handler.onDragStart(localStartY = startOffset.y)
                },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    handler.onVerticalDrag(
                        uptimeMillis = change.uptimeMillis,
                        position = change.position,
                        dragAmount = dragAmount,
                        useContainerRootY = true
                    )
                },
                onDragEnd = { handler.onDragEnd() },
                onDragCancel = { handler.onDragCancel() }
            )
        }
}
