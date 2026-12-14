package com.hitarashi.multibox.shared.presentation.viewmodel

import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.Song

interface PlaylistPlatformGateway {
    suspend fun saveCoverImage(
        imageUri: String,
        uniqueId: String,
        cropScale: Float,
        cropPanX: Float,
        cropPanY: Float
    ): String?

    fun deleteManagedCoverImage(path: String)

    suspend fun parseM3u(uri: String): Pair<String, List<String>>

    suspend fun exportM3u(playlist: Playlist, songs: List<Song>, uri: String)

    suspend fun exportPlaylistsAsM3u(playlistsWithSongs: List<Pair<Playlist, List<Song>>>)

    suspend fun showMessage(message: String)
}

object DefaultPlaylistPlatformGateway : PlaylistPlatformGateway {
    override suspend fun saveCoverImage(
        imageUri: String,
        uniqueId: String,
        cropScale: Float,
        cropPanX: Float,
        cropPanY: Float
    ): String? = null

    override fun deleteManagedCoverImage(path: String) = Unit

    override suspend fun parseM3u(uri: String): Pair<String, List<String>> = "Imported" to emptyList()

    override suspend fun exportM3u(playlist: Playlist, songs: List<Song>, uri: String) = Unit

    override suspend fun exportPlaylistsAsM3u(playlistsWithSongs: List<Pair<Playlist, List<Song>>>) = Unit

    override suspend fun showMessage(message: String) = Unit
}
