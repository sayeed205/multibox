package com.hitarashi.multibox.data.model

import androidx.annotation.StringRes
import com.hitarashi.multibox.R

@get:StringRes
val SortOption.methodLabelRes: Int
    get() = when (methodKey) {
        "song_default_order" -> R.string.sort_method_default_order
        "song_title", "album_title", "liked_title", "folder_song_title" -> R.string.sort_method_title
        "song_artist", "album_artist", "liked_artist", "folder_song_artist" -> R.string.sort_method_artist
        "song_album", "liked_album", "folder_song_album" -> R.string.sort_method_album
        "song_date_added", "album_date_added", "folder_song_date_added" -> R.string.sort_method_date_added
        "song_date_modified", "folder_song_date_modified" -> R.string.sort_method_date_modified
        "song_duration", "folder_song_duration" -> R.string.sort_method_duration
        "album_release_year" -> R.string.sort_method_release_year
        "album_size", "folder_song_count", "genre_song_count" -> R.string.sort_method_song_count
        "artist_name", "playlist_name", "folder_name", "genre_name" -> R.string.sort_method_name
        "artist_num_songs" -> R.string.sort_method_num_songs
        "playlist_date_created" -> R.string.sort_method_date_created
        "liked_date_liked" -> R.string.sort_method_date_liked
        "folder_subdir_count" -> R.string.sort_method_subfolder_count
        "folder_song_filename" -> R.string.sort_method_filename
        "folder_song_album_artist" -> R.string.sort_method_album_artist
        else -> error("Missing sort method label resource for methodKey=$methodKey")
    }
