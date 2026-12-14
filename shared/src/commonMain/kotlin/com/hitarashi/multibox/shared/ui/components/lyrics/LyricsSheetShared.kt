package com.hitarashi.multibox.shared.ui.components.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.SyncedLine
import com.hitarashi.multibox.data.preferences.DEFAULT_LYRICS_FONT_SIZE_SP
import com.hitarashi.multibox.data.preferences.LyricsWordHighlightStyle
import com.hitarashi.multibox.data.preferences.SupplementaryLyricsScale
import com.hitarashi.multibox.shared.ui.components.BlurEffectCache
import com.hitarashi.multibox.shared.ui.components.BubblesLine
import com.hitarashi.multibox.shared.ui.components.snapping.ExperimentalSnapperApi
import com.hitarashi.multibox.shared.ui.components.snapping.SnapperLayoutInfo
import com.hitarashi.multibox.shared.ui.components.snapping.rememberLazyListSnapperLayoutInfo
import com.hitarashi.multibox.shared.ui.components.snapping.rememberSnapperFlingBehavior
import com.hitarashi.multibox.shared.ui.platform.areSystemAnimatorsEnabled
import com.hitarashi.multibox.utils.MultiLangRomanizer
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal data class LyricsSheetColors(
    val container: Color,
    val content: Color,
    val controlContainer: Color,
    val controlContent: Color,
    val accent: Color,
    val accentContent: Color,
    val lyricHighlight: Color,
    val playPauseContainer: Color,
    val playPauseContent: Color,
    val syncButtonContainer: Color,
    val syncButtonContent: Color
)

internal fun lyricsSheetColors(colorScheme: ColorScheme): LyricsSheetColors {
    val container = colorScheme.primaryContainer
    val content = colorScheme.onPrimaryContainer
    val accent = colorScheme.primary
    val accentContent = colorScheme.onPrimary

    return LyricsSheetColors(
        container = container,
        content = content,
        controlContainer = colorScheme.surfaceContainerLowest,
        controlContent = colorScheme.onSurface,
        accent = accent,
        accentContent = accentContent,
        lyricHighlight = preferredContrastColor(
            background = container,
            preferred = accent,
            fallback = content
        ),
        playPauseContainer = colorScheme.tertiaryFixedDim,
        playPauseContent = colorScheme.onTertiaryFixed,
        syncButtonContainer = colorScheme.secondaryFixedDim,
        syncButtonContent = colorScheme.onSecondaryFixed
    )
}

private fun preferredContrastColor(
    background: Color,
    preferred: Color,
    fallback: Color,
    minContrastRatio: Double = 4.5
): Color {
    if (contrastRatio(preferred, background) >= minContrastRatio) return preferred
    if (contrastRatio(fallback, background) >= minContrastRatio) return fallback

    val blackContrast = contrastRatio(Color.Black, background)
    val whiteContrast = contrastRatio(Color.White, background)
    return if (blackContrast >= whiteContrast) Color.Black else Color.White
}

private fun contrastRatio(foreground: Color, background: Color): Double {
    val foregroundLuminance = foreground.relativeLuminance()
    val backgroundLuminance = background.relativeLuminance()
    val lighter = maxOf(foregroundLuminance, backgroundLuminance)
    val darker = minOf(foregroundLuminance, backgroundLuminance)
    return (lighter + 0.05) / (darker + 0.05)
}

private fun Color.relativeLuminance(): Double {
    val argb = encodedSrgbArgb()
    val red = linearizedChannel((argb shr 16) and 0xFF)
    val green = linearizedChannel((argb shr 8) and 0xFF)
    val blue = linearizedChannel(argb and 0xFF)
    return (0.2126 * red) + (0.7152 * green) + (0.0722 * blue)
}

private fun Color.encodedSrgbArgb(): Int = (value shr 32).toInt()

private fun linearizedChannel(channel: Int): Double {
    val value = channel / 255.0
    return if (value <= 0.03928) {
        value / 12.92
    } else {
        ((value + 0.055) / 1.055).pow(2.4)
    }
}

/**
 * Corner radius of the lyrics sheet for a predictive-back [progress] (0f = full-screen,
 * 1f = fully dismissed). Returns null at rest so the full-screen surface stays square.
 */
internal fun lyricsSheetCornerRadius(progress: Float): Dp? =
    if (progress > 0f) 32.dp * progress else null

@OptIn(ExperimentalSnapperApi::class)
@Composable
fun SyncedLyricsList(
    lines: ImmutableList<SyncedLine>,
    listState: LazyListState,
    playbackPositionFlow: StateFlow<Long>,
    isPlaying: Boolean,
    playbackSpeed: Float,
    lyricsSyncOffset: Int,
    positionOverrideMs: Long? = null,
    accentColor: Color,
    textStyle: TextStyle,
    onLineClick: (SyncedLine) -> Unit,
    onLineLongClick: ((SyncedLine) -> Unit)? = null,
    lineLongClickLabel: String? = null,
    highlightZoneFraction: Float,
    highlightOffsetDp: Dp,
    autoscrollAnimationSpec: AnimationSpec<Float>,
    useAnimatedLyrics: Boolean = false,
    animatedLyricsBlurEnabled: Boolean = true,
    animatedLyricsBlurStrength: Float = 2.5f,
    immersiveMode: Boolean = false,
    lyricsAlignment: String = "left",
    showTranslation: Boolean = true,
    showRomanization: Boolean = true,
    wordHighlightStyle: LyricsWordHighlightStyle = LyricsWordHighlightStyle.DEFAULT,
    duetLayoutEnabled: Boolean = true,
    showBackgroundVocals: Boolean = true,
    liveSpectrumFlow: StateFlow<FloatArray>? = null,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    footer: LazyListScope.() -> Unit = {}
) {
    val density = LocalDensity.current
    val displayLines = remember(lines, showBackgroundVocals) {
        insertInstrumentalInterludes(lines, showBackgroundVocals = showBackgroundVocals)
    }
    val sampledPlaybackPosition = playbackPositionFlow.collectAsStateWithLifecycle()
    val hasWordTimings = remember(displayLines) {
        displayLines.any { !it.words.isNullOrEmpty() || !it.background?.words.isNullOrEmpty() }
    }
    val interpolatedPosition = rememberInterpolatedPlaybackPosition(
        sampledPosition = sampledPlaybackPosition,
        isPlaying = isPlaying && hasWordTimings,
        playbackSpeed = playbackSpeed,
        positionOverrideMs = positionOverrideMs
    )
    val currentSyncOffset by rememberUpdatedState(lyricsSyncOffset)
    val currentPositionOverride by rememberUpdatedState(positionOverrideMs)
    val positionProvider: () -> Long = remember(interpolatedPosition) {
        {
            currentPositionOverride
                ?: (interpolatedPosition.value + currentSyncOffset).coerceAtLeast(0L)
        }
    }
    val isPreviewSeeking = positionOverrideMs != null
    val lineEndTimesMs = remember(displayLines, showBackgroundVocals) {
        resolveLineEndTimesMs(displayLines, includeBackground = showBackgroundVocals)
    }
    val litLines by remember(displayLines, lineEndTimesMs, positionProvider) {
        derivedStateOf {
            resolveLitLines(lines = displayLines, lineEndTimesMs = lineEndTimesMs, position = positionProvider())
        }
    }
    val linesHaveMultipleVoices = remember(displayLines) { hasMultipleVoices(displayLines) }
    val useDuetLayout = duetLayoutEnabled && linesHaveMultipleVoices
    val effectiveHighlightStyle = if (areSystemAnimatorsEnabled()) {
        wordHighlightStyle
    } else {
        LyricsWordHighlightStyle.CLASSIC
    }
    var hasAlignedInitialLine by remember(displayLines) { mutableStateOf(false) }
    var lastAutoScrolledLineIndex by remember(displayLines) { mutableIntStateOf(-1) }

    BoxWithConstraints(modifier = modifier) {
        val currentLineIndex = litLines.last
        val metrics = remember(maxHeight, highlightZoneFraction, highlightOffsetDp) {
            calculateHighlightMetrics(maxHeight, highlightZoneFraction, highlightOffsetDp)
        }
        val highlightOffsetPx = remember(highlightOffsetDp, density) { with(density) { highlightOffsetDp.toPx() } }

        val snapperLayoutInfo = rememberLazyListSnapperLayoutInfo(
            lazyListState = listState,
            snapOffsetForItem = { layoutInfo, item ->
                val viewportHeight = layoutInfo.endScrollOffset - layoutInfo.startScrollOffset
                highlightSnapOffsetPx(viewportHeight, item.size, highlightOffsetPx)
            }
        )
        val flingBehavior = rememberSnapperFlingBehavior(layoutInfo = snapperLayoutInfo)

        LaunchedEffect(currentLineIndex, displayLines.size, metrics, isPreviewSeeking) {
            if (displayLines.isEmpty()) return@LaunchedEffect
            if (currentLineIndex !in displayLines.indices) return@LaunchedEffect
            if (listState.layoutInfo.totalItemsCount == 0) {
                snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
            }

            if (!hasAlignedInitialLine) {
                listState.scrollToItem(currentLineIndex)
                snapToSnapIndex(
                    listState = listState,
                    layoutInfo = snapperLayoutInfo,
                    targetIndex = currentLineIndex
                )
                hasAlignedInitialLine = true
                lastAutoScrolledLineIndex = currentLineIndex
                return@LaunchedEffect
            }

            if (listState.isScrollInProgress && !isPreviewSeeking) return@LaunchedEffect

            val lineJumpDistance = if (lastAutoScrolledLineIndex >= 0) {
                abs(currentLineIndex - lastAutoScrolledLineIndex)
            } else {
                0
            }

            if (isPreviewSeeking) {
                if (lineJumpDistance > 2) {
                    listState.scrollToItem(currentLineIndex)
                    snapToSnapIndex(
                        listState = listState,
                        layoutInfo = snapperLayoutInfo,
                        targetIndex = currentLineIndex
                    )
                } else {
                    animateToSnapIndex(
                        listState = listState,
                        layoutInfo = snapperLayoutInfo,
                        targetIndex = currentLineIndex,
                        animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)
                    )
                }
                lastAutoScrolledLineIndex = currentLineIndex
                return@LaunchedEffect
            }

            val dynamicAnimationSpec = if (useAnimatedLyrics) {
                val currentLineTime = displayLines.getOrNull(currentLineIndex)?.time ?: 0
                val nextLineTime = displayLines.getOrNull(currentLineIndex + 1)?.time ?: (currentLineTime + 1000)
                val timeDiff = (nextLineTime - currentLineTime).coerceIn(250, 2000)

                tween<Float>(
                    durationMillis = timeDiff,
                    easing = FastOutSlowInEasing
                )
            } else {
                autoscrollAnimationSpec
            }

            animateToSnapIndex(
                listState = listState,
                layoutInfo = snapperLayoutInfo,
                targetIndex = currentLineIndex,
                animationSpec = dynamicAnimationSpec
            )
            lastAutoScrolledLineIndex = currentLineIndex
        }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                flingBehavior = flingBehavior,
                contentPadding = contentPadding
            ) {
                itemsIndexed(
                    items = displayLines,
                    key = { index, item -> "${item.time}_${index}_${item.line.isBlank()}" }
                ) { index, line ->
                    val lineEndTimeMs = lineEndTimesMs.getOrElse(index) { line.time + 1L }
                    val distanceFromCurrent = litLines.distanceTo(index)
                    val showsBackgroundOnly = line.line.isBlank() &&
                        showBackgroundVocals &&
                        line.background?.text?.isNotBlank() == true
                    val lineAlignment = resolveLineAlignment(
                        voice = line.voice,
                        userAlignment = lyricsAlignment,
                        duetLayout = useDuetLayout
                    )

                    val parallaxModifier = if (useAnimatedLyrics) {
                        Modifier.graphicsLayer {
                            val currentLayoutInfo = listState.layoutInfo
                            val lineItemInfo = currentLayoutInfo.visibleItemsInfo.find { it.index == index }
                            val itemCenter = lineItemInfo?.let { it.offset + (it.size / 2f) }
                            val viewportCenter = currentLayoutInfo.viewportEndOffset / 2f

                            val distanceFromCenter = itemCenter?.let { it - viewportCenter } ?: 0f

                            val maxTranslation = 40f
                            val distanceRatio = (distanceFromCenter / viewportCenter).coerceIn(-1f, 1f)
                            translationY = distanceRatio * distanceRatio * distanceRatio * maxTranslation
                        }
                    } else {
                        Modifier
                    }

                    if (line.line.isNotBlank() || showsBackgroundOnly) {
                        LyricLineRow(
                            line = line,
                            lineEndTimeMs = lineEndTimeMs,
                            positionProvider = positionProvider,
                            distanceFromCurrent = distanceFromCurrent,
                            useAnimatedLyrics = useAnimatedLyrics,
                            animatedLyricsBlurEnabled = animatedLyricsBlurEnabled,
                            animatedLyricsBlurStrength = animatedLyricsBlurStrength,
                            immersiveMode = immersiveMode,
                            lyricsAlignment = lineAlignment,
                            showTranslation = showTranslation,
                            showRomanization = showRomanization,
                            showBackgroundVocals = showBackgroundVocals,
                            wordHighlightStyle = effectiveHighlightStyle,
                            accentColor = accentColor,
                            style = textStyle,
                            modifier = parallaxModifier
                                .fillMaxWidth()
                                .testTag("synced_line_${line.time}"),
                            onLongClick = if (onLineLongClick != null) {
                                { onLineLongClick(line) }
                            } else {
                                null
                            },
                            onLongClickLabel = lineLongClickLabel,
                            onClick = { onLineClick(line) }
                        )
                    } else {
                        BubblesLine(
                            positionFlow = playbackPositionFlow,
                            time = line.time,
                            color = LocalContentColor.current,
                            nextTime = lineEndTimeMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                            alignment = lineAlignment,
                            accentColor = accentColor,
                            liveSpectrumFlow = liveSpectrumFlow,
                            syncOffsetMs = lyricsSyncOffset,
                            playbackSpeed = playbackSpeed,
                            isPlaying = isPlaying,
                            onClick = { onLineClick(line) },
                            modifier = parallaxModifier
                                .fillMaxWidth()
                                .testTag("instrumental_dots_${line.time}")
                        )
                    }
                }
                footer()
            }
        }
    }
}

@Composable
fun LyricLineRow(
    line: SyncedLine,
    lineEndTimeMs: Long,
    positionProvider: () -> Long,
    distanceFromCurrent: Int = 100,
    useAnimatedLyrics: Boolean = false,
    animatedLyricsBlurEnabled: Boolean = true,
    animatedLyricsBlurStrength: Float = 2.5f,
    immersiveMode: Boolean = false,
    lyricsAlignment: String = "left",
    showTranslation: Boolean = true,
    showRomanization: Boolean = true,
    showBackgroundVocals: Boolean = true,
    wordHighlightStyle: LyricsWordHighlightStyle = LyricsWordHighlightStyle.DEFAULT,
    accentColor: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    onClick: () -> Unit
) {
    val sanitizedLine = remember(line.line) { sanitizeLyricLineText(line.line) }
    val wordClusters = remember(line.words) { buildLyricClusters(line.words) }
    val background = line.background?.takeIf { showBackgroundVocals }
    val backgroundClusters = remember(background) { buildLyricClusters(background?.words) }
    val backgroundText = remember(background) { background?.text?.let(::sanitizeLyricLineText).orEmpty() }
    val lineStartTime = line.time.toLong()
    val isCurrentLine by remember(lineStartTime, lineEndTimeMs, positionProvider) {
        derivedStateOf { positionProvider() in lineStartTime..<lineEndTimeMs }
    }
    val focusDistance = if (isCurrentLine) 0 else distanceFromCurrent.coerceAtLeast(1)
    val decorativeMotionEnabled = useAnimatedLyrics && areSystemAnimatorsEnabled()
    val unhighlightedColor = LocalContentColor.current.copy(alpha = 0.45f)
    val unsungWordColor = if (decorativeMotionEnabled) {
        unhighlightedColor.copy(alpha = unhighlightedColor.alpha * 0.55f)
    } else {
        unhighlightedColor
    }
    val lineColor by animateColorAsState(
        targetValue = if (isCurrentLine) accentColor else unhighlightedColor,
        animationSpec = tween(
            durationMillis = if (decorativeMotionEnabled) 90 else 160,
            easing = FastOutSlowInEasing
        ),
        label = "lineColor"
    )

    val targetScale = if (decorativeMotionEnabled) {
        when (focusDistance) {
            0 -> if (immersiveMode) 1.02f else 1.07f
            1 -> 0.97f
            else -> 0.92f
        }
    } else {
        1f
    }
    val targetAlpha = if (decorativeMotionEnabled) {
        when (focusDistance) {
            0 -> 1.0f
            1 -> 0.6f
            else -> 0.3f
        }
    } else {
        1f
    }

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "lineScale"
    )
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "lineAlpha"
    )

    val targetBlur = if (decorativeMotionEnabled && animatedLyricsBlurEnabled && focusDistance > 0) {
        (focusDistance * animatedLyricsBlurStrength).coerceAtMost(10f).dp
    } else {
        0.dp
    }

    val blurRadius by animateDpAsState(
        targetValue = targetBlur,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "lineBlur"
    )
    val lineBlurEffectCache = remember { BlurEffectCache() }

    val verticalPadding = if (useAnimatedLyrics) 16.dp else 12.dp

    val baseModifier = if (useAnimatedLyrics && !immersiveMode) {
        when (lyricsAlignment) {
            "center" -> modifier.padding(horizontal = 36.dp)
            "right" -> modifier.padding(start = 36.dp)
            else -> modifier.padding(end = 36.dp)
        }
    } else {
        modifier
    }
    val animatedModifier = if (useAnimatedLyrics) {
        baseModifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                transformOrigin = TransformOrigin(
                    pivotFractionX = when (lyricsAlignment) {
                        "center" -> 0.5f
                        "right" -> 1f
                        else -> 0f
                    },
                    pivotFractionY = 0.5f
                )
                val radiusPx = blurRadius.toPx()
                renderEffect = if (radiusPx > 0.5f) {
                    lineBlurEffectCache.get(radiusPx.roundToInt().toFloat())
                } else {
                    null
                }
            }
    } else {
        baseModifier
    }

    val translationText = line.translation
    val romanizationText = line.romanization
    val supplementaryStyles = rememberLyricsSupplementaryStyles(style)
    val backgroundStyle = remember(style) {
        style.copy(
            fontSize = (style.fontSize.value * BACKGROUND_VOCALS_FONT_SCALE).sp,
            lineHeight = (style.fontSize.value * BACKGROUND_VOCALS_FONT_SCALE * SUPPLEMENTARY_LINE_HEIGHT_RATIO).sp,
            fontWeight = FontWeight.Medium
        )
    }

    val romanizationColor = lineColor.copy(alpha = lineColor.alpha * SUPPLEMENTARY_ALPHA)
    val translationColor = lineColor.copy(alpha = lineColor.alpha * SUPPLEMENTARY_ALPHA)

    val horizontalAlignment = when (lyricsAlignment) {
        "center" -> Alignment.CenterHorizontally
        "right" -> Alignment.End
        else -> Alignment.Start
    }

    val textAlign = when (lyricsAlignment) {
        "center" -> TextAlign.Center
        "right" -> TextAlign.Right
        else -> TextAlign.Left
    }

    val boxAlignment = when (lyricsAlignment) {
        "center" -> Alignment.TopCenter
        "right" -> Alignment.TopEnd
        else -> Alignment.TopStart
    }

    Column(
        modifier = animatedModifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(vertical = verticalPadding, horizontal = 2.dp),
        horizontalAlignment = horizontalAlignment
    ) {
        if (showTranslation && !translationText.isNullOrBlank()) {
            Text(
                text = translationText,
                style = supplementaryStyles.textStyle,
                color = translationColor,
                textAlign = textAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = supplementaryStyles.gap)
            )
        }

        if (!wordClusters.isNullOrEmpty()) {
            SyncedWordFlow(
                clusters = wordClusters,
                positionProvider = positionProvider,
                rangeStartMs = lineStartTime,
                rangeEndMs = lineEndTimeMs,
                style = style,
                fontWeight = FontWeight.Bold,
                reserveBoldWidth = true,
                highlightedColor = accentColor,
                unhighlightedColor = unsungWordColor,
                highlightStyle = wordHighlightStyle,
                emphasisEnabled = decorativeMotionEnabled,
                lyricsAlignment = lyricsAlignment
            )
        } else if (sanitizedLine.isNotBlank()) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = boxAlignment) {
                Text(
                    text = sanitizedLine,
                    style = style,
                    color = lineColor,
                    fontWeight = FontWeight.Bold,
                    textAlign = textAlign
                )
            }
        }

        if (!backgroundClusters.isNullOrEmpty()) {
            SyncedWordFlow(
                clusters = backgroundClusters,
                positionProvider = positionProvider,
                rangeStartMs = lineStartTime,
                rangeEndMs = lineEndTimeMs,
                style = backgroundStyle,
                fontWeight = FontWeight.Medium,
                reserveBoldWidth = false,
                highlightedColor = accentColor.copy(alpha = accentColor.alpha * BACKGROUND_VOCALS_HIGHLIGHT_ALPHA),
                unhighlightedColor = unsungWordColor,
                highlightStyle = wordHighlightStyle,
                emphasisEnabled = false,
                lyricsAlignment = lyricsAlignment,
                modifier = Modifier.padding(top = 4.dp)
            )
        } else if (backgroundText.isNotBlank()) {
            Text(
                text = backgroundText,
                style = backgroundStyle,
                color = lineColor.copy(alpha = lineColor.alpha * BACKGROUND_VOCALS_HIGHLIGHT_ALPHA),
                textAlign = textAlign,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (showRomanization && !romanizationText.isNullOrBlank()) {
            Text(
                text = romanizationText,
                style = supplementaryStyles.textStyle,
                color = romanizationColor,
                textAlign = textAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = supplementaryStyles.gap)
            )
        }
    }
}

private const val SUPPLEMENTARY_SCALE = 0.50f
private const val SUPPLEMENTARY_LINE_HEIGHT_RATIO = 1.3f
private const val SUPPLEMENTARY_ALPHA = 0.68f
private const val SUPPLEMENTARY_GAP_FACTOR = 0.14f
private const val BACKGROUND_VOCALS_FONT_SCALE = 0.60f
private const val BACKGROUND_VOCALS_HIGHLIGHT_ALPHA = 0.8f

internal val LocalSupplementaryLyricsScale = compositionLocalOf {
    SupplementaryLyricsScale.STANDARD
}

internal fun calculateSupplementaryLyricsSp(
    baseSp: Float,
    scale: SupplementaryLyricsScale = SupplementaryLyricsScale.STANDARD
): Float = baseSp * SUPPLEMENTARY_SCALE * scale.multiplier

@Immutable
internal data class LyricsSupplementaryStyles(
    val textStyle: TextStyle,
    val gap: Dp
)

@Composable
internal fun rememberLyricsSupplementaryStyles(
    primaryStyle: TextStyle,
    scale: SupplementaryLyricsScale = LocalSupplementaryLyricsScale.current
): LyricsSupplementaryStyles {
    return remember(primaryStyle, scale) {
        val baseSp = if (primaryStyle.fontSize.isSp && primaryStyle.fontSize.value > 0f) {
            primaryStyle.fontSize.value
        } else {
            DEFAULT_LYRICS_FONT_SIZE_SP
        }
        val supplementarySp = calculateSupplementaryLyricsSp(baseSp, scale)
        LyricsSupplementaryStyles(
            textStyle = primaryStyle.copy(
                fontSize = supplementarySp.sp,
                lineHeight = (supplementarySp * SUPPLEMENTARY_LINE_HEIGHT_RATIO).sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp
            ),
            gap = (baseSp * SUPPLEMENTARY_GAP_FACTOR).dp
        )
    }
}

@Composable
fun PlainLyricsLine(
    line: String,
    style: TextStyle,
    romanization: String? = null,
    lyricsAlignment: String = "left",
    showTranslation: Boolean = true,
    showRomanization: Boolean = true,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
) {
    val sanitizedLines = remember(line) { line.split("\n") }
    val primaryText = remember(sanitizedLines) {
        if (sanitizedLines.isNotEmpty()) sanitizeLyricLineText(sanitizedLines[0]) else ""
    }

    val isRomanizedScript = remember(primaryText) {
        MultiLangRomanizer.isScriptThatNeedsRomanization(primaryText)
    }

    val translationText = remember(sanitizedLines, primaryText, isRomanizedScript) {
        if (sanitizedLines.size > 1) {
            val firstExtra = sanitizedLines[1]
            val rest = if (sanitizedLines.size > 2) {
                sanitizedLines.drop(2).joinToString("\n") { sanitizeLyricLineText(it) }
            } else {
                ""
            }

            val isLatin = firstExtra.any { it.code in 32..126 }
            val isFirstRomanization = isRomanizedScript && isLatin

            if (isFirstRomanization) rest else sanitizedLines.drop(1).joinToString("\n") { sanitizeLyricLineText(it) }
        } else {
            ""
        }
    }

    val embeddedRomanizationText = remember(sanitizedLines, primaryText, isRomanizedScript) {
        if (sanitizedLines.size > 1) {
            val firstExtra = sanitizedLines[1]
            val isLatin = firstExtra.any { it.code in 32..126 }
            val isFirstRomanization = isRomanizedScript && isLatin

            if (isFirstRomanization) sanitizeLyricLineText(firstExtra) else ""
        } else {
            ""
        }
    }
    val romanizationText = romanization?.takeIf { it.isNotBlank() } ?: embeddedRomanizationText
    val textAlign = when (lyricsAlignment) {
        "center" -> TextAlign.Center
        "right" -> TextAlign.Right
        else -> TextAlign.Left
    }

    val horizontalAlignment = when (lyricsAlignment) {
        "center" -> Alignment.CenterHorizontally
        "right" -> Alignment.End
        else -> Alignment.Start
    }

    val primaryStyle = remember(style) { style.copy(fontWeight = FontWeight.Bold) }
    val supplementaryStyles = rememberLyricsSupplementaryStyles(style)
    val baseContentColor = LocalContentColor.current
    val romanizationColor = baseContentColor.copy(alpha = SUPPLEMENTARY_ALPHA)
    val translationColor = baseContentColor.copy(alpha = SUPPLEMENTARY_ALPHA)

    val hapticFeedback = LocalHapticFeedback.current
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val longClickModifier = if (onLongClick != null && primaryText.isNotBlank()) {
        Modifier
            .pointerInput(hapticFeedback) {
                detectTapGestures(
                    onLongPress = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnLongClick?.invoke()
                    }
                )
            }
            .semantics(mergeDescendants = true) {
                onLongClick(label = onLongClickLabel) {
                    currentOnLongClick?.invoke()
                    true
                }
            }
    } else {
        Modifier
    }

    Column(modifier = modifier.then(longClickModifier), horizontalAlignment = horizontalAlignment) {
        if (primaryText.isNotBlank()) {
            if (showTranslation && translationText.isNotBlank()) {
                Text(
                    text = translationText,
                    style = supplementaryStyles.textStyle,
                    color = translationColor,
                    textAlign = textAlign,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = supplementaryStyles.gap)
                )
            }

            Text(
                text = primaryText,
                style = primaryStyle,
                color = baseContentColor.copy(alpha = 0.88f),
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth()
            )

            if (showRomanization && romanizationText.isNotBlank()) {
                Text(
                    text = romanizationText,
                    style = supplementaryStyles.textStyle,
                    color = romanizationColor,
                    textAlign = textAlign,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = supplementaryStyles.gap)
                )
            }
        }
    }
}

private val KanaRange = '\u3040'..'\u30FF'

internal fun romanizePlainLyrics(lines: List<String>): List<String?> {
    val entireLyricsHasKana = lines.any { line -> line.any { it in KanaRange } }
    return lines.map { line ->
        val primary = sanitizeLyricLineText(line.substringBefore('\n'))
        if (MultiLangRomanizer.isScriptThatNeedsRomanization(primary)) {
            MultiLangRomanizer.romanizeLine(primary, entireLyricsHasKana)
        } else {
            null
        }
    }
}

internal fun Lyrics?.hasTranslatedContent(): Boolean {
    if (this == null) return false
    if (synced?.any { !it.translation.isNullOrBlank() } == true) return true
    return plain?.any { line ->
        val parts = line.split('\n')
        parts.size >= 3 || (parts.size == 2 && !MultiLangRomanizer.isScriptThatNeedsRomanization(parts[0]))
    } == true
}

internal fun TextStyle.withLyricsFontSize(fontSizeSp: Float): TextStyle {
    return copy(
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * DEFAULT_LYRICS_LINE_HEIGHT_RATIO).sp,
        fontWeight = FontWeight.Bold
    )
}

private const val DEFAULT_LYRICS_LINE_HEIGHT_RATIO = 1.3f

@Composable
internal fun rememberInterpolatedPlaybackPosition(
    sampledPosition: State<Long>,
    isPlaying: Boolean,
    playbackSpeed: Float,
    positionOverrideMs: Long?
): State<Long> {
    val interpolatedPosition = remember {
        mutableLongStateOf(positionOverrideMs ?: sampledPosition.value)
    }

    LaunchedEffect(sampledPosition, isPlaying, playbackSpeed, positionOverrideMs) {
        positionOverrideMs?.let {
            interpolatedPosition.longValue = it.coerceAtLeast(0L)
            return@LaunchedEffect
        }

        val safePlaybackSpeed = playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
        snapshotFlow { sampledPosition.value }.collectLatest { sampledPositionMs ->
            val anchorPositionMs = sampledPositionMs.coerceAtLeast(0L)
            interpolatedPosition.longValue = anchorPositionMs
            if (!isPlaying) return@collectLatest

            val anchorFrameNanos = withFrameNanos { it }
            while (true) {
                val frameNanos = withFrameNanos { it }
                val elapsedMs = ((frameNanos - anchorFrameNanos) / 1_000_000L).coerceAtLeast(0L)
                interpolatedPosition.longValue = anchorPositionMs + (elapsedMs * safePlaybackSpeed).roundToLong()
            }
        }
    }

    return interpolatedPosition
}

internal fun resolveLineEndTimeMs(
    line: SyncedLine,
    nextLineStartMs: Int,
    includeBackground: Boolean = true
): Long {
    val words = line.words.orEmpty()
    val backgroundWords = if (includeBackground) line.background?.words.orEmpty() else emptyList()
    if (words.isEmpty() && backgroundWords.isEmpty()) {
        return maxOf(nextLineStartMs.toLong(), line.time + 1L)
    }
    var lastWordStart = Long.MIN_VALUE
    var lastWordEnd = Long.MIN_VALUE
    for (word in words) {
        lastWordStart = maxOf(lastWordStart, word.time.toLong())
        lastWordEnd = maxOf(lastWordEnd, (word.endTime ?: word.time).toLong())
    }
    for (word in backgroundWords) {
        lastWordStart = maxOf(lastWordStart, word.time.toLong())
        lastWordEnd = maxOf(lastWordEnd, (word.endTime ?: word.time).toLong())
    }
    return maxOf(nextLineStartMs.toLong(), lastWordStart + 1L, lastWordEnd)
}

internal fun resolveLineEndTimesMs(
    lines: List<SyncedLine>,
    includeBackground: Boolean = true
): LongArray {
    val endTimes = LongArray(lines.size)
    var nextStartMs = Int.MAX_VALUE
    for (index in lines.indices.reversed()) {
        val line = lines[index]
        val following = lines.getOrNull(index + 1)
        if (following != null && following.time != line.time) nextStartMs = following.time
        endTimes[index] = resolveLineEndTimeMs(line, nextStartMs, includeBackground)
    }
    return endTimes
}

private const val INSTRUMENTAL_GAP_THRESHOLD_MS = 5_000L

private fun SyncedLine.hasRenderableVocals(showBackgroundVocals: Boolean): Boolean =
    line.isNotBlank() || (showBackgroundVocals && background?.text?.isNotBlank() == true)

private fun SyncedLine.knownEndTimeMs(showBackgroundVocals: Boolean): Int? {
    var maxEnd = Int.MIN_VALUE
    words.orEmpty().forEach { word ->
        word.endTime?.let { end -> if (end > maxEnd) maxEnd = end }
    }
    if (showBackgroundVocals) {
        background?.words.orEmpty().forEach { word ->
            word.endTime?.let { end -> if (end > maxEnd) maxEnd = end }
        }
    }
    return maxEnd.takeIf { it > time }
}

internal fun insertInstrumentalInterludes(
    lines: List<SyncedLine>,
    showBackgroundVocals: Boolean = true
): List<SyncedLine> {
    if (lines.isEmpty()) return lines
    val firstVocal = lines.firstOrNull { it.hasRenderableVocals(showBackgroundVocals) } ?: return lines
    val result = ArrayList<SyncedLine>(lines.size + 2)

    val hasLeadingInterlude = lines.first() !== firstVocal &&
        !lines.first().hasRenderableVocals(showBackgroundVocals)
    if (!hasLeadingInterlude && firstVocal.time >= INSTRUMENTAL_GAP_THRESHOLD_MS) {
        result += SyncedLine(time = 0, line = "")
    }

    for (index in lines.indices) {
        val current = lines[index]
        result += current
        if (!current.hasRenderableVocals(showBackgroundVocals)) continue

        val knownEndMs = current.knownEndTimeMs(showBackgroundVocals) ?: continue
        val next = lines.getOrNull(index + 1) ?: continue
        if (!next.hasRenderableVocals(showBackgroundVocals)) continue
        if (next.time - knownEndMs >= INSTRUMENTAL_GAP_THRESHOLD_MS) {
            result += SyncedLine(time = knownEndMs, line = "")
        }
    }
    return result
}

internal fun resolveSeekPositionMs(
    lineTimeMs: Long,
    lyricsSyncOffsetMs: Int
): Long = (lineTimeMs - lyricsSyncOffsetMs.toLong()).coerceAtLeast(0L)

internal data class HighlightZoneMetrics(
    val topPadding: Dp,
    val bottomPadding: Dp,
    val zoneHeight: Dp,
    val centerFromTop: Dp
)

internal fun calculateHighlightMetrics(
    containerHeight: Dp,
    highlightZoneFraction: Float,
    highlightOffset: Dp
): HighlightZoneMetrics {
    val container = containerHeight.value
    val zoneHeight = (containerHeight * highlightZoneFraction).value.coerceAtLeast(0f)
    val offset = highlightOffset.value
    val minCenter = zoneHeight / 2f
    val maxCenter = (container - zoneHeight / 2f).coerceAtLeast(minCenter)
    val unclampedCenter = container / 2f - offset
    val center = unclampedCenter.coerceIn(minCenter, maxCenter)
    val topPadding = (center - zoneHeight / 2f).coerceAtLeast(0f)
    val bottomPadding = (container - center - zoneHeight / 2f).coerceAtLeast(0f)

    return HighlightZoneMetrics(
        topPadding = topPadding.dp,
        bottomPadding = bottomPadding.dp,
        zoneHeight = zoneHeight.dp,
        centerFromTop = center.dp
    )
}

internal fun highlightSnapOffsetPx(
    viewportHeight: Int,
    itemSize: Int,
    highlightOffsetPx: Float
): Int {
    if (viewportHeight <= 0 || itemSize <= 0) return 0
    if (itemSize >= viewportHeight) return 0
    val viewport = viewportHeight.toFloat()
    val halfItem = itemSize / 2f
    val targetCenter = (viewport / 2f) - highlightOffsetPx
    val clampedCenter = targetCenter.coerceIn(halfItem, viewport - halfItem)
    return (clampedCenter - halfItem).roundToInt()
}

internal suspend fun animateToSnapIndex(
    listState: LazyListState,
    layoutInfo: SnapperLayoutInfo,
    targetIndex: Int,
    animationSpec: AnimationSpec<Float>
) {
    val distance = layoutInfo.distanceToIndexSnap(targetIndex)
    if (distance == 0) return

    listState.scroll {
        var previous = 0f
        AnimationState(initialValue = 0f).animateTo(
            targetValue = distance.toFloat(),
            animationSpec = animationSpec
        ) {
            val delta = value - previous
            val consumed = scrollBy(delta)
            previous = value
            if (abs(delta - consumed) > 0.5f) cancelAnimation()
        }
    }
}

internal suspend fun snapToSnapIndex(
    listState: LazyListState,
    layoutInfo: SnapperLayoutInfo,
    targetIndex: Int
) {
    val distance = layoutInfo.distanceToIndexSnap(targetIndex)
    if (distance == 0) return

    listState.scroll {
        scrollBy(distance.toFloat())
    }
}

internal fun resolveCurrentLineIndex(
    lines: List<SyncedLine>,
    position: Long
): Int = resolveLitLines(lines, resolveLineEndTimesMs(lines), position).last

internal data class LitLyricLines(val first: Int, val last: Int) {
    fun distanceTo(index: Int): Int = when {
        last < 0 -> NOTHING_LIT_DISTANCE
        index < first -> first - index
        index > last -> index - last
        else -> 0
    }

    companion object {
        val None = LitLyricLines(first = -1, last = -1)
        private const val NOTHING_LIT_DISTANCE = 100
    }
}

internal fun resolveLitLines(
    lines: List<SyncedLine>,
    lineEndTimesMs: LongArray,
    position: Long
): LitLyricLines {
    var first = -1
    var last = -1
    for (index in lines.indices) {
        val endTimeMs = lineEndTimesMs.getOrNull(index) ?: break
        if (position >= lines[index].time && position < endTimeMs) {
            if (first < 0) first = index
            last = index
        }
    }
    return if (last < 0) LitLyricLines.None else LitLyricLines(first, last)
}
