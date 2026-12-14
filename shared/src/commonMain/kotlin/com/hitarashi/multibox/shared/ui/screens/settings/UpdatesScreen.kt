@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.settings

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import com.hitarashi.multibox.shared.presentation.viewmodel.*
import com.hitarashi.multibox.shared.ui.components.*
import com.hitarashi.multibox.shared.ui.components.player.MasterOutputGainSheet
import com.hitarashi.multibox.shared.ui.components.player.PlaybackSpeedControls
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.platform.rememberLanguageOptionsMap
import com.hitarashi.multibox.shared.ui.platform.rememberPlatformAppBridge
import com.hitarashi.multibox.shared.ui.screens.settings.search.LocalSettingsHighlightTarget
import com.hitarashi.multibox.shared.ui.screens.settings.search.ProvideSettingsHighlight
import com.hitarashi.multibox.shared.ui.screens.settings.search.settingHighlight
import com.hitarashi.multibox.shared.ui.theme.ExpTitleTypography
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.updates_action_allow_installs
import multibox.shared.generated.resources.updates_action_cancel
import multibox.shared.generated.resources.updates_action_check
import multibox.shared.generated.resources.updates_action_check_again
import multibox.shared.generated.resources.updates_action_dismiss
import multibox.shared.generated.resources.updates_action_install
import multibox.shared.generated.resources.updates_action_open_prompt
import multibox.shared.generated.resources.updates_action_release_notes
import multibox.shared.generated.resources.updates_action_switch
import multibox.shared.generated.resources.updates_auto_check_subtitle
import multibox.shared.generated.resources.updates_auto_check_title
import multibox.shared.generated.resources.updates_channel_alpha
import multibox.shared.generated.resources.updates_channel_alpha_description
import multibox.shared.generated.resources.updates_channel_alpha_source
import multibox.shared.generated.resources.updates_channel_stable
import multibox.shared.generated.resources.updates_channel_stable_description
import multibox.shared.generated.resources.updates_channel_stable_source
import multibox.shared.generated.resources.updates_channel_title
import multibox.shared.generated.resources.updates_error_check
import multibox.shared.generated.resources.updates_error_download
import multibox.shared.generated.resources.updates_error_install
import multibox.shared.generated.resources.updates_error_invalid_apk
import multibox.shared.generated.resources.updates_error_not_newer
import multibox.shared.generated.resources.updates_error_nothing_published
import multibox.shared.generated.resources.updates_installed_version
import multibox.shared.generated.resources.updates_status_available
import multibox.shared.generated.resources.updates_status_checking
import multibox.shared.generated.resources.updates_status_confirm
import multibox.shared.generated.resources.updates_status_downloading
import multibox.shared.generated.resources.updates_status_downloading_progress
import multibox.shared.generated.resources.updates_status_idle
import multibox.shared.generated.resources.updates_status_installing
import multibox.shared.generated.resources.updates_status_permission
import multibox.shared.generated.resources.updates_status_reinstall
import multibox.shared.generated.resources.updates_status_reinstall_signature
import multibox.shared.generated.resources.updates_status_up_to_date
import multibox.shared.generated.resources.updates_switch_action_backup
import multibox.shared.generated.resources.updates_switch_action_close
import multibox.shared.generated.resources.updates_switch_action_download
import multibox.shared.generated.resources.updates_switch_action_open_fdroid
import multibox.shared.generated.resources.updates_switch_action_uninstall
import multibox.shared.generated.resources.updates_switch_dialog_body
import multibox.shared.generated.resources.updates_switch_dialog_title
import multibox.shared.generated.resources.updates_switch_step_backup
import multibox.shared.generated.resources.updates_switch_step_download_alpha
import multibox.shared.generated.resources.updates_switch_step_download_stable
import multibox.shared.generated.resources.updates_switch_step_uninstall
import multibox.shared.generated.resources.updates_title


import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.update.AppRelease
import com.hitarashi.multibox.data.update.UpdateChannel
import com.hitarashi.multibox.data.update.UpdateError
import com.hitarashi.multibox.data.update.UpdateStatus

@Composable
fun UpdatesScreen(
    onBack: () -> Unit,
    onOpenBackup: () -> Unit,
    viewModel: UpdatesViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val bridge = rememberPlatformAppBridge()
    var switchRelease by rememberSaveable { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ExpressivePullToRefreshBox(
        isRefreshing = state.status == UpdateStatus.Checking,
        onRefresh = viewModel::checkNow,
        respectStatusBarInset = true,
        backdropColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxSize()
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = stringResource(Res.string.updates_title), fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        FilledTonalIconButton(
                            onClick = onBack,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        ) {
                            SymbolIcon(symbol = MaterialSymbols.ArrowBack, contentDescription = stringResource(Res.string.auth_cd_back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                )
            }
        ) { scaffoldPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = scaffoldPadding.calculateTopPadding() + 12.dp,
                    end = 16.dp,
                    bottom = MiniPlayerHeight + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "status") {
                    UpdateStatusCard(
                        state = state,
                        onCheck = viewModel::checkNow,
                        onInstall = viewModel::downloadAndInstall,
                        onCancel = viewModel::cancel,
                        onDismiss = viewModel::dismissError,
                        onAllowInstalls = { bridge.openInstallUnknownAppsSettings() },
                        onOpenPrompt = { payload -> bridge.launchPlatformPrompt(payload) },
                        onOpenUrl = { url -> bridge.openUrl(url) },
                        onShowSwitch = { switchRelease = it.versionName },
                    )
                }
                item(key = "settings") {
                    ExpressiveSettingsGroup {
                        ThemeSelectorItem(
                            label = stringResource(Res.string.updates_channel_title),
                            description = stringResource(
                                when (state.selectedChannel) {
                                    UpdateChannel.STABLE -> Res.string.updates_channel_stable_description
                                    UpdateChannel.ALPHA -> Res.string.updates_channel_alpha_description
                                }
                            ),
                            options = mapOf(
                                UpdateChannel.STABLE.storageKey to stringResource(Res.string.updates_channel_stable_source),
                                UpdateChannel.ALPHA.storageKey to stringResource(Res.string.updates_channel_alpha_source),
                            ),
                            optionDescriptions = mapOf(
                                UpdateChannel.STABLE.storageKey to stringResource(Res.string.updates_channel_stable_description),
                                UpdateChannel.ALPHA.storageKey to stringResource(Res.string.updates_channel_alpha_description),
                            ),
                            selectedKey = state.selectedChannel.storageKey,
                            onSelectionChanged = { key ->
                                UpdateChannel.fromStorageKey(key)?.let(viewModel::setChannel)
                            },
                            leadingIcon = {
                                SymbolIcon(symbol = MaterialSymbols.NewReleases, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            }
                        )
                        Spacer(Modifier.height(4.dp))
                        SwitchSettingItem(
                            title = stringResource(Res.string.updates_auto_check_title),
                            subtitle = stringResource(Res.string.updates_auto_check_subtitle),
                            checked = state.autoCheckEnabled,
                            onCheckedChange = viewModel::setAutoCheck,
                            leadingIcon = {
                                SymbolIcon(symbol = MaterialSymbols.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            }
                        )
                    }
                }
            }
        }
    }

    val pendingSwitch = (state.status as? UpdateStatus.Available)?.release
        ?.takeIf { switchRelease != null && it.versionName == switchRelease }
    if (pendingSwitch != null) {
        ChannelSwitchDialog(
            release = pendingSwitch,
            onBackup = {
                switchRelease = null
                onOpenBackup()
            },
            onDownload = {
                bridge.openUrl(
                    if (pendingSwitch.channel == UpdateChannel.STABLE) pendingSwitch.pageUrl else pendingSwitch.apkUrl
                )
            },
            onUninstall = {
                bridge.openAppUninstall()
            },
            onDismiss = { switchRelease = null }
        )
    }
}

@Composable
private fun UpdateStatusCard(
    state: UpdatesUiState,
    onCheck: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onAllowInstalls: () -> Unit,
    onOpenPrompt: (Any?) -> Unit,
    onOpenUrl: (String) -> Unit,
    onShowSwitch: (AppRelease) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SymbolIcon(symbol = MaterialSymbols.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(Res.string.updates_installed_version, state.installedVersion),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(channelSource(state.installedChannel)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = statusMessage(state),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            when (val status = state.status) {
                UpdateStatus.Idle -> PrimaryAction(stringResource(Res.string.updates_action_check), onCheck)
                UpdateStatus.Checking -> LoadingIndicator(modifier = Modifier.size(28.dp))
                is UpdateStatus.UpToDate -> SecondaryAction(stringResource(Res.string.updates_action_check_again), onCheck)
                is UpdateStatus.Available -> {
                    if (status.requiresReinstall) {
                        PrimaryAction(stringResource(Res.string.updates_action_switch)) { onShowSwitch(status.release) }
                    } else {
                        PrimaryAction(stringResource(Res.string.updates_action_install), onInstall)
                    }
                    SecondaryAction(stringResource(Res.string.updates_action_release_notes)) {
                        onOpenUrl(status.release.pageUrl)
                    }
                }
                is UpdateStatus.Downloading -> {
                    val downloadProgress = status.progress
                    if (downloadProgress != null) {
                        LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    SecondaryAction(stringResource(Res.string.updates_action_cancel), onCancel)
                }
                is UpdateStatus.AwaitingInstallPermission -> {
                    PrimaryAction(stringResource(Res.string.updates_action_allow_installs), onAllowInstalls)
                    SecondaryAction(stringResource(Res.string.updates_action_cancel), onCancel)
                }
                // The committed session is decided in the system prompt (its Cancel aborts it).
                is UpdateStatus.AwaitingConfirmation ->
                    PrimaryAction(stringResource(Res.string.updates_action_open_prompt)) {
                        onOpenPrompt(status.confirmPayload)
                    }
                is UpdateStatus.Installing -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                is UpdateStatus.Failed -> {
                    PrimaryAction(stringResource(Res.string.updates_action_check_again), onCheck)
                    SecondaryAction(stringResource(Res.string.updates_action_dismiss), onDismiss)
                }
            }
        }
    }
}

@Composable
private fun PrimaryAction(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

@Composable
private fun SecondaryAction(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

@Composable
private fun statusMessage(state: UpdatesUiState): String = when (val status = state.status) {
    UpdateStatus.Idle -> stringResource(Res.string.updates_status_idle)
    UpdateStatus.Checking -> stringResource(Res.string.updates_status_checking)
    is UpdateStatus.UpToDate -> stringResource(
        Res.string.updates_status_up_to_date,
        stringResource(channelLabel(status.channel))
    )
    is UpdateStatus.Available -> when {
        !status.requiresReinstall -> stringResource(Res.string.updates_status_available, status.release.versionName)
        status.release.channel != state.installedChannel -> stringResource(
            Res.string.updates_status_reinstall,
            status.release.versionName,
            stringResource(channelLabel(status.release.channel))
        )
        else -> stringResource(Res.string.updates_status_reinstall_signature, status.release.versionName)
    }
    is UpdateStatus.Downloading -> status.progress
        ?.let { stringResource(Res.string.updates_status_downloading_progress, status.release.versionName, (it * 100).toInt()) }
        ?: stringResource(Res.string.updates_status_downloading, status.release.versionName)
    is UpdateStatus.AwaitingInstallPermission -> stringResource(Res.string.updates_status_permission, status.release.versionName)
    is UpdateStatus.AwaitingConfirmation -> stringResource(Res.string.updates_status_confirm, status.release.versionName)
    is UpdateStatus.Installing -> stringResource(Res.string.updates_status_installing, status.release.versionName)
    is UpdateStatus.Failed -> stringResource(
        when (status.error) {
            UpdateError.CHECK_FAILED -> Res.string.updates_error_check
            UpdateError.NOTHING_PUBLISHED -> Res.string.updates_error_nothing_published
            UpdateError.DOWNLOAD_FAILED -> Res.string.updates_error_download
            UpdateError.INVALID_APK -> Res.string.updates_error_invalid_apk
            UpdateError.NOT_NEWER -> Res.string.updates_error_not_newer
            UpdateError.INSTALL_FAILED -> Res.string.updates_error_install
        }
    )
}

@Composable
private fun ChannelSwitchDialog(
    release: AppRelease,
    onBackup: () -> Unit,
    onDownload: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.updates_switch_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.updates_switch_dialog_body))
                Text(stringResource(Res.string.updates_switch_step_backup))
                FilledTonalButton(onClick = onBackup, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.updates_switch_action_backup))
                }
                if (release.channel == UpdateChannel.STABLE) {
                    Text(stringResource(Res.string.updates_switch_step_download_stable))
                    FilledTonalButton(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(Res.string.updates_switch_action_open_fdroid))
                    }
                } else {
                    Text(stringResource(Res.string.updates_switch_step_download_alpha, release.versionName))
                    FilledTonalButton(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(Res.string.updates_switch_action_download))
                    }
                }
                Text(stringResource(Res.string.updates_switch_step_uninstall))
                OutlinedButton(onClick = onUninstall, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.updates_switch_action_uninstall), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.updates_switch_action_close)) }
        }
    )
}

private fun channelLabel(channel: UpdateChannel): StringResource = when (channel) {
    UpdateChannel.STABLE -> Res.string.updates_channel_stable
    UpdateChannel.ALPHA -> Res.string.updates_channel_alpha
}

private fun channelSource(channel: UpdateChannel): StringResource = when (channel) {
    UpdateChannel.STABLE -> Res.string.updates_channel_stable_source
    UpdateChannel.ALPHA -> Res.string.updates_channel_alpha_source
}

