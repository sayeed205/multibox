package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.hitarashi.multibox.shared.ui.platform.PlatformPredictiveBackHandler
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

@Composable
fun LyricsPredictiveBackHandler(
    enabled: Boolean,
    onProgressChanged: (Float) -> Unit,
    animationDurationMs: Int = 350,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val progressAnim = remember { Animatable(0f) }

    PlatformPredictiveBackHandler(
        enabled = enabled,
        onProgress = { progress, _ ->
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                progressAnim.snapTo(progress)
                onProgressChanged(progress)
            }
        },
        onCancel = {
            scope.launch {
                progressAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(animationDurationMs)
                ) { onProgressChanged(value) }
            }
        },
        onBack = {
            scope.launch {
                progressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(animationDurationMs / 2)
                ) { onProgressChanged(value) }
                onBack()
            }
        }
    )
}
