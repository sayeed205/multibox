package com.hitarashi.multibox.core.clients.reading

import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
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
 * Keyless Kitsu JSON:API manga/novel lookup & search adapter (`https://kitsu.app/api/edge/manga`).
 */
@Singleton
class KitsuReadingMetadataAdapter internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val baseApiUrl: String
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json
    ) : this(okHttpClient = okHttpClient, json = json, baseApiUrl = DEFAULT_API_URL)

    fun resolve(ids: MediaExternalIds, titleHint: String? = null): ResolvedReadingMetadata? {
        val kitsuId = ids.kitsu?.trim()?.takeIf { it.isNotEmpty() }
        if (kitsuId != null) {
            val root = okHttpClient.executeJsonObject(
                Request.Builder()
                    .url("$baseApiUrl/manga/$kitsuId")
                    .header("User-Agent", TRACKER_USER_AGENT)
                    .header("Accept", "application/vnd.api+json")
                    .get()
                    .build(),
                json
            ).getOrNull() ?: return null
            val data = root.objOrNull("data") ?: return null
            val chapterTitles = fetchChapterTitles(kitsuId)
            return parseKitsuManga(data, ids, chapterTitles)
        }
        val cleanHint = titleHint?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val first = search(cleanHint).firstOrNull() ?: return null
        return resolve(first.ids, null)
    }

    fun search(query: String, type: ReadingMediaType? = null): List<ReadingSearchHit> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val url = "$baseApiUrl/manga".toHttpUrl().newBuilder()
            .addQueryParameter("filter[text]", clean)
            .addQueryParameter("page[limit]", "12")
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(url)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/vnd.api+json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyList()
        return root.arrOrNull("data").orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val parsed = parseKitsuManga(obj, MediaExternalIds()) ?: return@mapNotNull null
            val subtype = obj.objOrNull("attributes")?.strOrNull("subtype")
            val inferred = ReadingMediaType.fromWire(subtype) ?: type ?: ReadingMediaType.MANGA
            ReadingSearchHit(
                type = inferred,
                title = parsed.title,
                releaseYear = parsed.releaseYear,
                coverUrl = parsed.coverUrl,
                overview = parsed.overview,
                chaptersCount = parsed.chaptersCount,
                volumesCount = parsed.volumesCount,
                rating = parsed.rating,
                ids = parsed.ids
            )
        }
    }

    internal fun parseKitsuManga(
        obj: JsonObject,
        fallbackIds: MediaExternalIds,
        chapterTitles: Map<String, String> = emptyMap()
    ): ResolvedReadingMetadata? {
        val kitsuId = obj.strOrNull("id") ?: return null
        val attr = obj.objOrNull("attributes") ?: return null
        val titles = attr.objOrNull("titles")
        val title = attr.strOrNull("canonicalTitle")
            ?: titles?.strOrNull("en")
            ?: titles?.strOrNull("en_jp")
            ?: titles?.strOrNull("ja_jp")
            ?: return null
        val poster = attr.objOrNull("posterImage")?.let {
            it.strOrNull("large") ?: it.strOrNull("original") ?: it.strOrNull("medium")
        }
        val cover = attr.objOrNull("coverImage")?.let {
            it.strOrNull("large") ?: it.strOrNull("original")
        }
        val avgRating = attr.strOrNull("averageRating")?.toFloatOrNull()?.let { it / 10f }
        val startYear = attr.strOrNull("startDate")?.take(4)?.toIntOrNull()
        val endYear = attr.strOrNull("endDate")?.take(4)?.toIntOrNull()

        val artworks = buildList {
            poster?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "Kitsu", it)) }
            cover?.let { add(MediaArtworkOption(MediaArtworkKind.BANNER, "Kitsu", it)) }
        }
        val ratings = avgRating?.let { r ->
            listOf(
                MediaProviderRating(
                    provider = "kitsu",
                    scoreText = String.format(Locale.US, "%.1f", r),
                    normalizedTenScale = r,
                    pageUrl = "https://kitsu.app/manga/$kitsuId"
                )
            )
        }.orEmpty()

        return ResolvedReadingMetadata(
            title = title,
            originalTitle = titles?.strOrNull("ja_jp"),
            overview = attr.strOrNull("synopsis") ?: attr.strOrNull("description"),
            releaseYear = startYear,
            endYear = endYear,
            coverUrl = poster,
            bannerUrl = cover,
            status = attr.strOrNull("status"),
            chaptersCount = attr.intOrNull("chapterCount"),
            volumesCount = attr.intOrNull("volumeCount"),
            rating = avgRating,
            ids = fallbackIds.copy(kitsu = kitsuId),
            providerRatings = ratings,
            artworkOptions = artworks,
            chapterTitles = chapterTitles
        )
    }

    internal fun fetchChapterTitles(kitsuId: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var offset = 0
        val limit = 20
        for (page in 0 until 45) {
            val url = "$baseApiUrl/manga/$kitsuId/chapters".toHttpUrl().newBuilder()
                .addQueryParameter("page[limit]", limit.toString())
                .addQueryParameter("page[offset]", offset.toString())
                .addQueryParameter("sort", "number")
                .build()
            val root = okHttpClient.executeJsonObject(
                Request.Builder()
                    .url(url)
                    .header("User-Agent", TRACKER_USER_AGENT)
                    .header("Accept", "application/vnd.api+json")
                    .get()
                    .build(),
                json
            ).getOrNull() ?: break
            val items = root.arrOrNull("data").orEmpty()
            if (items.isEmpty()) break
            var pageAdded = 0
            for (elem in items) {
                val attr = (elem as? JsonObject)?.objOrNull("attributes") ?: continue
                val num = attr.intOrNull("number")?.toString()
                    ?: attr.strOrNull("number")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: continue
                val titlesObj = attr.objOrNull("titles")
                val chTitle = (attr.strOrNull("canonicalTitle")
                    ?: titlesObj?.strOrNull("en_us")
                    ?: titlesObj?.strOrNull("en")
                    ?: titlesObj?.strOrNull("en_jp"))
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: continue
                if (result.putIfAbsent(num, chTitle) == null) pageAdded++
            }
            // Kitsu either populates chapter titles consistently or omits them across the whole series.
            if (page == 0 && pageAdded == 0) break
            val totalCount = root.objOrNull("meta")?.intOrNull("count") ?: Int.MAX_VALUE
            offset += items.size
            if (items.size < limit || offset >= totalCount) break
        }
        return result
    }

    private companion object {
        const val DEFAULT_API_URL = "https://kitsu.app/api/edge"
    }
}
