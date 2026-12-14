@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.data.model.LibraryTabId
import com.hitarashi.multibox.data.model.toLibraryTabIdOrNull
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.util.symbol
import com.hitarashi.multibox.shared.ui.util.titleRes
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.action_done
import multibox.shared.generated.resources.action_reset
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.cd_drag_handle
import multibox.shared.generated.resources.cd_reset
import multibox.shared.generated.resources.reorder_tabs_hidden_title
import multibox.shared.generated.resources.reorder_tabs_hide_action
import multibox.shared.generated.resources.reorder_tabs_reordering
import multibox.shared.generated.resources.reorder_tabs_reset_dialog_body
import multibox.shared.generated.resources.reorder_tabs_reset_dialog_title
import multibox.shared.generated.resources.reorder_tabs_sheet_title
import multibox.shared.generated.resources.reorder_tabs_show_action
import multibox.shared.generated.resources.reorder_tabs_visible_title
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

internal fun hiddenLibraryTabs(visibleTabs: List<String>): List<LibraryTabId> =
    LibraryTabId.entries.filter { it != LibraryTabId.FOLDERS && it.storageKey !in visibleTabs }

internal fun moveTabByKey(tabs: List<String>, fromKey: Any?, toKey: Any?): List<String>? {
    val fromIndex = tabs.indexOf(fromKey as? String ?: return null)
    val toIndex = tabs.indexOf(toKey as? String ?: return null)
    if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return null
    return tabs.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}

@Composable
fun ReorderTabsSheet(
    tabs: ImmutableList<String>,
    onReorder: (List<String>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var showResetDialog by remember { mutableStateOf(false) }
    var localTabs by remember { mutableStateOf(tabs) }

    LaunchedEffect(tabs) {
        localTabs = tabs
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(Res.string.reorder_tabs_reset_dialog_title)) },
            text = { Text(stringResource(Res.string.reorder_tabs_reset_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReset()
                        localTabs = tabs
                        showResetDialog = false
                    }
                ) {
                    Text(stringResource(Res.string.action_reset), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false }
                ) {
                    Text(stringResource(Res.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }

    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current

    val reorderableState = rememberReorderableLazyListState(
        onMove = { from, to ->
            val moved = moveTabByKey(localTabs, from.key, to.key)
                ?: return@rememberReorderableLazyListState
            localTabs = moved.toImmutableList()
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        },
        lazyListState = listState
    )
    var isLoading by remember { mutableStateOf(false) }

    val hiddenTabs = remember(localTabs) { hiddenLibraryTabs(localTabs) }

    ModalBottomSheet(
        onDismissRequest = { onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Scaffold(
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 26.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        stringResource(Res.string.reorder_tabs_sheet_title),
                        style = MaterialTheme.typography.displaySmall,
                        fontFamily = RoundedSans
                    )
                }
            },
            floatingActionButton = {
                ReorderTabsFloatingToolBar(
                    onReset = { showResetDialog = true },
                    onClick = {
                        scope.launch {
                            isLoading = true
                            delay(350)
                            onReorder(localTabs)
                            isLoading = false
                            onDismiss()
                        }
                    }
                )
            },
            floatingActionButtonPosition = FabPosition.Center,
            containerColor = MaterialTheme.colorScheme.surface
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                if (isLoading) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ContainedLoadingIndicator()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(Res.string.reorder_tabs_reordering))
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        contentPadding = PaddingValues(bottom = 120.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "visible_header") {
                            TabsEditorSectionHeader(
                                title = stringResource(Res.string.reorder_tabs_visible_title),
                                count = localTabs.size
                            )
                        }

                        items(localTabs, key = { it }) { tab ->
                            ReorderableItem(reorderableState, key = tab) { isDragging ->
                                VisibleTabRow(
                                    tabId = tab.toLibraryTabIdOrNull(),
                                    fallbackLabel = tab,
                                    isDragging = isDragging,
                                    canHide = localTabs.size > 1,
                                    dragHandle = {
                                        FilledIconButton(
                                            onClick = {},
                                            modifier = Modifier
                                                .draggableHandle(
                                                    onDragStarted = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    onDragStopped = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                )
                                                .size(44.dp),
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        ) {
                                            SymbolIcon(
                                                symbol = MaterialSymbols.DragIndicator,
                                                contentDescription = stringResource(Res.string.cd_drag_handle)
                                            )
                                        }
                                    },
                                    onHide = {
                                        if (localTabs.size > 1) {
                                            localTabs = (localTabs - tab).toImmutableList()
                                        }
                                    }
                                )
                            }
                        }

                        if (hiddenTabs.isNotEmpty()) {
                            item(key = "hidden_header") {
                                TabsEditorSectionHeader(
                                    title = stringResource(Res.string.reorder_tabs_hidden_title),
                                    count = hiddenTabs.size
                                )
                            }
                            items(hiddenTabs, key = { "hidden_${it.storageKey}" }) { tabId ->
                                HiddenTabRow(
                                    tabId = tabId,
                                    onShow = {
                                        localTabs = (localTabs + tabId.storageKey).toImmutableList()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabsEditorSectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun VisibleTabRow(
    tabId: LibraryTabId?,
    fallbackLabel: String,
    isDragging: Boolean,
    canHide: Boolean,
    dragHandle: @Composable () -> Unit,
    onHide: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDragging) 0.88f else 1f),
        shadowElevation = if (isDragging) 8.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            dragHandle()
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                if (tabId != null) {
                    SymbolIcon(
                        symbol = tabId.symbol(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            Text(
                text = tabId?.let { stringResource(it.titleRes) } ?: fallbackLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            FilledIconButton(
                onClick = onHide,
                enabled = canHide,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                )
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.Remove,
                    contentDescription = stringResource(Res.string.reorder_tabs_hide_action)
                )
            }
        }
    }
}

@Composable
private fun HiddenTabRow(
    tabId: LibraryTabId,
    onShow: () -> Unit
) {
    Surface(
        onClick = onShow,
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = tabId.symbol(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = stringResource(tabId.titleRes),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            FilledIconButton(
                onClick = onShow,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.Add,
                    contentDescription = stringResource(Res.string.reorder_tabs_show_action)
                )
            }
        }
    }
}

@Composable
private fun ReorderTabsFloatingToolBar(
    onReset: () -> Unit,
    onClick: () -> Unit
) {
    val backgroundShape = AbsoluteSmoothCornerShape(
        cornerRadiusTR = 22.dp,
        smoothnessAsPercentTL = 60,
        cornerRadiusTL = 22.dp,
        smoothnessAsPercentTR = 60,
        cornerRadiusBR = 22.dp,
        smoothnessAsPercentBL = 60,
        cornerRadiusBL = 22.dp,
        smoothnessAsPercentBR = 60
    )
    Box(
        modifier = Modifier
            .padding(8.dp)
            .background(
                shape = backgroundShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            )
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                modifier = Modifier.align(Alignment.CenterVertically),
                onClick = onReset
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.RestartAlt,
                    contentDescription = stringResource(Res.string.cd_reset),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            MediumExtendedFloatingActionButton(
                modifier = Modifier.align(Alignment.CenterVertically),
                shape = CircleShape,
                onClick = onClick,
                icon = {
                    SymbolIcon(
                        symbol = MaterialSymbols.Check,
                        contentDescription = stringResource(Res.string.action_done)
                    )
                },
                text = { Text(stringResource(Res.string.action_done)) }
            )
        }
    }
}
