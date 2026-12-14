package com.hitarashi.multibox.shared.ui.screens.settings.search

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

class SettingsHighlightTarget internal constructor(
    val itemKey: String,
    private val onConsumed: () -> Unit,
) {
    internal var isConsumed = false
        private set

    internal fun consume() {
        if (isConsumed) return
        isConsumed = true
        onConsumed()
    }
}

val LocalSettingsHighlightTarget = compositionLocalOf<SettingsHighlightTarget?> { null }

@Composable
fun ProvideSettingsHighlight(highlightKey: String?, content: @Composable () -> Unit) {
    var consumed by rememberSaveable(highlightKey) { mutableStateOf(false) }
    val target = remember(highlightKey) {
        if (highlightKey.isNullOrBlank() || consumed) {
            null
        } else {
            SettingsHighlightTarget(itemKey = highlightKey, onConsumed = { consumed = true })
        }
    }
    CompositionLocalProvider(LocalSettingsHighlightTarget provides target, content = content)
}

val DefaultSettingHighlightShape: Shape = RoundedCornerShape(10.dp)

fun Modifier.settingHighlight(
    itemKey: String,
    highlightKey: String?,
    shape: Shape = DefaultSettingHighlightShape,
    onHighlightFinished: (() -> Unit)? = null
): Modifier = composed {
    val target = LocalSettingsHighlightTarget.current
    if (target == null || highlightKey != itemKey || target.itemKey != itemKey) {
        return@composed this
    }
    val alreadyConsumed = remember(target) { target.isConsumed }
    if (alreadyConsumed) {
        return@composed this
    }

    val highlightAlpha = remember { Animatable(0f) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val currentOnFinished by rememberUpdatedState(onHighlightFinished)

    LaunchedEffect(target) {
        delay(250)
        val topRoom = with(density) { 200.dp.toPx() }
        val bottomRoom = with(density) { 140.dp.toPx() }
        try {
            bringIntoViewRequester.bringIntoView(
                Rect(0f, -topRoom, size.width.toFloat(), size.height + bottomRoom)
            )
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
        }
        target.consume()
        delay(150)

        highlightAlpha.animateTo(0.60f, animationSpec = tween(250, easing = FastOutSlowInEasing))
        highlightAlpha.animateTo(0.20f, animationSpec = tween(250, easing = FastOutSlowInEasing))
        highlightAlpha.animateTo(0.50f, animationSpec = tween(250, easing = FastOutSlowInEasing))
        highlightAlpha.animateTo(0f, animationSpec = tween(2000, easing = FastOutSlowInEasing))

        currentOnFinished?.invoke()
    }

    this
        .bringIntoViewRequester(bringIntoViewRequester)
        .onSizeChanged { size = it }
        .drawWithContent {
            drawContent()
            val alpha = highlightAlpha.value
            if (alpha > 0f && !this.size.isEmpty()) {
                drawOutline(
                    outline = shape.createOutline(this.size, layoutDirection, this),
                    color = primaryColor.copy(alpha = alpha)
                )
            }
        }
}

fun Modifier.settingHighlight(
    itemKey: String,
    highlightKey: String?,
    onHighlightFinished: (() -> Unit)?
): Modifier = settingHighlight(
    itemKey = itemKey,
    highlightKey = highlightKey,
    shape = DefaultSettingHighlightShape,
    onHighlightFinished = onHighlightFinished
)
