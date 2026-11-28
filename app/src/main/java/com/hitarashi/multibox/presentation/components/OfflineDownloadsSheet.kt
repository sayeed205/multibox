@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.R
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.applemusic.TelegramVariantKey
import com.hitarashi.multibox.presentation.utils.getSegmentedItemShape
import com.hitarashi.multibox.ui.theme.RoundedSans
import com.hitarashi.multibox.utils.tactilePressScale
import java.io.File
import java.util.Locale

data class ActiveOfflineDownloadUi(
    val trackId: String,
    val codec: String,
    val codecBadge: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val statusLabel: String,
    val progress: Float,
    val isDownloading: Boolean,
    val isFailed: Boolean,
    val errorMessage: String? = null
)

data class DownloadedOfflineTrackUi(
    val trackId: String,
    val codec: String,
    val codecBadge: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String?,
    val fileSizeBytes: Long,
    val localPath: String
)

data class OfflineDownloadsUiState(
    val activeDownloads: List<ActiveOfflineDownloadUi> = emptyList(),
    val downloadedTracks: List<DownloadedOfflineTrackUi> = emptyList(),
    val totalStorageBytes: Long = 0L
) {
    val activeCount: Int get() = activeDownloads.count { !it.isFailed }
    val failedCount: Int get() = activeDownloads.count { it.isFailed }
    val downloadedCount: Int get() = downloadedTracks.size
}

internal fun buildOfflineDownloadsUiState(
    tracks: List<AppleMusicTrackWithVariants>,
    downloadStates: Map<TelegramVariantKey, TelegramDownloadState>,
    fileSizeLookup: (String) -> Long? = { path ->
        File(path).takeIf { it.exists() }?.length()
    }
): OfflineDownloadsUiState {
    val tracksById = tracks.associateBy { it.appleTrackId }
    val activeDownloads = downloadStates.entries
        .map { (key, state) ->
            val track = tracksById[key.appleTrackId]
            val variant = track?.variants?.firstOrNull { it.codec == key.codec }
            val meta = track?.metadata
            val title = meta?.title?.takeIf { it.isNotBlank() }
                ?: variant?.fileName?.substringBeforeLast('.')
                ?: key.appleTrackId
            val artist = meta?.artistName?.takeIf { it.isNotBlank() } ?: "Telegram Music"
            val codecBadge = variant?.codecBadge ?: key.codec.uppercase(Locale.ROOT)
            val artworkUrl = meta?.artworkUrl(240)
            when (state) {
                TelegramDownloadState.Queued -> ActiveOfflineDownloadUi(
                    trackId = key.appleTrackId,
                    codec = key.codec,
                    codecBadge = codecBadge,
                    title = title,
                    artist = artist,
                    artworkUrl = artworkUrl,
                    statusLabel = "Queued",
                    progress = 0f,
                    isDownloading = false,
                    isFailed = false
                )
                is TelegramDownloadState.Downloading -> ActiveOfflineDownloadUi(
                    trackId = key.appleTrackId,
                    codec = key.codec,
                    codecBadge = codecBadge,
                    title = title,
                    artist = artist,
                    artworkUrl = artworkUrl,
                    statusLabel = "${formatStorageBytes(state.downloadedBytes)} / ${formatStorageBytes(state.totalBytes)}",
                    progress = state.progress,
                    isDownloading = true,
                    isFailed = false
                )
                is TelegramDownloadState.Failed -> ActiveOfflineDownloadUi(
                    trackId = key.appleTrackId,
                    codec = key.codec,
                    codecBadge = codecBadge,
                    title = title,
                    artist = artist,
                    artworkUrl = artworkUrl,
                    statusLabel = state.message,
                    progress = 0f,
                    isDownloading = false,
                    isFailed = true,
                    errorMessage = state.message
                )
            }
        }
        .sortedWith(compareBy<ActiveOfflineDownloadUi>({ it.isFailed }, { !it.isDownloading }, { it.title }))

    val downloadedTracks = tracks
        .flatMap { track ->
            val meta = track.metadata
            val artworkUrl = meta?.artworkUrl(240)
            track.variants.mapNotNull { variant ->
                val path = variant.localPath?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val actualBytes = fileSizeLookup(path) ?: return@mapNotNull null
                DownloadedOfflineTrackUi(
                    trackId = track.appleTrackId,
                    codec = variant.codec,
                    codecBadge = variant.codecBadge,
                    title = meta?.title?.takeIf { it.isNotBlank() }
                        ?: variant.fileName.substringBeforeLast('.'),
                    artist = meta?.artistName?.takeIf { it.isNotBlank() } ?: "Telegram Music",
                    album = meta?.albumName.orEmpty(),
                    artworkUrl = artworkUrl,
                    fileSizeBytes = actualBytes.takeIf { it > 0L } ?: variant.fileSizeBytes,
                    localPath = path
                )
            }
        }
        .sortedBy { it.title.lowercase(Locale.ROOT) }

    val totalBytes = downloadedTracks.sumOf { it.fileSizeBytes }
    return OfflineDownloadsUiState(
        activeDownloads = activeDownloads,
        downloadedTracks = downloadedTracks,
        totalStorageBytes = totalBytes
    )
}

internal fun formatStorageBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else if (mb >= 10.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.2f MB", mb)
    }
}

@Composable
fun OfflineModeTogglePill(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val pillContainer by animateColorAsState(
        targetValue = if (enabled) MaterialTheme.colorScheme.tertiaryContainer else containerColor,
        animationSpec = tween(220),
        label = "OfflinePillContainer"
    )
    val pillContent by animateColorAsState(
        targetValue = if (enabled) MaterialTheme.colorScheme.onTertiaryContainer else contentColor,
        animationSpec = tween(220),
        label = "OfflinePillContent"
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = pillContainer,
        contentColor = pillContent,
        modifier = modifier
            .height(40.dp)
            .tactilePressScale()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (enabled) Icons.Rounded.CloudOff else Icons.Rounded.Cloud,
                contentDescription = if (enabled) "Disable Offline Mode" else "Enable Offline Mode",
                modifier = Modifier.size(16.dp)
            )
            if (enabled) {
                Text(
                    text = "Offline",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun DownloadsBadgeButton(
    activeCount: Int,
    downloadedCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    FilledIconButton(
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        onClick = onClick,
        modifier = modifier.tactilePressScale()
    ) {
        BadgedBox(
            badge = {
                when {
                    activeCount > 0 -> Badge(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Text(text = activeCount.toString(), style = MaterialTheme.typography.labelSmall)
                    }
                    downloadedCount > 0 -> Badge(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
        ) {
            Icon(
                imageVector = Icons.Rounded.DownloadForOffline,
                contentDescription = stringResource(R.string.cd_open_downloads_manager)
            )
        }
    }
}

@Composable
fun DownloadsManagerBottomSheet(
    uiState: OfflineDownloadsUiState,
    offlineModeEnabled: Boolean,
    onToggleOfflineMode: (Boolean) -> Unit,
    onRetryDownload: (String, String) -> Unit,
    onCancelDownload: (String, String) -> Unit,
    onDeleteDownload: (String, String) -> Unit,
    onClearAllDownloads: () -> Unit,
    onDismissRequest: () -> Unit
) {
    val sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    var showClearAllDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 4.dp
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Downloads & Storage",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${uiState.downloadedCount} offline • ${formatStorageBytes(uiState.totalStorageBytes)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (uiState.downloadedCount > 0) {
                        FilledTonalButton(
                            onClick = { showClearAllDialog = true },
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            item(key = "offline_mode_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onToggleOfflineMode(!offlineModeEnabled) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (offlineModeEnabled) Icons.Rounded.CloudOff else Icons.Rounded.OfflinePin,
                            contentDescription = null,
                            tint = if (offlineModeEnabled) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Offline Mode",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Show only local & downloaded music across Home, Library & Search",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = offlineModeEnabled,
                            onCheckedChange = onToggleOfflineMode
                        )
                    }
                }
            }

            if (uiState.activeDownloads.isNotEmpty()) {
                item(key = "active_header") {
                    Text(
                        text = "Active & Failed Queue",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
                    )
                }

                itemsIndexed(
                    items = uiState.activeDownloads,
                    key = { _, item -> "active_${item.trackId}_${item.codec}" }
                ) { index, item ->
                    val shape = getSegmentedItemShape(index, uiState.activeDownloads.size)
                    Surface(
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SmartImage(
                                    model = item.artworkUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(44.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.artist} • ${item.codecBadge} • ${item.statusLabel}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = if (item.isFailed) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.isFailed) {
                                    IconButton(onClick = { onRetryDownload(item.trackId, item.codec) }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Retry download")
                                    }
                                }
                                IconButton(onClick = { onCancelDownload(item.trackId, item.codec) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Cancel download")
                                }
                            }
                            if (item.isDownloading) {
                                LinearWavyProgressIndicator(
                                    progress = { item.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.downloadedTracks.isNotEmpty()) {
                item(key = "downloaded_header") {
                    Text(
                        text = "Downloaded Tracks",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
                    )
                }

                itemsIndexed(
                    items = uiState.downloadedTracks,
                    key = { _, item -> "done_${item.trackId}_${item.codec}" }
                ) { index, item ->
                    val shape = getSegmentedItemShape(index, uiState.downloadedTracks.size)
                    Surface(
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SmartImage(
                                model = item.artworkUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(44.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.artist} • ${item.codecBadge} • ${formatStorageBytes(item.fileSizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteDownload(item.trackId, item.codec) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete offline download",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            } else if (uiState.activeDownloads.isEmpty()) {
                item(key = "empty") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadForOffline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "No offline downloads yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Download songs, albums, or playlists from Telegram to listen offline anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear all offline downloads?") },
            text = {
                Text(
                    "Remove ${uiState.downloadedCount} downloaded tracks (${formatStorageBytes(uiState.totalStorageBytes)}) from device storage? You can re-download them anytime."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        onClearAllDownloads()
                    }
                ) {
                    Text("Clear all", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
