package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.platform.PlatformPredictiveBackHandler
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

@Composable
internal fun PlayerSheetPredictiveBackHandler(
    enabled: Boolean,
    playerViewModel: SharedPlayerViewModel,
    sheetCollapsedTargetY: Float,
    sheetExpandedTargetY: Float,
    sheetMotionController: SheetMotionController,
    animationDurationMs: Int,
    onSwipeEdgeChanged: (Int?) -> Unit,
    registrationKey: Any? = Unit
) {
    val scope = rememberCoroutineScope()
    val latestCollapsedTargetY by rememberUpdatedState(sheetCollapsedTargetY)
    val latestOnSwipeEdgeChanged by rememberUpdatedState(onSwipeEdgeChanged)

    key(registrationKey) {
        PlatformPredictiveBackHandler(
            enabled = enabled,
            onProgress = { progress, swipeEdge ->
                latestOnSwipeEdgeChanged(swipeEdge)
                val curvedProgress = progress * progress
                playerViewModel.updatePredictiveBackCollapseFraction(progress)
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    sheetMotionController.snapTo(
                        translationYValue = lerp(
                            sheetExpandedTargetY,
                            latestCollapsedTargetY,
                            curvedProgress
                        ),
                        expansionFractionValue = 1f - curvedProgress
                    )
                }
            },
            onCancel = {
                scope.launch {
                    playerViewModel.updatePredictiveBackCollapseFraction(0f)
                    latestOnSwipeEdgeChanged(null)
                    sheetMotionController.animateTo(
                        targetExpanded = true,
                        canExpand = true,
                        collapsedY = latestCollapsedTargetY,
                        animationSpec = tween(durationMillis = animationDurationMs)
                    )
                }
            },
            onBack = {
                playerViewModel.updatePredictiveBackCollapseFraction(0f)
                latestOnSwipeEdgeChanged(null)
                playerViewModel.collapsePlayerSheet()
            }
        )
    }
}
