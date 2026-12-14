package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import com.hitarashi.multibox.shared.ui.platform.PlatformPredictiveBackHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

@Composable
internal fun QueuePredictiveBackHandler(
    enabled: Boolean,
    progress: Animatable<Float, AnimationVector1D>,
    animationDurationMs: Int,
    scope: CoroutineScope,
    onCollapseQueue: suspend () -> Unit
) {
    PlatformPredictiveBackHandler(
        enabled = enabled,
        onProgress = { fraction, _ ->
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                progress.snapTo(fraction)
            }
        },
        onCancel = {
            scope.launch {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = animationDurationMs)
                )
            }
        },
        onBack = {
            scope.launch {
                onCollapseQueue()
                progress.snapTo(0f)
            }
        }
    )
}
