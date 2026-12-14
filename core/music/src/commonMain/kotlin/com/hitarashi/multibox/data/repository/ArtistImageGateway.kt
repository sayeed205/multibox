package com.hitarashi.multibox.data.repository

interface ArtistImageGateway {
    suspend fun getArtistImageUrl(artistName: String, artistId: Long): String?
    suspend fun getEffectiveArtistImageUrl(artistId: Long, artistName: String): String?
    suspend fun setCustomArtistImageFromUri(artistId: Long, sourceUriString: String): String? = null
    suspend fun clearCustomArtistImage(artistId: Long) {}
}
