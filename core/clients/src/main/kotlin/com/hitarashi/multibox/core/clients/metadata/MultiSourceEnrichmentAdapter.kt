package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.ResolvedEpisodeMetadata
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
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

data class EnrichedSupplementalData(
    val ratings: List<MediaProviderRating> = emptyList(),
    val artworks: List<MediaArtworkOption> = emptyList(),
    val episodes: List<ResolvedEpisodeMetadata> = emptyList(),
    val logoUrl: String? = null,
    val bannerUrl: String? = null,
    val thumbUrl: String? = null,
    val endYear: Int? = null,
    val isOngoing: Boolean = false
)

/**
 * Fetches supplemental show/anime/movie ratings, per-episode ratings, and multi-type artworks
 * (banner, clearlogo, poster, backdrop, thumb) across Cinemeta (IMDb/Metahub), TVmaze,
 * Jikan (MyAnimeList), and Kitsu in parallel without requiring extra user API keys.
 */
@Singleton
class MultiSourceEnrichmentAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun enrich(
        type: VideoMediaType,
        title: String,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int>
    ): EnrichedSupplementalData = coroutineScope {
        val cinemetaDeferred = async {
            withTimeoutOrNull(4_500L) { fetchCinemeta(type, ids.imdb) }
        }
        val tvMazeDeferred = async {
            if (type == VideoMediaType.MOVIE) null
            else withTimeoutOrNull(4_500L) { fetchTvMaze(ids.imdb, ids.tvdb) }
        }
        val jikanDeferred = async {
            val mal = ids.mal?.trim()?.takeIf { it.isNotEmpty() }
            if (type == VideoMediaType.ANIME && mal != null) {
                withTimeoutOrNull(4_500L) { fetchJikan(mal) }
            } else {
                null
            }
        }
        val kitsuDeferred = async {
            if (type == VideoMediaType.ANIME && title.isNotBlank()) {
                withTimeoutOrNull(4_500L) { fetchKitsu(title) }
            } else {
                null
            }
        }

        val parts = listOfNotNull(
            cinemetaDeferred.await(),
            tvMazeDeferred.await(),
            jikanDeferred.await(),
            kitsuDeferred.await()
        )
        if (parts.isEmpty()) return@coroutineScope EnrichedSupplementalData()

        val allRatings = parts.flatMap { it.ratings }.distinctBy { it.provider }
        val allArtworks = parts.flatMap { it.artworks }.distinctBy { "${it.kind.wireValue}|${it.url}" }
        val mergedEpisodes = mergeEpisodeMetadata(parts.map { it.episodes })
        return@coroutineScope EnrichedSupplementalData(
            ratings = allRatings,
            artworks = allArtworks,
            episodes = mergedEpisodes,
            logoUrl = parts.firstNotNullOfOrNull { it.logoUrl },
            bannerUrl = parts.firstNotNullOfOrNull { it.bannerUrl },
            thumbUrl = parts.firstNotNullOfOrNull { it.thumbUrl },
            endYear = parts.mapNotNull { it.endYear }.maxOrNull(),
            isOngoing = parts.any { it.isOngoing }
        )
    }

    private fun fetchCinemeta(type: VideoMediaType, imdbId: String?): EnrichedSupplementalData? {
        val cleanImdb = imdbId?.trim()?.takeIf { it.startsWith("tt") } ?: return null
        val segment = if (type == VideoMediaType.MOVIE) "movie" else "series"
        val obj = okHttpClient.executeJsonObject(
            Request.Builder().url("https://v3-cinemeta.strem.io/meta/$segment/$cleanImdb.json").get().build(),
            json
        ).getOrNull() ?: return null
        val meta = obj["meta"] as? JsonObject ?: return null

        val ratings = buildList {
            val imdbScore = meta.strOrNull("imdbRating")?.toFloatOrNull()?.takeIf { it > 0f }
            if (imdbScore != null) {
                add(
                    MediaProviderRating(
                        provider = "imdb",
                        scoreText = String.format(Locale.US, "%.1f", imdbScore),
                        normalizedTenScale = imdbScore,
                        pageUrl = "https://www.imdb.com/title/$cleanImdb/"
                    )
                )
            }
        }
        val logo = meta.strOrNull("logo")
        val poster = meta.strOrNull("poster")
        val background = meta.strOrNull("background")
        val artworks = buildList {
            poster?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "IMDb / Metahub", it)) }
            background?.let { add(MediaArtworkOption(MediaArtworkKind.BACKDROP, "IMDb / Metahub", it)) }
            logo?.let { add(MediaArtworkOption(MediaArtworkKind.LOGO, "IMDb / Metahub", it)) }
        }
        val episodes = (meta["videos"] as? JsonArray)?.mapNotNull { elem ->
            val v = elem as? JsonObject ?: return@mapNotNull null
            val season = (v["season"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val ep = (v["episode"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val ratingVal = v.strOrNull("rating")?.toFloatOrNull()?.takeIf { it > 0f }
                ?: (v["rating"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            ResolvedEpisodeMetadata(
                seasonNumber = season,
                episodeNumber = ep,
                episodeTitle = v.strOrNull("name"),
                overview = v.strOrNull("overview") ?: v.strOrNull("description"),
                stillUrl = v.strOrNull("thumbnail"),
                airDate = v.strOrNull("released")?.take(10),
                rating = ratingVal
            )
        }.orEmpty()

        return EnrichedSupplementalData(
            ratings = ratings,
            artworks = artworks,
            episodes = episodes,
            logoUrl = logo
        )
    }

    private fun fetchTvMaze(imdbId: String?, tvdbId: String?): EnrichedSupplementalData? {
        val lookupUrl = when {
            !imdbId.isNullOrBlank() -> "https://api.tvmaze.com/lookup/shows?imdb=${imdbId.trim()}"
            !tvdbId.isNullOrBlank() -> "https://api.tvmaze.com/lookup/shows?thetvdb=${tvdbId.trim()}"
            else -> return null
        }
        val showObj = okHttpClient.executeJsonObject(
            Request.Builder().url(lookupUrl).get().build(),
            json
        ).getOrNull() ?: return null
        val showId = (showObj["id"] as? JsonPrimitive)?.intOrNull ?: return null
        val score = ((showObj["rating"] as? JsonObject)?.get("average") as? JsonPrimitive)
            ?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
        val imgObj = showObj["image"] as? JsonObject
        val poster = imgObj?.strOrNull("original") ?: imgObj?.strOrNull("medium")
        val showUrl = showObj.strOrNull("url") ?: "https://www.tvmaze.com/shows/$showId"
        val tvMazeStatus = showObj.strOrNull("status")
        val tvMazeEnded = showObj.strOrNull("ended")?.take(4)?.toIntOrNull()
        val ongoing = tvMazeStatus.equals("Running", ignoreCase = true) ||
            tvMazeStatus.equals("In Development", ignoreCase = true)
        val artworks = listOfNotNull(
            poster?.let { MediaArtworkOption(MediaArtworkKind.POSTER, "TVmaze", it) }
        )
        val ratings = listOfNotNull(
            score?.let {
                MediaProviderRating(
                    provider = "tvmaze",
                    scoreText = String.format(Locale.US, "%.1f", it),
                    normalizedTenScale = it,
                    pageUrl = showUrl
                )
            }
        )

        val epsText = okHttpClient.executeText(
            Request.Builder().url("https://api.tvmaze.com/shows/$showId/episodes").get().build()
        ).getOrNull()
        val epsArr = epsText?.let { runCatching { json.parseToJsonElement(it) as? JsonArray }.getOrNull() }
        val episodes = epsArr?.mapNotNull { elem ->
            val e = elem as? JsonObject ?: return@mapNotNull null
            val season = (e["season"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val number = (e["number"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val epScore = ((e["rating"] as? JsonObject)?.get("average") as? JsonPrimitive)
                ?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            val epImg = (e["image"] as? JsonObject)?.let { it.strOrNull("original") ?: it.strOrNull("medium") }
            ResolvedEpisodeMetadata(
                seasonNumber = season,
                episodeNumber = number,
                episodeTitle = e.strOrNull("name"),
                stillUrl = epImg,
                airDate = e.strOrNull("airdate")?.take(10),
                runtimeMinutes = (e["runtime"] as? JsonPrimitive)?.intOrNull,
                rating = epScore
            )
        }.orEmpty()

        return EnrichedSupplementalData(
            ratings = ratings,
            artworks = artworks,
            episodes = episodes,
            endYear = if (ongoing) null else tvMazeEnded,
            isOngoing = ongoing
        )
    }

    private fun fetchJikan(malId: String): EnrichedSupplementalData? {
        val obj = okHttpClient.executeJsonObject(
            Request.Builder().url("https://api.jikan.moe/v4/anime/$malId").get().build(),
            json
        ).getOrNull()
        val data = obj?.get("data") as? JsonObject
        val malScore = (data?.get("score") as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
        val scoredBy = (data?.get("scored_by") as? JsonPrimitive)?.intOrNull
        val ratings = listOfNotNull(
            malScore?.let {
                MediaProviderRating(
                    provider = "mal",
                    scoreText = String.format(Locale.US, "%.2f", it),
                    normalizedTenScale = it,
                    voteCount = scoredBy,
                    pageUrl = "https://myanimelist.net/anime/$malId"
                )
            }
        )

        val epsRoot = okHttpClient.executeJsonObject(
            Request.Builder().url("https://api.jikan.moe/v4/anime/$malId/episodes?page=1").get().build(),
            json
        ).getOrNull()
        val episodes = (epsRoot?.get("data") as? JsonArray)?.mapNotNull { elem ->
            val e = elem as? JsonObject ?: return@mapNotNull null
            val num = (e["mal_id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val epScore10 = (e["score"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.let { raw ->
                // Jikan episode scores are on 1..5 scale, convert to 10-point scale when <= 5f
                if (raw in 0.1f..5.0f) raw * 2f else raw
            }
            ResolvedEpisodeMetadata(
                seasonNumber = 1,
                episodeNumber = num,
                episodeTitle = e.strOrNull("title"),
                airDate = e.strOrNull("aired")?.take(10),
                rating = epScore10
            )
        }.orEmpty()

        if (ratings.isEmpty() && episodes.isEmpty()) return null
        return EnrichedSupplementalData(ratings = ratings, episodes = episodes)
    }

    private fun fetchKitsu(title: String): EnrichedSupplementalData? {
        val url = "https://kitsu.io/api/edge/anime".toHttpUrl().newBuilder()
            .addQueryParameter("filter[text]", title)
            .addQueryParameter("page[limit]", "1")
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder().url(url).header("Accept", "application/vnd.api+json").get().build(),
            json
        ).getOrNull() ?: return null
        val first = (root["data"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val attrs = first["attributes"] as? JsonObject ?: return null
        val pct = attrs.strOrNull("averageRating")?.toFloatOrNull()?.takeIf { it > 0f } ?: return null
        val tenScale = pct / 10f
        val poster = ((attrs["posterImage"] as? JsonObject)?.let { it.strOrNull("large") ?: it.strOrNull("original") })
        val cover = ((attrs["coverImage"] as? JsonObject)?.let { it.strOrNull("large") ?: it.strOrNull("original") })
        val artworks = buildList {
            poster?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "Kitsu", it)) }
            cover?.let { add(MediaArtworkOption(MediaArtworkKind.BANNER, "Kitsu", it)) }
        }
        val slug = attrs.strOrNull("slug") ?: first.strOrNull("id")
        return EnrichedSupplementalData(
            ratings = listOf(
                MediaProviderRating(
                    provider = "kitsu",
                    scoreText = String.format(Locale.US, "%.1f", tenScale),
                    normalizedTenScale = tenScale,
                    pageUrl = slug?.let { "https://kitsu.io/anime/$it" }
                )
            ),
            artworks = artworks,
            bannerUrl = cover
        )
    }

    companion object {
        fun mergeEpisodeMetadata(
            layers: List<List<ResolvedEpisodeMetadata>>
        ): List<ResolvedEpisodeMetadata> {
            val map = LinkedHashMap<Pair<Int, Int>, ResolvedEpisodeMetadata>()
            for (layer in layers) {
                for (ep in layer) {
                    val key = ep.seasonNumber to ep.episodeNumber
                    val prev = map[key]
                    map[key] = if (prev == null) {
                        ep
                    } else {
                        prev.copy(
                            episodeTitle = prev.episodeTitle ?: ep.episodeTitle,
                            overview = prev.overview ?: ep.overview,
                            stillUrl = prev.stillUrl ?: ep.stillUrl,
                            airDate = prev.airDate ?: ep.airDate,
                            runtimeMinutes = prev.runtimeMinutes ?: ep.runtimeMinutes,
                            rating = prev.rating ?: ep.rating
                        )
                    }
                }
            }
            return map.values.toList()
        }
    }
}
