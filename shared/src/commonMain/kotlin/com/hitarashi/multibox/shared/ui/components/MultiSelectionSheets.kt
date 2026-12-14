@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.size.Size
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Genre
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.theme.GenreThemeUtils
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import kotlinx.collections.immutable.ImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.action_add_to_queue
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.cd_add_to_playlist
import multibox.shared.generated.resources.cd_play_next_in_queue
import multibox.shared.generated.resources.delete_action
import multibox.shared.generated.resources.delete_playlists_confirmation_body
import multibox.shared.generated.resources.delete_playlists_confirmation_title
import multibox.shared.generated.resources.presentation_batch_b_delete_playlist_confirm_body
import multibox.shared.generated.resources.presentation_batch_b_delete_playlist_confirm_title
import multibox.shared.generated.resources.presentation_batch_g_selection_n_songs
import multibox.shared.generated.resources.presentation_batch_g_selection_one_song
import multibox.shared.generated.resources.presentation_batch_g_selection_play
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun MultiSelectionBottomSheet(
    selectedSongs: ImmutableList<Song>,
    favoriteSongIds: Set<String>,
    onDismiss: () -> Unit,
    onPlayAll: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleLikeAll: () -> Unit,
    onShareAll: () -> Unit = {},
    onDeleteAll: () -> Unit = {}
) {
    val allLiked = selectedSongs.isNotEmpty() && selectedSongs.all { it.id in favoriteSongIds }
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .animateContentSize(tween(200))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StackedArtworkPreview(uris = selectedSongs.take(4).map { it.albumArtUriString })
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedSongs.size == 1) {
                            "1 ${stringResource(Res.string.presentation_batch_g_selection_one_song)}"
                        } else {
                            "${selectedSongs.size} ${stringResource(Res.string.presentation_batch_g_selection_n_songs)}"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        fontFamily = RoundedSans
                    )
                    Text(
                        text = selectedSongs.take(3).joinToString(" · ") { it.title },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalIconButton(onClick = onToggleLikeAll) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Favorite,
                        contentDescription = null,
                        filled = allLiked
                    )
                }
            }

            SelectionSheetActionRow(
                primaryLabel = stringResource(Res.string.presentation_batch_g_selection_play),
                primarySymbol = MaterialSymbols.PlayArrow,
                onPrimaryClick = onPlayAll,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
fun AlbumMultiSelectionOptionSheet(
    selectedAlbums: ImmutableList<Album>,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .animateContentSize(tween(200))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StackedArtworkPreview(uris = selectedAlbums.take(4).map { it.albumArtUriString })
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${selectedAlbums.size} albums selected",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        fontFamily = RoundedSans
                    )
                    Text(
                        text = selectedAlbums.take(3).joinToString(" · ") { it.title },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            SelectionSheetActionRow(
                primaryLabel = stringResource(Res.string.presentation_batch_g_selection_play),
                primarySymbol = MaterialSymbols.PlayArrow,
                onPrimaryClick = onPlay,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
fun GenreMultiSelectionOptionSheet(
    selectedGenres: ImmutableList<Genre>,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val isDark = isSystemInDarkTheme()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .animateContentSize(tween(200))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row {
                    selectedGenres.take(3).forEachIndexed { idx, genre ->
                        val color = GenreThemeUtils.getGenreThemeColor(genre, isDark)
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(idx * -18, 0) }
                                .zIndex((3 - idx).toFloat())
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(color.container),
                            contentAlignment = Alignment.Center
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.MusicNote,
                                contentDescription = null,
                                tint = color.onContainer,
                                size = 20.dp
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${selectedGenres.size} genres selected",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        fontFamily = RoundedSans
                    )
                    Text(
                        text = selectedGenres.take(3).joinToString(" · ") { it.name },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            SelectionSheetActionRow(
                primaryLabel = stringResource(Res.string.presentation_batch_g_selection_play),
                primarySymbol = MaterialSymbols.PlayArrow,
                onPrimaryClick = onPlay,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
fun PlaylistMultiSelectionBottomSheet(
    selectedPlaylists: ImmutableList<Playlist>,
    onDismiss: () -> Unit,
    onDeleteAll: () -> Unit,
    onExportAll: () -> Unit = {},
    onMergeAll: () -> Unit = {},
    onShareAll: () -> Unit = {}
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "${selectedPlaylists.size} playlists selected",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                fontFamily = RoundedSans
            )
            Text(
                text = selectedPlaylists.take(3).joinToString(" · ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedPlaylists.size > 1) {
                    FilledTonalButton(
                        onClick = onMergeAll,
                        shape = ShapeCache.smooth20,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        SymbolIcon(symbol = MaterialSymbols.Merge, contentDescription = null, size = 18.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Merge")
                    }
                }
                FilledTonalButton(
                    onClick = onDeleteAll,
                    shape = ShapeCache.smooth20,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    SymbolIcon(symbol = MaterialSymbols.Delete, contentDescription = null, size = 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.delete_action))
                }
            }
        }
    }
}

@Composable
fun DeletePlaylistsConfirmationDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val title = if (count == 1) {
        stringResource(Res.string.presentation_batch_b_delete_playlist_confirm_title)
    } else {
        pluralStringResource(Res.plurals.delete_playlists_confirmation_title, count, count)
    }
    val body = if (count == 1) {
        stringResource(Res.string.presentation_batch_b_delete_playlist_confirm_body)
    } else {
        pluralStringResource(Res.plurals.delete_playlists_confirmation_body, count, count)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(Res.string.delete_action),
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(Res.string.cancel),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    )
}

@Composable
fun BatchPlaylistPickerSheet(
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val selectedIds = remember(playlists) { mutableStateListOf<String>() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(Res.string.cd_add_to_playlist),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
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
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        leadingContent = {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it && !checked) selectedIds.add(playlist.id) else if (!it) selectedIds.remove(playlist.id)
                                }
                            )
                        },
                        supportingContent = { Text("${playlist.songIds.size} songs") }
                    ) {
                        Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            FilledTonalButton(
                onClick = { onConfirm(selectedIds.toList()) },
                enabled = selectedIds.isNotEmpty(),
                shape = ShapeCache.smooth20,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(stringResource(Res.string.cd_add_to_playlist))
            }
        }
    }
}

@Composable
private fun StackedArtworkPreview(uris: List<String?>) {
    Row {
        uris.take(3).forEachIndexed { idx, uri ->
            SmartImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                targetSize = Size(96, 96),
                shape = CircleShape,
                modifier = Modifier
                    .offset { IntOffset(idx * -16, 0) }
                    .zIndex((3 - idx).toFloat())
                    .size(44.dp)
            )
        }
    }
}

@Composable
private fun SelectionSheetActionRow(
    primaryLabel: String,
    primarySymbol: MaterialSymbol,
    onPrimaryClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalButton(
            onClick = onPrimaryClick,
            shape = ShapeCache.smooth20,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier.weight(1f).height(48.dp)
        ) {
            SymbolIcon(symbol = primarySymbol, contentDescription = null, size = 20.dp)
            Spacer(Modifier.width(6.dp))
            Text(primaryLabel, maxLines = 1)
        }
        FilledTonalIconButton(
            onClick = onPlayNext,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            modifier = Modifier.size(48.dp)
        ) {
            SymbolIcon(symbol = MaterialSymbols.QueueMusic, contentDescription = stringResource(Res.string.cd_play_next_in_queue))
        }
        FilledTonalIconButton(
            onClick = onAddToQueue,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            modifier = Modifier.size(48.dp)
        ) {
            SymbolIcon(symbol = MaterialSymbols.Add, contentDescription = stringResource(Res.string.action_add_to_queue))
        }
        FilledTonalIconButton(
            onClick = onAddToPlaylist,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            ),
            modifier = Modifier.size(48.dp)
        ) {
            SymbolIcon(symbol = MaterialSymbols.PlaylistAdd, contentDescription = stringResource(Res.string.cd_add_to_playlist))
        }
    }
}
