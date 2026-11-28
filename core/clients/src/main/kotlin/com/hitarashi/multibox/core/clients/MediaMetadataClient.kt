package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType

data class ResolvedEpisodeMetadata(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String? = null,
    val overview: String? = null,
    val stillUrl: String? = null,
    val airDate: String? = null,
    val runtimeMinutes: Int? = null
)

data class ResolvedMediaMetadata(
    val title: String,
    val originalTitle: String? = null,
    val overview: String? = null,
    val releaseYear: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val genres: List<String> = emptyList(),
    val rating: Float? = null,
    val status: String? = null,
    val totalEpisodes: Int? = null,
    val tmdbId: String? = null,
    val imdbId: String? = null,
    val anilistId: String? = null,
    val malId: String? = null,
    val tvdbId: String? = null,
    val episodes: List<ResolvedEpisodeMetadata> = emptyList()
)

data class MediaSearchHit(
    val type: VideoMediaType,
    val title: String,
    val releaseYear: Int? = null,
    val posterUrl: String? = null,
    val overview: String? = null,
    val ids: MediaExternalIds
)

/**
 * Port exposing optional TMDB v3 API key or Read Access Token stored in user preferences.
 */
fun interface TmdbApiKeyProvider {
    suspend fun getApiKeyOrNull(): String?
}

/**
 * Width-bucket TMDB image URL builder adapted cleanly from `chrisbanes/tivi`.
 */
class TmdbImageUrlProvider(
    private val baseImageUrl: String = "https://image.tmdb.org/t/p/",
    private val posterSizes: List<String> = listOf("w92", "w154", "w185", "w342", "w500", "w780", "original"),
    private val backdropSizes: List<String> = listOf("w300", "w780", "w1280", "original"),
    private val stillSizes: List<String> = listOf("w92", "w185", "w300", "w500", "original")
) {
    fun getPosterUrl(path: String?, targetWidthPx: Int = 500): String? =
        buildUrl(path, posterSizes, targetWidthPx)

    fun getBackdropUrl(path: String?, targetWidthPx: Int = 1280): String? =
        buildUrl(path, backdropSizes, targetWidthPx)

    fun getStillUrl(path: String?, targetWidthPx: Int = 500): String? =
        buildUrl(path, stillSizes, targetWidthPx)

    private fun buildUrl(path: String?, sizes: List<String>, targetWidthPx: Int): String? {
        val cleanPath = path?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: return null
        val normalizedPath = if (cleanPath.startsWith("/")) cleanPath else "/$cleanPath"
        val size = selectBucket(sizes, targetWidthPx)
        return "$baseImageUrl$size$normalizedPath"
    }

    private fun selectBucket(sizes: List<String>, targetWidthPx: Int): String {
        var previousSize: String? = null
        var previousWidth = 0
        for (size in sizes) {
            val width = WIDTH_REGEX.matchEntire(size)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: continue
            if (width >= targetWidthPx) {
                if (previousSize != null && targetWidthPx <= (previousWidth + width) / 2) {
                    return previousSize
                }
                return size
            }
            previousSize = size
            previousWidth = width
        }
        return previousSize ?: sizes.last()
    }

    private companion object {
        val WIDTH_REGEX = Regex("w(\\d+)")
    }
}

/**
 * Deep seam for movie/show/anime metadata lookup across TMDB, AniList, Cinemeta, and Jikan.
 * Callers depend only on these two operations and never handle API keys, retries, or schemas.
 */
interface MediaMetadataClient {
    suspend fun resolveMedia(
        type: VideoMediaType,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int> = setOf(1)
    ): Result<ResolvedMediaMetadata?>

    suspend fun searchTitles(
        query: String,
        type: VideoMediaType? = null
    ): Result<List<MediaSearchHit>>
}
