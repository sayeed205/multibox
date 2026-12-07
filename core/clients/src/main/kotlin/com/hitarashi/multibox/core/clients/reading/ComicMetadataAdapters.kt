package com.hitarashi.multibox.core.clients.reading

import com.hitarashi.multibox.core.clients.ComicVineApiKeyProvider
import com.hitarashi.multibox.core.clients.MetronCredentialsProvider
import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.internal.stringList
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keyless OpenLibrary metadata adapter (`isbn` / `ol` work ID / book search) for Novels & Light Novels.
 */
@Singleton
class OpenLibraryMetadataAdapter internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val baseApiUrl: String,
    private val coversBaseUrl: String
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json
    ) : this(
        okHttpClient = okHttpClient,
        json = json,
        baseApiUrl = "https://openlibrary.org",
        coversBaseUrl = "https://covers.openlibrary.org"
    )

    fun resolve(ids: MediaExternalIds, titleHint: String? = null): ResolvedReadingMetadata? {
        val cleanIsbn = ids.isbn?.trim()?.replace("-", "")?.takeIf { it.isNotEmpty() }
        val cleanOl = ids.ol?.trim()?.removePrefix("/works/")?.takeIf { it.isNotEmpty() }

        val workId = when {
            cleanOl != null -> cleanOl
            cleanIsbn != null -> resolveWorkIdByIsbn(cleanIsbn)
            !titleHint.isNullOrBlank() -> search(titleHint).firstOrNull()?.ids?.ol
            else -> null
        } ?: return null

        val workObj = okHttpClient.executeJsonObject(
            Request.Builder()
                .url("$baseApiUrl/works/$workId.json")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null

        val title = workObj.strOrNull("title") ?: return null
        val desc = workObj.strOrNull("description") ?: workObj.objOrNull("description")?.strOrNull("value")
        val coverId = workObj.arrOrNull("covers")?.firstOrNull()?.let { (it as? JsonPrimitive)?.intOrNull }
        val coverUrl = coverId?.takeIf { it > 0 }?.let { "$coversBaseUrl/b/id/$it-L.jpg" }
            ?: cleanIsbn?.let { "$coversBaseUrl/b/isbn/$it-L.jpg" }
        val subjects = workObj.stringList("subjects").take(8)
        return ResolvedReadingMetadata(
            title = title,
            overview = desc,
            releaseYear = workObj.strOrNull("first_publish_date")?.let { Regex("\\d{4}").find(it)?.value?.toIntOrNull() },
            coverUrl = coverUrl,
            genres = subjects,
            recommendedDirection = ReadingDirection.LTR,
            ids = ids.copy(ol = workId, isbn = cleanIsbn ?: ids.isbn),
            artworkOptions = coverUrl?.let {
                listOf(MediaArtworkOption(MediaArtworkKind.POSTER, "OpenLibrary", it))
            }.orEmpty()
        )
    }

    fun search(query: String): List<ReadingSearchHit> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val url = "$baseApiUrl/search.json".toHttpUrl().newBuilder()
            .addQueryParameter("q", clean)
            .addQueryParameter("limit", "10")
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(url)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyList()
        return root.arrOrNull("docs").orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val title = obj.strOrNull("title") ?: return@mapNotNull null
            val olId = obj.strOrNull("key")?.removePrefix("/works/")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val isbn = obj.arrOrNull("isbn")?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull }
            val coverId = obj.intOrNull("cover_i")
            val coverUrl = coverId?.let { "$coversBaseUrl/b/id/$it-L.jpg" }
            ReadingSearchHit(
                type = ReadingMediaType.NOVEL,
                title = title,
                releaseYear = obj.intOrNull("first_publish_year"),
                coverUrl = coverUrl,
                authors = obj.stringList("author_name"),
                ids = MediaExternalIds(ol = olId, isbn = isbn)
            )
        }
    }

    private fun resolveWorkIdByIsbn(isbn: String): String? {
        val edition = okHttpClient.executeJsonObject(
            Request.Builder()
                .url("$baseApiUrl/isbn/$isbn.json")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        val firstWorkKey = edition.arrOrNull("works")?.firstOrNull()?.let {
            (it as? JsonObject)?.strOrNull("key")
        }
        return firstWorkKey?.removePrefix("/works/")?.takeIf { it.isNotBlank() }
    }
}

/**
 * ComicVine volume metadata adapter for Western Comics (uses optional [ComicVineApiKeyProvider]).
 */
@Singleton
class ComicVineMetadataAdapter internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val apiKeyProvider: ComicVineApiKeyProvider,
    private val baseApiUrl: String
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json,
        apiKeyProvider: ComicVineApiKeyProvider
    ) : this(
        okHttpClient = okHttpClient,
        json = json,
        apiKeyProvider = apiKeyProvider,
        baseApiUrl = "https://comicvine.gamespot.com/api"
    )

    fun resolve(ids: MediaExternalIds, titleHint: String? = null): ResolvedReadingMetadata? {
        val apiKey = apiKeyProvider.getApiKey().trim().takeIf { it.isNotEmpty() } ?: return null
        val volumeId = ids.cv?.trim()?.removePrefix("4050-")?.takeIf { it.isNotEmpty() }
            ?: titleHint?.trim()?.takeIf { it.isNotEmpty() }?.let { search(it).firstOrNull()?.ids?.cv }
            ?: return null

        val url = "$baseApiUrl/volume/4050-$volumeId/".toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("format", "json")
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(url)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        val res = root.objOrNull("results") ?: return null
        val chapterTitles = fetchVolumeIssueTitles(apiKey, volumeId)
        return parseVolumeObject(res, ids, chapterTitles)
    }

    fun search(query: String): List<ReadingSearchHit> {
        val apiKey = apiKeyProvider.getApiKey().trim().takeIf { it.isNotEmpty() } ?: return emptyList()
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val url = "$baseApiUrl/search/".toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("format", "json")
            .addQueryParameter("resources", "volume")
            .addQueryParameter("query", clean)
            .addQueryParameter("limit", "10")
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(url)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyList()
        return root.arrOrNull("results").orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val parsed = parseVolumeObject(obj, MediaExternalIds()) ?: return@mapNotNull null
            ReadingSearchHit(
                type = ReadingMediaType.COMIC,
                title = parsed.title,
                releaseYear = parsed.releaseYear,
                coverUrl = parsed.coverUrl,
                overview = parsed.overview,
                chaptersCount = parsed.chaptersCount,
                ids = parsed.ids
            )
        }
    }

    internal fun parseVolumeObject(
        res: JsonObject,
        fallbackIds: MediaExternalIds,
        chapterTitles: Map<String, String> = emptyMap()
    ): ResolvedReadingMetadata? {
        val id = (res.intOrNull("id")?.toString() ?: res.strOrNull("id")) ?: return null
        val title = res.strOrNull("name") ?: return null
        val image = res.objOrNull("image")
        val cover = image?.strOrNull("super_url") ?: image?.strOrNull("medium_url") ?: image?.strOrNull("original_url")
        val publisher = res.objOrNull("publisher")?.strOrNull("name")
        val overview = (res.strOrNull("deck") ?: res.strOrNull("description"))
            ?.replace(Regex("<[^>]+>"), " ")
            ?.replace(Regex("\\s{2,}"), " ")
            ?.trim()

        return ResolvedReadingMetadata(
            title = title,
            overview = overview,
            releaseYear = res.strOrNull("start_year")?.toIntOrNull() ?: res.intOrNull("start_year"),
            coverUrl = cover,
            publishers = listOfNotNull(publisher),
            chaptersCount = res.intOrNull("count_of_issues"),
            recommendedDirection = ReadingDirection.LTR,
            ids = fallbackIds.copy(cv = id),
            artworkOptions = cover?.let {
                listOf(MediaArtworkOption(MediaArtworkKind.POSTER, "ComicVine", it))
            }.orEmpty(),
            chapterTitles = chapterTitles
        )
    }

    private fun fetchVolumeIssueTitles(apiKey: String, volumeId: String): Map<String, String> {
        val url = "$baseApiUrl/issues/".toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("format", "json")
            .addQueryParameter("filter", "volume:$volumeId")
            .addQueryParameter("field_list", "issue_number,name")
            .addQueryParameter("sort", "issue_number:asc")
            .addQueryParameter("limit", "100")
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(url)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        root.arrOrNull("results").orEmpty().forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val num = obj.strOrNull("issue_number")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            val name = obj.strOrNull("name")?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
            out.putIfAbsent(num, name)
        }
        return out
    }
}

/**
 * Metron REST API series metadata adapter for Western Comics (uses optional [MetronCredentialsProvider]).
 */
@Singleton
class MetronMetadataAdapter internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val credentialsProvider: MetronCredentialsProvider,
    private val baseApiUrl: String
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json,
        credentialsProvider: MetronCredentialsProvider
    ) : this(
        okHttpClient = okHttpClient,
        json = json,
        credentialsProvider = credentialsProvider,
        baseApiUrl = "https://metron.cloud/api"
    )

    fun resolve(ids: MediaExternalIds, titleHint: String? = null): ResolvedReadingMetadata? {
        val creds = credentialsProvider.getCredentials()
        if (!creds.isConfigured) return null
        val seriesId = ids.metron?.trim()?.toIntOrNull()
            ?: titleHint?.trim()?.takeIf { it.isNotEmpty() }?.let { search(it).firstOrNull()?.ids?.metron?.toIntOrNull() }
            ?: return null

        val basicAuth = Credentials.basic(creds.username, creds.password)
        val obj = okHttpClient.executeJsonObject(
            Request.Builder()
                .url("$baseApiUrl/series/$seriesId/")
                .header("Authorization", basicAuth)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        val chapterTitles = fetchSeriesIssueTitles(seriesId, basicAuth)
        return parseSeriesObject(obj, ids, chapterTitles)
    }

    fun search(query: String): List<ReadingSearchHit> {
        val creds = credentialsProvider.getCredentials()
        if (!creds.isConfigured) return emptyList()
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val basicAuth = Credentials.basic(creds.username, creds.password)
        val url = "$baseApiUrl/series/".toHttpUrl().newBuilder()
            .addQueryParameter("name", clean)
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(url)
                .header("Authorization", basicAuth)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyList()
        return root.arrOrNull("results").orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val parsed = parseSeriesObject(obj, MediaExternalIds()) ?: return@mapNotNull null
            ReadingSearchHit(
                type = ReadingMediaType.COMIC,
                title = parsed.title,
                releaseYear = parsed.releaseYear,
                coverUrl = parsed.coverUrl,
                overview = parsed.overview,
                chaptersCount = parsed.chaptersCount,
                ids = parsed.ids
            )
        }
    }

    internal fun parseSeriesObject(
        obj: JsonObject,
        fallbackIds: MediaExternalIds,
        chapterTitles: Map<String, String> = emptyMap()
    ): ResolvedReadingMetadata? {
        val id = (obj.intOrNull("id")?.toString() ?: obj.strOrNull("id")) ?: return null
        val title = obj.strOrNull("name") ?: obj.strOrNull("series") ?: return null
        val publisher = obj.objOrNull("publisher")?.strOrNull("name")
        val cvId = obj.intOrNull("cv_id")?.toString() ?: obj.strOrNull("cv_id")
        val genres = obj.arrOrNull("genres").orEmpty().mapNotNull {
            (it as? JsonObject)?.strOrNull("name")
        }
        return ResolvedReadingMetadata(
            title = title,
            overview = obj.strOrNull("desc"),
            releaseYear = obj.intOrNull("year_began"),
            endYear = obj.intOrNull("year_end"),
            publishers = listOfNotNull(publisher),
            genres = genres.distinct(),
            chaptersCount = obj.intOrNull("issue_count"),
            recommendedDirection = ReadingDirection.LTR,
            ids = fallbackIds.copy(metron = id, cv = fallbackIds.cv ?: cvId),
            chapterTitles = chapterTitles
        )
    }

    private fun fetchSeriesIssueTitles(seriesId: Int, basicAuth: String): Map<String, String> {
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url("$baseApiUrl/series/$seriesId/issue_list/")
                .header("Authorization", basicAuth)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        root.arrOrNull("results").orEmpty().forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val num = obj.strOrNull("number")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            val name = obj.strOrNull("issue_name")?.trim()?.takeIf { it.isNotBlank() }
                ?: obj.strOrNull("name")?.trim()?.takeIf { it.isNotBlank() }
                ?: return@forEach
            out.putIfAbsent(num, name)
        }
        return out
    }
}
