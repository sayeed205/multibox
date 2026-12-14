package com.hitarashi.multibox.shared.ui.screens.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsViewModel
import com.hitarashi.multibox.shared.ui.components.FileExplorerContent
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.platform.rememberPlatformAppBridge
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.setcat_excluded_directories_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ExcludedDirectoriesScreen(
    onBack: () -> Unit,
    isMiniplayerVisible: Boolean = false,
    settingsViewModel: SettingsViewModel = koinViewModel()
) {
    val bridge = rememberPlatformAppBridge()
    val currentPath by settingsViewModel.currentPath.collectAsStateWithLifecycle()
    val directoryChildren by settingsViewModel.currentDirectoryChildren.collectAsStateWithLifecycle()
    val availableStorages by settingsViewModel.availableStorages.collectAsStateWithLifecycle()
    val selectedStorageIndex by settingsViewModel.selectedStorageIndex.collectAsStateWithLifecycle()
    val isLoadingDirectories by settingsViewModel.isLoadingDirectories.collectAsStateWithLifecycle()
    val isExplorerPriming by settingsViewModel.isExplorerPriming.collectAsStateWithLifecycle()
    val isExplorerReady by settingsViewModel.isExplorerReady.collectAsStateWithLifecycle()
    val isCurrentDirectoryResolved by settingsViewModel.isCurrentDirectoryResolved.collectAsStateWithLifecycle()
    val allAudioFolders by settingsViewModel.allAudioFolders.collectAsStateWithLifecycle()
    val isLoadingAllAudioFolders by settingsViewModel.isLoadingAllAudioFolders.collectAsStateWithLifecycle()
    val explorerRoot = settingsViewModel.explorerRoot()
    val isAtRoot = settingsViewModel.isAtRoot()

    LaunchedEffect(bridge) {
        settingsViewModel.openExplorer(bridge)
    }

    val currentOnBack by rememberUpdatedState(onBack)
    val leave: () -> Unit = {
        settingsViewModel.applyPendingDirectoryRuleChanges()
        currentOnBack()
    }

    PlatformBackHandler(enabled = !isAtRoot) {
        settingsViewModel.navigateUp(bridge)
    }

    FileExplorerContent(
        currentPath = currentPath,
        directoryChildren = directoryChildren,
        availableStorages = availableStorages,
        selectedStorageIndex = selectedStorageIndex,
        isLoading = isLoadingDirectories,
        isPriming = isExplorerPriming,
        isReady = isExplorerReady,
        isCurrentDirectoryResolved = isCurrentDirectoryResolved,
        isAtRoot = isAtRoot,
        rootDirectory = explorerRoot,
        onNavigateTo = { path -> settingsViewModel.loadDirectory(path, bridge) },
        onNavigateUp = { settingsViewModel.navigateUp(bridge) },
        onNavigateHome = { settingsViewModel.loadDirectory(explorerRoot, bridge) },
        onToggleAllowed = settingsViewModel::toggleDirectoryAllowed,
        onRefresh = { settingsViewModel.refreshExplorer(bridge) },
        onStorageSelected = { idx -> settingsViewModel.selectStorage(idx, bridge) },
        onDone = leave,
        onDismiss = leave,
        title = stringResource(Res.string.setcat_excluded_directories_title),
        navigationIcon = {
            FilledIconButton(
                modifier = Modifier.padding(start = 6.dp),
                onClick = leave,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.ArrowBack,
                    contentDescription = stringResource(Res.string.auth_cd_back)
                )
            }
        },
        extraBottomPadding = if (isMiniplayerVisible) MiniPlayerHeight else 0.dp,
        allFolders = allAudioFolders,
        isLoadingAllFolders = isLoadingAllAudioFolders,
        onRequestAllFolders = settingsViewModel::loadAllAudioFolders,
        modifier = Modifier.fillMaxSize()
    )
}
