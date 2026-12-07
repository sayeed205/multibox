package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.ResolvedEpisodeMetadata
import com.hitarashi.multibox.core.clients.SimklClientIdProvider
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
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
import kotlinx.serialization.serializer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class EnrichedSupplementalData(
    val ratings: List<MediaProviderRating> = emptyList(),
    val artworks: List<MediaArtworkOption> = emptyList(),
    val episodes: List<ResolvedEpisodeMetadata> = emptyList(),
    val seasons: List<MediaSeasonMetadata> = emptyList(),
    val resolvedIds: MediaExternalIds? = null,
    val letterboxdSlug: String? = null,
    val logoUrl: String? = null,
    val bannerUrl: String? = null,
    val thumbUrl: String? = null,
    val endYear: Int? = null,
    val isOngoing: Boolean = false
)

private data class CrossIdResolution(
    val ids: MediaExternalIds,
    val simklId: String? = null
)

/**
 * Fetches supplemental show/anime/movie ratings, per-episode ratings, cross-linked external IDs,
 * and multi-type artworks across Cinemeta (IMDb/Metahub), TVmaze, Simkl public catalog,
 * Jikan / MyAnimeList, Kitsu, Bangumi, Shikimori, TMDb (over DoH), Rotten Tomatoes, and
 * Letterboxd in parallel without requiring user login.
 */
@Singleton
class MultiSourceEnrichmentAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val simklClientIdProvider: SimklClientIdProvider,
    private val json: Json
) {
    internal constructor(
        okHttpClient: OkHttpClient,
        json: Json
    ) : this(
        okHttpClient = okHttpClient,
        simklClientIdProvider = SimklClientIdProvider { "" },
        json = json
    )

    suspend fun enrich(
        type: VideoMediaType,
        title: String,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int>,
        originalTitle: String? = null,
        releaseYear: Int? = null
    ): EnrichedSupplementalData = coroutineScope {
        val cross = if (
            type == VideoMediaType.ANIME &&
            (ids.mal.isNullOrBlank() || ids.anilist.isNullOrBlank() || ids.imdb.isNullOrBlank() || ids.tmdb.isNullOrBlank() || ids.tvdb.isNullOrBlank())
        ) {
            withTimeoutOrNull(3_000L) { fetchCrossAnimeIds(ids) } ?: CrossIdResolution(ids)
        } else {
            CrossIdResolution(ids)
        }
        val bridgedIds = cross.ids

        val cinemetaDeferred = async {
            withTimeoutOrNull(4_500L) { fetchCinemeta(type, bridgedIds.imdb) }
        }
        val tvMazeDeferred = async {
            if (type == VideoMediaType.MOVIE) null
            else withTimeoutOrNull(4_500L) { fetchTvMaze(bridgedIds.imdb, bridgedIds.tvdb) }
        }
        val simklDeferred = async {
            withTimeoutOrNull(4_500L) { fetchSimklPublic(type, bridgedIds, cross.simklId) }
        }
        val jikanDeferred = async {
            val mal = bridgedIds.mal?.trim()?.takeIf { it.isNotEmpty() }
            if (type == VideoMediaType.ANIME && mal != null) {
                fetchJikanWithFallback(mal)
            } else {
                null
            }
        }
        val shikimoriDeferred = async {
            val mal = bridgedIds.mal?.trim()?.takeIf { it.isNotEmpty() }
            if (type == VideoMediaType.ANIME && mal != null) {
                withTimeoutOrNull(4_500L) { fetchShikimori(mal) }
            } else {
                null
            }
        }
        val bangumiDeferred = async {
            if (type != VideoMediaType.MOVIE && (title.isNotBlank() || !originalTitle.isNullOrBlank())) {
                withTimeoutOrNull(4_500L) { fetchBangumi(type, title, originalTitle, releaseYear) }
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
        val tmdbDeferred = async {
            val tmdb = bridgedIds.tmdb?.trim()?.takeIf { it.isNotEmpty() }
            if (tmdb != null) {
                withTimeoutOrNull(5_000L) { fetchTmdbPublic(type, tmdb) }
            } else {
                null
            }
        }
        val rtDeferred = async {
            if (title.isNotBlank()) {
                withTimeoutOrNull(5_000L) { fetchRottenTomatoesPublic(type, title, originalTitle, releaseYear) }
            } else {
                null
            }
        }

        val simklPart = simklDeferred.await()
        val letterboxdPart = if (type == VideoMediaType.MOVIE && (!bridgedIds.imdb.isNullOrBlank() || !simklPart?.letterboxdSlug.isNullOrBlank())) {
            withTimeoutOrNull(4_500L) { fetchLetterboxdPublic(bridgedIds.imdb, simklPart?.letterboxdSlug) }
        } else {
            null
        }

        val parts = listOfNotNull(
            cinemetaDeferred.await(),
            tvMazeDeferred.await(),
            jikanDeferred.await(),
            shikimoriDeferred.await(),
            bangumiDeferred.await(),
            kitsuDeferred.await(),
            simklPart,
            tmdbDeferred.await(),
            rtDeferred.await(),
            letterboxdPart
        )
        if (parts.isEmpty() && bridgedIds == ids) return@coroutineScope EnrichedSupplementalData()

        val allRatings = parts.flatMap { it.ratings }.distinctBy { it.provider }
        val allArtworks = parts.flatMap { it.artworks }.distinctBy { "${it.kind.wireValue}|${it.url}" }
        val mergedEpisodes = mergeEpisodeMetadata(parts.map { it.episodes })
        val mergedSeasons = mergeSeasonMetadata(parts.map { it.seasons })
        return@coroutineScope EnrichedSupplementalData(
            ratings = allRatings,
            artworks = allArtworks,
            episodes = mergedEpisodes,
            seasons = mergedSeasons,
            resolvedIds = bridgedIds,
            letterboxdSlug = simklPart?.letterboxdSlug,
            logoUrl = parts.firstNotNullOfOrNull { it.logoUrl },
            bannerUrl = parts.firstNotNullOfOrNull { it.bannerUrl },
            thumbUrl = parts.firstNotNullOfOrNull { it.thumbUrl },
            endYear = parts.mapNotNull { it.endYear }.maxOrNull(),
            isOngoing = parts.any { it.isOngoing }
        )
    }

    private fun fetchCrossAnimeIds(ids: MediaExternalIds): CrossIdResolution {
        val (source, idVal) = when {
            !ids.anilist.isNullOrBlank() -> "anilist" to ids.anilist!!.trim()
            !ids.mal.isNullOrBlank() -> "myanimelist" to ids.mal!!.trim()
            !ids.imdb.isNullOrBlank() -> "imdb" to ids.imdb!!.trim()
            !ids.tvdb.isNullOrBlank() -> "thetvdb" to ids.tvdb!!.trim()
            !ids.tmdb.isNullOrBlank() -> "themoviedb" to ids.tmdb!!.trim()
            else -> return CrossIdResolution(ids)
        }
        val endpoints = listOf(
            "https://relations.yuna.moe/api/v2/ids?source=$source&id=$idVal",
            "https://arm.haglund.dev/api/v2/ids?source=$source&id=$idVal"
        )
        val obj = endpoints.firstNotNullOfOrNull { url ->
            okHttpClient.executeJsonObject(
                Request.Builder()
                    .url(url)
                    .header("User-Agent", MULTIBOX_UA)
                    .get()
                    .build(),
                json
            ).getOrNull()
        } ?: return CrossIdResolution(ids)

        fun intOrStr(key: String): String? =
            (obj[key] as? JsonPrimitive)?.intOrNull?.toString() ?: obj.strOrNull(key)

        return CrossIdResolution(
            ids = MediaExternalIds(
                tmdb = ids.tmdb ?: intOrStr("themoviedb"),
                imdb = ids.imdb ?: obj.strOrNull("imdb"),
                anilist = ids.anilist ?: intOrStr("anilist"),
                mal = ids.mal ?: intOrStr("myanimelist"),
                tvdb = ids.tvdb ?: intOrStr("thetvdb")
            ),
            simklId = intOrStr("simkl")
        )
    }

    private fun fetchSimklPublic(
        type: VideoMediaType,
        ids: MediaExternalIds,
        simklId: String?
    ): EnrichedSupplementalData? {
        val clientId = simklClientIdProvider.getClientId().trim().takeIf { it.isNotEmpty() } ?: return null
        val pathSeg = when (type) {
            VideoMediaType.MOVIE -> "movies"
            VideoMediaType.SHOW -> "tv"
            VideoMediaType.ANIME -> "anime"
        }
        val candidates = listOfNotNull(
            simklId?.trim()?.takeIf { it.isNotEmpty() },
            ids.imdb?.trim()?.takeIf { it.startsWith("tt") },
            if (type != VideoMediaType.ANIME) ids.tmdb?.trim()?.takeIf { it.isNotEmpty() } else null
        ).distinct()
        if (candidates.isEmpty()) return null

        val root = candidates.firstNotNullOfOrNull { lookupId ->
            okHttpClient.executeJsonObject(
                Request.Builder()
                    .url("https://api.simkl.com/$pathSeg/$lookupId?extended=full&client_id=$clientId")
                    .header("User-Agent", MULTIBOX_UA)
                    .header("Accept", "application/json")
                    .get()
                    .build(),
                json
            ).getOrNull()
        } ?: return null

        val idsObj = root["ids"] as? JsonObject
        val resolvedSimklId = (idsObj?.get("simkl") as? JsonPrimitive)?.intOrNull?.toString()
            ?: idsObj?.strOrNull("simkl")
        val slug = idsObj?.strOrNull("slug")
        val letterboxdSlug = idsObj?.strOrNull("letterboxd")
        val malIdStr = (idsObj?.get("mal") as? JsonPrimitive)?.intOrNull?.toString()
            ?: idsObj?.strOrNull("mal")
            ?: ids.mal
        val imdbStr = idsObj?.strOrNull("imdb") ?: ids.imdb

        val ratingsObj = root["ratings"] as? JsonObject ?: return null
        val parsedRatings = buildList {
            val simklObj = ratingsObj["simkl"] as? JsonObject
            val simklScore = (simklObj?.get("rating") as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            val simklVotes = (simklObj?.get("votes") as? JsonPrimitive)?.intOrNull
            if (simklScore != null) {
                val simklUrl = if (resolvedSimklId != null) {
                    if (slug != null) "https://simkl.com/$pathSeg/$resolvedSimklId/$slug"
                    else "https://simkl.com/$pathSeg/$resolvedSimklId"
                } else null
                add(
                    MediaProviderRating(
                        provider = "simkl",
                        scoreText = String.format(Locale.US, "%.1f", simklScore),
                        normalizedTenScale = simklScore,
                        voteCount = simklVotes,
                        pageUrl = simklUrl
                    )
                )
            }
            val malObj = ratingsObj["mal"] as? JsonObject
            val malScore = (malObj?.get("rating") as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            val malVotes = (malObj?.get("votes") as? JsonPrimitive)?.intOrNull
            if (malScore != null) {
                add(
                    MediaProviderRating(
                        provider = "mal",
                        scoreText = String.format(Locale.US, "%.1f", malScore),
                        normalizedTenScale = malScore,
                        voteCount = malVotes,
                        pageUrl = malIdStr?.let { "https://myanimelist.net/anime/$it" }
                    )
                )
            }
            val imdbObj = ratingsObj["imdb"] as? JsonObject
            val imdbScore = (imdbObj?.get("rating") as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            val imdbVotes = (imdbObj?.get("votes") as? JsonPrimitive)?.intOrNull
            if (imdbScore != null) {
                add(
                    MediaProviderRating(
                        provider = "imdb",
                        scoreText = String.format(Locale.US, "%.1f", imdbScore),
                        normalizedTenScale = imdbScore,
                        voteCount = imdbVotes,
                        pageUrl = imdbStr?.let { "https://www.imdb.com/title/$it/" }
                    )
                )
            }
        }
        return if (parsedRatings.isEmpty() && letterboxdSlug == null) null
        else EnrichedSupplementalData(ratings = parsedRatings, letterboxdSlug = letterboxdSlug)
    }

    private fun fetchShikimori(malId: String): EnrichedSupplementalData? {
        val obj = okHttpClient.executeJsonObject(
            Request.Builder()
                .url("https://shikimori.one/api/animes/$malId")
                .header("User-Agent", MULTIBOX_UA)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        val score = obj.strOrNull("score")?.toFloatOrNull()?.takeIf { it > 0f }
            ?: (obj["score"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            ?: return null
        val relUrl = obj.strOrNull("url")
        val pageUrl = when {
            relUrl == null -> "https://shikimori.one/animes/$malId"
            relUrl.startsWith("http") -> relUrl
            else -> "https://shikimori.one$relUrl"
        }
        return EnrichedSupplementalData(
            ratings = listOf(
                MediaProviderRating(
                    provider = "shikimori",
                    scoreText = String.format(Locale.US, "%.2f", score),
                    normalizedTenScale = score,
                    pageUrl = pageUrl
                )
            )
        )
    }

    private fun fetchBangumi(
        type: VideoMediaType,
        title: String,
        originalTitle: String?,
        releaseYear: Int?
    ): EnrichedSupplementalData? {
        val bgmSubjectType = if (type == VideoMediaType.ANIME) 2 else 6
        val queries = listOfNotNull(
            originalTitle?.trim()?.takeIf { it.isNotEmpty() },
            title.trim().takeIf { it.isNotEmpty() }
        ).distinct()

        for (query in queries) {
            val body = """{"keyword":${json.encodeToString(serializer<String>(), query)},"filter":{"type":[$bgmSubjectType]}}"""
            val searchRoot = okHttpClient.executeJsonObject(
                Request.Builder()
                    .url("https://api.bgm.tv/v0/search/subjects?limit=8&offset=0")
                    .post(body.toRequestBody(JSON_CONTENT_TYPE))
                    .header("User-Agent", MULTIBOX_UA)
                    .header("Accept", "application/json")
                    .build(),
                json
            ).getOrNull() ?: continue

            val candidates = (searchRoot["data"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            val hit = candidates
                .filter { elem ->
                    val r = elem["rating"] as? JsonObject
                    ((r?.get("score") as? JsonPrimitive)?.doubleOrNull?.toFloat() ?: 0f) > 0f
                }
                .maxByOrNull { elem ->
                    val r = elem["rating"] as? JsonObject
                    val total = (r?.get("total") as? JsonPrimitive)?.intOrNull ?: 0
                    val yearBonus = if (releaseYear != null && elem.strOrNull("date")?.startsWith(releaseYear.toString()) == true) {
                        1_000_000L
                    } else {
                        0L
                    }
                    yearBonus + total
                } ?: continue

            val bgmId = (hit["id"] as? JsonPrimitive)?.intOrNull ?: continue
            val ratingObj = hit["rating"] as? JsonObject ?: continue
            val score = (ratingObj["score"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f } ?: continue
            val total = (ratingObj["total"] as? JsonPrimitive)?.intOrNull
            return EnrichedSupplementalData(
                ratings = listOf(
                    MediaProviderRating(
                        provider = "bangumi",
                        scoreText = String.format(Locale.US, "%.1f", score),
                        normalizedTenScale = score,
                        voteCount = total,
                        pageUrl = "https://bgm.tv/subject/$bgmId"
                    )
                )
            )
        }
        return null
    }

    private fun fetchTmdbPublic(type: VideoMediaType, tmdbId: String): EnrichedSupplementalData? {
        val seg = if (type == VideoMediaType.MOVIE) "movie" else "tv"
        val url = "https://www.themoviedb.org/$seg/$tmdbId"
        val html = okHttpClient.executeText(
            Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()
        ).getOrNull() ?: return null

        val ldScore = TMDB_RATING_VALUE_REGEX.find(html)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        val pctScore = TMDB_DATA_PERCENT_REGEX.find(html)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        val tenScale = when {
            ldScore != null && ldScore > 0f -> if (ldScore > 10f) ldScore / 10f else ldScore
            pctScore != null && pctScore > 0f -> pctScore / 10f
            else -> return null
        }
        return EnrichedSupplementalData(
            ratings = listOf(
                MediaProviderRating(
                    provider = "tmdb",
                    scoreText = String.format(Locale.US, "%.1f", tenScale),
                    normalizedTenScale = tenScale,
                    pageUrl = url
                )
            )
        )
    }

    private fun fetchRottenTomatoesPublic(
        type: VideoMediaType,
        title: String,
        originalTitle: String?,
        releaseYear: Int?
    ): EnrichedSupplementalData? {
        val kindSeg = if (type == VideoMediaType.MOVIE) "m" else "tv"
        val slugs = buildList {
            val baseSlugs = listOfNotNull(title, originalTitle)
                .map { it.lowercase(Locale.ROOT).replace(RT_NON_ALNUM_REGEX, "_").trim('_') }
                .filter { it.isNotEmpty() }
                .distinct()
            for (s in baseSlugs) {
                if (releaseYear != null) add("${s}_$releaseYear")
                add(s)
            }
        }
        for (slug in slugs.take(3)) {
            val url = "https://www.rottentomatoes.com/$kindSeg/$slug"
            val html = okHttpClient.executeText(
                Request.Builder()
                    .url(url)
                    .header("User-Agent", BROWSER_UA)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .get()
                    .build()
            ).getOrNull() ?: continue

            val critics = RT_CRITICS_REGEX.find(html)?.groupValues?.getOrNull(1)
            val audience = RT_AUDIENCE_REGEX.find(html)?.groupValues?.getOrNull(1)
            val pctText = critics ?: audience ?: continue
            val pctNum = pctText.toFloatOrNull()?.takeIf { it > 0f } ?: continue
            return EnrichedSupplementalData(
                ratings = listOf(
                    MediaProviderRating(
                        provider = "rotten_tomatoes",
                        scoreText = "${pctNum.toInt()}%",
                        normalizedTenScale = pctNum / 10f,
                        pageUrl = url
                    )
                )
            )
        }
        return null
    }

    private fun fetchLetterboxdPublic(imdbId: String?, letterboxdSlug: String?): EnrichedSupplementalData? {
        val candidateUrl = when {
            !letterboxdSlug.isNullOrBlank() -> "https://letterboxd.com/film/${letterboxdSlug.trim()}/"
            !imdbId.isNullOrBlank() -> "https://letterboxd.com/imdb/${imdbId.trim()}/"
            else -> return null
        }
        val html = okHttpClient.executeText(
            Request.Builder()
                .url(candidateUrl)
                .header("User-Agent", BROWSER_UA)
                .get()
                .build()
        ).getOrNull() ?: return null
        val score5 = JSON_LD_RATING_REGEX.find(html)?.groupValues?.getOrNull(1)?.toFloatOrNull()
            ?.takeIf { it > 0f && it <= 5f }
            ?: return null
        return EnrichedSupplementalData(
            ratings = listOf(
                MediaProviderRating(
                    provider = "letterboxd",
                    scoreText = String.format(Locale.US, "%.1f", score5),
                    normalizedTenScale = score5 * 2f,
                    pageUrl = candidateUrl
                )
            )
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

        val cinemetaSeasons = buildEpisodeAverageSeasonRatings("imdb", episodes) { season ->
            "https://www.imdb.com/title/$cleanImdb/episodes/?season=$season"
        }.map { (season, epAvg) ->
            MediaSeasonMetadata(
                seasonNumber = season,
                rating = epAvg.normalizedTenScale,
                providerRatings = listOf(epAvg)
            )
        }

        return EnrichedSupplementalData(
            ratings = ratings,
            artworks = artworks,
            episodes = episodes,
            seasons = cinemetaSeasons,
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

        val tvMazeAvgBySeason = buildEpisodeAverageSeasonRatings("tvmaze", episodes) { null }
        val seasonsText = okHttpClient.executeText(
            Request.Builder().url("https://api.tvmaze.com/shows/$showId/seasons").get().build()
        ).getOrNull()
        val seasonsArr = seasonsText?.let { runCatching { json.parseToJsonElement(it) as? JsonArray }.getOrNull() }
        val rawSeasons = seasonsArr?.mapNotNull { elem ->
            val s = elem as? JsonObject ?: return@mapNotNull null
            val num = (s["number"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val sImg = (s["image"] as? JsonObject)?.let { it.strOrNull("original") ?: it.strOrNull("medium") }
            val sSummary = cleanHtmlSummary(s.strOrNull("summary"))
            val avgRating = tvMazeAvgBySeason[num]
            MediaSeasonMetadata(
                seasonNumber = num,
                name = s.strOrNull("name"),
                overview = sSummary,
                posterUrl = sImg,
                airDate = s.strOrNull("premiereDate")?.take(10),
                rating = avgRating?.normalizedTenScale,
                providerRatings = listOfNotNull(avgRating),
                artworkOptions = listOfNotNull(sImg?.let { MediaArtworkOption(MediaArtworkKind.POSTER, "TVmaze", it) })
            )
        }.orEmpty()
        val rawNums = rawSeasons.mapTo(HashSet()) { it.seasonNumber }
        val extraRatingOnlySeasons = tvMazeAvgBySeason.entries
            .filter { (seasonNum, _) -> seasonNum !in rawNums }
            .map { (seasonNum, avgRating) ->
                MediaSeasonMetadata(
                    seasonNumber = seasonNum,
                    rating = avgRating.normalizedTenScale,
                    providerRatings = listOf(avgRating)
                )
            }
        val seasons = rawSeasons + extraRatingOnlySeasons

        return EnrichedSupplementalData(
            ratings = ratings,
            artworks = artworks,
            episodes = episodes,
            seasons = seasons,
            endYear = if (ongoing) null else tvMazeEnded,
            isOngoing = ongoing
        )
    }

    private suspend fun fetchJikanWithFallback(malId: String): EnrichedSupplementalData? = coroutineScope {
        val showDef = async {
            withTimeoutOrNull(4_500L) {
                val obj = okHttpClient.executeJsonObject(
                    Request.Builder().url("https://api.jikan.moe/v4/anime/$malId").get().build(),
                    json
                ).getOrNull()
                val data = obj?.get("data") as? JsonObject
                val malScore = (data?.get("score") as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
                val scoredBy = (data?.get("scored_by") as? JsonPrimitive)?.intOrNull
                malScore?.let {
                    MediaProviderRating(
                        provider = "mal",
                        scoreText = String.format(Locale.US, "%.2f", it),
                        normalizedTenScale = it,
                        voteCount = scoredBy,
                        pageUrl = "https://myanimelist.net/anime/$malId"
                    )
                }
            } ?: withTimeoutOrNull(4_500L) {
                fetchMalHtmlRating(malId)
            }
        }
        val epsDef = async {
            withTimeoutOrNull(4_500L) {
                val epsRoot = okHttpClient.executeJsonObject(
                    Request.Builder().url("https://api.jikan.moe/v4/anime/$malId/episodes?page=1").get().build(),
                    json
                ).getOrNull()
                (epsRoot?.get("data") as? JsonArray)?.mapNotNull { elem ->
                    val e = elem as? JsonObject ?: return@mapNotNull null
                    val num = (e["mal_id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
                    val epScore10 = (e["score"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.let { raw ->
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
            }.orEmpty()
        }
        val rating = showDef.await()
        val episodes = epsDef.await()
        if (rating == null && episodes.isEmpty()) null
        else EnrichedSupplementalData(ratings = listOfNotNull(rating), episodes = episodes)
    }

    private fun fetchMalHtmlRating(malId: String): MediaProviderRating? {
        val pageUrl = "https://myanimelist.net/anime/$malId"
        val html = okHttpClient.executeText(
            Request.Builder()
                .url(pageUrl)
                .header("User-Agent", BROWSER_UA)
                .get()
                .build()
        ).getOrNull() ?: return null
        val score = MAL_HTML_SCORE_REGEX.find(html)?.groupValues?.getOrNull(1)?.toFloatOrNull()
            ?.takeIf { it > 0f }
            ?: return null
        return MediaProviderRating(
            provider = "mal",
            scoreText = String.format(Locale.US, "%.2f", score),
            normalizedTenScale = score,
            pageUrl = pageUrl
        )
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
        private const val MULTIBOX_UA = "Multibox/1.0 (https://github.com/sayeed205/multibox)"
        private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private val JSON_CONTENT_TYPE = "application/json; charset=utf-8".toMediaType()
        private val TMDB_RATING_VALUE_REGEX = Regex("\"ratingValue\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)")
        private val TMDB_DATA_PERCENT_REGEX = Regex("data-percent=\"([0-9]+(?:\\.[0-9]+)?)\"")
        private val RT_NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
        private val RT_CRITICS_REGEX = Regex("\"criticsScore\"\\s*:\\s*\\{[^}]*\"scorePercent\"\\s*:\\s*\"(\\d+)%\"")
        private val RT_AUDIENCE_REGEX = Regex("\"audienceScore\"\\s*:\\s*\\{[^}]*\"scorePercent\"\\s*:\\s*\"(\\d+)%\"")
        private val JSON_LD_RATING_REGEX = Regex("\"ratingValue\"\\s*:\\s*\"?([0-9]+(?:\\.[0-9]+)?)\"?")
        private val MAL_HTML_SCORE_REGEX = Regex("itemprop=\"ratingValue\"[^>]*>([0-9]+(?:\\.[0-9]+)?)")
        private val HTML_TAG_REGEX = Regex("<[^>]+>")

        private fun cleanHtmlSummary(raw: String?): String? = raw
            ?.replace(HTML_TAG_REGEX, " ")
            ?.replace("&amp;", "&")
            ?.replace("&quot;", "\"")
            ?.replace("&#39;", "'")
            ?.replace("&apos;", "'")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        fun mergeSeasonMetadata(
            layers: List<List<MediaSeasonMetadata>>
        ): List<MediaSeasonMetadata> {
            val map = LinkedHashMap<Int, MediaSeasonMetadata>()
            for (layer in layers) {
                for (season in layer) {
                    val prev = map[season.seasonNumber]
                    map[season.seasonNumber] = if (prev == null) {
                        season
                    } else {
                        prev.copy(
                            name = prev.name ?: season.name,
                            overview = prev.overview ?: season.overview,
                            posterUrl = prev.posterUrl ?: season.posterUrl,
                            bannerUrl = prev.bannerUrl ?: season.bannerUrl,
                            airDate = prev.airDate ?: season.airDate,
                            rating = prev.rating ?: season.rating,
                            episodeCount = prev.episodeCount ?: season.episodeCount,
                            episodes = if (prev.episodes.isNotEmpty()) prev.episodes else season.episodes,
                            providerRatings = (prev.providerRatings + season.providerRatings)
                                .distinctBy { it.provider },
                            artworkOptions = (prev.artworkOptions + season.artworkOptions)
                                .distinctBy { "${it.kind.wireValue}|${it.url}" }
                        )
                    }
                }
            }
            return map.values.sortedBy { it.seasonNumber }
        }

        private fun buildEpisodeAverageSeasonRatings(
            provider: String,
            episodes: List<ResolvedEpisodeMetadata>,
            urlForSeason: (Int) -> String?
        ): Map<Int, MediaProviderRating> {
            if (episodes.isEmpty()) return emptyMap()
            return episodes
                .filter { it.rating != null && it.rating > 0f }
                .groupBy { it.seasonNumber }
                .mapValues { (season, eps) ->
                    val scores = eps.mapNotNull { it.rating }
                    val avg = (scores.sum() / scores.size.toFloat())
                    MediaProviderRating(
                        provider = provider,
                        scoreText = String.format(Locale.US, "%.1f", avg),
                        normalizedTenScale = avg,
                        pageUrl = urlForSeason(season)
                    )
                }
        }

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
