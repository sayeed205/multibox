@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.isSmartPlaylist
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.ui.components.player.PlayerArtistPickerBottomSheet
import com.hitarashi.multibox.shared.ui.components.player.scoped.rememberBatchAnimatedColorScheme
import kotlinx.collections.immutable.toImmutableList
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.rememberPlatformAppBridge
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxAmoledTheme
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import com.hitarashi.multibox.shared.ui.theme.withAmoledSurfaces
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.action_add_to_queue
import multibox.shared.generated.resources.cd_add_to_playlist
import multibox.shared.generated.resources.cd_play_next_in_queue
import multibox.shared.generated.resources.presentation_batch_e_action_save_as_playlist
import multibox.shared.generated.resources.presentation_batch_g_genre_sort_album
import multibox.shared.generated.resources.presentation_batch_g_genre_sort_artist
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun RecentlyPlayedSongOptionsSheet(
    song: Song,
    queueSongs: ImmutableList<Song>,
    queueName: String,
    playFromLibrary: Boolean = false,
    playerViewModel: SharedPlayerViewModel,
    playlistViewModel: PlaylistViewModel = koinViewModel(),
    onDismiss: () -> Unit,
    onSongDeleted: (Song) -> Unit = {},
    onNavigateToAlbum: (Song) -> Unit = {},
    onNavigateToArtist: (artistId: String) -> Unit = {},
    onNavigateToGenre: (Song) -> Unit = {},
    onRemoveFromQueue: (() -> Unit)? = null
) {
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
    val downloadStates by playerViewModel.telegramDownloadManager.downloadStates.collectAsStateWithLifecycle()
    val bridge = rememberPlatformAppBridge()
    val scope = rememberCoroutineScope()
    var showPlaylistPicker by remember(song.id) { mutableStateOf(false) }

    LaunchedEffect(song.id) {
        playerViewModel.selectSongForInfo(song)
    }
    val sheetSong = selectedSongForInfo?.takeIf { it.id == song.id } ?: song
    val isFavorite = favoriteSongIds.contains(sheetSong.id)
    var resolvedAppleTrackId by remember(sheetSong.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(sheetSong.id, sheetSong.isTelegramTrack) {
        resolvedAppleTrackId = if (sheetSong.isTelegramTrack) {
            playerViewModel.resolveAppleTrackIdForSong(sheetSong)
        } else {
            null
        }
    }
    val activeDownloadState = resolvedAppleTrackId?.let { trackId ->
        downloadStates.entries.firstOrNull { it.key.appleTrackId == trackId }?.value
    }
    val isDownloading = activeDownloadState is TelegramDownloadState.Queued ||
        activeDownloadState is TelegramDownloadState.Downloading
    val downloadProgressPct = (activeDownloadState as? TelegramDownloadState.Downloading)
        ?.let { (it.progress * 100f).toInt().coerceIn(0, 100) }

    val fallbackColorScheme = MaterialTheme.colorScheme
    val isDarkTheme = LocalMultiboxDarkTheme.current
    val isAmoledTheme = LocalMultiboxAmoledTheme.current
    val albumColorSchemePair by remember(sheetSong.albumArtUriString, playerViewModel) {
        playerViewModel.observeAlbumColorScheme(sheetSong.albumArtUriString)
    }.collectAsStateWithLifecycle()
    val targetColorScheme = remember(albumColorSchemePair, isDarkTheme, isAmoledTheme, fallbackColorScheme) {
        val resolved = albumColorSchemePair?.let { if (isDarkTheme) it.dark else it.light } ?: fallbackColorScheme
        if (isAmoledTheme) resolved.withAmoledSurfaces() else resolved
    }
    val sheetColorScheme = rememberBatchAnimatedColorScheme(targetColorScheme)

    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    MaterialTheme(
        colorScheme = sheetColorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeCache.smooth20)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmartImage(
                    model = sheetSong.albumArtUriString,
                    contentDescription = sheetSong.title,
                    contentScale = ContentScale.Crop,
                    shape = ShapeCache.smooth14,
                    modifier = Modifier.size(56.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sheetSong.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    ArtistLineWithOfflineBadge(
                        text = sheetSong.displayArtist,
                        isDownloaded = sheetSong.isOfflineDownloaded,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        badgeTint = MaterialTheme.colorScheme.primary
                    )
                }
                FilledTonalIconButton(
                    onClick = { playerViewModel.toggleFavoriteSpecificSong(sheetSong) },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isFavorite) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        contentColor = if (isFavorite) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Favorite,
                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite",
                        filled = isFavorite
                    )
                }
            }

            Surface(
                shape = ShapeCache.smooth24,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SongOptionRow(
                        symbol = MaterialSymbols.PlayArrow,
                        label = "Play",
                        onClick = {
                            if (playFromLibrary) {
                                playerViewModel.showAndPlaySongFromLibrary(sheetSong, queueName = queueName)
                            } else if (queueSongs.any { it.id == sheetSong.id }) {
                                playerViewModel.showAndPlaySong(sheetSong, queue = queueSongs, sourceName = queueName)
                            } else {
                                playerViewModel.showAndPlaySong(sheetSong)
                            }
                            onDismiss()
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    SongOptionRow(
                        symbol = MaterialSymbols.QueueMusic,
                        label = stringResource(Res.string.cd_play_next_in_queue),
                        onClick = {
                            playerViewModel.addSongNextToQueue(sheetSong)
                            onDismiss()
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    SongOptionRow(
                        symbol = MaterialSymbols.Add,
                        label = stringResource(Res.string.action_add_to_queue),
                        onClick = {
                            playerViewModel.addSongToQueue(sheetSong)
                            onDismiss()
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    SongOptionRow(
                        symbol = MaterialSymbols.PlaylistAdd,
                        label = stringResource(Res.string.cd_add_to_playlist),
                        onClick = { showPlaylistPicker = true }
                    )
                    if (onRemoveFromQueue != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        SongOptionRow(
                            symbol = MaterialSymbols.Close,
                            label = "Remove from queue",
                            onClick = {
                                onRemoveFromQueue()
                                onDismiss()
                            }
                        )
                    }
                }
            }

            val hasNavigationOptions = sheetSong.albumId != 0L ||
                sheetSong.artistId != 0L ||
                !sheetSong.genre.isNullOrBlank()
            if (hasNavigationOptions) {
                Surface(
                    shape = ShapeCache.smooth24,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        var hasPrecedingNavItem = false
                        if (sheetSong.albumId != 0L) {
                            SongOptionRow(
                                symbol = MaterialSymbols.Album,
                                label = "Go to ${stringResource(Res.string.presentation_batch_g_genre_sort_album)}: ${sheetSong.album}",
                                onClick = {
                                    onNavigateToAlbum(sheetSong)
                                    onDismiss()
                                }
                            )
                            hasPrecedingNavItem = true
                        }
                        if (sheetSong.artistId != 0L) {
                            if (hasPrecedingNavItem) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                            val pickerArtists = remember(sheetSong.id, sheetSong.artists) {
                                sheetSong.artists
                                    .asSequence()
                                    .filter { it.id != 0L && it.id != -1L && it.name.isNotBlank() }
                                    .distinctBy { it.id }
                                    .map { Artist(id = it.id, name = it.name, songCount = 0) }
                                    .toList()
                                    .toImmutableList()
                            }
                            var showSongArtistPicker by remember(sheetSong.id) { mutableStateOf(false) }
                            SongOptionRow(
                                symbol = MaterialSymbols.Person,
                                label = "Go to ${stringResource(Res.string.presentation_batch_g_genre_sort_artist)}: ${sheetSong.displayArtist}",
                                onClick = {
                                    if (pickerArtists.size > 1) {
                                        showSongArtistPicker = true
                                    } else {
                                        onNavigateToArtist(sheetSong.artistId.toString())
                                        onDismiss()
                                    }
                                }
                            )
                            if (showSongArtistPicker && pickerArtists.isNotEmpty()) {
                                val pickerState = rememberBottomSheetState(
                                    initialValue = SheetValue.Hidden,
                                    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
                                )
                                PlayerArtistPickerBottomSheet(
                                    song = sheetSong,
                                    artists = pickerArtists,
                                    sheetState = pickerState,
                                    onDismiss = { showSongArtistPicker = false },
                                    onArtistClick = { artist ->
                                        showSongArtistPicker = false
                                        onNavigateToArtist(artist.id.toString())
                                        onDismiss()
                                    }
                                )
                            }
                            hasPrecedingNavItem = true
                        }
                        sheetSong.genre?.takeIf { it.isNotBlank() }?.let { genre ->
                            if (hasPrecedingNavItem) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                            SongOptionRow(
                                symbol = MaterialSymbols.MusicNote,
                                label = "Go to Genre: $genre",
                                onClick = {
                                    onNavigateToGenre(sheetSong)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }

            Surface(
                shape = ShapeCache.smooth24,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (sheetSong.isTelegramTrack) {
                        val downloadLabel = when {
                            sheetSong.isOfflineDownloaded -> "Remove downloaded file"
                            isDownloading -> downloadProgressPct?.let { "Downloading ($it%)…" } ?: "Downloading…"
                            else -> "Download"
                        }
                        val downloadSymbol = if (sheetSong.isOfflineDownloaded) {
                            MaterialSymbols.DeleteOutline
                        } else {
                            MaterialSymbols.Download
                        }
                        SongOptionRow(
                            symbol = downloadSymbol,
                            label = downloadLabel,
                            enabled = !isDownloading,
                            onClick = {
                                if (sheetSong.isOfflineDownloaded) {
                                    playerViewModel.removeSingleSongDownload(sheetSong)
                                } else {
                                    playerViewModel.downloadSingleSong(sheetSong)
                                }
                                onDismiss()
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                    SongOptionRow(
                        symbol = MaterialSymbols.Share,
                        label = "Share",
                        onClick = {
                            scope.launch {
                                val (shareTitle, shareText) = playerViewModel.resolveSongSharePayload(sheetSong)
                                bridge.shareText(title = shareTitle, text = shareText)
                                onDismiss()
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

        if (showPlaylistPicker) {
            PlaylistSelectionSheet(
                playlists = playlistUiState.playlists.filterNot { it.isSmartPlaylist },
                songId = sheetSong.id,
                onDismiss = { showPlaylistPicker = false },
                onSave = { selectedIds ->
                    playlistViewModel.addOrRemoveSongFromPlaylists(
                        songId = sheetSong.id,
                        playlistIds = selectedIds,
                        currentPlaylistId = null
                    )
                    showPlaylistPicker = false
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun SongOptionRow(
    symbol: MaterialSymbol,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    ListItem(
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.55f),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = symbol,
                    contentDescription = null,
                    size = 20.dp,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PlaylistSelectionSheet(
    playlists: List<Playlist>,
    songId: String,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    val selectedIds = remember(playlists, songId) {
        mutableStateListOf<String>().apply {
            addAll(playlists.filter { songId in it.songIds }.map { it.id })
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(Res.string.cd_add_to_playlist),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            if (playlists.isEmpty()) {
                Text(
                    text = "No editable playlists yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        val checked = playlist.id in selectedIds
                        ListItem(
                            modifier = Modifier
                                .clip(ShapeCache.smooth16)
                                .clickable {
                                    if (checked) selectedIds.remove(playlist.id) else selectedIds.add(playlist.id)
                                },
                            colors = ListItemDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            leadingContent = {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked) {
                                            if (!checked) selectedIds.add(playlist.id)
                                        } else {
                                            selectedIds.remove(playlist.id)
                                        }
                                    }
                                )
                            },
                            supportingContent = {
                                Text("${playlist.songIds.size} songs")
                            }
                        ) {
                            Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            FilledTonalButton(
                onClick = { onSave(selectedIds.toList()) },
                shape = ShapeCache.smooth20,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(stringResource(Res.string.presentation_batch_e_action_save_as_playlist))
            }
            Spacer(modifier = Modifier.width(1.dp))
        }
    }
}
