package com.hitarashi.multibox.presentation.viewmodel

import com.hitarashi.multibox.data.database.ApplePlaylistEntity
import com.hitarashi.multibox.data.database.ApplePlaylistTrackEntity
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SortOption
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

data class PlaylistUiState(
    val playlists: ImmutableList<Playlist> = persistentListOf(),
    val currentPlaylistSongs: List<Song> = emptyList(),
    val currentPlaylistDetails: Playlist? = null,
    val importedApplePlaylistMeta: ApplePlaylistEntity? = null,
    val pendingApplePlaylistTracks: List<ApplePlaylistTrackEntity> = emptyList(),
    val isSyncingApplePlaylist: Boolean = false,
    val isLoading: Boolean = false,
    val playlistNotFound: Boolean = false,

    val currentPlaylistSortOption: SortOption = SortOption.PlaylistNameAZ,
    val currentPlaylistSongsSortOption: SortOption = SortOption.SongTitleAZ,
    val playlistSongsOrderMode: PlaylistSongsOrderMode = PlaylistSongsOrderMode.Sorted(SortOption.SongTitleAZ),
    val playlistOrderModes: Map<String, PlaylistSongsOrderMode> = emptyMap(),
)

sealed class PlaylistSongsOrderMode {
    object Manual : PlaylistSongsOrderMode()
    data class Sorted(val option: SortOption) : PlaylistSongsOrderMode()
}
