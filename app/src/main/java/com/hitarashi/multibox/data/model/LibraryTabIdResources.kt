package com.hitarashi.multibox.data.model

import androidx.annotation.StringRes
import com.hitarashi.multibox.R

@get:StringRes
val LibraryTabId.titleRes: Int
    get() = when (this) {
        LibraryTabId.SONGS -> R.string.library_tab_songs
        LibraryTabId.ALBUMS -> R.string.library_tab_albums
        LibraryTabId.ARTISTS -> R.string.library_tab_artists
        LibraryTabId.PLAYLISTS -> R.string.library_tab_playlists
        LibraryTabId.FOLDERS -> R.string.library_tab_folders
        LibraryTabId.LIKED -> R.string.library_tab_liked
        LibraryTabId.GENRES -> R.string.library_tab_genres
    }
