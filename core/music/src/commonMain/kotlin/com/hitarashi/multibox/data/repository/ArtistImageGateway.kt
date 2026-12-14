package com.hitarashi.multibox.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

interface ArtistImageGateway {
    val folderArtworkRevision: StateFlow<Long>
        get() = DEFAULT_REVISION

    suspend fun getArtistImageUrl(artistName: String, artistId: Long): String?
    suspend fun getEffectiveArtistImageUrl(artistId: Long, artistName: String): String?
    suspend fun getFolderArtistImageUrl(artistId: Long, artistName: String): String? = null
    suspend fun prefetchArtistImages(artists: List<Pair<Long, String>>) {}
    suspend fun setCustomArtistImageFromUri(artistId: Long, sourceUriString: String): String? = null
    suspend fun clearCustomArtistImage(artistId: Long) {}

    companion object {
        private val DEFAULT_REVISION = MutableStateFlow(0L)
    }
}
