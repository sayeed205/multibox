package com.hitarashi.multibox.core.clients.reading

import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.doubleOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keyless MangaDex API v5 metadata & search adapter (works with UUID `md` or title search),
 * extracting cover art, creators, cross-linked IDs (`anilist`, `mal`, `kitsu`, `mu`), and Bayesian rating.
 */
@Singleton
class MangaDexMetadataAdapter internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val baseApiUrl: String,
    private val uploadsBaseUrl: String
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json
    ) : this(
        okHttpClient = okHttpClient,
        json = json,
        baseApiUrl = DEFAULT_API_URL,
        uploadsBaseUrl = DEFAULT_UPLOADS_URL
    )

    fun resolve(ids: MediaExternalIds, titleHint: String? = null): ResolvedReadingMetadata? {
        val mdId = ids.md?.trim()?.takeIf { it.isNotEmpty() }
            ?: titleHint?.trim()?.takeIf { it.isNotEmpty() }?.let { search(it).firstOrNull()?.ids?.md }
            ?: return null

        val mangaUrl = "$baseApiUrl/manga/$mdId".toHttpUrl().newBuilder()
            .addQueryParameter("includes[]", "cover_art")
            .addQueryParameter("includes[]", "author")
            .addQueryParameter("includes[]", "artist")
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(mangaUrl)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        val data = root.objOrNull("data") ?: return null
        val ratingTen = fetchRating(mdId)
        val chapterTitles = fetchChapterTitles(mdId)
        return parseMangaObject(data, ids, ratingTen, chapterTitles)
    }

    fun search(query: String, type: ReadingMediaType? = null): List<ReadingSearchHit> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()
        val urlBuilder = "$baseApiUrl/manga".toHttpUrl().newBuilder()
            .addQueryParameter("title", cleanQuery)
            .addQueryParameter("limit", "12")
            .addQueryParameter("includes[]", "cover_art")
            .addQueryParameter("includes[]", "author")
        when (type) {
            ReadingMediaType.MANHWA -> urlBuilder.addQueryParameter("originalLanguage[]", "ko")
            ReadingMediaType.MANHUA -> {
                urlBuilder.addQueryParameter("originalLanguage[]", "zh")
                urlBuilder.addQueryParameter("originalLanguage[]", "zh-hk")
            }
            ReadingMediaType.MANGA -> urlBuilder.addQueryParameter("originalLanguage[]", "ja")
            else -> Unit
        }
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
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
                    scoreText = String.format(Locale.US, "%.1f", score),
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

    internal fun fetchChapterTitles(mdId: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var offset = 0
        val limit = 500
        for (page in 0 until 2) {
            val feedUrl = "$baseApiUrl/manga/$mdId/feed".toHttpUrl().newBuilder()
                .addQueryParameter("limit", limit.toString())
                .addQueryParameter("offset", offset.toString())
                .addQueryParameter("translatedLanguage[]", "en")
                .addQueryParameter("order[chapter]", "asc")
                .addQueryParameter("includeFuturePublishAt", "0")
                .build()
            val root = okHttpClient.executeJsonObject(
                Request.Builder()
                    .url(feedUrl)
                    .header("User-Agent", TRACKER_USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build(),
                json
            ).getOrNull() ?: break
            val items = root.arrOrNull("data").orEmpty()
            for (elem in items) {
                val obj = elem as? JsonObject ?: continue
                val attr = obj.objOrNull("attributes") ?: continue
                val chNum = normalizeChapterKey(attr.strOrNull("chapter")) ?: continue
                val chTitle = attr.strOrNull("title")?.trim()?.takeIf { it.isNotBlank() } ?: continue
                result.putIfAbsent(chNum, chTitle)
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

    internal fun fetchRating(mdId: String): Float? {
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url("$baseApiUrl/statistics/manga/$mdId")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        val stats = root.objOrNull("statistics")?.objOrNull(mdId) ?: return null
        val ratingObj = stats.objOrNull("rating") ?: return null
        return (ratingObj.doubleOrNull("bayesian") ?: ratingObj.doubleOrNull("average"))?.toFloat()
    }

    private fun inferType(origLang: String?, fallback: ReadingMediaType?): ReadingMediaType =
        when (origLang?.lowercase(Locale.ROOT)) {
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
