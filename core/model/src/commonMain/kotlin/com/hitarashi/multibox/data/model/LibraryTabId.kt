package com.hitarashi.multibox.data.model

enum class LibraryTabId(
    val storageKey: String,
    val defaultSort: SortOption
) {
    SONGS("SONGS", SortOption.SongTitleAZ),
    ALBUMS("ALBUMS", SortOption.AlbumTitleAZ),
    ARTISTS("ARTIST", SortOption.ArtistNameAZ),
    PLAYLISTS("PLAYLISTS", SortOption.PlaylistNameAZ),
    FOLDERS("FOLDERS", SortOption.FolderNameAZ),
    LIKED("LIKED", SortOption.LikedSongDateLiked),
    GENRES("GENRES", SortOption.GenreNameAZ);

    companion object {
        fun fromStorageKey(key: String): LibraryTabId =
            entries.firstOrNull { it.storageKey == key } ?: SONGS
    }
}

fun String.toLibraryTabIdOrNull(): LibraryTabId? =
    LibraryTabId.entries.firstOrNull { it.storageKey == this }
