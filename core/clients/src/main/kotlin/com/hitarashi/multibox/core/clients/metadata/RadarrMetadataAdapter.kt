package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.internal.stringList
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

/**
 * Unauthenticated movie metadata adapter powered by Radarr's public metadata proxy
 * (`api.radarr.video`), returning TMDB/IMDb IDs, rich movie metadata, multi-source ratings,
 * and full-resolution poster/fanart URLs without requiring a user TMDB key.
 */
@Singleton
class RadarrMetadataAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    fun resolve(ids: MediaExternalIds): ResolvedMediaMetadata? {
        ids.tmdb?.trim()?.takeIf { it.isNotEmpty() }?.let { tmdb ->
            val obj = okHttpClient.executeJsonObject(
                Request.Builder().url("$BASE_URL/movie/$tmdb").get().build(),
                json
            ).getOrNull()
            if (obj != null) return parseMovieObject(obj, ids)
        }

        ids.imdb?.trim()?.takeIf { it.isNotEmpty() }?.let { imdb ->
            val text = okHttpClient.executeText(
                Request.Builder().url("$BASE_URL/movie/imdb/$imdb").get().build()
            ).getOrNull() ?: return null
            val first = runCatching { json.parseToJsonElement(text) as? JsonArray }
                .getOrNull()?.firstOrNull() as? JsonObject
            if (first != null) return parseMovieObject(first, ids)
        }

        return null
    }

    fun search(query: String, limit: Int = 10): List<MediaSearchHit> {
        val url = "$BASE_URL/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.trim())
            .build()
        val text = okHttpClient.executeText(Request.Builder().url(url).get().build()).getOrNull()
            ?: return emptyList()
        val arr = runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return arr.take(limit).mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val title = obj.strOrNull("Title") ?: return@mapNotNull null
            val tmdbId = (obj["TmdbId"] as? JsonPrimitive)?.intOrNull?.toString()
            val imdbId = obj.strOrNull("ImdbId")
            if (tmdbId == null && imdbId == null) return@mapNotNull null
            MediaSearchHit(
                type = VideoMediaType.MOVIE,
                title = title,
                releaseYear = (obj["Year"] as? JsonPrimitive)?.intOrNull,
                posterUrl = extractImage(obj["Images"] as? JsonArray, "Poster"),
                overview = obj.strOrNull("Overview"),
                ids = MediaExternalIds(tmdb = tmdbId, imdb = imdbId)
            )
        }
    }

    internal fun parseMovieObject(
        obj: JsonObject,
        fallbackIds: MediaExternalIds
    ): ResolvedMediaMetadata? {
        val title = obj.strOrNull("Title") ?: return null
        val images = obj["Images"] as? JsonArray
        val ratings = obj["MovieRatings"] as? JsonObject ?: obj["Ratings"] as? JsonObject
        val rating = extractRatingValue(ratings, "Imdb")
            ?: extractRatingValue(ratings, "Tmdb")
            ?: extractRatingValue(ratings, "Trakt")
        return ResolvedMediaMetadata(
            title = title,
            originalTitle = obj.strOrNull("OriginalTitle"),
            overview = obj.strOrNull("Overview"),
            releaseYear = (obj["Year"] as? JsonPrimitive)?.intOrNull,
            posterUrl = extractImage(images, "Poster"),
            backdropUrl = extractImage(images, "Fanart"),
            genres = obj.stringList("Genres"),
            rating = rating,
            status = obj.strOrNull("Status"),
            tmdbId = (obj["TmdbId"] as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.tmdb,
            imdbId = obj.strOrNull("ImdbId") ?: fallbackIds.imdb,
            anilistId = fallbackIds.anilist,
            malId = fallbackIds.mal,
            tvdbId = fallbackIds.tvdb
        )
    }

    private fun extractImage(images: JsonArray?, coverType: String): String? =
        images?.firstNotNullOfOrNull { elem ->
            val obj = elem as? JsonObject ?: return@firstNotNullOfOrNull null
            if (obj.strOrNull("CoverType").equals(coverType, ignoreCase = true)) {
                obj.strOrNull("Url")
            } else {
                null
            }
        }

    private fun extractRatingValue(ratingsObj: JsonObject?, sourceKey: String): Float? {
        val source = ratingsObj?.get(sourceKey) as? JsonObject ?: return null
        return (source["Value"] as? JsonPrimitive)?.doubleOrNull?.toFloat()
    }

    private companion object {
        const val BASE_URL = "https://api.radarr.video/v1"
    }
}
