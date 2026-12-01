package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedEpisodeMetadata
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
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
class AniListMetadataAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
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
        val root = okHttpClient.executeJsonObject(request, json).getOrNull() ?: return null
        val parsed = parseMediaObject(root, ids) ?: return null
        val extraSeasons = collectSequelTvSeasons(root, parsed.seasons)
        return parsed.copy(
            seasons = MultiSourceEnrichmentAdapter.mergeSeasonMetadata(
                listOf(parsed.seasons, extraSeasons)
            )
        )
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
        val payload = buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject { put("search", queryText) })
        }.toString()
        val request = Request.Builder()
            .url(ANILIST_URL)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()
        val root = okHttpClient.executeJsonObject(request, json).getOrNull() ?: return emptyList()
        val items = ((root["data"] as? JsonObject)?.get("Page") as? JsonObject)
            ?.get("media") as? JsonArray ?: return emptyList()

        return items.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val titleObj = obj["title"] as? JsonObject
            val title = titleObj?.strOrNull("english")
                ?: titleObj?.strOrNull("romaji")
                ?: titleObj?.strOrNull("native")
                ?: return@mapNotNull null
            val alId = (obj["id"] as? JsonPrimitive)?.intOrNull?.toString() ?: return@mapNotNull null
            val malId = (obj["idMal"] as? JsonPrimitive)?.intOrNull?.toString()
            val format = obj.strOrNull("format")
            val resolvedType = if (format.equals("MOVIE", ignoreCase = true)) {
                VideoMediaType.MOVIE
            } else {
                VideoMediaType.ANIME
            }
            MediaSearchHit(
                type = resolvedType,
                title = title,
                releaseYear = (obj["seasonYear"] as? JsonPrimitive)?.intOrNull
                    ?: ((obj["startDate"] as? JsonObject)?.get("year") as? JsonPrimitive)?.intOrNull,
                posterUrl = (obj["coverImage"] as? JsonObject)?.strOrNull("large"),
                overview = stripHtml(obj.strOrNull("description")),
                ids = MediaExternalIds(anilist = alId, mal = malId)
            )
        }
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
            collected += MediaSeasonMetadata(
                seasonNumber = nextSeason,
                overview = stripHtml(sequelNode.strOrNull("description")),
                posterUrl = sPoster,
                bannerUrl = sBanner,
                airDate = sYear?.toString(),
                rating = sScore,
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
            val payload = buildJsonObject {
                put("query", nextQuery)
                put("variables", buildJsonObject { put("id", sAlId) })
            }.toString()
            val req = Request.Builder()
                .url(ANILIST_URL)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json")
                .build()
            val nextRoot = okHttpClient.executeJsonObject(req, json).getOrNull() ?: break
            currentMedia = (nextRoot["data"] as? JsonObject)?.get("Media") as? JsonObject ?: break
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
