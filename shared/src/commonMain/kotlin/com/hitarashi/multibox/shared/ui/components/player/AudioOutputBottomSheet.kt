package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputDevice
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputKind
import com.hitarashi.multibox.shared.presentation.viewmodel.AudioOutputViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.player_audio_output_more_devices
import multibox.shared.generated.resources.player_audio_output_more_devices_subtitle
import multibox.shared.generated.resources.player_audio_output_title
import multibox.shared.generated.resources.presentation_batch_g_cd_selected
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioOutputBottomSheet(
    sheetState: SheetState,
    onDismiss: () -> Unit,
    viewModel: AudioOutputViewModel = koinViewModel()
) {
    val outputs by viewModel.outputs.collectAsStateWithLifecycle()

    DisposableEffect(viewModel) {
        viewModel.setPickerActive(true)
        onDispose { viewModel.setPickerActive(false) }
    }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(Res.string.player_audio_output_title),
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )

            AudioOutputList(
                outputs = outputs,
                onSelectOutput = viewModel::selectOutput
            )

            MoreDevicesRow(onClick = viewModel::openSystemOutputSwitcher)

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AudioOutputList(
    outputs: List<AudioOutputDevice>,
    onSelectOutput: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.clip(RoundedCornerShape(24.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        outputs.forEach { output ->
            val containerColor by animateColorAsState(
                targetValue = if (output.isActive) colors.secondaryContainer else colors.surfaceContainer,
                label = "audioOutputRowContainer"
            )
            val contentColor = if (output.isActive) colors.onSecondaryContainer else colors.onSurface
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(containerColor)
                    .selectable(
                        selected = output.isActive,
                        role = Role.RadioButton,
                        onClick = { onSelectOutput(output.id) }
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SymbolIcon(
                    symbol = output.kind.symbol(),
                    contentDescription = null,
                    tint = if (output.isActive) colors.onSecondaryContainer else colors.primary
                )
                Text(
                    text = output.name,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (output.isActive) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (output.isActive) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Check,
                        contentDescription = stringResource(Res.string.presentation_batch_g_cd_selected),
                        tint = contentColor,
                        size = 20.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreDevicesRow(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        shape = RoundedCornerShape(24.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(14.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(colors.tertiaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.Devices,
                    contentDescription = null,
                    tint = colors.onTertiaryContainer,
                    size = 20.dp
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.player_audio_output_more_devices),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = stringResource(Res.string.player_audio_output_more_devices_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SymbolIcon(
                symbol = MaterialSymbols.OpenInNew,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                size = 18.dp
            )
        }
    }
}

private fun AudioOutputKind.symbol(): MaterialSymbol = when (this) {
    AudioOutputKind.PhoneSpeaker -> MaterialSymbols.PhoneAndroid
    AudioOutputKind.Wired -> MaterialSymbols.Headphones
    AudioOutputKind.Usb -> MaterialSymbols.Usb
    AudioOutputKind.Bluetooth -> MaterialSymbols.Bluetooth
    AudioOutputKind.HearingAid -> MaterialSymbols.Hearing
    AudioOutputKind.Other -> MaterialSymbols.Speaker
}
