package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimeScroll
import androidx.compose.material3.VibrantTimePickerDialog
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.shared.ui.components.rememberSyncedSliderState
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.cd_switch_on
import multibox.shared.generated.resources.ok
import multibox.shared.generated.resources.sleep_timer_n_minutes_format
import multibox.shared.generated.resources.sleep_timer_play_count_times
import multibox.shared.generated.resources.sleep_timer_ui_cancel_timer
import multibox.shared.generated.resources.sleep_timer_ui_custom_time
import multibox.shared.generated.resources.sleep_timer_ui_end_of_current_track
import multibox.shared.generated.resources.sleep_timer_ui_play_count_label
import multibox.shared.generated.resources.sleep_timer_ui_play_count_one_time
import multibox.shared.generated.resources.sleep_timer_ui_set_custom_duration
import multibox.shared.generated.resources.sleep_timer_ui_slider_label_timer
import multibox.shared.generated.resources.sleep_timer_ui_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

val predefinedTimes = listOf(0, 5, 10, 15, 20, 30, 45, 60)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TimerOptionsBottomSheet(
    onPlayCounter: (count: Int) -> Unit,
    activeTimerValueDisplay: String?,
    activeTimerDurationMinutes: Int?,
    playCount: Float,
    isEndOfTrackTimerActive: Boolean,
    onDismiss: () -> Unit,
    onCancelCountedPlay: () -> Unit,
    onSetPredefinedTimer: (minutes: Int) -> Unit,
    onSetEndOfTrackTimer: (enable: Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenCustomTimePicker: () -> Unit,
    onCancelTimer: () -> Unit
) {
    var showCustomTimePicker by rememberSaveable { mutableStateOf(false) }
    val hapticFeedback = LocalHapticFeedback.current
    var timerSliderPosition by remember { mutableFloatStateOf(0f) }
    var prevTimerIndex by rememberSaveable { mutableIntStateOf(0) }
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

    val isSwitchEnabled = isEndOfTrackTimerActive

    var counterSliderPosition by remember { mutableFloatStateOf(1f) }
    var prevCounterValue by rememberSaveable { mutableIntStateOf(1) }
    var isTimerMode by remember { mutableStateOf(true) }

    val boxBackgroundColor by animateColorAsState(
        targetValue = if (isSwitchEnabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "boxBackgroundColorAnimation"
    )

    val boxCornerRadius by animateDpAsState(
        targetValue = if (isSwitchEnabled) 18.dp else 50.dp,
        label = "boxCornerRadiusAnimation"
    )

    LaunchedEffect(activeTimerDurationMinutes, activeTimerValueDisplay, playCount) {
        timerSliderPosition = when {
            activeTimerDurationMinutes != null -> {
                val index = predefinedTimes.indexOf(activeTimerDurationMinutes)
                if (index != -1) index.toFloat() else 0f
            }
            activeTimerValueDisplay == null -> 0f
            else -> 0f
        }
        prevTimerIndex = timerSliderPosition.roundToInt().coerceIn(0, predefinedTimes.size - 1)
        counterSliderPosition = playCount
        prevCounterValue = playCount.roundToInt().coerceIn(1, 10)
        if (playCount > 1f) {
            isTimerMode = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.background(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = CircleShape
                )
            ) {
                Text(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    text = stringResource(Res.string.sleep_timer_ui_title),
                    fontFamily = RoundedSans,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(24.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                val currentIndex = timerSliderPosition.roundToInt().coerceIn(0, predefinedTimes.size - 1)
                val currentMinutes = predefinedTimes[currentIndex]
                val timerDisplayText = if (currentMinutes == 0) {
                    stringResource(Res.string.sleep_timer_ui_slider_label_timer)
                } else {
                    stringResource(Res.string.sleep_timer_n_minutes_format, currentMinutes)
                }
                Text(
                    text = timerDisplayText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(18.dp)
                        )
                ) {
                    Slider(
                        state = rememberSyncedSliderState(
                            value = timerSliderPosition,
                            steps = predefinedTimes.size - 2,
                            valueRange = 0f..(predefinedTimes.size - 1).toFloat()
                        ),
                        onValueChange = { newValue ->
                            timerSliderPosition = newValue
                            isTimerMode = true
                            val roundedIndex = newValue.roundToInt().coerceIn(0, predefinedTimes.size - 1)
                            if (roundedIndex != prevTimerIndex) {
                                prevTimerIndex = roundedIndex
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        enabled = isTimerMode || counterSliderPosition == 1f,
                        onValueChangeFinished = {
                            val selectedIndexOnFinish = timerSliderPosition.roundToInt()
                                .coerceIn(0, predefinedTimes.size - 1)
                            val selectedMinutesOnFinish = predefinedTimes[selectedIndexOnFinish]
                            if (selectedMinutesOnFinish == 0) {
                                if (activeTimerDurationMinutes != null) {
                                    onCancelTimer()
                                }
                            } else {
                                onSetPredefinedTimer(selectedMinutesOnFinish)
                            }
                        },
                        track = { sliderState ->
                            SliderDefaults.Track(
                                sliderState = sliderState,
                                modifier = Modifier.heightIn(min = 32.dp)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                val currentPlayCount = counterSliderPosition.toInt()
                val timesPart = if (currentPlayCount == 1) {
                    stringResource(Res.string.sleep_timer_ui_play_count_one_time)
                } else {
                    pluralStringResource(
                        Res.plurals.sleep_timer_play_count_times,
                        currentPlayCount,
                        currentPlayCount
                    )
                }
                val counterDisplayText = stringResource(Res.string.sleep_timer_ui_play_count_label, timesPart)
                Text(
                    text = counterDisplayText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(18.dp)
                        )
                ) {
                    Slider(
                        state = rememberSyncedSliderState(
                            value = counterSliderPosition,
                            steps = 8,
                            valueRange = 1f..10f
                        ),
                        onValueChange = { newValue ->
                            counterSliderPosition = newValue
                            isTimerMode = false
                            val roundedValue = newValue.roundToInt().coerceIn(1, 10)
                            if (roundedValue != prevCounterValue) {
                                prevCounterValue = roundedValue
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        enabled = !isTimerMode || timerSliderPosition == 0f,
                        onValueChangeFinished = {
                            onCancelTimer()
                            onSetEndOfTrackTimer(false)
                            onPlayCounter(counterSliderPosition.toInt())
                        },
                        track = { sliderState ->
                            SliderDefaults.Track(
                                sliderState = sliderState,
                                modifier = Modifier.heightIn(min = 32.dp)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        AbsoluteSmoothCornerShape(
                            cornerRadiusBL = boxCornerRadius,
                            smoothnessAsPercentBR = 60,
                            cornerRadiusTR = boxCornerRadius,
                            smoothnessAsPercentTL = 60,
                            cornerRadiusTL = boxCornerRadius,
                            smoothnessAsPercentBL = 60,
                            cornerRadiusBR = boxCornerRadius,
                            smoothnessAsPercentTR = 60
                        )
                    )
                    .background(color = boxBackgroundColor)
                    .clickable(
                        enabled = isTimerMode || counterSliderPosition == 1f,
                        onClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSetEndOfTrackTimer(!isSwitchEnabled)
                        }
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(Res.string.sleep_timer_ui_end_of_current_track),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        color = if (isSwitchEnabled) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = isSwitchEnabled,
                        enabled = isTimerMode || counterSliderPosition == 1f,
                        onCheckedChange = { newValue ->
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSetEndOfTrackTimer(newValue)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.tertiary,
                            checkedTrackColor = MaterialTheme.colorScheme.tertiaryContainer,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        thumbContent = if (isSwitchEnabled) {
                            {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Check,
                                    contentDescription = stringResource(Res.string.cd_switch_on),
                                    tint = MaterialTheme.colorScheme.tertiaryContainer,
                                    size = SwitchDefaults.IconSize
                                )
                            }
                        } else {
                            null
                        }
                    )
                }
            }

            val buttonHeight = 68.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp, horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    enabled = counterSliderPosition == 1f,
                    onClick = { showCustomTimePicker = true },
                    shape = RoundedCornerShape(
                        topStart = 50.dp,
                        bottomStart = 50.dp,
                        topEnd = 8.dp,
                        bottomEnd = 8.dp
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(buttonHeight)
                ) {
                    Text(stringResource(Res.string.sleep_timer_ui_custom_time))
                }
                Button(
                    onClick = {
                        onCancelTimer()
                        onDismiss()
                        onCancelCountedPlay()
                    },
                    shape = RoundedCornerShape(
                        topStart = 8.dp,
                        bottomStart = 8.dp,
                        topEnd = 50.dp,
                        bottomEnd = 50.dp
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    enabled = activeTimerValueDisplay != null || counterSliderPosition != 1f,
                    modifier = Modifier
                        .weight(1f)
                        .height(buttonHeight)
                ) {
                    Text(stringResource(Res.string.sleep_timer_ui_cancel_timer))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showCustomTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = 0,
            initialMinute = 15,
            is24Hour = true
        )

        VibrantTimePickerDialog(
            onDismissRequest = { showCustomTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val totalMinutes = timePickerState.hour * 60 + timePickerState.minute
                        if (totalMinutes > 0) {
                            onSetPredefinedTimer(totalMinutes)
                        }
                        showCustomTimePicker = false
                        onDismiss()
                    }
                ) {
                    Text(stringResource(Res.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomTimePicker = false }) {
                    Text(
                        text = stringResource(Res.string.cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        ) {
            Text(
                text = stringResource(Res.string.sleep_timer_ui_set_custom_duration),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(bottom = 20.dp)
            )
            TimeScroll(state = timePickerState, shapes = TimePickerDefaults.shapes())
        }
    }
}
