package com.hitarashi.multibox.data.video

import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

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

/**
 * Resolves rich metadata, artwork, and episode guides from zero-key public APIs
 * (AniList GraphQL, Cinemeta IMDb, Jikan MAL) plus optional official TMDB v3 when a
 * TMDB API key / Read Access Token is configured.
 */
@Singleton
class MediaMetadataResolver @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val json: Json
) {
    suspend fun resolveMetadata(
        type: VideoMediaType,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int> = setOf(1)
    ): ResolvedMediaMetadata? = withContext(Dispatchers.IO) {
        val tmdbKey = userPreferencesRepository.tmdbApiKeyFlow.first()
        if (type == VideoMediaType.ANIME && (!ids.anilist.isNullOrBlank() || !ids.mal.isNullOrBlank())) {
            fetchFromAniList(ids)?.let { anilistMeta ->
                val enrichedEpisodes = if (anilistMeta.episodes.isEmpty() && !ids.mal.isNullOrBlank()) {
                    fetchJikanEpisodes(ids.mal!!)
                } else {
                    anilistMeta.episodes
                }
                return@withContext anilistMeta.copy(episodes = enrichedEpisodes)
            }
        }

        if (!tmdbKey.isNullOrBlank()) {
            val resolvedTmdbId = ids.tmdb?.takeIf { it.isNotBlank() }
                ?: ids.imdb?.takeIf { it.isNotBlank() }?.let { imdb -> findTmdbIdByImdb(imdb, type, tmdbKey) }
            if (!resolvedTmdbId.isNullOrBlank()) {
                fetchFromTmdb(type, resolvedTmdbId, ids, tmdbKey, seasonsNeeded)?.let { return@withContext it }
            }
        }

        if (!ids.imdb.isNullOrBlank()) {
            fetchFromCinemeta(type, ids.imdb!!, ids)?.let { return@withContext it }
        }

        if (!ids.anilist.isNullOrBlank() || !ids.mal.isNullOrBlank()) {
            fetchFromAniList(ids)?.let { return@withContext it }
        }

        if (!ids.mal.isNullOrBlank()) {
            fetchFromJikan(ids.mal!!, ids)?.let { return@withContext it }
        }

        null
    }

    internal fun parseAniListResponse(body: String, fallbackIds: MediaExternalIds): ResolvedMediaMetadata? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val media = (root["data"] as? JsonObject)?.get("Media") as? JsonObject ?: return null
        val titleObj = media["title"] as? JsonObject
        val title = titleObj?.stringOrNull("english")
            ?: titleObj?.stringOrNull("romaji")
            ?: titleObj?.stringOrNull("native")
            ?: return null
        val originalTitle = titleObj?.stringOrNull("native") ?: titleObj?.stringOrNull("romaji")
        val coverObj = media["coverImage"] as? JsonObject
        val posterUrl = coverObj?.stringOrNull("extraLarge") ?: coverObj?.stringOrNull("large")
        val backdropUrl = media.stringOrNull("bannerImage")
        val genres = (media["genres"] as? JsonArray)?.mapNotNull {
            (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { g -> g.isNotEmpty() }
        }.orEmpty()
        val score = (media["averageScore"] as? JsonPrimitive)?.intOrNull?.let { it / 10f }
        val streamingEpisodes = (media["streamingEpisodes"] as? JsonArray)?.mapIndexedNotNull { index, elem ->
            val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
            val rawTitle = obj.stringOrNull("title")
            val parsedEp = parseAniListEpisodeNumber(rawTitle) ?: (index + 1)
            val cleanTitle = rawTitle?.replace(ANILIST_EP_PREFIX_REGEX, "")?.trim()?.ifBlank { rawTitle }
            ResolvedEpisodeMetadata(
                seasonNumber = 1,
                episodeNumber = parsedEp,
                episodeTitle = cleanTitle,
                stillUrl = obj.stringOrNull("thumbnail")
            )
        }.orEmpty()

        return ResolvedMediaMetadata(
            title = title,
            originalTitle = originalTitle,
            overview = stripHtml(media.stringOrNull("description")),
            releaseYear = (media["seasonYear"] as? JsonPrimitive)?.intOrNull
                ?: ((media["startDate"] as? JsonObject)?.get("year") as? JsonPrimitive)?.intOrNull,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            genres = genres,
            rating = score,
            status = media.stringOrNull("status"),
            totalEpisodes = (media["episodes"] as? JsonPrimitive)?.intOrNull,
            tmdbId = fallbackIds.tmdb,
            imdbId = fallbackIds.imdb,
            anilistId = (media["id"] as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.anilist,
            malId = (media["idMal"] as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.mal,
            tvdbId = fallbackIds.tvdb,
            episodes = streamingEpisodes
        )
    }

    internal fun parseCinemetaResponse(body: String, fallbackIds: MediaExternalIds): ResolvedMediaMetadata? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val meta = root["meta"] as? JsonObject ?: return null
        val name = meta.stringOrNull("name") ?: return null
        val genres = (meta["genres"] as? JsonArray)?.mapNotNull {
            (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { g -> g.isNotEmpty() }
        }.orEmpty()
        val year = meta.stringOrNull("year")?.take(4)?.toIntOrNull()
            ?: meta.stringOrNull("releaseInfo")?.take(4)?.toIntOrNull()
        val rating = meta.stringOrNull("imdbRating")?.toFloatOrNull()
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
                episodeTitle = obj.stringOrNull("name") ?: obj.stringOrNull("title"),
                overview = obj.stringOrNull("overview"),
                stillUrl = obj.stringOrNull("thumbnail"),
                airDate = obj.stringOrNull("released")?.take(10)
            )
        }.orEmpty()

        return ResolvedMediaMetadata(
            title = name,
            overview = meta.stringOrNull("description"),
            releaseYear = year,
            posterUrl = meta.stringOrNull("poster"),
            backdropUrl = meta.stringOrNull("background"),
            genres = genres,
            rating = rating,
            status = meta.stringOrNull("status"),
            totalEpisodes = episodes.size.takeIf { it > 0 },
            tmdbId = fallbackIds.tmdb,
            imdbId = meta.stringOrNull("imdb_id") ?: fallbackIds.imdb,
            anilistId = fallbackIds.anilist,
            malId = fallbackIds.mal,
            tvdbId = fallbackIds.tvdb,
            episodes = episodes
        )
    }

    private fun fetchFromAniList(ids: MediaExternalIds): ResolvedMediaMetadata? {
        val idNum = ids.anilist?.toIntOrNull()
        val malNum = ids.mal?.toIntOrNull()
        if (idNum == null && malNum == null) return null
        val query = """
            query (${if (idNum != null) "${'$'}id: Int" else "${'$'}mal: Int"}) {
              Media(${if (idNum != null) "id: ${'$'}id" else "idMal: ${'$'}mal"}, type: ANIME) {
                id
                idMal
                title { romaji english native }
                description(asHtml: false)
                seasonYear
                startDate { year }
                episodes
                status
                averageScore
                genres
                bannerImage
                coverImage { extraLarge large }
                streamingEpisodes { title thumbnail }
              }
            }
        """.trimIndent()
        val payload = buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject {
                if (idNum != null) put("id", idNum) else put("mal", malNum!!)
            })
        }.toString()
        val request = Request.Builder()
            .url(ANILIST_URL)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()
        val body = executeForBody(request) ?: return null
        return parseAniListResponse(body, ids)
    }

    private fun fetchJikanEpisodes(malId: String): List<ResolvedEpisodeMetadata> {
        val url = "https://api.jikan.moe/v4/anime/${malId.trim()}/episodes"
        val body = executeForBody(Request.Builder().url(url).get().build()) ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return emptyList()
        val data = root["data"] as? JsonArray ?: return emptyList()
        return data.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val epNum = (obj["mal_id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            ResolvedEpisodeMetadata(
                seasonNumber = 1,
                episodeNumber = epNum,
                episodeTitle = obj.stringOrNull("title") ?: obj.stringOrNull("title_romanji"),
                airDate = obj.stringOrNull("aired")?.take(10)
            )
        }
    }

    private fun fetchFromJikan(malId: String, ids: MediaExternalIds): ResolvedMediaMetadata? {
        val url = "https://api.jikan.moe/v4/anime/${malId.trim()}"
        val body = executeForBody(Request.Builder().url(url).get().build()) ?: return null
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val data = root["data"] as? JsonObject ?: return null
        val title = data.stringOrNull("title_english") ?: data.stringOrNull("title") ?: return null
        val images = (data["images"] as? JsonObject)?.get("jpg") as? JsonObject
        val genres = (data["genres"] as? JsonArray)?.mapNotNull {
            (it as? JsonObject)?.stringOrNull("name")
        }.orEmpty()
        return ResolvedMediaMetadata(
            title = title,
            originalTitle = data.stringOrNull("title_japanese"),
            overview = data.stringOrNull("synopsis"),
            releaseYear = (data["year"] as? JsonPrimitive)?.intOrNull,
            posterUrl = images?.stringOrNull("large_image_url") ?: images?.stringOrNull("image_url"),
            genres = genres,
            rating = (data["score"] as? JsonPrimitive)?.doubleOrNull?.toFloat(),
            status = data.stringOrNull("status"),
            totalEpisodes = (data["episodes"] as? JsonPrimitive)?.intOrNull,
            tmdbId = ids.tmdb,
            imdbId = ids.imdb,
            anilistId = ids.anilist,
            malId = malId,
            tvdbId = ids.tvdb,
            episodes = fetchJikanEpisodes(malId)
        )
    }

    private fun fetchFromCinemeta(
        type: VideoMediaType,
        imdbId: String,
        fallbackIds: MediaExternalIds
    ): ResolvedMediaMetadata? {
        val cleanImdb = imdbId.trim()
        val mediaSegment = if (type == VideoMediaType.MOVIE) "movie" else "series"
        val url = "https://v3-cinemeta.strem.io/meta/$mediaSegment/$cleanImdb.json"
        val body = executeForBody(Request.Builder().url(url).get().build()) ?: return null
        return parseCinemetaResponse(body, fallbackIds)
    }

    private fun findTmdbIdByImdb(imdbId: String, type: VideoMediaType, apiKey: String): String? {
        val url = "$TMDB_BASE_URL/find/${imdbId.trim()}".toHttpUrl().newBuilder()
            .addQueryParameter("external_source", "imdb_id")
            .addApiKeyIfV3(apiKey)
            .build()
        val req = Request.Builder().url(url).applyTmdbAuth(apiKey).get().build()
        val body = executeForBody(req) ?: return null
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val key = if (type == VideoMediaType.MOVIE) "movie_results" else "tv_results"
        val first = (root[key] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        return (first["id"] as? JsonPrimitive)?.intOrNull?.toString()
    }

    private fun fetchFromTmdb(
        type: VideoMediaType,
        tmdbId: String,
        fallbackIds: MediaExternalIds,
        apiKey: String,
        seasonsNeeded: Set<Int>
    ): ResolvedMediaMetadata? {
        val pathSegment = if (type == VideoMediaType.MOVIE) "movie" else "tv"
        val url = "$TMDB_BASE_URL/$pathSegment/$tmdbId".toHttpUrl().newBuilder()
            .addQueryParameter("append_to_response", "external_ids")
            .addApiKeyIfV3(apiKey)
            .build()
        val body = executeForBody(Request.Builder().url(url).applyTmdbAuth(apiKey).get().build())
            ?: return null
        val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val title = if (type == VideoMediaType.MOVIE) {
            obj.stringOrNull("title")
        } else {
            obj.stringOrNull("name")
        } ?: return null
        val originalTitle = if (type == VideoMediaType.MOVIE) {
            obj.stringOrNull("original_title")
        } else {
            obj.stringOrNull("original_name")
        }
        val dateStr = if (type == VideoMediaType.MOVIE) {
            obj.stringOrNull("release_date")
        } else {
            obj.stringOrNull("first_air_date")
        }
        val externalIdsObj = obj["external_ids"] as? JsonObject
        val genres = (obj["genres"] as? JsonArray)?.mapNotNull {
            (it as? JsonObject)?.stringOrNull("name")
        }.orEmpty()
        val episodeMeta = if (type.isEpisodic) {
            seasonsNeeded.filter { it >= 0 }.distinct().flatMap { season ->
                fetchTmdbSeasonEpisodes(tmdbId, season, apiKey)
            }
        } else {
            emptyList()
        }

        return ResolvedMediaMetadata(
            title = title,
            originalTitle = originalTitle,
            overview = obj.stringOrNull("overview"),
            releaseYear = dateStr?.take(4)?.toIntOrNull(),
            posterUrl = obj.stringOrNull("poster_path")?.let { "$TMDB_IMG_POSTER$it" },
            backdropUrl = obj.stringOrNull("backdrop_path")?.let { "$TMDB_IMG_BACKDROP$it" },
            genres = genres,
            rating = (obj["vote_average"] as? JsonPrimitive)?.doubleOrNull?.toFloat(),
            status = obj.stringOrNull("status"),
            totalEpisodes = (obj["number_of_episodes"] as? JsonPrimitive)?.intOrNull,
            tmdbId = tmdbId,
            imdbId = externalIdsObj?.stringOrNull("imdb_id") ?: obj.stringOrNull("imdb_id") ?: fallbackIds.imdb,
            anilistId = fallbackIds.anilist,
            malId = fallbackIds.mal,
            tvdbId = (externalIdsObj?.get("tvdb_id") as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.tvdb,
            episodes = episodeMeta
        )
    }

    private fun fetchTmdbSeasonEpisodes(
        tmdbId: String,
        seasonNumber: Int,
        apiKey: String
    ): List<ResolvedEpisodeMetadata> {
        val url = "$TMDB_BASE_URL/tv/$tmdbId/season/$seasonNumber".toHttpUrl().newBuilder()
            .addApiKeyIfV3(apiKey)
            .build()
        val body = executeForBody(Request.Builder().url(url).applyTmdbAuth(apiKey).get().build())
            ?: return emptyList()
        val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return emptyList()
        val eps = obj["episodes"] as? JsonArray ?: return emptyList()
        return eps.mapNotNull { elem ->
            val epObj = elem as? JsonObject ?: return@mapNotNull null
            val epNum = (epObj["episode_number"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            ResolvedEpisodeMetadata(
                seasonNumber = seasonNumber,
                episodeNumber = epNum,
                episodeTitle = epObj.stringOrNull("name"),
                overview = epObj.stringOrNull("overview"),
                stillUrl = epObj.stringOrNull("still_path")?.let { "$TMDB_IMG_STILL$it" },
                airDate = epObj.stringOrNull("air_date"),
                runtimeMinutes = (epObj["runtime"] as? JsonPrimitive)?.intOrNull
            )
        }
    }

    private fun executeForBody(request: Request): String? {
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Timber.d("Metadata lookup HTTP %d for %s", response.code, request.url.host)
                    return null
                }
                response.body.string()
            }
        } catch (t: Throwable) {
            Timber.d(t, "Metadata lookup failed for %s", request.url.host)
            null
        }
    }

    private fun okhttp3.HttpUrl.Builder.addApiKeyIfV3(token: String) = apply {
        if (!token.startsWith("eyJ")) {
            addQueryParameter("api_key", token)
        }
    }

    private fun Request.Builder.applyTmdbAuth(token: String) = apply {
        if (token.startsWith("eyJ")) {
            header("Authorization", "Bearer $token")
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
        }

    private fun stripHtml(raw: String?): String? =
        raw?.replace(HTML_TAG_REGEX, " ")?.replace(MULTI_SPACE_REGEX, " ")?.trim()?.takeIf { it.isNotEmpty() }

    private fun parseAniListEpisodeNumber(title: String?): Int? {
        val text = title ?: return null
        val match = ANILIST_EP_NUMBER_REGEX.find(text) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()
    }

    companion object {
        private const val ANILIST_URL = "https://graphql.anilist.co"
        private const val TMDB_BASE_URL = "https://api.themoviedb.org/3"
        private const val TMDB_IMG_POSTER = "https://image.tmdb.org/t/p/w500"
        private const val TMDB_IMG_BACKDROP = "https://image.tmdb.org/t/p/w1280"
        private const val TMDB_IMG_STILL = "https://image.tmdb.org/t/p/w500"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val MULTI_SPACE_REGEX = Regex("\\s{2,}")
        private val ANILIST_EP_NUMBER_REGEX = Regex("(?i)\\bEpisode\\s+(\\d+)\\b")
        private val ANILIST_EP_PREFIX_REGEX = Regex("(?i)^Episode\\s+\\d+\\s*[-:]?\\s*")
    }
}
