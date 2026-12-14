package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.EnhancedSongListItem
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Immutable
internal data class LibrarySongPlaybackUiState(
    val isCurrentSong: Boolean = false,
    val isPlaying: Boolean = false
)

@Composable
internal fun LibraryPlaybackAwareSongItem(
    song: Song,
    playerViewModel: SharedPlayerViewModel,
    modifier: Modifier = Modifier,
    albumArtSize: Dp = 50.dp,
    customShape: Shape? = null,
    showAlbumArt: Boolean = true,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    isSelectionMode: Boolean = false,
    onLongPress: () -> Unit = {},
    onSwipeToQueue: (() -> Unit)? = null,
    onMoreOptionsClick: (Song) -> Unit,
    onClick: () -> Unit
) {
    val playbackUiState by remember(song.id, playerViewModel) {
        playerViewModel.stablePlayerState
            .map { state ->
                val isCurrentSong = state.currentSong?.id == song.id
                LibrarySongPlaybackUiState(
                    isCurrentSong = isCurrentSong,
                    isPlaying = isCurrentSong && state.isPlaying
                )
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = LibrarySongPlaybackUiState())

    EnhancedSongListItem(
        modifier = modifier,
        song = song,
        customShape = customShape,
        isPlaying = playbackUiState.isPlaying,
        isCurrentSong = playbackUiState.isCurrentSong,
        isLoading = false,
        albumArtSize = albumArtSize,
        showAlbumArt = showAlbumArt,
        isSelected = isSelected,
        selectionIndex = selectionIndex,
        isSelectionMode = isSelectionMode,
        onLongPress = onLongPress,
        onSwipeToQueue = onSwipeToQueue,
        onMoreOptionsClick = onMoreOptionsClick,
        onClick = onClick
    )
}
