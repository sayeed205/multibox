package com.hitarashi.multibox.core.clients.reading

import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.doubleOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.formatOneDecimal
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import io.ktor.client.HttpClient
import io.ktor.http.HttpMethod
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class MangaDexMetadataAdapter internal constructor(
    private val httpClient: HttpClient,
    private val json: Json,
    private val baseApiUrl: String,
    private val uploadsBaseUrl: String
) {
    constructor(
        httpClient: HttpClient,
        json: Json
    ) : this(
        httpClient = httpClient,
        json = json,
        baseApiUrl = DEFAULT_API_URL,
        uploadsBaseUrl = DEFAULT_UPLOADS_URL
    )

    suspend fun resolve(ids: MediaExternalIds, titleHint: String? = null): ResolvedReadingMetadata? {
        val mdId = ids.md?.trim()?.takeIf { it.isNotEmpty() }
            ?: titleHint?.trim()?.takeIf { it.isNotEmpty() }?.let { search(it).firstOrNull()?.ids?.md }
            ?: return null

        val mangaUrl = com.hitarashi.multibox.core.clients.internal.buildUrl(
            "$baseApiUrl/manga/$mdId",
            "includes[]" to "cover_art",
            "includes[]" to "author",
            "includes[]" to "artist"
        )
        val root = httpClient.executeJsonObject(
            url = mangaUrl,
            json = json,
            headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
        ).getOrNull() ?: return null
        val data = root.objOrNull("data") ?: return null
        val ratingTen = fetchRating(mdId)
        val chapterTitles = fetchChapterTitles(mdId)
        return parseMangaObject(data, ids, ratingTen, chapterTitles)
    }

    suspend fun search(query: String, type: ReadingMediaType? = null): List<ReadingSearchHit> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()
        val params = buildList {
            add("title" to cleanQuery)
            add("limit" to "12")
            add("includes[]" to "cover_art")
            add("includes[]" to "author")
            when (type) {
                ReadingMediaType.MANHWA -> add("originalLanguage[]" to "ko")
                ReadingMediaType.MANHUA -> {
                    add("originalLanguage[]" to "zh")
                    add("originalLanguage[]" to "zh-hk")
                }
                ReadingMediaType.MANGA -> add("originalLanguage[]" to "ja")
                else -> Unit
            }
        }
        val root = httpClient.executeJsonObject(
            url = com.hitarashi.multibox.core.clients.internal.buildUrl("$baseApiUrl/manga", queryParams = params),
            json = json,
            headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
        ).getOrNull() ?: return emptyList()
        return root.arrOrNull("data").orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val parsed = parseMangaObject(obj, MediaExternalIds(), null) ?: return@mapNotNull null
            val inferredType = inferType(obj.objOrNull("attributes")?.strOrNull("originalLanguage"), type)
            ReadingSearchHit(
                type = inferredType,
                title = parsed.title,
                releaseYear = parsed.releaseYear,
                coverUrl = parsed.coverUrl,
                overview = parsed.overview,
                authors = parsed.authors,
                chaptersCount = parsed.chaptersCount,
                volumesCount = parsed.volumesCount,
                ids = parsed.ids
            )
        }
    }

    internal fun parseMangaObject(
        data: JsonObject,
        fallbackIds: MediaExternalIds,
        bayesianRating: Float?,
        chapterTitles: Map<String, String> = emptyMap()
    ): ResolvedReadingMetadata? {
        val mdId = data.strOrNull("id") ?: return null
        val attr = data.objOrNull("attributes") ?: return null
        val titleObj = attr.objOrNull("title")
        val title = titleObj?.strOrNull("en")
            ?: titleObj?.strOrNull("ja-ro")
            ?: titleObj?.values?.firstNotNullOfOrNull { it.toString().trim('"').takeIf(String::isNotBlank) }
            ?: return null

        val altTitles = attr.arrOrNull("altTitles").orEmpty().flatMap { elem ->
            val altObj = elem as? JsonObject ?: return@flatMap emptyList()
            altObj.keys.mapNotNull { key -> altObj.strOrNull(key) }
        }.distinct()
        val origTitle = attr.arrOrNull("altTitles").orEmpty().firstNotNullOfOrNull { elem ->
            val o = elem as? JsonObject ?: return@firstNotNullOfOrNull null
            o.strOrNull("ja") ?: o.strOrNull("ko") ?: o.strOrNull("zh")
        }

        val descObj = attr.objOrNull("description")
        val overview = descObj?.strOrNull("en")
            ?: descObj?.keys?.firstNotNullOfOrNull { descObj.strOrNull(it) }

        val authors = mutableListOf<String>()
        val artists = mutableListOf<String>()
        var coverFilename: String? = null
        data.arrOrNull("relationships").orEmpty().forEach { elem ->
            val rel = elem as? JsonObject ?: return@forEach
            val relAttr = rel.objOrNull("attributes") ?: return@forEach
            when (rel.strOrNull("type")) {
                "cover_art" -> if (coverFilename == null) coverFilename = relAttr.strOrNull("fileName")
                "author" -> relAttr.strOrNull("name")?.let(authors::add)
                "artist" -> relAttr.strOrNull("name")?.let(artists::add)
            }
        }
        val coverUrl = coverFilename?.let { "$uploadsBaseUrl/covers/$mdId/$it.512.jpg" }
        val originalCoverUrl = coverFilename?.let { "$uploadsBaseUrl/covers/$mdId/$it" }

        val genres = mutableListOf<String>()
        val tags = mutableListOf<String>()
        attr.arrOrNull("tags").orEmpty().forEach { elem ->
            val tagObj = elem as? JsonObject ?: return@forEach
            val tagAttr = tagObj.objOrNull("attributes") ?: return@forEach
            val name = tagAttr.objOrNull("name")?.strOrNull("en") ?: return@forEach
            if (tagAttr.strOrNull("group") == "genre") genres += name else tags += name
        }

        val links = attr.objOrNull("links")
        val mergedIds = fallbackIds.copy(
            md = mdId,
            anilist = fallbackIds.anilist ?: links?.strOrNull("al"),
            mal = fallbackIds.mal ?: links?.strOrNull("mal"),
            kitsu = fallbackIds.kitsu ?: links?.strOrNull("kt"),
            mu = fallbackIds.mu ?: links?.strOrNull("mu")
        )

        val artworks = buildList {
            coverUrl?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "MangaDex", it)) }
            originalCoverUrl?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "MangaDex Full", it)) }
        }
        val ratings = bayesianRating?.let { score ->
            listOf(
                MediaProviderRating(
                    provider = "mangadex",
                    scoreText = formatOneDecimal(score.toDouble()),
                    normalizedTenScale = score,
                    pageUrl = "https://mangadex.org/title/$mdId"
                )
            )
        }.orEmpty()

        val origLang = attr.strOrNull("originalLanguage")
        val recommendedDir = when (origLang) {
            "ko", "zh", "zh-hk" -> ReadingDirection.WEBTOON
            else -> ReadingDirection.RTL
        }

        return ResolvedReadingMetadata(
            title = title,
            originalTitle = origTitle,
            alternativeTitles = altTitles,
            overview = overview,
            releaseYear = attr.intOrNull("year"),
            coverUrl = coverUrl ?: originalCoverUrl,
            authors = authors.distinct(),
            artists = artists.distinct(),
            genres = genres.distinct(),
            tags = tags.distinct(),
            status = attr.strOrNull("status"),
            chaptersCount = attr.strOrNull("lastChapter")?.toFloatOrNull()?.toInt(),
            volumesCount = attr.strOrNull("lastVolume")?.toFloatOrNull()?.toInt(),
            rating = bayesianRating,
            recommendedDirection = recommendedDir,
            ids = mergedIds,
            providerRatings = ratings,
            artworkOptions = artworks,
            chapterTitles = chapterTitles
        )
    }

    internal suspend fun fetchChapterTitles(mdId: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var offset = 0
        val limit = 500
        for (page in 0 until 2) {
            val feedUrl = com.hitarashi.multibox.core.clients.internal.buildUrl(
                "$baseApiUrl/manga/$mdId/feed",
                "limit" to limit.toString(),
                "offset" to offset.toString(),
                "translatedLanguage[]" to "en",
                "order[chapter]" to "asc",
                "includeFuturePublishAt" to "0"
            )
            val root = httpClient.executeJsonObject(
                url = feedUrl,
                json = json,
                headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
            ).getOrNull() ?: break
            val items = root.arrOrNull("data").orEmpty()
            for (elem in items) {
                val obj = elem as? JsonObject ?: continue
                val attr = obj.objOrNull("attributes") ?: continue
                val chNum = normalizeChapterKey(attr.strOrNull("chapter")) ?: continue
                val chTitle = attr.strOrNull("title")?.trim()?.takeIf { it.isNotBlank() } ?: continue
                if (!result.containsKey(chNum)) result[chNum] = chTitle
            }
            val total = root.intOrNull("total") ?: items.size
            offset += items.size
            if (items.size < limit || offset >= total) break
        }
        return result
    }

    private fun normalizeChapterKey(raw: String?): String? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val num = clean.toFloatOrNull() ?: return clean
        val i = num.toInt()
        return if (num == i.toFloat()) i.toString() else num.toString()
    }

    internal suspend fun fetchRating(mdId: String): Float? {
        val root = httpClient.executeJsonObject(
            url = "$baseApiUrl/statistics/manga/$mdId",
            json = json,
            headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
        ).getOrNull() ?: return null
        val stats = root.objOrNull("statistics")?.objOrNull(mdId) ?: return null
        val ratingObj = stats.objOrNull("rating") ?: return null
        return (ratingObj.doubleOrNull("bayesian") ?: ratingObj.doubleOrNull("average"))?.toFloat()
    }

    private fun inferType(origLang: String?, fallback: ReadingMediaType?): ReadingMediaType =
        when (origLang?.lowercase()) {
            "ko" -> ReadingMediaType.MANHWA
            "zh", "zh-hk" -> ReadingMediaType.MANHUA
            "ja" -> fallback ?: ReadingMediaType.MANGA
            else -> fallback ?: ReadingMediaType.MANGA
        }

    private companion object {
        const val DEFAULT_API_URL = "https://api.mangadex.org"
        const val DEFAULT_UPLOADS_URL = "https://uploads.mangadex.org"
    }
}
