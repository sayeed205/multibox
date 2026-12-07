package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedEpisodeMetadata
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.internal.stringList
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMerger
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AniListMetadataAdapter internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val endpointUrl: String
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json
    ) : this(okHttpClient = okHttpClient, json = json, endpointUrl = ANILIST_URL)

    fun resolve(ids: MediaExternalIds): ResolvedMediaMetadata? {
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
                endDate { year }
                episodes
                status
                nextAiringEpisode { episode }
                averageScore
                genres
                bannerImage
                coverImage { extraLarge large }
                streamingEpisodes { title thumbnail }
                relations {
                  edges {
                    relationType
                    node {
                      id
                      idMal
                      type
                      format
                      title { romaji english }
                      averageScore
                      episodes
                      status
                      nextAiringEpisode { episode }
                      description(asHtml: false)
                      bannerImage
                      coverImage { extraLarge large }
                      seasonYear
                      startDate { year }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val root = postGraphql(query) {
            if (idNum != null) put("id", idNum) else put("mal", malNum!!)
        } ?: return null
        val parsed = parseMediaObject(root, ids) ?: return null
        val extraSeasons = collectSequelTvSeasons(root, parsed.seasons)
        return parsed.copy(
            seasons = MediaSeasonMerger.merge(
                listOf(parsed.seasons, extraSeasons)
            )
        )
    }

    fun resolveReading(
        ids: MediaExternalIds,
        titleHint: String? = null
    ): ResolvedReadingMetadata? {
        val idNum = ids.anilist?.toIntOrNull()
        val malNum = ids.mal?.toIntOrNull()
        if (idNum == null && malNum == null) {
            val cleanHint = titleHint?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val firstHit = searchReadings(cleanHint).firstOrNull() ?: return null
            return resolveReading(firstHit.ids, null)
        }

        val query = """
            query (${if (idNum != null) "${'$'}id: Int" else "${'$'}mal: Int"}) {
              Media(${if (idNum != null) "id: ${'$'}id" else "idMal: ${'$'}mal"}, type: MANGA) {
                id
                idMal
                format
                countryOfOrigin
                title { romaji english native }
                synonyms
                description(asHtml: false)
                startDate { year }
                endDate { year }
                chapters
                volumes
                status
                averageScore
                genres
                tags { name rank isMediaSpoiler }
                bannerImage
                coverImage { extraLarge large }
                staff(perPage: 12) {
                  edges {
                    role
                    node { name { full userPreferred } }
                  }
                }
              }
            }
        """.trimIndent()
        val root = postGraphql(query) {
            if (idNum != null) put("id", idNum) else put("mal", malNum!!)
        } ?: return null
        return parseReadingObject(root, ids)
    }

    fun search(queryText: String): List<MediaSearchHit> {
        val query = """
            query (${'$'}search: String) {
              Page(page: 1, perPage: 15) {
                media(search: ${'$'}search, type: ANIME, sort: POPULARITY_DESC) {
                  id
                  idMal
                  format
                  title { romaji english native }
                  description(asHtml: false)
                  seasonYear
                  startDate { year }
                  coverImage { large }
                }
              }
            }
        """.trimIndent()
        val root = postGraphql(query) { put("search", queryText) } ?: return emptyList()
        val items = root.objOrNull("data")?.objOrNull("Page")?.arrOrNull("media") ?: return emptyList()

        return items.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val titleObj = obj.objOrNull("title")
            val title = titleObj?.strOrNull("english")
                ?: titleObj?.strOrNull("romaji")
                ?: titleObj?.strOrNull("native")
                ?: return@mapNotNull null
            val alId = obj.intOrNull("id")?.toString() ?: return@mapNotNull null
            val malId = obj.intOrNull("idMal")?.toString()
            val format = obj.strOrNull("format")
            val resolvedType = if (format.equals("MOVIE", ignoreCase = true)) {
                VideoMediaType.MOVIE
            } else {
                VideoMediaType.ANIME
            }
            MediaSearchHit(
                type = resolvedType,
                title = title,
                releaseYear = obj.intOrNull("seasonYear") ?: obj.objOrNull("startDate")?.intOrNull("year"),
                posterUrl = obj.objOrNull("coverImage")?.strOrNull("large"),
                overview = stripHtml(obj.strOrNull("description")),
                ids = MediaExternalIds(anilist = alId, mal = malId)
            )
        }
    }

    fun searchReadings(queryText: String, type: ReadingMediaType? = null): List<ReadingSearchHit> {
        val formatFilter = when (type) {
            ReadingMediaType.LIGHT_NOVEL, ReadingMediaType.NOVEL -> ", format: NOVEL"
            ReadingMediaType.ONESHOT -> ", format: ONE_SHOT"
            ReadingMediaType.MANGA, ReadingMediaType.MANHWA, ReadingMediaType.MANHUA -> ", format: MANGA"
            else -> ""
        }
        val query = """
            query (${'$'}search: String) {
              Page(page: 1, perPage: 15) {
                media(search: ${'$'}search, type: MANGA$formatFilter, sort: POPULARITY_DESC) {
                  id
                  idMal
                  format
                  countryOfOrigin
                  title { romaji english native }
                  description(asHtml: false)
                  startDate { year }
                  chapters
                  volumes
                  averageScore
                  coverImage { extraLarge large }
                }
              }
            }
        """.trimIndent()
        val root = postGraphql(query) { put("search", queryText) } ?: return emptyList()
        val items = root.objOrNull("data")?.objOrNull("Page")?.arrOrNull("media") ?: return emptyList()

        return items.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val titleObj = obj.objOrNull("title")
            val title = titleObj?.strOrNull("english")
                ?: titleObj?.strOrNull("romaji")
                ?: titleObj?.strOrNull("native")
                ?: return@mapNotNull null
            val alId = obj.intOrNull("id")?.toString() ?: return@mapNotNull null
            val malId = obj.intOrNull("idMal")?.toString()
            val resolvedType = inferReadingType(
                format = obj.strOrNull("format"),
                country = obj.strOrNull("countryOfOrigin"),
                fallback = type
            )
            ReadingSearchHit(
                type = resolvedType,
                title = title,
                releaseYear = obj.objOrNull("startDate")?.intOrNull("year"),
                coverUrl = obj.objOrNull("coverImage")?.let { it.strOrNull("extraLarge") ?: it.strOrNull("large") },
                overview = stripHtml(obj.strOrNull("description")),
                chaptersCount = obj.intOrNull("chapters"),
                volumesCount = obj.intOrNull("volumes"),
                rating = obj.intOrNull("averageScore")?.let { it / 10f },
                ids = MediaExternalIds(anilist = alId, mal = malId)
            )
        }
    }

    internal fun parseReadingObject(root: JsonObject, fallbackIds: MediaExternalIds): ResolvedReadingMetadata? {
        val media = root.objOrNull("data")?.objOrNull("Media") ?: return null
        val titleObj = media.objOrNull("title")
        val title = titleObj?.strOrNull("english")
            ?: titleObj?.strOrNull("romaji")
            ?: titleObj?.strOrNull("native")
            ?: return null
        val originalTitle = titleObj?.strOrNull("native") ?: titleObj?.strOrNull("romaji")
        val altTitles = buildList {
            titleObj?.strOrNull("romaji")?.takeIf { !it.equals(title, ignoreCase = true) }?.let(::add)
            titleObj?.strOrNull("native")?.takeIf { !it.equals(title, ignoreCase = true) }?.let(::add)
            addAll(media.stringList("synonyms"))
        }.distinct()

        val coverObj = media.objOrNull("coverImage")
        val cover = coverObj?.strOrNull("extraLarge") ?: coverObj?.strOrNull("large")
        val banner = media.strOrNull("bannerImage")
        val score10 = media.intOrNull("averageScore")?.let { it / 10f }
        val resolvedAniListId = media.intOrNull("id")?.toString() ?: fallbackIds.anilist
        val resolvedMalId = media.intOrNull("idMal")?.toString() ?: fallbackIds.mal

        val artworks = buildList {
            cover?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "AniList", it)) }
            coverObj?.strOrNull("large")?.takeIf { it != cover }?.let {
                add(MediaArtworkOption(MediaArtworkKind.POSTER, "AniList", it))
            }
            banner?.let {
                add(MediaArtworkOption(MediaArtworkKind.BANNER, "AniList", it))
                add(MediaArtworkOption(MediaArtworkKind.BACKDROP, "AniList", it))
            }
        }
        val ratings = score10?.let { s ->
            listOf(
                MediaProviderRating(
                    provider = "anilist",
                    scoreText = String.format(Locale.US, "%.1f", s),
                    normalizedTenScale = s,
                    pageUrl = resolvedAniListId?.let { "https://anilist.co/manga/$it" }
                )
            )
        }.orEmpty()

        val authors = mutableListOf<String>()
        val artists = mutableListOf<String>()
        media.objOrNull("staff")?.arrOrNull("edges")?.forEach { elem ->
            val edge = elem as? JsonObject ?: return@forEach
            val role = edge.strOrNull("role").orEmpty().lowercase(Locale.ROOT)
            // Exclude localization/editorial credits so primary creators aren't displaced by translators.
            if (role.contains("translat") || role.contains("letter") ||
                role.contains("proofread") || role.contains("editor")
            ) {
                return@forEach
            }
            val nameObj = edge.objOrNull("node")?.objOrNull("name")
            val name = nameObj?.strOrNull("userPreferred") ?: nameObj?.strOrNull("full") ?: return@forEach
            val isStory = role.contains("story") || role.contains("author") ||
                role.contains("creator") || role.contains("original")
            val isArt = role.contains("art") || role.contains("illustrat")
            if (isStory) authors += name
            if (isArt) artists += name
            if (!isStory && !isArt && role.isBlank()) authors += name
        }
        val tags = media.arrOrNull("tags")?.mapNotNull { elem ->
            val tag = elem as? JsonObject ?: return@mapNotNull null
            if ((tag["isMediaSpoiler"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
            val rank = tag.intOrNull("rank")
            if (rank != null && rank < 55) return@mapNotNull null
            tag.strOrNull("name")
        }.orEmpty()

        val country = media.strOrNull("countryOfOrigin")?.uppercase(Locale.ROOT)
        val format = media.strOrNull("format")?.uppercase(Locale.ROOT)
        val recommendedDir = when {
            country == "KR" || country == "CN" || country == "TW" -> ReadingDirection.WEBTOON
            format == "NOVEL" -> ReadingDirection.LTR
            else -> ReadingDirection.RTL
        }

        val statusText = media.strOrNull("status")
        return ResolvedReadingMetadata(
            title = title,
            originalTitle = originalTitle,
            alternativeTitles = altTitles,
            overview = stripHtml(media.strOrNull("description")),
            releaseYear = media.objOrNull("startDate")?.intOrNull("year"),
            endYear = if (statusText.equals("RELEASING", true)) null else media.objOrNull("endDate")?.intOrNull("year"),
            coverUrl = cover,
            bannerUrl = banner,
            authors = authors.distinct(),
            artists = artists.distinct(),
            genres = media.stringList("genres"),
            tags = tags.distinct(),
            status = statusText,
            chaptersCount = media.intOrNull("chapters"),
            volumesCount = media.intOrNull("volumes"),
            rating = score10,
            recommendedDirection = recommendedDir,
            ids = fallbackIds.copy(
                anilist = resolvedAniListId ?: fallbackIds.anilist,
                mal = resolvedMalId ?: fallbackIds.mal
            ),
            providerRatings = ratings,
            artworkOptions = artworks
        )
    }

    private fun inferReadingType(
        format: String?,
        country: String?,
        fallback: ReadingMediaType?
    ): ReadingMediaType {
        return when {
            format.equals("NOVEL", ignoreCase = true) -> ReadingMediaType.LIGHT_NOVEL
            format.equals("ONE_SHOT", ignoreCase = true) -> ReadingMediaType.ONESHOT
            country.equals("KR", ignoreCase = true) -> ReadingMediaType.MANHWA
            country.equals("CN", ignoreCase = true) || country.equals("TW", ignoreCase = true) -> ReadingMediaType.MANHUA
            else -> fallback ?: ReadingMediaType.MANGA
        }
    }

    private fun postGraphql(
        query: String,
        buildVariables: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit
    ): JsonObject? {
        val payload = buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject(buildVariables))
        }.toString()
        val request = Request.Builder()
            .url(endpointUrl)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()
        return okHttpClient.executeJsonObject(request, json).getOrNull()
    }

    internal fun parseMediaObject(root: JsonObject, fallbackIds: MediaExternalIds): ResolvedMediaMetadata? {
        val media = (root["data"] as? JsonObject)?.get("Media") as? JsonObject ?: return null
        val titleObj = media["title"] as? JsonObject
        val title = titleObj?.strOrNull("english")
            ?: titleObj?.strOrNull("romaji")
            ?: titleObj?.strOrNull("native")
            ?: return null
        val originalTitle = titleObj?.strOrNull("native") ?: titleObj?.strOrNull("romaji")
        val coverObj = media["coverImage"] as? JsonObject
        val streamingEpisodes = (media["streamingEpisodes"] as? JsonArray)?.mapIndexedNotNull { index, elem ->
            val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
            val rawTitle = obj.strOrNull("title")
            val parsedEp = parseEpisodeNumber(rawTitle) ?: (index + 1)
            val cleanTitle = rawTitle?.replace(EP_PREFIX_REGEX, "")?.trim()?.ifBlank { rawTitle }
            ResolvedEpisodeMetadata(
                seasonNumber = 1,
                episodeNumber = parsedEp,
                episodeTitle = cleanTitle,
                stillUrl = obj.strOrNull("thumbnail")
            )
        }.orEmpty()

        val poster = coverObj?.strOrNull("extraLarge") ?: coverObj?.strOrNull("large")
        val banner = media.strOrNull("bannerImage")
        val score10 = (media["averageScore"] as? JsonPrimitive)?.intOrNull?.let { it / 10f }
        val artworks = buildList {
            poster?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "AniList", it)) }
            coverObj?.strOrNull("large")?.takeIf { it != poster }?.let {
                add(MediaArtworkOption(MediaArtworkKind.POSTER, "AniList", it))
            }
            banner?.let {
                add(MediaArtworkOption(MediaArtworkKind.BANNER, "AniList", it))
                add(MediaArtworkOption(MediaArtworkKind.BACKDROP, "AniList", it))
            }
        }
        val resolvedAniListId = (media["id"] as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.anilist
        val resolvedMalId = (media["idMal"] as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.mal
        val ratings = score10?.let { s ->
            listOf(
                MediaProviderRating(
                    provider = "anilist",
                    scoreText = String.format(Locale.US, "%.1f", s),
                    normalizedTenScale = s,
                    pageUrl = resolvedAniListId?.let { "https://anilist.co/anime/$it" }
                )
            )
        }.orEmpty()
        val statusText = media.strOrNull("status")
        val airedEpisodeCount = ((media["nextAiringEpisode"] as? JsonObject)?.get("episode") as? JsonPrimitive)
            ?.intOrNull
            ?.minus(1)
            ?.takeIf { it > 0 }
        val declaredEpisodeCount = (media["episodes"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
        val effectiveEpisodeCount = if (statusText.equals("RELEASING", ignoreCase = true) && airedEpisodeCount != null) {
            airedEpisodeCount
        } else {
            declaredEpisodeCount
        }
        val endYear = if (statusText.equals("RELEASING", ignoreCase = true)) {
            null
        } else {
            ((media["endDate"] as? JsonObject)?.get("year") as? JsonPrimitive)?.intOrNull
        }

        val season1 = MediaSeasonMetadata(
            seasonNumber = 1,
            overview = stripHtml(media.strOrNull("description")),
            posterUrl = poster,
            bannerUrl = banner,
            airDate = (media["seasonYear"] as? JsonPrimitive)?.intOrNull?.toString()
                ?: ((media["startDate"] as? JsonObject)?.get("year") as? JsonPrimitive)?.intOrNull?.toString(),
            rating = score10,
            episodeCount = effectiveEpisodeCount,
            providerRatings = ratings,
            artworkOptions = artworks.filter {
                it.kind == MediaArtworkKind.POSTER || it.kind == MediaArtworkKind.BANNER
            }
        )

        return ResolvedMediaMetadata(
            title = title,
            originalTitle = originalTitle,
            overview = stripHtml(media.strOrNull("description")),
            releaseYear = (media["seasonYear"] as? JsonPrimitive)?.intOrNull
                ?: ((media["startDate"] as? JsonObject)?.get("year") as? JsonPrimitive)?.intOrNull,
            endYear = endYear,
            posterUrl = poster,
            backdropUrl = banner,
            bannerUrl = banner,
            genres = media.stringList("genres"),
            rating = score10,
            status = statusText,
            totalEpisodes = (media["episodes"] as? JsonPrimitive)?.intOrNull,
            tmdbId = fallbackIds.tmdb,
            imdbId = fallbackIds.imdb,
            anilistId = resolvedAniListId,
            malId = resolvedMalId,
            tvdbId = fallbackIds.tvdb,
            episodes = streamingEpisodes,
            seasons = listOf(season1),
            providerRatings = ratings,
            artworkOptions = artworks
        )
    }

    private fun collectSequelTvSeasons(
        firstRoot: JsonObject,
        initial: List<MediaSeasonMetadata>
    ): List<MediaSeasonMetadata> {
        val collected = mutableListOf<MediaSeasonMetadata>()
        var currentMedia = (firstRoot["data"] as? JsonObject)?.get("Media") as? JsonObject ?: return emptyList()
        var currentSeason = initial.maxOfOrNull { it.seasonNumber } ?: 1
        val visited = HashSet<Int>()
        (currentMedia["id"] as? JsonPrimitive)?.intOrNull?.let(visited::add)

        for (step in 0 until 6) {
            val edges = (currentMedia["relations"] as? JsonObject)?.get("edges") as? JsonArray ?: break
            val sequelNode = edges.firstNotNullOfOrNull { elem ->
                val edge = elem as? JsonObject ?: return@firstNotNullOfOrNull null
                if (edge.strOrNull("relationType") != "SEQUEL") return@firstNotNullOfOrNull null
                val node = edge["node"] as? JsonObject ?: return@firstNotNullOfOrNull null
                if (node.strOrNull("type") != "ANIME") return@firstNotNullOfOrNull null
                val fmt = node.strOrNull("format")
                if (fmt != "TV" && fmt != "ONA") return@firstNotNullOfOrNull null
                val nodeId = (node["id"] as? JsonPrimitive)?.intOrNull ?: return@firstNotNullOfOrNull null
                if (!visited.add(nodeId)) return@firstNotNullOfOrNull null
                node
            } ?: break

            val titleObj = sequelNode["title"] as? JsonObject
            val nodeTitle = titleObj?.strOrNull("english") ?: titleObj?.strOrNull("romaji").orEmpty()
            val explicitSeason = SEASON_NUMBER_REGEX.find(nodeTitle)?.let { match ->
                match.groupValues.drop(1).firstNotNullOfOrNull { it.toIntOrNull() }
            }
            val nextSeason = when {
                explicitSeason != null && explicitSeason >= currentSeason -> explicitSeason
                PART_CONTINUATION_REGEX.containsMatchIn(nodeTitle) -> currentSeason
                else -> currentSeason + 1
            }
            currentSeason = nextSeason

            val coverObj = sequelNode["coverImage"] as? JsonObject
            val sPoster = coverObj?.strOrNull("extraLarge") ?: coverObj?.strOrNull("large")
            val sBanner = sequelNode.strOrNull("bannerImage")
            val sScore = (sequelNode["averageScore"] as? JsonPrimitive)?.intOrNull?.let { it / 10f }
            val sAlId = (sequelNode["id"] as? JsonPrimitive)?.intOrNull
            val sArtworks = buildList {
                sPoster?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "AniList", it)) }
                sBanner?.let { add(MediaArtworkOption(MediaArtworkKind.BANNER, "AniList", it)) }
            }
            val sRatings = sScore?.let { r ->
                listOf(
                    MediaProviderRating(
                        provider = "anilist",
                        scoreText = String.format(Locale.US, "%.1f", r),
                        normalizedTenScale = r,
                        pageUrl = sAlId?.let { "https://anilist.co/anime/$it" }
                    )
                )
            }.orEmpty()
            val sYear = (sequelNode["seasonYear"] as? JsonPrimitive)?.intOrNull
                ?: ((sequelNode["startDate"] as? JsonObject)?.get("year") as? JsonPrimitive)?.intOrNull
            val sStatus = sequelNode.strOrNull("status")
            val sAiredCount = ((sequelNode["nextAiringEpisode"] as? JsonObject)?.get("episode") as? JsonPrimitive)
                ?.intOrNull
                ?.minus(1)
                ?.takeIf { it > 0 }
            val sEpisodeCount = if (sStatus.equals("RELEASING", ignoreCase = true) && sAiredCount != null) {
                sAiredCount
            } else {
                (sequelNode["episodes"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
            }
            collected += MediaSeasonMetadata(
                seasonNumber = nextSeason,
                overview = stripHtml(sequelNode.strOrNull("description")),
                posterUrl = sPoster,
                bannerUrl = sBanner,
                airDate = sYear?.toString(),
                rating = sScore,
                episodeCount = sEpisodeCount,
                providerRatings = sRatings,
                artworkOptions = sArtworks
            )

            if (sAlId == null) break
            val nextQuery = """
                query (${'$'}id: Int) {
                  Media(id: ${'$'}id, type: ANIME) {
                    id
                    relations {
                      edges {
                        relationType
                        node {
                          id
                          idMal
                          type
                          format
                          title { romaji english }
                          averageScore
                          episodes
                          status
                          nextAiringEpisode { episode }
                          description(asHtml: false)
                          bannerImage
                          coverImage { extraLarge large }
                          seasonYear
                          startDate { year }
                        }
                      }
                    }
                  }
                }
            """.trimIndent()
            val nextRoot = postGraphql(nextQuery) { put("id", sAlId) } ?: break
            currentMedia = nextRoot.objOrNull("data")?.objOrNull("Media") ?: break
        }
        return collected
    }

    private fun stripHtml(raw: String?): String? =
        raw?.replace(HTML_TAG_REGEX, " ")?.replace(MULTI_SPACE_REGEX, " ")?.trim()?.takeIf { it.isNotEmpty() }

    private fun parseEpisodeNumber(title: String?): Int? =
        title?.let { EP_NUMBER_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }

    private companion object {
        const val ANILIST_URL = "https://graphql.anilist.co"
        val HTML_TAG_REGEX = Regex("<[^>]+>")
        val MULTI_SPACE_REGEX = Regex("\\s{2,}")
        val EP_NUMBER_REGEX = Regex("(?i)\\bEpisode\\s+(\\d+)\\b")
        val EP_PREFIX_REGEX = Regex("(?i)^Episode\\s+\\d+\\s*[-:]?\\s*")
        val SEASON_NUMBER_REGEX = Regex("(?i)\\b(?:Season|Series)\\s+(\\d+)\\b|\\b(\\d+)(?:st|nd|rd|th)\\s+Season\\b")
        val PART_CONTINUATION_REGEX = Regex("(?i)\\bPart\\s+[2-9]\\b|\\bCour\\s+[2-9]\\b")
    }
}
