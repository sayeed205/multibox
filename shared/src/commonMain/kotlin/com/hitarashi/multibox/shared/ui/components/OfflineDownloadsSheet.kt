@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.applemusic.TelegramVariantKey
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.getSegmentedItemShape
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import com.hitarashi.multibox.shared.ui.theme.tactilePressScale
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.cd_open_downloads_manager
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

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

fun buildOfflineDownloadsUiState(
    tracks: List<AppleMusicTrackWithVariants>,
    downloadStates: Map<TelegramVariantKey, TelegramDownloadState>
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
            val codecBadge = variant?.codecBadge ?: key.codec.uppercase()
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
            val downloadedVariants = track.variants.filter { !it.localPath.isNullOrBlank() }
            if (downloadedVariants.isEmpty()) {
                return@flatMap emptyList()
            }
            val meta = track.metadata
            val artworkUrl = meta?.artworkUrl(240)
            downloadedVariants.map { variant ->
                val path = variant.localPath.orEmpty()
                DownloadedOfflineTrackUi(
                    trackId = track.appleTrackId,
                    codec = variant.codec,
                    codecBadge = variant.codecBadge,
                    title = meta?.title?.takeIf { it.isNotBlank() }
                        ?: variant.fileName.substringBeforeLast('.'),
                    artist = meta?.artistName?.takeIf { it.isNotBlank() } ?: "Telegram Music",
                    album = meta?.albumName.orEmpty(),
                    artworkUrl = artworkUrl,
                    fileSizeBytes = variant.fileSizeBytes,
                    localPath = path
                )
            }
        }
        .sortedBy { it.title.lowercase() }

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
        val gb = ((mb / 1024.0) * 100.0).roundToInt() / 100.0
        "$gb GB"
    } else if (mb >= 10.0) {
        val rounded = (mb * 10.0).roundToInt() / 10.0
        "$rounded MB"
    } else {
        val rounded = (mb * 100.0).roundToInt() / 100.0
        "$rounded MB"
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
            SymbolIcon(
                symbol = if (enabled) MaterialSymbols.CloudOff else MaterialSymbols.Cloud,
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
            SymbolIcon(
                symbol = MaterialSymbols.DownloadForOffline,
                contentDescription = stringResource(Res.string.cd_open_downloads_manager)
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
    var confirmClearAll by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Offline Downloads",
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${uiState.downloadedCount} tracks · ${formatStorageBytes(uiState.totalStorageBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (uiState.downloadedCount > 0 || uiState.activeDownloads.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = { confirmClearAll = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = CircleShape
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Clear All", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Surface(
                shape = ShapeCache.smooth20,
                color = if (offlineModeEnabled) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleOfflineMode(!offlineModeEnabled) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SymbolIcon(
                        symbol = if (offlineModeEnabled) MaterialSymbols.CloudOff else MaterialSymbols.Cloud,
                        contentDescription = null
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Offline Mode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (offlineModeEnabled) "Showing only locally available songs" else "Showing local and cloud tracks",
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

            if (uiState.activeDownloads.isEmpty() && uiState.downloadedTracks.isEmpty()) {
                Surface(
                    shape = ShapeCache.smooth20,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.OfflinePin,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "No offline downloads yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Download Telegram or Apple Music tracks to listen offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    itemsIndexed(
                        items = uiState.activeDownloads,
                        key = { _, item -> "active_${item.trackId}_${item.codec}" }
                    ) { index, item ->
                        Surface(
                            shape = getSegmentedItemShape(index, uiState.activeDownloads.size),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MultiboxArtwork(
                                    model = item.artworkUrl,
                                    contentDescription = item.title,
                                    placeholderSymbol = MaterialSymbols.MusicNote,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).clip(ShapeCache.smooth12)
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
                                        text = "${item.codecBadge} · ${item.statusLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.isFailed) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.isDownloading) {
                                        Spacer(Modifier.height(4.dp))
                                        LinearWavyProgressIndicator(
                                            progress = { item.progress.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(4.dp)
                                        )
                                    }
                                }
                                if (item.isFailed) {
                                    IconButton(onClick = { onRetryDownload(item.trackId, item.codec) }) {
                                        SymbolIcon(symbol = MaterialSymbols.Refresh, contentDescription = "Retry")
                                    }
                                } else {
                                    IconButton(onClick = { onCancelDownload(item.trackId, item.codec) }) {
                                        SymbolIcon(symbol = MaterialSymbols.Close, contentDescription = "Cancel")
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(
                        items = uiState.downloadedTracks,
                        key = { _, item -> "done_${item.trackId}_${item.codec}" }
                    ) { index, item ->
                        Surface(
                            shape = getSegmentedItemShape(index, uiState.downloadedTracks.size),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MultiboxArtwork(
                                    model = item.artworkUrl,
                                    contentDescription = item.title,
                                    placeholderSymbol = MaterialSymbols.MusicNote,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).clip(ShapeCache.smooth12)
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
                                        text = "${item.artist} · ${item.codecBadge} · ${formatStorageBytes(item.fileSizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onDeleteDownload(item.trackId, item.codec) }) {
                                    SymbolIcon(
                                        symbol = MaterialSymbols.DeleteOutline,
                                        contentDescription = "Delete download"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear all downloads?") },
            text = { Text("Removes all downloaded offline tracks from device storage.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        onClearAllDownloads()
                    }
                ) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error)
                }
            },
                dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            }
        )
    }
}

@Composable
fun OfflineModeFilterBanner(
    hiddenCount: Int,
    visibleCount: Int,
    onDisableOfflineMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (visibleCount == 0) {
                        "No downloaded tracks available offline"
                    } else {
                        "Offline Mode • $hiddenCount streamed track${if (hiddenCount == 1) "" else "s"} hidden"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                if (visibleCount == 0 && hiddenCount > 0) {
                    Text(
                        text = "$hiddenCount track${if (hiddenCount == 1) "" else "s"} require streaming",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
            TextButton(onClick = onDisableOfflineMode) {
                Text("Show all", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
