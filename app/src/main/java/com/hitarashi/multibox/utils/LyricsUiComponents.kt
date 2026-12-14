package com.hitarashi.multibox.utils

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.equalizer.LiveAudioSpectrumTap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ProviderText(
    providerText: String,
    uri: String,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
    accentColor: Color? = null,
    providerName: String = "LRCLIB",
    author: String? = null,
    authorUrl: String? = null
) {
    val linkColor = accentColor ?: MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    val annotatedString = buildAnnotatedString {
        withStyle(style = SpanStyle(color = textColor)) {
            append(providerText.trimEnd())
            append(" ")
        }
        val cleanUri = uri.trim()
        if (cleanUri.isNotEmpty()) {
            withLink(
                LinkAnnotation.Url(
                    url = cleanUri,
                    styles = TextLinkStyles(style = SpanStyle(color = linkColor))
                )
            ) {
                append(providerName)
            }
        } else {
            withStyle(style = SpanStyle(color = linkColor)) {
                append(providerName)
            }
        }
        if (!author.isNullOrBlank()) {
            withStyle(style = SpanStyle(color = textColor)) {
                append(" · ")
            }
            val cleanAuthorUri = authorUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanAuthorUri != null) {
                withLink(
                    LinkAnnotation.Url(
                        url = cleanAuthorUri,
                        styles = TextLinkStyles(style = SpanStyle(color = linkColor))
                    )
                ) {
                    append(author)
                }
            } else {
                withStyle(style = SpanStyle(color = textColor)) {
                    append(author)
                }
            }
        }
    }

    val baseStyle = MaterialTheme.typography.bodySmall
    val finalStyle = textAlign?.let { baseStyle.copy(textAlign = it) } ?: baseStyle

    Text(
        text = annotatedString,
        style = finalStyle,
        modifier = modifier
    )
}

private const val INTERLUDE_PILLAR_COUNT = LiveAudioSpectrumTap.BAND_COUNT

private val INTERLUDE_SILHOUETTE_WEIGHTS = floatArrayOf(
    0.40f, 0.56f, 0.74f, 0.88f, 0.76f,
    0.58f, 0.44f, 0.54f, 0.72f, 0.90f,
    1.00f, 0.90f, 0.74f, 0.56f, 0.44f,
    0.54f, 0.66f, 0.50f, 0.36f
)

@Composable
fun BubblesLine(
    positionFlow: Flow<Long>,
    time: Int,
    color: Color,
    nextTime: Int,
    modifier: Modifier = Modifier,
    alignment: String = "left",
    accentColor: Color = color,
    liveSpectrumFlow: StateFlow<FloatArray>? = null,
    syncOffsetMs: Int = 0,
    playbackSpeed: Float = 1f,
    isPlaying: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val rawPosition by positionFlow.collectAsStateWithLifecycle(initialValue = 0L)
    val effectivePosition = (rawPosition + syncOffsetMs.toLong()).coerceAtLeast(0L)
    val isCurrent = effectivePosition in time until nextTime

    val animatorsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val boxAlignment = when (alignment) {
        "center" -> Alignment.Center
        "right" -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }

    AnimatedVisibility(
        visible = isCurrent,
        modifier = modifier,
        enter = if (animatorsEnabled) {
            fadeIn(animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)) +
                expandVertically(
                    expandFrom = Alignment.CenterVertically,
                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                ) +
                scaleIn(
                    initialScale = 0.86f,
                    animationSpec = spring(
                        dampingRatio = 0.76f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
        } else {
            fadeIn(animationSpec = tween(durationMillis = 120)) + expandVertically()
        },
        exit = if (animatorsEnabled) {
            fadeOut(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)) +
                shrinkVertically(
                    shrinkTowards = Alignment.CenterVertically,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                ) +
                scaleOut(
                    targetScale = 0.86f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                )
        } else {
            fadeOut(animationSpec = tween(durationMillis = 100)) + shrinkVertically()
        }
    ) {
        val spectrumSnapshot by (liveSpectrumFlow?.collectAsStateWithLifecycle()
            ?: remember { androidx.compose.runtime.mutableStateOf(FloatArray(INTERLUDE_PILLAR_COUNT) { LiveAudioSpectrumTap.RESTING_LEVEL }) })
        val latestSpectrum by rememberUpdatedState(spectrumSnapshot)
        val latestEffectivePosition by rememberUpdatedState(effectivePosition)
        val displayBands = remember {
            FloatArray(INTERLUDE_PILLAR_COUNT) { LiveAudioSpectrumTap.RESTING_LEVEL }
        }
        val framePositionMs = remember { mutableLongStateOf(effectivePosition) }

        LaunchedEffect(effectivePosition) {
            framePositionMs.longValue = effectivePosition
        }

        LaunchedEffect(isCurrent, isPlaying, playbackSpeed, animatorsEnabled) {
            if (!isCurrent) return@LaunchedEffect
            val safeSpeed = playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
            var lastAnchorPos = latestEffectivePosition
            var lastFrameNanos = withFrameNanos { it }
            var clockOffsetMs = 0f

            while (true) {
                val frameNanos = withFrameNanos { it }
                val dtMs = ((frameNanos - lastFrameNanos) / 1_000_000f).coerceIn(0f, 64f)
                lastFrameNanos = frameNanos

                val sampled = latestEffectivePosition
                if (sampled != lastAnchorPos) {
                    lastAnchorPos = sampled
                    clockOffsetMs = 0f
                } else if (isPlaying) {
                    clockOffsetMs = (clockOffsetMs + dtMs * safeSpeed).coerceAtMost(250f)
                }
                framePositionMs.longValue = (lastAnchorPos + clockOffsetMs.toLong()).coerceAtLeast(0L)

                val targetBands = latestSpectrum
                val smoothRate = if (animatorsEnabled) (dtMs / 48f).coerceIn(0.18f, 0.72f) else 1f
                for (i in 0 until INTERLUDE_PILLAR_COUNT) {
                    val target = if (isPlaying) {
                        targetBands.getOrElse(i) { LiveAudioSpectrumTap.RESTING_LEVEL }
                    } else {
                        LiveAudioSpectrumTap.RESTING_LEVEL
                    }
                    displayBands[i] = displayBands[i] + (target - displayBands[i]) * smoothRate
                }
            }
        }

        val density = LocalDensity.current
        val pillarWidthPx = remember(density) { with(density) { 4.2.dp.toPx() } }
        val gapPx = remember(density) { with(density) { 4.2.dp.toPx() } }
        val totalWaveWidthDp = remember { (INTERLUDE_PILLAR_COUNT * 4.2f + (INTERLUDE_PILLAR_COUNT - 1) * 4.2f).dp }

        val playedColor = accentColor
        val unplayedColor = color.copy(alpha = 0.26f)

        Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = boxAlignment
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier.size(width = totalWaveWidthDp, height = 38.dp)
                ) {
                    val durationMs = (nextTime - time).coerceAtLeast(1)
                    val progress = ((framePositionMs.longValue - time).toFloat() / durationMs.toFloat())
                        .coerceIn(0f, 1f)
                    val litCursor = progress * INTERLUDE_PILLAR_COUNT
                    val centerY = size.height / 2f
                    val minHeightPx = pillarWidthPx
                    val maxHeightPx = size.height
                    val stepPx = pillarWidthPx + gapPx

                    for (i in 0 until INTERLUDE_PILLAR_COUNT) {
                        val fillFraction = (litCursor - i).coerceIn(0f, 1f)
                        val pillarColor = lerpColor(unplayedColor, playedColor, fillFraction)
                        val spectrumLevel = displayBands[i].coerceIn(0f, 1f)
                        val shapedAmplitude = (
                            (0.28f + 0.72f * spectrumLevel) *
                                INTERLUDE_SILHOUETTE_WEIGHTS[i] *
                                (0.94f + 0.08f * fillFraction)
                            ).coerceIn(0.08f, 1f)
                        val barHeight = (minHeightPx + shapedAmplitude * (maxHeightPx - minHeightPx))
                            .coerceIn(minHeightPx, maxHeightPx)
                        val corner = pillarWidthPx / 2f
                        drawRoundRect(
                            color = pillarColor,
                            topLeft = Offset(x = i * stepPx, y = centerY - barHeight / 2f),
                            size = Size(width = pillarWidthPx, height = barHeight),
                            cornerRadius = CornerRadius(corner, corner)
                        )
                    }
                }
            }
        }
    }
}
