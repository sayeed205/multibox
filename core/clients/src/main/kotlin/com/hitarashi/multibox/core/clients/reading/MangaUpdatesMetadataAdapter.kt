package com.hitarashi.multibox.core.clients.reading

import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.VND_API_JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.doubleOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.longOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keyless MangaUpdates REST v1 series lookup & search adapter.
 */
@Singleton
class MangaUpdatesMetadataAdapter internal constructor(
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
        val muId = ids.mu?.trim()?.takeIf { it.isNotEmpty() }
            ?: titleHint?.trim()?.takeIf { it.isNotEmpty() }?.let { search(it).firstOrNull()?.ids?.mu }
            ?: return null

        val obj = okHttpClient.executeJsonObject(
            Request.Builder()
                .url("$baseApiUrl/series/$muId")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        return parseSeriesRecord(obj, ids)
    }

    fun search(query: String, type: ReadingMediaType? = null): List<ReadingSearchHit> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val payload = buildJsonObject {
            put("search", clean)
            put("perpage", 12)
        }.toString()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url("$baseApiUrl/series/search")
                .post(payload.toRequestBody(VND_API_JSON_MEDIA_TYPE))
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .build(),
            json
        ).getOrNull() ?: return emptyList()
        return root.arrOrNull("results").orEmpty().mapNotNull { elem ->
            val record = (elem as? JsonObject)?.objOrNull("record") ?: return@mapNotNull null
            val parsed = parseSeriesRecord(record, MediaExternalIds()) ?: return@mapNotNull null
            val inferred = when (record.strOrNull("type")?.lowercase(Locale.ROOT)) {
                "manhwa" -> ReadingMediaType.MANHWA
                "manhua" -> ReadingMediaType.MANHUA
                "novel", "light novel" -> ReadingMediaType.LIGHT_NOVEL
                "doujinshi" -> ReadingMediaType.DOUJINSHI
                "comic" -> ReadingMediaType.COMIC
                else -> type ?: ReadingMediaType.MANGA
            }
            ReadingSearchHit(
                type = inferred,
                title = parsed.title,
                releaseYear = parsed.releaseYear,
                coverUrl = parsed.coverUrl,
                overview = parsed.overview,
                chaptersCount = parsed.chaptersCount,
                rating = parsed.rating,
                ids = parsed.ids
            )
        }
    }

    internal fun parseSeriesRecord(
        obj: JsonObject,
        fallbackIds: MediaExternalIds
    ): ResolvedReadingMetadata? {
        val id = (obj.longOrNull("series_id")?.toString() ?: obj.strOrNull("series_id")) ?: return null
        val title = obj.strOrNull("title") ?: return null
        val cover = obj.objOrNull("image")?.objOrNull("url")?.let {
            it.strOrNull("original") ?: it.strOrNull("thumb")
        }
        val rating = (obj.doubleOrNull("bayesian_rating") ?: obj.doubleOrNull("rating"))?.toFloat()
        val genres = obj.arrOrNull("genres").orEmpty().mapNotNull {
            (it as? JsonObject)?.strOrNull("genre")
        }
        val tags = obj.arrOrNull("categories").orEmpty().mapNotNull {
            (it as? JsonObject)?.strOrNull("category")
        }
        val authors = mutableListOf<String>()
        val artists = mutableListOf<String>()
        obj.arrOrNull("authors").orEmpty().forEach { elem ->
            val a = elem as? JsonObject ?: return@forEach
            val name = a.strOrNull("name") ?: return@forEach
            when (a.strOrNull("type")?.lowercase(Locale.ROOT)) {
                "artist" -> artists += name
                else -> authors += name
            }
        }
        val publishers = obj.arrOrNull("publishers").orEmpty().mapNotNull {
            (it as? JsonObject)?.strOrNull("publisher_name")
        }
        val ratings = rating?.let { r ->
            listOf(
                MediaProviderRating(
                    provider = "mangaupdates",
                    scoreText = String.format(Locale.US, "%.1f", r),
                    normalizedTenScale = r,
                    pageUrl = obj.strOrNull("url") ?: "https://www.mangaupdates.com/series/$id"
                )
            )
        }.orEmpty()
        val artworks = cover?.let {
            listOf(MediaArtworkOption(MediaArtworkKind.POSTER, "MangaUpdates", it))
        }.orEmpty()
        val cleanOverview = obj.strOrNull("description")
            ?.replace(Regex("<[^>]+>"), " ")
            ?.replace(Regex("\\s{2,}"), " ")
            ?.trim()

        return ResolvedReadingMetadata(
            title = title,
            alternativeTitles = obj.arrOrNull("associated").orEmpty().mapNotNull {
                (it as? JsonObject)?.strOrNull("title")
            }.distinct(),
            overview = cleanOverview,
            releaseYear = obj.strOrNull("year")?.toIntOrNull() ?: obj.intOrNull("year"),
            coverUrl = cover,
            authors = authors.distinct(),
            artists = artists.distinct(),
            publishers = publishers.distinct(),
            genres = genres.distinct(),
            tags = tags.distinct(),
            status = obj.strOrNull("status"),
            chaptersCount = obj.intOrNull("latest_chapter"),
            rating = rating,
            ids = fallbackIds.copy(mu = id),
            providerRatings = ratings,
            artworkOptions = artworks
        )
    }

    private companion object {
        const val DEFAULT_API_URL = "https://api.mangaupdates.com/v1"
    }
}
