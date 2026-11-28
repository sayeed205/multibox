package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedEpisodeMetadata
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.TmdbApiKeyProvider
import com.hitarashi.multibox.core.clients.TmdbImageUrlProvider
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TmdbMetadataAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val apiKeyProvider: TmdbApiKeyProvider,
    private val imageUrls: TmdbImageUrlProvider,
    private val json: Json
) {
    suspend fun resolve(
        type: VideoMediaType,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int>
    ): ResolvedMediaMetadata? {
        val token = apiKeyProvider.getApiKeyOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val tmdbId = ids.tmdb?.takeIf { it.isNotBlank() }
            ?: ids.imdb?.takeIf { it.isNotBlank() }?.let { findByImdb(it, type, token) }
            ?: return null

        val pathSegment = if (type == VideoMediaType.MOVIE) "movie" else "tv"
        val url = "$BASE_URL/$pathSegment/$tmdbId".toHttpUrl().newBuilder()
            .addQueryParameter("append_to_response", "external_ids")
            .addV3ApiKey(token)
            .build()
        val obj = okHttpClient.executeJsonObject(buildRequest(url, token), json).getOrNull() ?: return null

        val title = if (type == VideoMediaType.MOVIE) obj.strOrNull("title") else obj.strOrNull("name")
        title ?: return null
        val originalTitle = if (type == VideoMediaType.MOVIE) {
            obj.strOrNull("original_title")
        } else {
            obj.strOrNull("original_name")
        }
        val dateStr = if (type == VideoMediaType.MOVIE) {
            obj.strOrNull("release_date")
        } else {
            obj.strOrNull("first_air_date")
        }
        val externalIdsObj = obj["external_ids"] as? JsonObject
        val genres = (obj["genres"] as? JsonArray).orEmpty().mapNotNull {
            (it as? JsonObject)?.strOrNull("name")
        }
        val episodes = if (type.isEpisodic) {
            seasonsNeeded.filter { it >= 0 }.distinct().flatMap { season ->
                fetchSeasonEpisodes(tmdbId, season, token)
            }
        } else {
            emptyList()
        }

        return ResolvedMediaMetadata(
            title = title,
            originalTitle = originalTitle,
            overview = obj.strOrNull("overview"),
            releaseYear = dateStr?.take(4)?.toIntOrNull(),
            posterUrl = imageUrls.getPosterUrl(obj.strOrNull("poster_path")),
            backdropUrl = imageUrls.getBackdropUrl(obj.strOrNull("backdrop_path")),
            genres = genres,
            rating = (obj["vote_average"] as? JsonPrimitive)?.doubleOrNull?.toFloat(),
            status = obj.strOrNull("status"),
            totalEpisodes = (obj["number_of_episodes"] as? JsonPrimitive)?.intOrNull,
            tmdbId = tmdbId,
            imdbId = externalIdsObj?.strOrNull("imdb_id") ?: obj.strOrNull("imdb_id") ?: ids.imdb,
            anilistId = ids.anilist,
            malId = ids.mal,
            tvdbId = (externalIdsObj?.get("tvdb_id") as? JsonPrimitive)?.intOrNull?.toString() ?: ids.tvdb,
            episodes = episodes
        )
    }

    suspend fun search(query: String, type: VideoMediaType?): List<MediaSearchHit> {
        val token = apiKeyProvider.getApiKeyOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val endpoint = when (type) {
            VideoMediaType.MOVIE -> "search/movie"
            VideoMediaType.SHOW, VideoMediaType.ANIME -> "search/tv"
            null -> "search/multi"
        }
        val url = "$BASE_URL/$endpoint".toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .addV3ApiKey(token)
            .build()
        val obj = okHttpClient.executeJsonObject(buildRequest(url, token), json).getOrNull() ?: return emptyList()
        val results = obj["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { elem ->
            val item = elem as? JsonObject ?: return@mapNotNull null
            val mediaType = when (item.strOrNull("media_type")) {
                "movie" -> VideoMediaType.MOVIE
                "tv" -> VideoMediaType.SHOW
                null -> type ?: VideoMediaType.MOVIE
                else -> return@mapNotNull null
            }
            val hitTitle = if (mediaType == VideoMediaType.MOVIE) item.strOrNull("title") else item.strOrNull("name")
            val tmdbId = (item["id"] as? JsonPrimitive)?.intOrNull?.toString()
            if (hitTitle.isNullOrBlank() || tmdbId == null) return@mapNotNull null
            val dateStr = if (mediaType == VideoMediaType.MOVIE) item.strOrNull("release_date") else item.strOrNull("first_air_date")
            MediaSearchHit(
                type = mediaType,
                title = hitTitle,
                releaseYear = dateStr?.take(4)?.toIntOrNull(),
                posterUrl = imageUrls.getPosterUrl(item.strOrNull("poster_path"), targetWidthPx = 342),
                overview = item.strOrNull("overview"),
                ids = MediaExternalIds(tmdb = tmdbId)
            )
        }
    }

    private fun findByImdb(imdbId: String, type: VideoMediaType, token: String): String? {
        val url = "$BASE_URL/find/${imdbId.trim()}".toHttpUrl().newBuilder()
            .addQueryParameter("external_source", "imdb_id")
            .addV3ApiKey(token)
            .build()
        val root = okHttpClient.executeJsonObject(buildRequest(url, token), json).getOrNull() ?: return null
        val key = if (type == VideoMediaType.MOVIE) "movie_results" else "tv_results"
        val first = (root[key] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        return (first["id"] as? JsonPrimitive)?.intOrNull?.toString()
    }

    private fun fetchSeasonEpisodes(tmdbId: String, seasonNumber: Int, token: String): List<ResolvedEpisodeMetadata> {
        val url = "$BASE_URL/tv/$tmdbId/season/$seasonNumber".toHttpUrl().newBuilder()
            .addV3ApiKey(token)
            .build()
        val obj = okHttpClient.executeJsonObject(buildRequest(url, token), json).getOrNull() ?: return emptyList()
        val eps = obj["episodes"] as? JsonArray ?: return emptyList()
        return eps.mapNotNull { elem ->
            val epObj = elem as? JsonObject ?: return@mapNotNull null
            val epNum = (epObj["episode_number"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            ResolvedEpisodeMetadata(
                seasonNumber = seasonNumber,
                episodeNumber = epNum,
                episodeTitle = epObj.strOrNull("name"),
                overview = epObj.strOrNull("overview"),
                stillUrl = imageUrls.getStillUrl(epObj.strOrNull("still_path")),
                airDate = epObj.strOrNull("air_date"),
                runtimeMinutes = (epObj["runtime"] as? JsonPrimitive)?.intOrNull
            )
        }
    }

    private fun okhttp3.HttpUrl.Builder.addV3ApiKey(token: String) = apply {
        if (!token.startsWith("eyJ")) {
            addQueryParameter("api_key", token)
        }
    }

    private fun buildRequest(url: okhttp3.HttpUrl, token: String): Request =
        Request.Builder()
            .url(url)
            .apply {
                if (token.startsWith("eyJ")) {
                    header("Authorization", "Bearer $token")
                }
            }
            .get()
            .build()

    private companion object {
        const val BASE_URL = "https://api.themoviedb.org/3"
    }
}
