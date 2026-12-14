@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import com.hitarashi.multibox.shared.presentation.viewmodel.DirectoryEntry
import com.hitarashi.multibox.shared.presentation.viewmodel.StorageInfo
import com.hitarashi.multibox.shared.ui.components.ExpressiveScrollBar
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.screens.music.TabAnimation
import com.hitarashi.multibox.shared.ui.theme.LocalShowScrollbar
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.folder_state_excluded
import multibox.shared.generated.resources.folder_state_included
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_cd_close
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_cd_done
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_cd_go_root
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_cd_navigate_up
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_cd_refresh
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_done
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_empty_folders
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_hint
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_loading_all_subfolders
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_mode_all_subfolders
import multibox.shared.generated.resources.presentation_batch_g_file_explorer_mode_folders
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FileExplorerDialog(
    visible: Boolean,
    currentPath: String,
    directoryChildren: ImmutableList<DirectoryEntry>,
    availableStorages: ImmutableList<StorageInfo>,
    selectedStorageIndex: Int,
    isLoading: Boolean,
    isPriming: Boolean = false,
    isReady: Boolean = true,
    isCurrentDirectoryResolved: Boolean = true,
    isAtRoot: Boolean,
    rootDirectory: String,
    onNavigateTo: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateHome: () -> Unit,
    onToggleAllowed: (String) -> Unit,
    onRefresh: () -> Unit,
    onStorageSelected: (Int) -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible

    if (transitionState.currentState || transitionState.targetState) {
        Dialog(
            onDismissRequest = {
                if (!isAtRoot) {
                    onNavigateUp()
                } else {
                    onDismiss()
                }
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {
            AnimatedVisibility(
                visibleState = transitionState,
                enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(animationSpec = tween(200)),
                label = "file_explorer_dialog"
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    FileExplorerContent(
                        currentPath = currentPath,
                        directoryChildren = directoryChildren,
                        availableStorages = availableStorages,
                        selectedStorageIndex = selectedStorageIndex,
                        isLoading = isLoading,
                        isPriming = isPriming,
                        isReady = isReady,
                        isCurrentDirectoryResolved = isCurrentDirectoryResolved,
                        isAtRoot = isAtRoot,
                        rootDirectory = rootDirectory,
                        onNavigateTo = onNavigateTo,
                        onNavigateUp = onNavigateUp,
                        onNavigateHome = onNavigateHome,
                        onToggleAllowed = onToggleAllowed,
                        onRefresh = onRefresh,
                        onStorageSelected = onStorageSelected,
                        onDone = onDone,
                        onDismiss = onDismiss,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerContent(
    currentPath: String,
    directoryChildren: ImmutableList<DirectoryEntry>,
    availableStorages: ImmutableList<StorageInfo>,
    selectedStorageIndex: Int,
    isLoading: Boolean,
    isPriming: Boolean,
    isReady: Boolean,
    isCurrentDirectoryResolved: Boolean,
    isAtRoot: Boolean,
    rootDirectory: String,
    onNavigateTo: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateHome: () -> Unit,
    onToggleAllowed: (String) -> Unit,
    onRefresh: () -> Unit,
    onStorageSelected: (Int) -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
    title: String = "Excluded folders",
    leadingContent: @Composable (() -> Unit)? = null,
    /** Replaces the default close button — a hosting screen passes a back arrow here. */
    navigationIcon: @Composable (() -> Unit)? = null,
    /**
     * Extra room under the content. As a full-screen dialog nothing overlaps the bottom;
     * as a navigation destination the mini player floats over it.
     */
    extraBottomPadding: Dp = 0.dp,
    /**
     * Flat list of every audio folder for the "All subfolders" mode. Null hides the mode
     * switcher entirely (the setup wizard keeps the plain tree).
     */
    allFolders: ImmutableList<DirectoryEntry>? = null,
    isLoadingAllFolders: Boolean = false,
    /** Asks the host to (re)build [allFolders]; `true` forces a fresh MediaStore scan. */
    onRequestAllFolders: (forceRefresh: Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val allFoldersListState = rememberLazyListState()
    val supportsAllFolders = allFolders != null
    var showAllFolders by rememberSaveable { mutableStateOf(false) }
    val isShowingAllFolders = supportsAllFolders && showAllFolders
    val activeListState = if (isShowingAllFolders) allFoldersListState else listState
    // Follows the mini player showing/hiding, like the other floating actions in the app.
    val animatedExtraBottomPadding by animateDpAsState(
        targetValue = extraBottomPadding,
        animationSpec = tween(durationMillis = 250),
        label = "file_explorer_fab_bottom_padding"
    )

    LaunchedEffect(isShowingAllFolders) {
        if (isShowingAllFolders) onRequestAllFolders(false)
    }
    // The flat list is a view, not a place in the tree: Back returns to the tree first.
    PlatformBackHandler(enabled = isShowingAllFolders) {
        showAllFolders = false
    }
    val safeSelectedStorageIndex = remember(availableStorages, selectedStorageIndex) {
        if (availableStorages.isEmpty()) {
            0
        } else {
            selectedStorageIndex.coerceIn(0, availableStorages.lastIndex)
        }
    }
    val showLoadingState = remember(
        directoryChildren,
        isLoading,
        isPriming,
        isReady,
        isCurrentDirectoryResolved
    ) {
        directoryChildren.isEmpty() && (
            isLoading || isPriming || !isReady || !isCurrentDirectoryResolved
        )
    }
    val loadingMessage = remember(isPriming, isReady) {
        if (isPriming || !isReady) {
            "Preparing folders…"
        } else {
            "Loading folders…"
        }
    }
    val loadingHint = remember(isPriming, isReady) {
        if (isPriming || !isReady) {
            "This can take a moment while Multibox scans the available subfolders."
        } else {
            null
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = title,
                        fontFamily = RoundedSans,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 22.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                navigationIcon = {
                    if (navigationIcon != null) {
                        navigationIcon()
                    } else {
                        FilledIconButton(
                            modifier = Modifier.padding(start = 6.dp),
                            onClick = onDismiss,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            SymbolIcon(
                            symbol = MaterialSymbols.Close,
                                contentDescription = stringResource(Res.string.presentation_batch_g_file_explorer_cd_close)
                            )
                        }
                    }
                },
                actions = {
                    FilledIconButton(
                        modifier = Modifier.padding(end = 6.dp),
                        onClick = {
                            if (isShowingAllFolders) onRequestAllFolders(true) else onRefresh()
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Refresh,
                            contentDescription = stringResource(Res.string.presentation_batch_g_file_explorer_cd_refresh)
                        )
                    }
                }
            )
        },
        contentWindowInsets = WindowInsets.systemBars,
        floatingActionButton = {
            MediumExtendedFloatingActionButton(
                modifier = Modifier.padding(end = 12.dp, bottom = animatedExtraBottomPadding),
                onClick = onDone,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = CircleShape,
            ) {
                SymbolIcon(
                            symbol = MaterialSymbols.Done,
                    contentDescription = stringResource(Res.string.presentation_batch_g_file_explorer_cd_done),
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = stringResource(Res.string.presentation_batch_g_file_explorer_done))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(7.2.dp)
        ) {
            if (availableStorages.size > 1) {
                PrimaryTabRow(
                    modifier = Modifier
                        .fillMaxWidth(),
                    selectedTabIndex = safeSelectedStorageIndex,
                    containerColor = Color.Transparent,
                    indicator = {
                        TabRowDefaults.PrimaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(
                                selectedTabIndex = safeSelectedStorageIndex,
                                matchContentSize = true
                            ),
                            height = 3.dp,
                            color = Color.Transparent
                        )
                    },
                    divider = {}
                ) {
                    availableStorages.forEachIndexed { index, storage ->
                        TabAnimation(
                            index = index,
                            selectedIndex = safeSelectedStorageIndex,
                            onClick = { onStorageSelected(index) }
                        ) {
                            Text(
                                text = storage.displayName,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                fontFamily = RoundedSans
                            )
                        }
                    }
                }
            }

            Text(
                text = stringResource(Res.string.presentation_batch_g_file_explorer_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 10.dp)
                    .padding(horizontal = 18.dp)
            )

            if (supportsAllFolders) {
                FileExplorerModeSwitcher(
                    showAllFolders = isShowingAllFolders,
                    onShowAllFoldersChange = { showAllFolders = it },
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .padding(top = 4.dp)
                )
            }

            if (!isShowingAllFolders) {
                FileExplorerHeader(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    currentPath = currentPath,
                    rootDirectory = rootDirectory,
                    isAtRoot = isAtRoot,
                    onNavigateUp = onNavigateUp,
                    onNavigateHome = onNavigateHome,
                    onNavigateTo = onNavigateTo,
                    navigationEnabled = true
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 18.dp)
            ) {
                if (isShowingAllFolders) {
                    AllFoldersList(
                        folders = allFolders ?: persistentListOf(),
                        isLoading = isLoadingAllFolders,
                        listState = allFoldersListState,
                        extraBottomPadding = extraBottomPadding,
                        onToggleAllowed = onToggleAllowed
                    )
                } else AnimatedContent(
                    targetState = Triple(
                        currentPath,
                        directoryChildren,
                        listOf(isLoading, isPriming, isReady, isCurrentDirectoryResolved)
                    ),
                    label = "directory_content",
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(200))
                    }
                ) { (_, children, _) ->
                    when {
                        showLoadingState -> ExplorerLoadingState(
                            message = loadingMessage,
                            supportingText = loadingHint
                        )

                        children.isEmpty() -> ExplorerEmptyState(text = stringResource(Res.string.presentation_batch_g_file_explorer_empty_folders))

                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(
                                        RoundedCornerShape(
                                            topEnd = 20.dp,
                                            topStart = 20.dp
                                        )
                                    ),
                                contentPadding = PaddingValues(
                                    bottom = 24.dp + extraBottomPadding,
                                    end = animatedScrollbarInset(LocalShowScrollbar.current && (listState.canScrollForward || listState.canScrollBackward), 24.dp, 0.dp)
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                state = listState
                            ) {
                                items(children, key = { it.path }) { directoryEntry ->
                                    val displayCount = directoryEntry.totalAudioCount

                                    FileExplorerItem(
                                        file = directoryEntry.path,
                                        audioCount = displayCount,
                                        displayName = directoryEntry.displayName,
                                        isBlocked = directoryEntry.isBlocked,
                                        onNavigate = { onNavigateTo(directoryEntry.path) },
                                        onToggleAllowed = { onToggleAllowed(directoryEntry.canonicalPath) },
                                        navigationEnabled = true
                                    )
                                }
                                item { Spacer(modifier = Modifier.height(76.dp)) }
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(30.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            )
                        )
                )
                
                ExpressiveScrollBar(
                    listState = activeListState,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(
                            top = 6.dp, 
                            bottom = 88.dp
                        )
                )
            }
        }
    }
}

@Composable
private fun FileExplorerModeSwitcher(
    showAllFolders: Boolean,
    onShowAllFoldersChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf(
        stringResource(Res.string.presentation_batch_g_file_explorer_mode_folders),
        stringResource(Res.string.presentation_batch_g_file_explorer_mode_all_subfolders)
    )
    val selectedIndex = if (showAllFolders) 1 else 0
    // Connected Material 3 Expressive button group, so the two modes read as one control.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        ButtonGroup(
            overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
            modifier = Modifier.height(52.dp),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
            tabs.forEachIndexed { index, label ->
                customItem(
                    buttonGroupContent = {
                        val selected = selectedIndex == index
                        val interactionSource = remember(index) { MutableInteractionSource() }
                        ToggleButton(
                            checked = selected,
                            onCheckedChange = { onShowAllFoldersChange(index == 1) },
                            modifier = Modifier
                                .weight(if (selected) 1.15f else 1f)
                                .animateWidth(interactionSource)
                                .height(52.dp)
                                .semantics { role = Role.Tab },
                            shapes = if (index == 0) {
                                ButtonGroupDefaults.connectedLeadingButtonShapes()
                            } else {
                                ButtonGroupDefaults.connectedTrailingButtonShapes()
                            },
                            colors = ToggleButtonDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                checkedContainerColor = MaterialTheme.colorScheme.primary,
                                checkedContentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            elevation = null,
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            interactionSource = interactionSource
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = RoundedSans,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    menuContent = { menuState ->
                        SelectableDropdownMenuItem(
                            selected = selectedIndex == index,
                            onClick = {
                                onShowAllFoldersChange(index == 1)
                                menuState.dismiss()
                            },
                            text = { Text(label) },
                            shapes = MenuDefaults.itemShape(index = index, count = tabs.size),
                            selectedLeadingIcon = {
                                SymbolIcon(
                            symbol = MaterialSymbols.Check, contentDescription = null)
                            }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun AllFoldersList(
    folders: ImmutableList<DirectoryEntry>,
    isLoading: Boolean,
    listState: LazyListState,
    extraBottomPadding: Dp,
    onToggleAllowed: (String) -> Unit
) {
    when {
        folders.isEmpty() && isLoading -> ExplorerLoadingState(
            message = stringResource(Res.string.presentation_batch_g_file_explorer_loading_all_subfolders)
        )

        folders.isEmpty() -> ExplorerEmptyState(
            text = stringResource(Res.string.presentation_batch_g_file_explorer_empty_folders)
        )

        else -> LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(topEnd = 20.dp, topStart = 20.dp)),
            contentPadding = PaddingValues(
                bottom = 24.dp + extraBottomPadding,
                end = animatedScrollbarInset(LocalShowScrollbar.current && (listState.canScrollForward || listState.canScrollBackward), 24.dp, 0.dp)
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            state = listState
        ) {
            items(folders, key = { it.canonicalPath }) { directoryEntry ->
                FileExplorerItem(
                    file = directoryEntry.path,
                    audioCount = directoryEntry.directAudioCount,
                    displayName = directoryEntry.displayName,
                    isBlocked = directoryEntry.isBlocked,
                    onNavigate = {},
                    onToggleAllowed = { onToggleAllowed(directoryEntry.canonicalPath) },
                    navigationEnabled = false
                )
            }
            item { Spacer(modifier = Modifier.height(76.dp)) }
        }
    }
}

@Composable
private fun ExplorerEmptyState(
    text: String,
    iconColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SymbolIcon(
                            symbol = MaterialSymbols.FolderOff,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ExplorerLoadingState(
    message: String,
    supportingText: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ContainedLoadingIndicator()
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (supportingText != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FileExplorerItem(
    file: String,
    audioCount: Int,
    displayName: String?,
    isBlocked: Boolean,
    onNavigate: () -> Unit,
    onToggleAllowed: () -> Unit,
    navigationEnabled: Boolean
) {
    val shape = RoundedCornerShape(18.dp)

    val isAllowed = !isBlocked

    val containerColor = if (isBlocked) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val contentColor = if (isBlocked) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    val badgeColor = if (isBlocked) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.secondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            // Without tree navigation (the flat "All subfolders" list) the whole card toggles.
            .clickable { if (navigationEnabled) onNavigate() else onToggleAllowed() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(shape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            SymbolIcon(
                            symbol = MaterialSymbols.Folder,
                contentDescription = null,
                tint = contentColor
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName ?: fileNameOf(file).ifEmpty { file },
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = file,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis
            )
            Spacer(
                modifier = Modifier
                    .height(6.dp)
                    .fillMaxWidth()
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = when {
                        audioCount < 0 -> "Scanning..."
                        audioCount == 1 -> "1 song"
                        audioCount > 99 -> "99+ songs"
                        else -> "$audioCount songs"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (navigationEnabled) {
            SymbolIcon(
                            symbol = MaterialSymbols.ChevronRight,
                contentDescription = null,
                tint = contentColor
            )
        } else {
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(if (isBlocked) Res.string.folder_state_excluded else Res.string.folder_state_included),
                style = MaterialTheme.typography.labelMedium,
                color = if (isBlocked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
            RadioButton(
                selected = isBlocked,
                onClick = onToggleAllowed,
                colors = RadioButtonDefaults.colors(
                    selectedColor = MaterialTheme.colorScheme.onErrorContainer,
                    unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileExplorerHeader(
    modifier: Modifier,
    currentPath: String,
    rootDirectory: String,
    isAtRoot: Boolean,
    onNavigateUp: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateTo: (String) -> Unit,
    navigationEnabled: Boolean
) {
    val listState = rememberLazyListState()

    val breadcrumbs by remember(currentPath, rootDirectory) {
        mutableStateOf(buildList {
            var cursor: String? = currentPath
            val rootPath = rootDirectory
            while (cursor != null) {
                add(cursor)
                if (cursor == rootPath) break
                cursor = parentDirPathOrNull(cursor)
            }
            reverse()
        })
    }

    val rootLabel = remember(rootDirectory) {
        when (fileNameOf(rootDirectory)) {
            "0", "" -> "Internal storage"
            else -> fileNameOf(rootDirectory)
        }
    }

    val showStartFade by remember { derivedStateOf { listState.canScrollBackward } }
    val showEndFade by remember { derivedStateOf { listState.canScrollForward } }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isAtRoot && navigationEnabled) {
                IconButton(
                    onClick = onNavigateUp,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    )
                ) {
                    SymbolIcon(
                            symbol = MaterialSymbols.ArrowBack,
                        contentDescription = stringResource(Res.string.presentation_batch_g_file_explorer_cd_navigate_up),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (!isAtRoot) {
                LaunchedEffect(breadcrumbs.size) {
                    if (breadcrumbs.isNotEmpty()) {
                        listState.animateScrollToItem(breadcrumbs.lastIndex)
                    }
                }

                LazyRow(
                    state = listState,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val gradientWidth = 24.dp.toPx()

                            if (showStartFade) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Black),
                                        endX = gradientWidth
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }

                            if (showEndFade) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Black, Color.Transparent),
                                        startX = size.width - gradientWidth
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                ) {
                    item { Spacer(modifier = Modifier.width(4.dp)) }

                    items(breadcrumbs.size, key = { breadcrumbs[it] }) { index ->
                        val file = breadcrumbs[index]
                        val isRoot = file == rootDirectory
                        val isLast = index == breadcrumbs.lastIndex
                        val label = if (isRoot) rootLabel else fileNameOf(file).ifEmpty { file }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = !isLast && navigationEnabled) {
                                        if (isRoot) onNavigateHome() else onNavigateTo(file)
                                    }
                                    .background(
                                        color = if (isLast) {
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        shape = CircleShape
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                if (isRoot) {
                                    SymbolIcon(
                            symbol = MaterialSymbols.Home,
                                        contentDescription = stringResource(Res.string.presentation_batch_g_file_explorer_cd_go_root),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .size(16.dp)
                                    )
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isLast) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!isLast) {
                                SymbolIcon(
                            symbol = MaterialSymbols.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 6.dp, end = 2.dp)
                                )
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.width(12.dp)) }
                }
            }
        }
    }
}


private fun fileNameOf(path: String): String =
    path.trimEnd('/').substringAfterLast('/')

private fun parentDirPathOrNull(path: String): String? {
    val clean = path.trimEnd('/')
    val idx = clean.lastIndexOf('/')
    return if (idx > 0) clean.substring(0, idx) else null
}
