package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.SwipeToQueueAction
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import kotlinx.coroutines.launch

private val SwipeToQueueThreshold = 72.dp

@Composable
fun rememberSwipeToQueue(playerViewModel: SharedPlayerViewModel): ((Song) -> Unit)? {
    val action by playerViewModel.swipeToQueueAction.collectAsStateWithLifecycle()
    return remember(action, playerViewModel) {
        if (action == SwipeToQueueAction.OFF) null else playerViewModel::queueSongFromSwipe
    }
}

/**
 * Lets a song row slide towards the end edge; letting go past the threshold calls [onSwipe].
 * With a null [onSwipe], [content] gets [modifier] as is and no gesture is added.
 */
@Composable
fun SwipeToQueueBox(
    onSwipe: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit
) {
    if (onSwipe == null) {
        content(modifier)
        return
    }

    val currentOnSwipe by rememberUpdatedState(onSwipe)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val thresholdPx = with(LocalDensity.current) { SwipeToQueueThreshold.toPx() }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    Box(modifier) {
        SymbolIcon(
            symbol = MaterialSymbols.QueueMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 20.dp)
                .graphicsLayer {
                    val progress = (offset.value / thresholdPx).coerceIn(0f, 1f)
                    alpha = progress
                    scaleX = 0.6f + 0.4f * progress
                    scaleY = scaleX
                }
        )
        content(
            Modifier
                .graphicsLayer { translationX = offset.value * direction }
                .pointerInput(direction, thresholdPx) {
                    var dragged = 0f
                    fun settle() {
                        dragged = 0f
                        scope.launch { offset.animateTo(0f) }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = {
                            if (dragged >= thresholdPx) currentOnSwipe()
                            settle()
                        },
                        onDragCancel = { settle() }
                    ) { change, dragAmount ->
                        val signedDelta = dragAmount * direction
                        if (dragged == 0f && signedDelta <= 0f) return@detectHorizontalDragGestures
                        change.consume()
                        val prev = dragged
                        dragged = (dragged + signedDelta).coerceIn(0f, thresholdPx * 1.15f)
                        if (prev < thresholdPx && dragged >= thresholdPx) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        scope.launch { offset.snapTo(dragged) }
                    }
                }
        )
    }
}
