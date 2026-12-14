package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_playback_position
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.TimeSource

@Composable
fun PlayerSeekBar(
    backgroundColor: Color,
    @Suppress("UNUSED_PARAMETER") onBackgroundColor: Color,
    primaryColor: Color,
    currentPosition: Long,
    totalDuration: Long,
    onSeek: (Long) -> Unit,
    onSeekPreview: ((Long?) -> Unit)? = null,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val hapticFeedback = LocalHapticFeedback.current
    val progressFraction = remember(currentPosition, totalDuration) {
        if (totalDuration > 0) {
            (currentPosition.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    var isUserSeeking by remember { mutableStateOf(false) }
    var lastSeekFinishedMark by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    var targetSeekFraction by remember { mutableFloatStateOf(-1f) }
    var seekFraction by remember { mutableFloatStateOf(progressFraction) }
    val lastHapticStep = remember { intArrayOf(-1) }

    LaunchedEffect(progressFraction, isUserSeeking) {
        if (!isUserSeeking) {
            val finishedMark = lastSeekFinishedMark
            val timeSinceSeekMs = finishedMark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
            val diffFraction = abs(progressFraction - targetSeekFraction)
            if (targetSeekFraction < 0f || timeSinceSeekMs > 5000L || diffFraction < 0.04f) {
                seekFraction = progressFraction
                targetSeekFraction = -1f
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                clip = false
            )
            .clip(CircleShape)
            .background(backgroundColor)
            .padding(horizontal = 16.dp, vertical = 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WavySliderExpressive(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 0.dp),
            value = { seekFraction },
            onValueChange = { newFraction ->
                isUserSeeking = true
                seekFraction = newFraction
                onSeekPreview?.invoke((newFraction * totalDuration).roundToLong())
                val quantized = (newFraction.coerceIn(0f, 1f) * 20f).toInt()
                if (quantized != lastHapticStep[0]) {
                    lastHapticStep[0] = quantized
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
            onValueCommit = { finalFraction ->
                seekFraction = finalFraction
                onSeek((finalFraction * totalDuration).roundToLong())
                onSeekPreview?.invoke(null)
                targetSeekFraction = finalFraction
                lastSeekFinishedMark = TimeSource.Monotonic.markNow()
                isUserSeeking = false
            },
            strokeWidth = 5.dp,
            thumbRadius = 8.dp,
            activeTrackColor = primaryColor,
            inactiveTrackColor = primaryColor.copy(alpha = 0.2f),
            thumbColor = primaryColor,
            wavelength = 30.dp,
            isPlaying = isPlaying,
            semanticsLabel = stringResource(Res.string.cd_playback_position)
        )
    }
}
