package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import kotlinx.coroutines.delay
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.next_track
import multibox.shared.generated.resources.previous_track
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private enum class PlaybackButtonType { PREVIOUS, PLAY_PAUSE, NEXT }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AnimatedPlaybackControls(
    isPlayingProvider: () -> Boolean,
    isLoadingProvider: () -> Boolean = { false },
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 90.dp,
    baseWeight: Float = 1f,
    expansionWeight: Float = 1.1f,
    compressionWeight: Float = 0.65f,
    pressAnimationSpec: AnimationSpec<Float>,
    releaseDelay: Long = 220L,
    playPauseCornerPlaying: Dp = 60.dp,
    playPauseCornerPaused: Dp = 26.dp,
    colorOtherButtons: Color = LocalMaterialTheme.current.secondaryContainer,
    colorPlayPause: Color = LocalMaterialTheme.current.primary,
    tintPlayPauseIcon: Color = LocalMaterialTheme.current.onPrimary,
    tintOtherIcons: Color = LocalMaterialTheme.current.onSecondaryContainer,
    colorPreviousButton: Color = colorOtherButtons,
    colorNextButton: Color = colorOtherButtons,
    tintPreviousIcon: Color = tintOtherIcons,
    tintNextIcon: Color = tintOtherIcons,
    playPauseIconSize: Dp = 36.dp,
    iconSize: Dp = 32.dp,
    buttonGap: Dp = ButtonGap,
    previousEnabled: Boolean = true,
    nextEnabled: Boolean = true
) {
    val isPlaying = isPlayingProvider()
    val isLoading = isLoadingProvider()
    var lastClicked by remember { mutableStateOf<PlaybackButtonType?>(null) }
    val latestIsPlayingProvider by rememberUpdatedState(newValue = isPlayingProvider)
    val latestIsLoadingProvider by rememberUpdatedState(newValue = isLoadingProvider)
    val latestLastClicked by rememberUpdatedState(newValue = lastClicked)
    val isPlayPauseLocked =
        lastClicked == PlaybackButtonType.NEXT || lastClicked == PlaybackButtonType.PREVIOUS
    var playPauseVisualState by remember { mutableStateOf(isPlaying) }
    var pendingPlayPauseState by remember { mutableStateOf<Boolean?>(null) }
    var playPauseTapCount by remember { mutableIntStateOf(0) }
    val hapticFeedback = LocalHapticFeedback.current

    LaunchedEffect(lastClicked) {
        if (lastClicked != null) {
            delay(releaseDelay)
            lastClicked = null
        }
    }

    LaunchedEffect(isPlaying, isLoading) {
        if (isLoading) {
            pendingPlayPauseState = null
            playPauseVisualState = false
            return@LaunchedEffect
        }
        if (isPlaying) {
            pendingPlayPauseState = true
            return@LaunchedEffect
        }

        val tapsBeforeDelay = playPauseTapCount
        val shouldDelay = latestLastClicked != PlaybackButtonType.PLAY_PAUSE
        if (shouldDelay) {
            delay(releaseDelay)
        }
        if (playPauseTapCount == tapsBeforeDelay && !latestIsPlayingProvider() && !latestIsLoadingProvider()) {
            pendingPlayPauseState = false
        }
    }

    LaunchedEffect(isPlayPauseLocked, pendingPlayPauseState) {
        if (!isPlayPauseLocked) {
            pendingPlayPauseState?.let {
                playPauseVisualState = it
                pendingPlayPauseState = null
            }
        }
    }

    LaunchedEffect(playPauseTapCount) {
        if (playPauseTapCount == 0) return@LaunchedEffect
        delay(PLAY_PAUSE_CONFIRM_TIMEOUT_MS)
        if (!latestIsLoadingProvider()) {
            playPauseVisualState = latestIsPlayingProvider()
        }
    }

    fun weightFor(button: PlaybackButtonType): Float = when (lastClicked) {
        button -> expansionWeight
        null -> baseWeight
        else -> compressionWeight
    }

    val prevWeight = animateFloatAsState(
        targetValue = weightFor(PlaybackButtonType.PREVIOUS),
        animationSpec = pressAnimationSpec,
        label = "prevWeight"
    )
    val playWeight = animateFloatAsState(
        targetValue = weightFor(PlaybackButtonType.PLAY_PAUSE),
        animationSpec = pressAnimationSpec,
        label = "playWeight"
    )
    val nextWeight = animateFloatAsState(
        targetValue = weightFor(PlaybackButtonType.NEXT),
        animationSpec = pressAnimationSpec,
        label = "nextWeight"
    )

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        content = {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colorPreviousButton)
                    .clickable(enabled = previousEnabled) {
                        lastClicked = PlaybackButtonType.PREVIOUS
                        onPrevious()
                    },
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.SkipPrevious,
                    contentDescription = stringResource(Res.string.previous_track),
                    tint = tintPreviousIcon,
                    size = iconSize,
                    filled = true
                )
            }

            val playCornerFraction by animateFloatAsState(
                targetValue = if (isLoading || !playPauseVisualState) 1f else 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "playCornerFraction"
            )
            val playCorner = lerp(playPauseCornerPaused, playPauseCornerPlaying, playCornerFraction)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        clip = true
                        shape = AbsoluteSmoothCornerShape(
                            cornerRadiusTL = playCorner,
                            smoothnessAsPercentTR = 60,
                            cornerRadiusBL = playCorner,
                            smoothnessAsPercentTL = 60,
                            cornerRadiusTR = playCorner,
                            smoothnessAsPercentBL = 60,
                            cornerRadiusBR = playCorner,
                            smoothnessAsPercentBR = 60
                        )
                    }
                    .background(colorPlayPause)
                    .clickable(enabled = !isLoading) {
                        lastClicked = PlaybackButtonType.PLAY_PAUSE
                        playPauseVisualState = !playPauseVisualState
                        pendingPlayPauseState = null
                        playPauseTapCount++
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPlayPause()
                    },
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = isLoading,
                    transitionSpec = {
                        fadeIn(tween(durationMillis = 160)) togetherWith fadeOut(tween(durationMillis = 120))
                    },
                    label = "playPauseLoadingSwitch"
                ) { loading ->
                    if (loading) {
                        CircularWavyProgressIndicator(
                            color = tintPlayPauseIcon,
                            trackColor = tintPlayPauseIcon.copy(alpha = 0.24f),
                            modifier = Modifier.size(playPauseIconSize)
                        )
                    } else {
                        MorphingPlayPauseIcon(
                            isPlaying = playPauseVisualState,
                            tint = tintPlayPauseIcon,
                            size = playPauseIconSize
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colorNextButton)
                    .clickable(enabled = nextEnabled) {
                        lastClicked = PlaybackButtonType.NEXT
                        onNext()
                    },
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.SkipNext,
                    contentDescription = stringResource(Res.string.next_track),
                    tint = tintNextIcon,
                    size = iconSize,
                    filled = true
                )
            }
        }
    ) { measurables, constraints ->
        val weights = floatArrayOf(prevWeight.value, playWeight.value, nextWeight.value)
        val gap = buttonGap.roundToPx()
        val available = (constraints.maxWidth - gap * (measurables.size - 1)).coerceAtLeast(0)
        val totalWeight = weights.sum()
        var cumulativeWeight = 0f
        var start = 0
        val placeables = measurables.mapIndexed { index, measurable ->
            cumulativeWeight += weights[index]
            val end = (available * cumulativeWeight / totalWeight).roundToInt()
            measurable.measure(Constraints.fixed(end - start, constraints.maxHeight))
                .also { start = end }
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            var x = 0
            placeables.forEach { placeable ->
                placeable.place(x, 0)
                x += placeable.width + gap
            }
        }
    }
}

private val ButtonGap = 6.dp
private const val PLAY_PAUSE_CONFIRM_TIMEOUT_MS = 1_000L

internal data class TransportButtonColors(
    val container: Color,
    val content: Color
)

internal fun expressivePlayPauseButtonColors(colorScheme: ColorScheme): TransportButtonColors {
    return TransportButtonColors(
        container = colorScheme.tertiaryFixedDim,
        content = colorScheme.onTertiaryFixed
    )
}

internal fun expressiveSkipButtonColors(colorScheme: ColorScheme): TransportButtonColors {
    return TransportButtonColors(
        container = colorScheme.secondaryFixedDim,
        content = colorScheme.onSecondaryFixed
    )
}
