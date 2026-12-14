package com.hitarashi.multibox.core.clients.reading

import com.hitarashi.multibox.core.clients.ComicVineApiKeyProvider
import com.hitarashi.multibox.core.clients.MetronCredentialsProvider
import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.basicAuthHeader
import com.hitarashi.multibox.core.clients.internal.buildUrl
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
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

class OpenLibraryMetadataAdapter internal constructor(
    private val httpClient: HttpClient,
    private val json: Json,
    private val baseApiUrl: String,
    private val coversBaseUrl: String
) {
    constructor(
        httpClient: HttpClient,
        json: Json
    ) : this(
        httpClient = httpClient,
        json = json,
        baseApiUrl = "https://openlibrary.org",
        coversBaseUrl = "https://covers.openlibrary.org"
    )

    suspend fun resolve(ids: MediaExternalIds, titleHint: String? = null): ResolvedReadingMetadata? {
        val cleanIsbn = ids.isbn?.trim()?.replace("-", "")?.takeIf { it.isNotEmpty() }
        val cleanOl = ids.ol?.trim()?.removePrefix("/works/")?.takeIf { it.isNotEmpty() }

        val workId = when {
            cleanOl != null -> cleanOl
            cleanIsbn != null -> resolveWorkIdByIsbn(cleanIsbn)
            !titleHint.isNullOrBlank() -> search(titleHint).firstOrNull()?.ids?.ol
            else -> null
        } ?: return null

        val workObj = httpClient.executeJsonObject(
            url = "$baseApiUrl/works/$workId.json",
            json = json,
            headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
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

    suspend fun search(query: String): List<ReadingSearchHit> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val url = buildUrl("$baseApiUrl/search.json", "q" to clean, "limit" to "10")
        val root = httpClient.executeJsonObject(
            url = url,
            json = json,
            headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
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

    private suspend fun resolveWorkIdByIsbn(isbn: String): String? {
        val edition = httpClient.executeJsonObject(
            url = "$baseApiUrl/isbn/$isbn.json",
            json = json,
            headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
        ).getOrNull() ?: return null
        val firstWorkKey = edition.arrOrNull("works")?.firstOrNull()?.let {
            (it as? JsonObject)?.strOrNull("key")
        }
        return firstWorkKey?.removePrefix("/works/")?.takeIf { it.isNotBlank() }
    }
}

class ComicVineMetadataAdapter internal constructor(
    private val httpClient: HttpClient,
    private val json: Json,
    private val apiKeyProvider: ComicVineApiKeyProvider,
    private val baseApiUrl: String
) {
    constructor(
        httpClient: HttpClient,
        json: Json,
        apiKeyProvider: ComicVineApiKeyProvider
    ) : this(
        httpClient = httpClient,
        json = json,
        apiKeyProvider = apiKeyProvider,
        baseApiUrl = "https://comicvine.gamespot.com/api"
    )

    suspend fun resolve(ids: MediaExternalIds, titleHint: String? = null): ResolvedReadingMetadata? {
        val apiKey = apiKeyProvider.getApiKey().trim().takeIf { it.isNotEmpty() } ?: return null
        val volumeId = ids.cv?.trim()?.removePrefix("4050-")?.takeIf { it.isNotEmpty() }
            ?: titleHint?.trim()?.takeIf { it.isNotEmpty() }?.let { search(it).firstOrNull()?.ids?.cv }
            ?: return null

        val url = buildUrl(
            "$baseApiUrl/volume/4050-$volumeId/",
            "api_key" to apiKey,
            "format" to "json"
        )
        val root = httpClient.executeJsonObject(
            url = url,
            json = json,
            headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
        ).getOrNull() ?: return null
        val res = root.objOrNull("results") ?: return null
        val chapterTitles = fetchVolumeIssueTitles(apiKey, volumeId)
        return parseVolumeObject(res, ids, chapterTitles)
    }

    suspend fun search(query: String): List<ReadingSearchHit> {
        val apiKey = apiKeyProvider.getApiKey().trim().takeIf { it.isNotEmpty() } ?: return emptyList()
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val url = buildUrl(
            "$baseApiUrl/search/",
            "api_key" to apiKey,
            "format" to "json",
            "resources" to "volume",
            "query" to clean,
            "limit" to "10"
        )
        val root = httpClient.executeJsonObject(
            url = url,
            json = json,
            headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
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

    private suspend fun fetchVolumeIssueTitles(apiKey: String, volumeId: String): Map<String, String> {
        val url = buildUrl(
            "$baseApiUrl/issues/",
            "api_key" to apiKey,
            "format" to "json",
            "filter" to "volume:$volumeId",
            "field_list" to "issue_number,name",
            "sort" to "issue_number:asc",
            "limit" to "100"
        )
        val root = httpClient.executeJsonObject(
            url = url,
            json = json,
            headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json")
        ).getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        root.arrOrNull("results").orEmpty().forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val num = obj.strOrNull("issue_number")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            val name = obj.strOrNull("name")?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
            if (!out.containsKey(num)) out[num] = name
        }
        return out
    }
}

class MetronMetadataAdapter internal constructor(
    private val httpClient: HttpClient,
    private val json: Json,
    private val credentialsProvider: MetronCredentialsProvider,
    private val baseApiUrl: String
) {
    constructor(
        httpClient: HttpClient,
        json: Json,
        credentialsProvider: MetronCredentialsProvider
    ) : this(
        httpClient = httpClient,
        json = json,
        credentialsProvider = credentialsProvider,
        baseApiUrl = "https://metron.cloud/api"
    )

    suspend fun resolve(ids: MediaExternalIds, titleHint: String? = null): ResolvedReadingMetadata? {
        val creds = credentialsProvider.getCredentials()
        if (!creds.isConfigured) return null
        val seriesId = ids.metron?.trim()?.toIntOrNull()
            ?: titleHint?.trim()?.takeIf { it.isNotEmpty() }?.let { search(it).firstOrNull()?.ids?.metron?.toIntOrNull() }
            ?: return null

        val basicAuth = basicAuthHeader(creds.username, creds.password)
        val obj = httpClient.executeJsonObject(
            url = "$baseApiUrl/series/$seriesId/",
            json = json,
            headers = mapOf(
                "Authorization" to basicAuth,
                "User-Agent" to TRACKER_USER_AGENT,
                "Accept" to "application/json"
            )
        ).getOrNull() ?: return null
        val chapterTitles = fetchSeriesIssueTitles(seriesId, basicAuth)
        return parseSeriesObject(obj, ids, chapterTitles)
    }

    suspend fun search(query: String): List<ReadingSearchHit> {
        val creds = credentialsProvider.getCredentials()
        if (!creds.isConfigured) return emptyList()
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val basicAuth = basicAuthHeader(creds.username, creds.password)
        val url = buildUrl("$baseApiUrl/series/", "name" to clean)
        val root = httpClient.executeJsonObject(
            url = url,
            json = json,
            headers = mapOf(
                "Authorization" to basicAuth,
                "User-Agent" to TRACKER_USER_AGENT,
                "Accept" to "application/json"
            )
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

    private suspend fun fetchSeriesIssueTitles(seriesId: Int, basicAuth: String): Map<String, String> {
        val root = httpClient.executeJsonObject(
            url = "$baseApiUrl/series/$seriesId/issue_list/",
            json = json,
            headers = mapOf(
                "Authorization" to basicAuth,
                "User-Agent" to TRACKER_USER_AGENT,
                "Accept" to "application/json"
            )
        ).getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        root.arrOrNull("results").orEmpty().forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val num = obj.strOrNull("number")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            val name = obj.strOrNull("issue_name")?.trim()?.takeIf { it.isNotBlank() }
                ?: obj.strOrNull("name")?.trim()?.takeIf { it.isNotBlank() }
                ?: return@forEach
            if (!out.containsKey(num)) out[num] = name
        }
        return out
    }
}
