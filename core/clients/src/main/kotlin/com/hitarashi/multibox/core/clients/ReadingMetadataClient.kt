package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType

data class ResolvedReadingMetadata(
    val title: String,
    val originalTitle: String? = null,
    val alternativeTitles: List<String> = emptyList(),
    val overview: String? = null,
    val releaseYear: Int? = null,
    val endYear: Int? = null,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val authors: List<String> = emptyList(),
    val artists: List<String> = emptyList(),
    val publishers: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val status: String? = null,
    val chaptersCount: Int? = null,
    val volumesCount: Int? = null,
    val rating: Float? = null,
    val recommendedDirection: ReadingDirection? = null,
    val ids: MediaExternalIds = MediaExternalIds(),
    val providerRatings: List<MediaProviderRating> = emptyList(),
    val artworkOptions: List<MediaArtworkOption> = emptyList(),
    val chapterTitles: Map<String, String> = emptyMap()
)

data class ReadingSearchHit(
    val type: ReadingMediaType,
    val title: String,
    val releaseYear: Int? = null,
    val coverUrl: String? = null,
    val overview: String? = null,
    val authors: List<String> = emptyList(),
    val chaptersCount: Int? = null,
    val volumesCount: Int? = null,
    val rating: Float? = null,
    val ids: MediaExternalIds
)

/** Optional ComicVine API key provider for Western comics metadata. */
fun interface ComicVineApiKeyProvider {
    fun getApiKey(): String
}

data class MetronCredentials(
    val username: String = "",
    val password: String = ""
) {
    val isConfigured: Boolean
        get() = username.isNotBlank() && password.isNotBlank()
}

/** Optional Metron API credentials provider for Western comics metadata. */
fun interface MetronCredentialsProvider {
    fun getCredentials(): MetronCredentials
}

/**
 * Deep seam for manga/manhwa/manhua/webtoon/comic/novel metadata resolution & search across
 * AniList, MangaDex, MangaUpdates, Jikan (MAL), Kitsu, OpenLibrary, ComicVine, and Metron.
 */
interface ReadingMetadataClient {
    suspend fun resolveReading(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        titleHint: String? = null
    ): Result<ResolvedReadingMetadata?>

    suspend fun searchReadings(
        query: String,
        type: ReadingMediaType? = null
    ): Result<List<ReadingSearchHit>>
}
