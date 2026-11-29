package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.internal.stringList
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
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
import java.util.Locale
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
        val poster = extractImage(images, "Poster")
        val fanart = extractImage(images, "Fanart")
        val banner = extractImage(images, "Banner")
        val logo = extractImage(images, "Clearlogo")
        val artworks = buildList {
            images?.forEach { elem ->
                val imgObj = elem as? JsonObject ?: return@forEach
                val url = imgObj.strOrNull("Url") ?: return@forEach
                val kind = when (imgObj.strOrNull("CoverType")?.lowercase(Locale.ROOT)) {
                    "poster" -> MediaArtworkKind.POSTER
                    "fanart" -> MediaArtworkKind.BACKDROP
                    "banner" -> MediaArtworkKind.BANNER
                    "clearlogo" -> MediaArtworkKind.LOGO
                    else -> null
                } ?: return@forEach
                add(MediaArtworkOption(kind = kind, source = "TMDb / Radarr", url = url))
            }
        }
        val resolvedTmdb = (obj["TmdbId"] as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.tmdb
        val resolvedImdb = obj.strOrNull("ImdbId") ?: fallbackIds.imdb
        val titleSlug = obj.strOrNull("TitleSlug")
        val providerRatings = buildList {
            fun addRating(sourceKey: String, providerId: String, pageUrl: String? = null, isPercent: Boolean = false) {
                val srcObj = ratings?.get(sourceKey) as? JsonObject ?: return
                val value = (srcObj["Value"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f } ?: return
                val votes = (srcObj["Votes"] as? JsonPrimitive)?.intOrNull
                val scoreText = if (isPercent) "${value.toInt()}%" else String.format(Locale.US, "%.1f", value)
                val normalized = if (isPercent) value / 10f else value
                add(MediaProviderRating(providerId, scoreText, normalized, votes, pageUrl))
            }
            addRating("Imdb", "imdb", resolvedImdb?.let { "https://www.imdb.com/title/$it/" })
            addRating("Tmdb", "tmdb", resolvedTmdb?.let { "https://www.themoviedb.org/movie/$it" })
            addRating(
                "Trakt",
                "trakt",
                (titleSlug ?: resolvedImdb)?.let { "https://trakt.tv/movies/$it" }
            )
            addRating(
                "RottenTomatoes",
                "rotten_tomatoes",
                "https://www.rottentomatoes.com/search?search=${title.replace(" ", "%20")}",
                isPercent = true
            )
            addRating(
                "Metacritic",
                "metacritic",
                "https://www.metacritic.com/search/${title.replace(" ", "%20")}/",
                isPercent = true
            )
        }
        return ResolvedMediaMetadata(
            title = title,
            originalTitle = obj.strOrNull("OriginalTitle"),
            overview = obj.strOrNull("Overview"),
            releaseYear = (obj["Year"] as? JsonPrimitive)?.intOrNull,
            posterUrl = poster,
            backdropUrl = fanart ?: banner,
            bannerUrl = banner ?: fanart,
            logoUrl = logo,
            genres = obj.stringList("Genres"),
            rating = rating,
            status = obj.strOrNull("Status"),
            tmdbId = (obj["TmdbId"] as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.tmdb,
            imdbId = obj.strOrNull("ImdbId") ?: fallbackIds.imdb,
            anilistId = fallbackIds.anilist,
            malId = fallbackIds.mal,
            tvdbId = fallbackIds.tvdb,
            providerRatings = providerRatings,
            artworkOptions = artworks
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
