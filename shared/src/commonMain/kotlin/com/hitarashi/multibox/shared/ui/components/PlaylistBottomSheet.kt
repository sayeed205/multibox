@file:OptIn(ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.isSmartPlaylist
import com.hitarashi.multibox.presentation.viewmodel.PlaylistUiState
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.screens.music.CreatePlaylistDialogRedesigned
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.action_save
import multibox.shared.generated.resources.cd_close
import multibox.shared.generated.resources.cd_toggle_grid_list
import multibox.shared.generated.resources.playlist_created_songs_added_toast
import multibox.shared.generated.resources.playlist_picker_add_songs_title
import multibox.shared.generated.resources.playlist_picker_select_playlists
import multibox.shared.generated.resources.playlist_saved_toast
import multibox.shared.generated.resources.playlist_songs_added_toast
import multibox.shared.generated.resources.presentation_batch_d_view_grid
import multibox.shared.generated.resources.presentation_batch_d_view_list
import multibox.shared.generated.resources.search_playlists_hint
import multibox.shared.generated.resources.song_picker_action_add
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun PlaylistBottomSheet(
    playlistUiState: PlaylistUiState,
    songs: ImmutableList<Song>,
    onDismiss: () -> Unit,
    bottomBarHeight: Dp,
    playerViewModel: SharedPlayerViewModel,
    playlistViewModel: PlaylistViewModel = koinViewModel(),
    currentPlaylistId: String? = null
) {
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

    var searchQuery by remember { mutableStateOf("") }
    var isGridView by rememberSaveable { mutableStateOf(false) }
    val editablePlaylists = remember(playlistUiState.playlists) {
        playlistUiState.playlists.filterNot { it.isSmartPlaylist }.toImmutableList()
    }
    val filteredPlaylists = remember(searchQuery, editablePlaylists) {
        if (searchQuery.isBlank()) editablePlaylists
        else editablePlaylists.filter { it.name.contains(searchQuery, ignoreCase = true) }.toImmutableList()
    }
    val singleSong = songs.singleOrNull()
    val initialPlaylistIds = remember(editablePlaylists, singleSong?.id) {
        if (singleSong == null) {
            emptySet()
        } else {
            buildSet {
                editablePlaylists.forEach { playlist ->
                    if (singleSong.id in playlist.songIds) add(playlist.id)
                }
            }
        }
    }
    val selectionEdits = rememberPlaylistPickerSelectionEdits(songs)
    val edits = selectionEdits.toMap()
    val selection = remember(initialPlaylistIds, edits, songs.size) {
        PlaylistPickerSelection(initialPlaylistIds, edits, songs.size)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null,
        contentWindowInsets = { BottomSheetDefaults.modalWindowInsets }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val playlistCreatedToast = stringResource(Res.string.playlist_created_songs_added_toast)
            val songsAddedToast = stringResource(Res.string.playlist_songs_added_toast)
            val savedToast = stringResource(Res.string.playlist_saved_toast)

            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 26.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (songs.size > 1) {
                            stringResource(Res.string.playlist_picker_add_songs_title, songs.size)
                        } else {
                            stringResource(Res.string.playlist_picker_select_playlists)
                        },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.displaySmall,
                        fontFamily = RoundedSans
                    )
                    IconButton(onClick = onDismiss) {
                        SymbolIcon(MaterialSymbols.Close, stringResource(Res.string.cd_close))
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            unfocusedTrailingIconColor = Color.Transparent,
                            focusedSupportingTextColor = Color.Transparent,
                        ),
                        onValueChange = { searchQuery = it },
                        label = { Text(stringResource(Res.string.search_playlists_hint)) },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        singleLine = true,
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    SymbolIcon(MaterialSymbols.Clear, contentDescription = null)
                                }
                            }
                        }
                    )
                    val layoutDescription = stringResource(
                        if (isGridView) Res.string.presentation_batch_d_view_grid
                        else Res.string.presentation_batch_d_view_list
                    )
                    FilledTonalIconButton(
                        onClick = { isGridView = !isGridView },
                        modifier = Modifier.semantics { stateDescription = layoutDescription }
                    ) {
                        SymbolIcon(
                            symbol = if (isGridView) MaterialSymbols.ViewList else MaterialSymbols.GridView,
                            contentDescription = stringResource(Res.string.cd_toggle_grid_list)
                        )
                    }
                }
                LibraryActionRow(
                    modifier = Modifier.padding(
                        top = 10.dp,
                        start = 10.dp,
                        end = 10.dp
                    ),
                    onMainActionClick = { showCreatePlaylistDialog = true },
                    iconRotation = 0f,
                    showSortButton = false,
                    showImportButton = false,
                    onSortClick = {},
                    isPlaylistTab = true,
                    isFoldersTab = false,
                    currentFolder = null,
                    folderRootPath = "",
                    folderRootLabel = "Internal Storage",
                    onFolderClick = {},
                    onNavigateBack = {}
                )

                Spacer(modifier = Modifier.height(8.dp))

                PlaylistContainer(
                    playlistUiState = playlistUiState,
                    bottomBarHeight = bottomBarHeight,
                    onOpenPlaylist = {},
                    playerViewModel = playerViewModel,
                    isAddingToPlaylist = true,
                    filteredPlaylists = filteredPlaylists,
                    selectedPlaylistIds = selection.selectedPlaylistIds,
                    onPlaylistSelectionToggle = { playlist ->
                        val initiallySelected = playlist.id in initialPlaylistIds
                        val selected = !(selectionEdits[playlist.id] ?: initiallySelected)
                        if (selected == initiallySelected) {
                            selectionEdits.remove(playlist.id)
                        } else {
                            selectionEdits[playlist.id] = selected
                        }
                    },
                    isGridView = isGridView
                )

                if (showCreatePlaylistDialog) {
                    CreatePlaylistDialogRedesigned(
                        onDismiss = { showCreatePlaylistDialog = false },
                        onCreate = { name ->
                            playlistViewModel.createPlaylist(name, songIds = songs.map { it.id })
                            showCreatePlaylistDialog = false
                            onDismiss()
                            playerViewModel.sendToast(playlistCreatedToast)
                            playerViewModel.multiSelectionStateHolder.clearSelection()
                        }
                    )
                }
            }

            Button(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 18.dp, end = 8.dp)
                    .heightIn(min = 56.dp),
                shape = CircleShape,
                enabled = selection.canSave,
                onClick = {
                    val selectedPlaylistIds = selection.selectedPlaylistIds.toList()
                    if (singleSong != null) {
                        playlistViewModel.addOrRemoveSongFromPlaylists(
                            singleSong.id,
                            selectedPlaylistIds,
                            currentPlaylistId
                        )
                    } else {
                        playlistViewModel.addSongsToPlaylists(songs.map { it.id }, selectedPlaylistIds)
                    }
                    onDismiss()
                    playerViewModel.sendToast(if (songs.size > 1) songsAddedToast else savedToast)
                    playerViewModel.multiSelectionStateHolder.clearSelection()
                }
            ) {
                SymbolIcon(MaterialSymbols.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(
                        if (songs.size > 1) Res.string.song_picker_action_add else Res.string.action_save
                    )
                )
            }
        }
    }
}

@Composable
internal fun rememberPlaylistPickerSelectionEdits(
    songs: ImmutableList<Song>
): SnapshotStateMap<String, Boolean> {
    val songIds = remember(songs) {
        buildSet(songs.size) { songs.forEach { add(it.id) } }
    }
    return remember(songIds) { mutableStateMapOf() }
}

internal class PlaylistPickerSelection(
    initialPlaylistIds: Set<String>,
    edits: Map<String, Boolean>,
    songCount: Int
) {
    val selectedPlaylistIds = buildSet {
        addAll(initialPlaylistIds)
        edits.forEach { (id, selected) ->
            if (selected) add(id) else remove(id)
        }
    }

    val canSave = when (songCount) {
        0 -> false
        1 -> selectedPlaylistIds != initialPlaylistIds
        else -> selectedPlaylistIds.isNotEmpty()
    }
}
