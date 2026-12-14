package com.hitarashi.multibox.shared.ui.util

import com.hitarashi.multibox.data.model.LibraryTabId
import com.hitarashi.multibox.data.model.SortOption
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.library_tab_albums
import multibox.shared.generated.resources.library_tab_artists
import multibox.shared.generated.resources.library_tab_folders
import multibox.shared.generated.resources.library_tab_genres
import multibox.shared.generated.resources.library_tab_liked
import multibox.shared.generated.resources.library_tab_playlists
import multibox.shared.generated.resources.library_tab_songs
import multibox.shared.generated.resources.sort_method_album
import multibox.shared.generated.resources.sort_method_album_artist
import multibox.shared.generated.resources.sort_method_artist
import multibox.shared.generated.resources.sort_method_date_added
import multibox.shared.generated.resources.sort_method_date_created
import multibox.shared.generated.resources.sort_method_date_liked
import multibox.shared.generated.resources.sort_method_date_modified
import multibox.shared.generated.resources.sort_method_default_order
import multibox.shared.generated.resources.sort_method_duration
import multibox.shared.generated.resources.sort_method_filename
import multibox.shared.generated.resources.sort_method_name
import multibox.shared.generated.resources.sort_method_num_songs
import multibox.shared.generated.resources.sort_method_release_year
import multibox.shared.generated.resources.sort_method_song_count
import multibox.shared.generated.resources.sort_method_subfolder_count
import multibox.shared.generated.resources.sort_method_title
import org.jetbrains.compose.resources.StringResource

val SortOption.methodLabelRes: StringResource
    get() = when (methodKey) {
        "song_default_order" -> Res.string.sort_method_default_order
        "song_title", "album_title", "liked_title", "folder_song_title" -> Res.string.sort_method_title
        "song_artist", "album_artist", "liked_artist", "folder_song_artist" -> Res.string.sort_method_artist
        "song_album", "liked_album", "folder_song_album" -> Res.string.sort_method_album
        "song_date_added", "album_date_added", "folder_song_date_added" -> Res.string.sort_method_date_added
        "song_date_modified", "folder_song_date_modified" -> Res.string.sort_method_date_modified
        "song_duration", "folder_song_duration" -> Res.string.sort_method_duration
        "album_release_year" -> Res.string.sort_method_release_year
        "album_size", "folder_song_count", "genre_song_count" -> Res.string.sort_method_song_count
        "artist_name", "playlist_name", "folder_name", "genre_name" -> Res.string.sort_method_name
        "artist_num_songs" -> Res.string.sort_method_num_songs
        "playlist_date_created" -> Res.string.sort_method_date_created
        "liked_date_liked" -> Res.string.sort_method_date_liked
        "folder_subdir_count" -> Res.string.sort_method_subfolder_count
        "folder_song_filename" -> Res.string.sort_method_filename
        "folder_song_album_artist" -> Res.string.sort_method_album_artist
        else -> error("Missing sort method label resource for methodKey=$methodKey")
    }

val LibraryTabId.titleRes: StringResource
    get() = when (this) {
        LibraryTabId.SONGS -> Res.string.library_tab_songs
        LibraryTabId.ALBUMS -> Res.string.library_tab_albums
        LibraryTabId.ARTISTS -> Res.string.library_tab_artists
        LibraryTabId.PLAYLISTS -> Res.string.library_tab_playlists
        LibraryTabId.FOLDERS -> Res.string.library_tab_folders
        LibraryTabId.LIKED -> Res.string.library_tab_liked
        LibraryTabId.GENRES -> Res.string.library_tab_genres
    }

fun LibraryTabId.symbol(): MaterialSymbol = when (this) {
    LibraryTabId.SONGS -> MaterialSymbols.MusicNote
    LibraryTabId.ALBUMS -> MaterialSymbols.Album
    LibraryTabId.ARTISTS -> MaterialSymbols.Artist
    LibraryTabId.PLAYLISTS -> MaterialSymbols.PlaylistPlay
    LibraryTabId.FOLDERS -> MaterialSymbols.Folder
    LibraryTabId.LIKED -> MaterialSymbols.Favorite
    LibraryTabId.GENRES -> MaterialSymbols.Category
}
