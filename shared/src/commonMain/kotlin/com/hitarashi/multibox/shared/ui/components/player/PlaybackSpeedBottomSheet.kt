package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.shared.ui.components.PlaybackSpeedUtils
import com.hitarashi.multibox.shared.ui.components.rememberSyncedSliderState
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.action_done
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.ok
import multibox.shared.generated.resources.playback_speed_custom_action
import multibox.shared.generated.resources.playback_speed_custom_error
import multibox.shared.generated.resources.playback_speed_custom_field_label
import multibox.shared.generated.resources.playback_speed_custom_supporting
import multibox.shared.generated.resources.playback_speed_custom_title
import multibox.shared.generated.resources.playback_speed_decrease
import multibox.shared.generated.resources.playback_speed_description
import multibox.shared.generated.resources.playback_speed_increase
import multibox.shared.generated.resources.playback_speed_multiplier_suffix
import multibox.shared.generated.resources.playback_speed_presets
import multibox.shared.generated.resources.playback_speed_state_description
import multibox.shared.generated.resources.playback_speed_value
import multibox.shared.generated.resources.setcat_playback_speed
import org.jetbrains.compose.resources.stringResource

const val PLAYBACK_SPEED_SLIDER_TEST_TAG = "playback_speed_slider"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSpeedBottomSheet(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        },
        containerColor = colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PlaybackSpeedControls(
                speed = speed,
                onSpeedChange = onSpeedChange,
                titleStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold
                )
            )

            Button(
                onClick = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(Res.string.action_done))
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSpeedControls(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium
) {
    val colors = MaterialTheme.colorScheme
    var pending by remember { mutableStateOf<Float?>(null) }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    var showInputDialog by rememberSaveable { mutableStateOf(false) }
    val currentSpeed by rememberUpdatedState(speed)

    LaunchedEffect(speed) {
        val awaited = pending
        if (awaited != null && PlaybackSpeedUtils.matches(speed, awaited)) pending = null
    }

    val draft = dragValue ?: pending ?: PlaybackSpeedUtils.normalize(speed)

    fun latestSpeed(): Float = dragValue ?: pending ?: PlaybackSpeedUtils.normalize(currentSpeed)

    val commit: (Float) -> Unit = { value ->
        val normalized = PlaybackSpeedUtils.normalize(value)
        if (!PlaybackSpeedUtils.matches(normalized, pending ?: currentSpeed)) {
            pending = normalized
            onSpeedChange(normalized)
        }
    }

    val title = stringResource(Res.string.setcat_playback_speed)
    val valueText = stringResource(
        Res.string.playback_speed_value,
        PlaybackSpeedUtils.formatFixed(draft)
    )
    val customActionLabel = stringResource(Res.string.playback_speed_custom_action)
    val sliderStateDescription = stringResource(
        Res.string.playback_speed_state_description,
        PlaybackSpeedUtils.formatCompact(draft)
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = titleStyle.copy(hyphens = Hyphens.Auto),
                color = colors.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = { showInputDialog = true },
                modifier = Modifier.semantics {
                    onClick(label = customActionLabel) {
                        showInputDialog = true
                        true
                    }
                    liveRegion = LiveRegionMode.Polite
                }
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.Edit,
                    contentDescription = null,
                    size = 16.dp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = { commit(PlaybackSpeedUtils.stepBy(latestSpeed(), -1)) },
                enabled = PlaybackSpeedUtils.canStep(draft, -1)
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.Remove,
                    contentDescription = stringResource(Res.string.playback_speed_decrease)
                )
            }
            Slider(
                state = rememberSyncedSliderState(
                    value = draft,
                    steps = PlaybackSpeedUtils.SLIDER_STEPS,
                    valueRange = PlaybackSpeedUtils.MIN_SPEED..PlaybackSpeedUtils.MAX_SPEED
                ),
                onValueChange = { dragValue = PlaybackSpeedUtils.snapToFineStep(it) },
                onValueChangeFinished = {
                    dragValue?.let(commit)
                    dragValue = null
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        drawTick = { _, _ -> }
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag(PLAYBACK_SPEED_SLIDER_TEST_TAG)
                    .semantics {
                        contentDescription = title
                        stateDescription = sliderStateDescription
                    }
            )
            FilledTonalIconButton(
                onClick = { commit(PlaybackSpeedUtils.stepBy(latestSpeed(), 1)) },
                enabled = PlaybackSpeedUtils.canStep(draft, 1)
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.Add,
                    contentDescription = stringResource(Res.string.playback_speed_increase)
                )
            }
        }

        Text(
            text = stringResource(Res.string.playback_speed_presets),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlaybackSpeedUtils.PRESETS.forEach { preset ->
                FilterChip(
                    selected = PlaybackSpeedUtils.matches(draft, preset),
                    onClick = { commit(preset) },
                    label = {
                        Text(
                            stringResource(
                                Res.string.playback_speed_value,
                                PlaybackSpeedUtils.formatCompact(preset)
                            )
                        )
                    }
                )
            }
        }

        Text(
            text = stringResource(Res.string.playback_speed_description),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )
    }

    if (showInputDialog) {
        PlaybackSpeedInputDialog(
            initialSpeed = draft,
            onConfirm = { value ->
                showInputDialog = false
                commit(value)
            },
            onDismiss = { showInputDialog = false }
        )
    }
}

@Composable
fun PlaybackSpeedInputDialog(
    initialSpeed: Float,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var fieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val text = PlaybackSpeedUtils.formatFixed(initialSpeed)
        mutableStateOf(TextFieldValue(text = text, selection = TextRange(0, text.length)))
    }
    val parsed = PlaybackSpeedUtils.parse(fieldValue.text)
    val isError = fieldValue.text.isNotBlank() && parsed == null
    val minText = PlaybackSpeedUtils.formatCompact(PlaybackSpeedUtils.MIN_SPEED)
    val maxText = PlaybackSpeedUtils.formatCompact(PlaybackSpeedUtils.MAX_SPEED)

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.playback_speed_custom_title)) },
        text = {
            OutlinedTextField(
                value = fieldValue,
                onValueChange = { candidate ->
                    if (PlaybackSpeedUtils.isEditableInput(candidate.text)) fieldValue = candidate
                },
                label = { Text(stringResource(Res.string.playback_speed_custom_field_label)) },
                suffix = { Text(stringResource(Res.string.playback_speed_multiplier_suffix)) },
                supportingText = {
                    Text(
                        if (isError) {
                            stringResource(Res.string.playback_speed_custom_error, minText, maxText)
                        } else {
                            stringResource(Res.string.playback_speed_custom_supporting, minText, maxText)
                        }
                    )
                },
                isError = isError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { parsed?.let(onConfirm) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let(onConfirm) },
                enabled = parsed != null
            ) {
                Text(stringResource(Res.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.cancel))
            }
        }
    )
}
