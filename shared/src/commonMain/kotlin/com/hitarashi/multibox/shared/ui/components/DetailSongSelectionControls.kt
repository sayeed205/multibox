package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.selection.DetailSongSelection
import kotlinx.collections.immutable.ImmutableList

val DetailSongSelectionControlsHeight = 112.dp

@Composable
fun <K> DetailSongSelectionControls(
    selection: DetailSongSelection<K>,
    visibleSongs: () -> Map<K, Song>,
    favoriteSongIds: Set<String>,
    playerViewModel: SharedPlayerViewModel,
    playlistViewModel: PlaylistViewModel,
    bottomBarHeight: Dp,
    modifier: Modifier = Modifier,
    currentPlaylistId: String? = null
) {
    var showOptions by remember(selection) { mutableStateOf(false) }
    var playlistSheetSongs by remember(selection) { mutableStateOf<ImmutableList<Song>?>(null) }
    val isActive = selection.isActive

    LaunchedEffect(isActive) {
        if (!isActive) {
            showOptions = false
        }
    }

    if (isActive) {
        val rows = visibleSongs()
        LaunchedEffect(rows) {
            selection.keepVisible(rows.keys)
        }

        Column(
            modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SelectionCountPill(selectedCount = selection.keys.size)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shadowElevation = 8.dp
            ) {
                SelectionActionRow(
                    selectedCount = selection.keys.size,
                    onSelectAll = { selection.selectAll(rows.keys) },
                    onDeselect = selection::clear,
                    onOptionsClick = { showOptions = true },
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        if (showOptions) {
            val keys = selection.keys
            val songs = remember(keys, rows) { selection.songsIn(rows) }
            if (songs.isNotEmpty()) {
                val callback = selection.completionCallback()
                MultiSelectionBottomSheet(
                    selectedSongs = songs,
                    favoriteSongIds = favoriteSongIds,
                    onDismiss = { showOptions = false },
                    onPlayAll = { playerViewModel.playSelectedSongs(songs, callback) },
                    onAddToQueue = { playerViewModel.addSelectedToQueue(songs, callback) },
                    onPlayNext = { playerViewModel.addSelectedAsNext(songs, callback) },
                    onAddToPlaylist = {
                        playlistSheetSongs = songs
                        selection.clear()
                    },
                    onToggleLikeAll = {
                        playerViewModel.toggleLikeSelectedSongs(songs)
                        callback()
                    }
                )
            }
        }
    }

    playlistSheetSongs?.let { songs ->
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = songs,
            onDismiss = { playlistSheetSongs = null },
            currentPlaylistId = currentPlaylistId,
            bottomBarHeight = bottomBarHeight,
            playerViewModel = playerViewModel,
            playlistViewModel = playlistViewModel
        )
    }
}
