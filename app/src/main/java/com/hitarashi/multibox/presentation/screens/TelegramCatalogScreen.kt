@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.hitarashi.multibox.presentation.components.rememberModalSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.applemusic.TelegramVariantKey
import com.hitarashi.multibox.presentation.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.presentation.viewmodel.CatalogCodecFilter
import com.hitarashi.multibox.presentation.viewmodel.TelegramCatalogViewModel
import com.hitarashi.multibox.ui.theme.RoundedSans
import com.hitarashi.multibox.utils.tactilePressScale
import java.io.File
import java.util.Locale

@Composable
fun TelegramCatalogScreen(
    onBackClick: () -> Unit,
    viewModel: TelegramCatalogViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showChannelPicker by remember { mutableStateOf(false) }
    var inspectTrackId by remember { mutableStateOf<String?>(null) }
    val inspectedTrack = remember(uiState.tracks, inspectTrackId) {
        inspectTrackId?.let { id -> uiState.tracks.firstOrNull { it.appleTrackId == id } }
    }

    ExpressivePullToRefreshBox(
        isRefreshing = uiState.isSyncingCatalog,
        onRefresh = viewModel::resyncSelectedChat,
        respectStatusBarInset = true,
        backdropColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .statusBarsPadding()
        ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            title = {
                Column {
                    Text(
                        text = "Telegram Music",
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = uiState.botHandle?.let { "Synced via $it" }
                            ?: "Private channel library",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                if (uiState.selectedChatId != null && !uiState.isSyncingCatalog) {
                    IconButton(onClick = viewModel::resyncSelectedChat) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan channel")
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                CatalogControlCard(
                    botHandle = uiState.botHandle,
                    selectedChatTitle = uiState.selectedChatTitle,
                    canSwitchAssignedChannel = uiState.assignedMusicChannels.size > 1,
                    isTelegramConnected = uiState.isTelegramConnected,
                    isSyncing = uiState.isSyncingCatalog,
                    dolbySupported = uiState.dolbyEac3Supported,
                    preferredCodec = uiState.preferredCodec,
                    cachedMetadataCount = uiState.cachedMetadataCount,
                    variantCount = uiState.variantCount,
                    downloadedCount = uiState.downloadedCount,
                    downloadedSizeBytes = uiState.downloadedSizeBytes,
                    storageRootLabel = uiState.storageRootLabel,
                    reportText = uiState.lastSyncReport?.let { r ->
                        buildString {
                            append("Checked ${r.scannedMessages} posts • ${r.parsedVariants} audio files indexed")
                            if (r.removedVariants > 0) append(" • ${r.removedVariants} removed")
                        }
                    },
                    onPickChannel = {
                        if (uiState.assignedMusicChannels.size > 1) {
                            showChannelPicker = true
                        }
                    },
                    onSelectPreferredCodec = viewModel::setPreferredCodec,
                    liveProfileMusicEnabled = uiState.liveProfileMusicEnabled,
                    onLiveProfileMusicChange = viewModel::setLiveProfileMusicEnabled,
                    onSyncNow = viewModel::resyncSelectedChat,
                    onRetryPending = viewModel::retryMissingMetadata,
                    onDownloadAll = viewModel::downloadAllFilteredTracks,
                    onClearAllDownloads = viewModel::clearAllDownloads,
                    hasPendingMetadata = uiState.tracks.any { it.metadata == null },
                    canDownloadBatch = uiState.filteredTracks.isNotEmpty()
                )
            }

            uiState.errorMessage?.let { err ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = viewModel::dismissError,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    singleLine = true,
                    placeholder = { Text("Filter tracks, artists, or albums…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(CatalogCodecFilter.entries) { filter ->
                        val selected = uiState.codecFilter == filter
                        val bg by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            animationSpec = tween(160),
                            label = "FilterChipBg"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(160),
                            label = "FilterChipFg"
                        )
                        Surface(
                            shape = CircleShape,
                            color = bg,
                            modifier = Modifier
                                .tactilePressScale()
                                .clip(CircleShape)
                                .clickable { viewModel.setCodecFilter(filter) }
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = fg,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.filteredTracks.isEmpty()) {
                item {
                    CatalogEmptyStateCard(
                        selectedChatTitle = uiState.selectedChatTitle,
                        isSyncing = uiState.isSyncingCatalog,
                        hasFilterOrQuery = uiState.codecFilter != CatalogCodecFilter.ALL || uiState.searchQuery.isNotBlank(),
                        onSyncNow = viewModel::resyncSelectedChat
                    )
                }
            } else {
                items(
                    items = uiState.filteredTracks,
                    key = { it.appleTrackId }
                ) { track ->
                    CatalogTrackCard(
                        track = track,
                        downloadStates = uiState.downloadStates,
                        onInspectVariants = { inspectTrackId = track.appleTrackId },
                        onDownload = { codec -> viewModel.downloadTrack(track.appleTrackId, codec) },
                        onCancelDownload = { codec -> viewModel.cancelDownload(track.appleTrackId, codec) },
                        onDeleteDownload = { codec -> viewModel.deleteTrackDownload(track.appleTrackId, codec) }
                    )
                }
            }
        }
        }
    }

    if (showChannelPicker && uiState.assignedMusicChannels.size > 1) {
        ModalBottomSheet(
            onDismissRequest = { showChannelPicker = false },
            sheetState = rememberModalSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Music Channels",
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Switch among music channels assigned by ${uiState.botHandle ?: "your Multibox bot"}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        items = uiState.assignedMusicChannels,
                        key = { it.chatId }
                    ) { chat ->
                        val isSelected = chat.chatId == uiState.selectedChatId
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    showChannelPicker = false
                                    viewModel.selectAndSyncAssignedChannel(chat)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = chat.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Assigned Music Channel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedTrack?.let { track ->
        ModalBottomSheet(
            onDismissRequest = { inspectTrackId = null },
            sheetState = rememberModalSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            TrackVariantsBottomSheetContent(
                track = track,
                downloadStates = uiState.downloadStates,
                onDownload = { codec -> viewModel.downloadTrack(track.appleTrackId, codec) },
                onCancel = { codec -> viewModel.cancelDownload(track.appleTrackId, codec) },
                onDelete = { codec -> viewModel.deleteTrackDownload(track.appleTrackId, codec) }
            )
        }
    }
}

@Composable
private fun TrackVariantsBottomSheetContent(
    track: AppleMusicTrackWithVariants,
    downloadStates: Map<TelegramVariantKey, TelegramDownloadState>,
    onDownload: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = track.metadata?.title ?: "Audio Variants",
            style = MaterialTheme.typography.titleLarge,
            fontFamily = RoundedSans,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        track.metadata?.let { meta ->
            Text(
                text = listOf(meta.artistName, meta.albumName).filter { it.isNotBlank() }.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        track.variants.forEach { variant ->
            val key = TelegramVariantKey(track.appleTrackId, variant.codec)
            val state = downloadStates[key]
            val isDownloaded = variant.isDownloadedOnDisk()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = variant.codecBadge,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    if (variant.fileSizeBytes > 0L) {
                                        append(formatBytesMb(variant.fileSizeBytes))
                                        append(" • ")
                                    }
                                    append(if (isDownloaded) "Downloaded offline" else "Stream from Telegram")
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when {
                            state is TelegramDownloadState.Queued || state is TelegramDownloadState.Downloading -> {
                                FilledTonalButton(onClick = { onCancel(variant.codec) }, shape = CircleShape) {
                                    Text("Cancel")
                                }
                            }
                            isDownloaded -> {
                                FilledTonalButton(
                                    onClick = { onDelete(variant.codec) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Delete")
                                }
                            }
                            else -> {
                                FilledTonalButton(onClick = { onDownload(variant.codec) }, shape = CircleShape) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Download")
                                }
                            }
                        }
                    }

                    if (state is TelegramDownloadState.Downloading) {
                        LinearWavyProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (isDownloaded && !variant.localPath.isNullOrBlank()) {
                        Text(
                            text = variant.localPath!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogControlCard(
    botHandle: String?,
    selectedChatTitle: String?,
    canSwitchAssignedChannel: Boolean,
    isTelegramConnected: Boolean,
    isSyncing: Boolean,
    dolbySupported: Boolean,
    preferredCodec: TelegramPreferredCodec,
    cachedMetadataCount: Int,
    variantCount: Int,
    downloadedCount: Int,
    downloadedSizeBytes: Long,
    storageRootLabel: String,
    reportText: String?,
    onPickChannel: () -> Unit,
    onSelectPreferredCodec: (TelegramPreferredCodec) -> Unit,
    liveProfileMusicEnabled: Boolean,
    onLiveProfileMusicChange: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onRetryPending: () -> Unit,
    onDownloadAll: () -> Unit,
    onClearAllDownloads: () -> Unit,
    hasPendingMetadata: Boolean,
    canDownloadBatch: Boolean
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Songs",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = cachedMetadataCount.toString(),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Audio Files",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = variantCount.toString(),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = downloadedCount.toString(),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (dolbySupported) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Dolby Atmos supported",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Preferred codec (playback & download)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TelegramPreferredCodec.entries
                        .filter { it != TelegramPreferredCodec.EC3 || dolbySupported }
                        .forEach { option ->
                            val isSelected = preferredCodec == option
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onSelectPreferredCodec(option) }
                            ) {
                                Text(
                                    text = option.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                        if (canSwitchAssignedChannel && isTelegramConnected && !isSyncing) {
                            Modifier
                                .tactilePressScale()
                                .clickable(onClick = onPickChannel)
                        } else {
                            Modifier
                        }
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = botHandle?.let { "Music Channel ($it)" } ?: "Music Channel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = selectedChatTitle ?: if (isTelegramConnected) {
                                "Connect your Multibox bot in Accounts"
                            } else {
                                "Connect Telegram first"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (canSwitchAssignedChannel) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Switch music channel",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isSyncing) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = isTelegramConnected) {
                        onLiveProfileMusicChange(!liveProfileMusicEnabled)
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Show playing song on Telegram profile",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isTelegramConnected) {
                                "Automatically display active Telegram tracks while playing"
                            } else {
                                "Connect Telegram to sync profile listening status"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = liveProfileMusicEnabled,
                        onCheckedChange = onLiveProfileMusicChange,
                        enabled = isTelegramConnected
                    )
                }
            }

            reportText?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSyncNow,
                    enabled = isTelegramConnected && selectedChatTitle != null && !isSyncing,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .tactilePressScale()
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (selectedChatTitle != null) "Sync Music" else "No Channel Assigned",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (canDownloadBatch) {
                    FilledTonalButton(
                        onClick = onDownloadAll,
                        enabled = isTelegramConnected,
                        shape = CircleShape,
                        modifier = Modifier
                            .height(48.dp)
                            .tactilePressScale()
                    ) {
                        Icon(
                            Icons.Rounded.DownloadForOffline,
                            contentDescription = "Download all shown tracks",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Offline")
                    }
                }

                if (hasPendingMetadata) {
                    FilledTonalButton(
                        onClick = onRetryPending,
                        enabled = !isSyncing,
                        shape = CircleShape,
                        modifier = Modifier
                            .height(48.dp)
                            .tactilePressScale()
                    ) {
                        Icon(
                            Icons.Rounded.CloudSync,
                            contentDescription = "Refresh missing details",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (downloadedCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$downloadedCount offline (${formatBytesMb(downloadedSizeBytes)}) • $storageRootLabel",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClearAllDownloads) {
                        Text("Clear offline")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogTrackCard(
    track: AppleMusicTrackWithVariants,
    downloadStates: Map<TelegramVariantKey, TelegramDownloadState>,
    onInspectVariants: () -> Unit,
    onDownload: (String?) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteDownload: (String) -> Unit
) {
    val meta = track.metadata
    val artworkUrl = remember(meta?.artworkUrlTemplate) { meta?.artworkUrl(1200) }
    val primaryVariant = track.preferredVariant ?: track.variants.firstOrNull()
    val primaryKey = primaryVariant?.let { TelegramVariantKey(track.appleTrackId, it.codec) }
    val activeState = primaryKey?.let { downloadStates[it] }
    val downloadedVariant = track.variants.firstOrNull { it.isDownloadedOnDisk() }
    val isAnyDownloaded = downloadedVariant != null

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onInspectVariants)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (artworkUrl != null) {
                        AsyncImage(
                            model = artworkUrl,
                            contentDescription = meta?.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    if (isAnyDownloaded) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = "Downloaded",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = meta?.title
                            ?: track.variants.firstOrNull()?.fileName?.substringBeforeLast('.')
                            ?: "Untitled track",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = if (meta != null) {
                            listOf(meta.artistName, meta.albumName)
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                        } else {
                            "Fetching track details…"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        track.variants.forEach { variant ->
                            CodecVariantPill(
                                variant = variant,
                                isPreferred = variant == track.preferredVariant,
                                isDownloaded = variant.isDownloadedOnDisk()
                            )
                        }
                    }
                }

                primaryVariant?.let { target ->
                    when {
                        activeState is TelegramDownloadState.Queued || activeState is TelegramDownloadState.Downloading -> {
                            IconButton(
                                onClick = { onCancelDownload(target.codec) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cancel download",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        downloadedVariant != null -> {
                            IconButton(
                                onClick = { onDeleteDownload(downloadedVariant.codec) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DownloadDone,
                                    contentDescription = "Delete offline download",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        else -> {
                            IconButton(
                                onClick = { onDownload(target.codec) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DownloadForOffline,
                                    contentDescription = "Download offline",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (activeState is TelegramDownloadState.Downloading) {
                LinearWavyProgressIndicator(
                    progress = { activeState.progress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CodecVariantPill(
    variant: AppleMusicAudioVariant,
    isPreferred: Boolean,
    isDownloaded: Boolean
) {
    Surface(
        shape = CircleShape,
        color = if (isPreferred) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (isPreferred) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isDownloaded) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                    tint = if (isPreferred) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
            Text(
                text = variant.codecBadge,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isPreferred) FontWeight.Bold else FontWeight.Medium,
                color = if (isPreferred) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun CatalogEmptyStateCard(
    selectedChatTitle: String?,
    isSyncing: Boolean,
    hasFilterOrQuery: Boolean,
    onSyncNow: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = when {
                    hasFilterOrQuery -> "No matching tracks"
                    selectedChatTitle == null -> "No music channel linked"
                    else -> "No music synced yet"
                },
                style = MaterialTheme.typography.titleMedium,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when {
                    hasFilterOrQuery -> "Try clearing your search or switching filter chips."
                    selectedChatTitle != null -> "Tap Sync Music above to load songs from $selectedChatTitle."
                    else -> "Connect your Multibox bot in Accounts to link a music channel."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AnimatedVisibility(visible = !hasFilterOrQuery && selectedChatTitle != null && !isSyncing) {
                FilledTonalButton(
                    onClick = onSyncNow,
                    shape = CircleShape,
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Text("Sync Music")
                }
            }
        }
    }
}

private fun AppleMusicAudioVariant.isDownloadedOnDisk(): Boolean {
    val path = localPath?.takeIf { it.isNotBlank() } ?: return false
    return File(path).exists()
}

private fun formatBytesMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
