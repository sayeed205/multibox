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
 * Keyless Jikan v4 (MyAnimeList REST) metadata & search adapter for Manga, Manhwa, Manhua,
 * Light Novels, and One-shots.
 */
@Singleton
class JikanReadingMetadataAdapter internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val baseApiUrl: String
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json
    ) : this(okHttpClient = okHttpClient, json = json, baseApiUrl = DEFAULT_API_URL)

    fun resolve(ids: MediaExternalIds): ResolvedReadingMetadata? {
        val malId = ids.mal?.trim()?.toIntOrNull() ?: return null
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url("$baseApiUrl/manga/$malId/full")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        val data = root.objOrNull("data") ?: return null
        return parseMangaObject(data, ids)
    }

    fun search(query: String, type: ReadingMediaType? = null): List<ReadingSearchHit> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val urlBuilder = "$baseApiUrl/manga".toHttpUrl().newBuilder()
            .addQueryParameter("q", clean)
            .addQueryParameter("limit", "12")
        val jikanType = when (type) {
            ReadingMediaType.LIGHT_NOVEL -> "lightnovel"
            ReadingMediaType.NOVEL -> "novel"
            ReadingMediaType.MANHWA -> "manhwa"
            ReadingMediaType.MANHUA -> "manhua"
            ReadingMediaType.ONESHOT -> "oneshot"
            ReadingMediaType.DOUJINSHI -> "doujin"
            ReadingMediaType.MANGA -> "manga"
            else -> null
        }
        jikanType?.let { urlBuilder.addQueryParameter("type", it) }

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
            val parsed = parseMangaObject(obj, MediaExternalIds()) ?: return@mapNotNull null
            val inferred = ReadingMediaType.fromWire(obj.strOrNull("type")) ?: type ?: ReadingMediaType.MANGA
            ReadingSearchHit(
                type = inferred,
                title = parsed.title,
                releaseYear = parsed.releaseYear,
                coverUrl = parsed.coverUrl,
                overview = parsed.overview,
                authors = parsed.authors,
                chaptersCount = parsed.chaptersCount,
                volumesCount = parsed.volumesCount,
                rating = parsed.rating,
                ids = parsed.ids
            )
        }
    }

    internal fun parseMangaObject(
        obj: JsonObject,
        fallbackIds: MediaExternalIds
    ): ResolvedReadingMetadata? {
        val malId = obj.intOrNull("mal_id")?.toString() ?: return null
        val title = obj.strOrNull("title_english") ?: obj.strOrNull("title") ?: return null
        val origTitle = obj.strOrNull("title_japanese") ?: obj.strOrNull("title")
        val jpg = obj.objOrNull("images")?.objOrNull("jpg")
        val cover = jpg?.strOrNull("large_image_url") ?: jpg?.strOrNull("image_url")
        val score = obj.doubleOrNull("score")?.toFloat()
        val authors = obj.arrOrNull("authors").orEmpty().mapNotNull {
            (it as? JsonObject)?.strOrNull("name")
        }
        val genres = (obj.arrOrNull("genres").orEmpty() + obj.arrOrNull("themes").orEmpty()).mapNotNull {
            (it as? JsonObject)?.strOrNull("name")
        }
        val publishers = obj.arrOrNull("serializations").orEmpty().mapNotNull {
            (it as? JsonObject)?.strOrNull("name")
        }
        val releaseYear = obj.objOrNull("published")?.objOrNull("prop")?.objOrNull("from")?.intOrNull("year")
        val endYear = obj.objOrNull("published")?.objOrNull("prop")?.objOrNull("to")?.intOrNull("year")

        val ratings = score?.let { r ->
            listOf(
                MediaProviderRating(
                    provider = "mal",
                    scoreText = String.format(Locale.US, "%.1f", r),
                    normalizedTenScale = r,
                    pageUrl = obj.strOrNull("url") ?: "https://myanimelist.net/manga/$malId"
                )
            )
        }.orEmpty()

        return ResolvedReadingMetadata(
            title = title,
            originalTitle = origTitle,
            overview = obj.strOrNull("synopsis"),
            releaseYear = releaseYear,
            endYear = endYear,
            coverUrl = cover,
            authors = authors.distinct(),
            publishers = publishers.distinct(),
            genres = genres.distinct(),
            status = obj.strOrNull("status"),
            chaptersCount = obj.intOrNull("chapters"),
            volumesCount = obj.intOrNull("volumes"),
            rating = score,
            ids = fallbackIds.copy(mal = malId),
            providerRatings = ratings,
            artworkOptions = cover?.let {
                listOf(MediaArtworkOption(MediaArtworkKind.POSTER, "MyAnimeList", it))
            }.orEmpty()
        )
    }

    private companion object {
        const val DEFAULT_API_URL = "https://api.jikan.moe/v4"
    }
}
