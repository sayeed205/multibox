package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedEpisodeMetadata
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.internal.stringList
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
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
 * Public Trakt v2 metadata client using `extended=full` (overview, IDs, ratings, season episodes,
 * and cached-required WebP `images` payloads). Works with a Trakt `client_id` alone — no user
 * OAuth login and no TMDB API key required.
 */
@Singleton
class TraktMetadataAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val clientIdProvider: TraktClientIdProvider,
    private val json: Json
) {
    fun resolve(
        type: VideoMediaType,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int>
    ): ResolvedMediaMetadata? {
        val clientId = clientIdProvider.getClientId().trim().takeIf { it.isNotEmpty() } ?: return null
        val isMovie = type == VideoMediaType.MOVIE
        val pathSegment = if (isMovie) "movies" else "shows"

        val obj = findMediaObject(ids, isMovie, clientId) ?: return null
        val parsed = parseMediaObject(obj, isMovie, ids) ?: return null
        if (isMovie || seasonsNeeded.isEmpty()) return parsed

        val slugOrId = (obj["ids"] as? JsonObject)?.let { idObj ->
            idObj.strOrNull("slug") ?: (idObj["trakt"] as? JsonPrimitive)?.intOrNull?.toString()
        } ?: parsed.imdbId ?: return parsed

        val seasons = fetchShowSeasons(slugOrId, clientId)
        val episodes = seasonsNeeded.sorted().flatMap { season ->
            fetchSeasonEpisodes(slugOrId, season, clientId)
        }
        return parsed.copy(episodes = episodes, seasons = seasons)
    }

    fun search(query: String, type: VideoMediaType?, limit: Int = 10): List<MediaSearchHit> {
        val clientId = clientIdProvider.getClientId().trim().takeIf { it.isNotEmpty() } ?: return emptyList()
        val typeParam = when (type) {
            VideoMediaType.MOVIE -> "movie"
            VideoMediaType.SHOW, VideoMediaType.ANIME -> "show"
            null -> "movie,show"
        }
        val url = "$API_BASE/search/$typeParam".toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("extended", "full")
            .addQueryParameter("limit", limit.toString())
            .build()
        val text = okHttpClient.executeText(traktGet(url.toString(), clientId)).getOrNull()
            ?: return emptyList()
        val arr = runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull()
            ?: return emptyList()

        return arr.mapNotNull { elem ->
            val wrapper = elem as? JsonObject ?: return@mapNotNull null
            val hitType = wrapper.strOrNull("type")
            val isMovie = hitType == "movie"
            val itemObj = wrapper[if (isMovie) "movie" else "show"] as? JsonObject ?: return@mapNotNull null
            val title = itemObj.strOrNull("title") ?: return@mapNotNull null
            val ids = parseIds(itemObj["ids"] as? JsonObject)
            val poster = extractFirstImage(itemObj["images"] as? JsonObject, "poster")
            MediaSearchHit(
                type = if (isMovie) VideoMediaType.MOVIE else VideoMediaType.SHOW,
                title = title,
                releaseYear = (itemObj["year"] as? JsonPrimitive)?.intOrNull,
                posterUrl = poster,
                overview = itemObj.strOrNull("overview"),
                ids = ids
            )
        }
    }

    private fun findMediaObject(
        ids: MediaExternalIds,
        isMovie: Boolean,
        clientId: String
    ): JsonObject? {
        val segment = if (isMovie) "movies" else "shows"
        val expectedKey = if (isMovie) "movie" else "show"

        ids.imdb?.takeIf { it.isNotBlank() }?.let { imdb ->
            okHttpClient.executeJsonObject(
                traktGet("$API_BASE/$segment/${imdb.trim()}?extended=full", clientId),
                json
            ).getOrNull()?.let { return it }
        }

        val lookupPairs = listOfNotNull(
            ids.tmdb?.takeIf { it.isNotBlank() }?.let { "tmdb" to it.trim() },
            ids.tvdb?.takeIf { it.isNotBlank() }?.let { "tvdb" to it.trim() }
        )
        for ((idType, value) in lookupPairs) {
            val url = "$API_BASE/search/$idType/$value".toHttpUrl().newBuilder()
                .addQueryParameter("type", expectedKey)
                .addQueryParameter("extended", "full")
                .build()
            val text = okHttpClient.executeText(traktGet(url.toString(), clientId)).getOrNull()
                ?: continue
            val arr = runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull()
                ?: continue
            val matched = (arr.firstOrNull() as? JsonObject)?.get(expectedKey) as? JsonObject
            if (matched != null) return matched
        }
        return null
    }

    internal fun parseMediaObject(
        obj: JsonObject,
        isMovie: Boolean,
        fallbackIds: MediaExternalIds
    ): ResolvedMediaMetadata? {
        val title = obj.strOrNull("title") ?: return null
        val ids = parseIds(obj["ids"] as? JsonObject)
        val imagesObj = obj["images"] as? JsonObject
        val genres = obj.stringList("genres").map { g ->
            g.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
        val poster = extractFirstImage(imagesObj, "poster")
        val fanart = extractFirstImage(imagesObj, "fanart")
        val banner = extractFirstImage(imagesObj, "banner")
        val logo = extractFirstImage(imagesObj, "logo")
        val thumb = extractFirstImage(imagesObj, "thumb")
        val ratingVal = (obj["rating"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
        val votes = (obj["votes"] as? JsonPrimitive)?.intOrNull
        val artworks = buildList {
            fun addAll(key: String, kind: MediaArtworkKind) {
                extractAllImages(imagesObj, key).forEach { url ->
                    add(MediaArtworkOption(kind = kind, source = "Trakt", url = url))
                }
            }
            addAll("poster", MediaArtworkKind.POSTER)
            addAll("fanart", MediaArtworkKind.BACKDROP)
            addAll("banner", MediaArtworkKind.BANNER)
            addAll("logo", MediaArtworkKind.LOGO)
            addAll("thumb", MediaArtworkKind.THUMB)
        }
        val slugOrId = (obj["ids"] as? JsonObject)?.let { idObj ->
            idObj.strOrNull("slug") ?: (idObj["trakt"] as? JsonPrimitive)?.intOrNull?.toString()
        }
        val traktUrl = slugOrId?.let { slug ->
            "https://trakt.tv/${if (isMovie) "movies" else "shows"}/$slug"
        }
        val ratings = ratingVal?.let { r ->
            listOf(
                MediaProviderRating(
                    provider = "trakt",
                    scoreText = String.format(Locale.US, "%.1f", r),
                    normalizedTenScale = r,
                    voteCount = votes,
                    pageUrl = traktUrl
                )
            )
        }.orEmpty()
        return ResolvedMediaMetadata(
            title = title,
            overview = obj.strOrNull("overview"),
            releaseYear = (obj["year"] as? JsonPrimitive)?.intOrNull,
            posterUrl = poster,
            backdropUrl = fanart ?: banner,
            bannerUrl = banner ?: fanart,
            logoUrl = logo,
            thumbUrl = thumb,
            genres = genres,
            rating = ratingVal,
            status = obj.strOrNull("status"),
            totalEpisodes = if (!isMovie) (obj["aired_episodes"] as? JsonPrimitive)?.intOrNull else null,
            tmdbId = ids.tmdb ?: fallbackIds.tmdb,
            imdbId = ids.imdb ?: fallbackIds.imdb,
            anilistId = fallbackIds.anilist,
            malId = fallbackIds.mal,
            tvdbId = ids.tvdb ?: fallbackIds.tvdb,
            providerRatings = ratings,
            artworkOptions = artworks
        )
    }

    internal fun parseSeasonEpisodes(episodesJson: String): List<ResolvedEpisodeMetadata> {
        val arr = runCatching { json.parseToJsonElement(episodesJson) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val season = (obj["season"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val ep = (obj["number"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val still = extractFirstImage(obj["images"] as? JsonObject, "screenshot")
            val airDate = (obj.strOrNull("first_aired") ?: obj.strOrNull("released"))?.take(10)
            val epRating = (obj["rating"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            ResolvedEpisodeMetadata(
                seasonNumber = season,
                episodeNumber = ep,
                episodeTitle = obj.strOrNull("title"),
                overview = obj.strOrNull("overview"),
                stillUrl = still,
                airDate = airDate,
                runtimeMinutes = (obj["runtime"] as? JsonPrimitive)?.intOrNull,
                rating = epRating
            )
        }
    }

    private fun fetchShowSeasons(
        slugOrId: String,
        clientId: String
    ): List<MediaSeasonMetadata> {
        val url = "$API_BASE/shows/$slugOrId/seasons?extended=full"
        val text = okHttpClient.executeText(traktGet(url, clientId)).getOrNull() ?: return emptyList()
        val arr = runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val seasonNum = (obj["number"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val imagesObj = obj["images"] as? JsonObject
            val artworks = buildList {
                extractAllImages(imagesObj, "poster").forEach {
                    add(MediaArtworkOption(MediaArtworkKind.POSTER, "Trakt", it))
                }
                extractAllImages(imagesObj, "thumb").forEach {
                    add(MediaArtworkOption(MediaArtworkKind.BANNER, "Trakt", it))
                }
            }
            val ratingVal = (obj["rating"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            val votes = (obj["votes"] as? JsonPrimitive)?.intOrNull
            val ratings = ratingVal?.let { r ->
                listOf(
                    MediaProviderRating(
                        provider = "trakt",
                        scoreText = String.format(Locale.US, "%.1f", r),
                        normalizedTenScale = r,
                        voteCount = votes,
                        pageUrl = "https://trakt.tv/shows/$slugOrId/seasons/$seasonNum"
                    )
                )
            }.orEmpty()
            val airedCount = (obj["aired_episodes"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
                ?: (obj["episode_count"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
            MediaSeasonMetadata(
                seasonNumber = seasonNum,
                name = obj.strOrNull("title"),
                overview = obj.strOrNull("overview"),
                posterUrl = artworks.firstOrNull { it.kind == MediaArtworkKind.POSTER }?.url,
                bannerUrl = artworks.firstOrNull { it.kind == MediaArtworkKind.BANNER }?.url,
                airDate = obj.strOrNull("first_aired")?.take(10),
                rating = ratingVal,
                episodeCount = airedCount,
                providerRatings = ratings,
                artworkOptions = artworks
            )
        }
    }

    private fun fetchSeasonEpisodes(
        slugOrId: String,
        season: Int,
        clientId: String
    ): List<ResolvedEpisodeMetadata> {
        val url = "$API_BASE/shows/$slugOrId/seasons/$season?extended=full"
        val text = okHttpClient.executeText(traktGet(url, clientId)).getOrNull() ?: return emptyList()
        return parseSeasonEpisodes(text)
    }

    private fun parseIds(idsObj: JsonObject?): MediaExternalIds = MediaExternalIds(
        tmdb = (idsObj?.get("tmdb") as? JsonPrimitive)?.intOrNull?.toString(),
        imdb = idsObj?.strOrNull("imdb"),
        tvdb = (idsObj?.get("tvdb") as? JsonPrimitive)?.intOrNull?.toString()
    )

    private fun extractAllImages(imagesObj: JsonObject?, key: String): List<String> {
        val arr = imagesObj?.get(key) as? JsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val raw = (elem as? JsonPrimitive)?.content?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                ?: return@mapNotNull null
            if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        }
    }

    private fun extractFirstImage(imagesObj: JsonObject?, key: String): String? =
        extractAllImages(imagesObj, key).firstOrNull()

    private fun traktGet(url: String, clientId: String): Request = Request.Builder()
        .url(url)
        .header("Content-Type", "application/json")
        .header("trakt-api-version", "2")
        .header("trakt-api-key", clientId)
        .get()
        .build()

    private companion object {
        const val API_BASE = "https://api.trakt.tv"
    }
}
