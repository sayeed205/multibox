package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.ResolvedEpisodeMetadata
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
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
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CinemetaMetadataAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    fun resolve(type: VideoMediaType, imdbId: String, fallbackIds: MediaExternalIds): ResolvedMediaMetadata? {
        val cleanImdb = imdbId.trim().takeIf { it.isNotEmpty() } ?: return null
        val segment = if (type == VideoMediaType.MOVIE) "movie" else "series"
        val request = Request.Builder()
            .url("https://v3-cinemeta.strem.io/meta/$segment/$cleanImdb.json")
            .get()
            .build()
        val root = okHttpClient.executeJsonObject(request, json).getOrNull() ?: return null
        return parseResponse(root, fallbackIds)
    }

    internal fun parseResponse(root: JsonObject, fallbackIds: MediaExternalIds): ResolvedMediaMetadata? {
        val meta = root["meta"] as? JsonObject ?: return null
        val name = meta.strOrNull("name") ?: return null
        val year = meta.strOrNull("year")?.take(4)?.toIntOrNull()
            ?: meta.strOrNull("releaseInfo")?.take(4)?.toIntOrNull()
        val rating = meta.strOrNull("imdbRating")?.toFloatOrNull()
            ?: (meta["imdbRating"] as? JsonPrimitive)?.doubleOrNull?.toFloat()
        val episodes = (meta["videos"] as? JsonArray)?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val season = (obj["season"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val ep = (obj["episode"] as? JsonPrimitive)?.intOrNull
                ?: (obj["number"] as? JsonPrimitive)?.intOrNull
                ?: return@mapNotNull null
            ResolvedEpisodeMetadata(
                seasonNumber = season,
                episodeNumber = ep,
                episodeTitle = obj.strOrNull("name") ?: obj.strOrNull("title"),
                overview = obj.strOrNull("overview"),
                stillUrl = obj.strOrNull("thumbnail"),
                airDate = obj.strOrNull("released")?.take(10)
            )
        }.orEmpty()

        return ResolvedMediaMetadata(
            title = name,
            overview = meta.strOrNull("description"),
            releaseYear = year,
            posterUrl = meta.strOrNull("poster"),
            backdropUrl = meta.strOrNull("background"),
            genres = meta.stringList("genres"),
            rating = rating,
            status = meta.strOrNull("status"),
            totalEpisodes = episodes.size.takeIf { it > 0 },
            tmdbId = fallbackIds.tmdb,
            imdbId = meta.strOrNull("imdb_id") ?: fallbackIds.imdb,
            anilistId = fallbackIds.anilist,
            malId = fallbackIds.mal,
            tvdbId = fallbackIds.tvdb,
            episodes = episodes
        )
    }
}

@Singleton
class JikanMetadataAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    fun resolve(malId: String, fallbackIds: MediaExternalIds): ResolvedMediaMetadata? {
        val cleanMal = malId.trim().takeIf { it.isNotEmpty() } ?: return null
        val root = okHttpClient.executeJsonObject(
            Request.Builder().url("https://api.jikan.moe/v4/anime/$cleanMal").get().build(),
            json
        ).getOrNull() ?: return null
        val data = root["data"] as? JsonObject ?: return null
        val title = data.strOrNull("title_english") ?: data.strOrNull("title") ?: return null
        val images = (data["images"] as? JsonObject)?.get("jpg") as? JsonObject
        val genres = (data["genres"] as? JsonArray).orEmpty().mapNotNull {
            (it as? JsonObject)?.strOrNull("name")
        }
        return ResolvedMediaMetadata(
            title = title,
            originalTitle = data.strOrNull("title_japanese"),
            overview = data.strOrNull("synopsis"),
            releaseYear = (data["year"] as? JsonPrimitive)?.intOrNull,
            posterUrl = images?.strOrNull("large_image_url") ?: images?.strOrNull("image_url"),
            genres = genres,
            rating = (data["score"] as? JsonPrimitive)?.doubleOrNull?.toFloat(),
            status = data.strOrNull("status"),
            totalEpisodes = (data["episodes"] as? JsonPrimitive)?.intOrNull,
            tmdbId = fallbackIds.tmdb,
            imdbId = fallbackIds.imdb,
            anilistId = fallbackIds.anilist,
            malId = cleanMal,
            tvdbId = fallbackIds.tvdb,
            episodes = fetchEpisodes(cleanMal)
        )
    }

    fun fetchEpisodes(malId: String): List<ResolvedEpisodeMetadata> {
        val root = okHttpClient.executeJsonObject(
            Request.Builder().url("https://api.jikan.moe/v4/anime/${malId.trim()}/episodes").get().build(),
            json
        ).getOrNull() ?: return emptyList()
        val data = root["data"] as? JsonArray ?: return emptyList()
        return data.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val epNum = (obj["mal_id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            ResolvedEpisodeMetadata(
                seasonNumber = 1,
                episodeNumber = epNum,
                episodeTitle = obj.strOrNull("title") ?: obj.strOrNull("title_romanji"),
                airDate = obj.strOrNull("aired")?.take(10)
            )
        }
    }
}
