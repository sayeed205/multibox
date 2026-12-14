package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicCatalogSearchResults
import com.hitarashi.multibox.core.model.applemusic.AppleMusicChartsResult
import com.hitarashi.multibox.core.model.applemusic.AppleMusicCuratorDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicGenre
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicStationDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

interface AppleMusicDeveloperTokenStore {
    @OptIn(ExperimentalTime::class)
    suspend fun getValidToken(nowMs: Long = Clock.System.now().toEpochMilliseconds()): String?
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

    suspend fun searchCatalog(
        query: String,
        limit: Int = 15
    ): AppleMusicCatalogSearchResults = AppleMusicCatalogSearchResults()

    suspend fun fetchAlbumDetail(
        albumId: String,
        preferredStorefront: String? = null
    ): AppleMusicAlbumDetail? = null

    suspend fun fetchArtistDetail(
        artistId: String,
        preferredStorefront: String? = null
    ): AppleMusicArtistDetail? = null

    suspend fun fetchPlaylistDetail(
        playlistId: String,
        preferredStorefront: String? = null
    ): AppleMusicPlaylistDetail? = null

    suspend fun fetchCuratorDetail(
        curatorId: String,
        preferredStorefront: String? = null
    ): AppleMusicCuratorDetail? = null

    suspend fun fetchCharts(
        genreId: String? = null,
        limit: Int = 20,
        preferredStorefront: String? = null
    ): AppleMusicChartsResult = AppleMusicChartsResult()

    suspend fun fetchGenres(
        preferredStorefront: String? = null
    ): List<AppleMusicGenre> = emptyList()

    suspend fun fetchStationDetail(
        stationId: String,
        preferredStorefront: String? = null
    ): AppleMusicStationDetail? = null
}
