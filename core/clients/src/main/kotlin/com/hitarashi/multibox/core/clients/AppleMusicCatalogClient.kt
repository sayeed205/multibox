package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata

/**
 * Port for persisting and invalidating the scraped Apple Music MusicKit developer JWT.
 */
interface AppleMusicDeveloperTokenStore {
    suspend fun getValidToken(nowMs: Long = System.currentTimeMillis()): String?
    suspend fun saveToken(token: String, expiresAtMs: Long)
    suspend fun invalidateToken(token: String? = null)
}

/**
 * Port for detecting the user's preferred Apple Music 2-letter storefront code (e.g. `in`, `us`).
 */
fun interface AppleMusicStorefrontProvider {
    fun detectStorefront(): String?
}

/**
 * Deep-module interface for Apple Music catalog metadata lookup via MusicKit web scraping and
 * `amp-api.music.apple.com` batch endpoints with storefront cascade fallback.
 */
interface AppleMusicCatalogClient {
    suspend fun getDeveloperToken(forceRefresh: Boolean = false): String
    suspend fun fetchSongsByIds(trackIds: List<String>): Map<String, AppleMusicTrackMetadata>
    fun resolveStorefrontCascade(): List<String>
}
