package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata

interface AppleMusicDeveloperTokenStore {
    suspend fun getValidToken(nowMs: Long = System.currentTimeMillis()): String?
    suspend fun saveToken(token: String, expiresAtMs: Long)
    suspend fun invalidateToken(token: String? = null)
}

fun interface AppleMusicStorefrontProvider {
    fun detectStorefront(): String?
}

interface AppleMusicCatalogClient {
    suspend fun getDeveloperToken(forceRefresh: Boolean = false): String
    suspend fun fetchSongsByIds(trackIds: List<String>): Map<String, AppleMusicTrackMetadata>
    fun resolveStorefrontCascade(): List<String>

    suspend fun searchSongMetadata(
        query: String,
        hintTokens: Set<String> = emptySet(),
        targetDurationSec: Int = 0
    ): AppleMusicTrackMetadata? = null
}
