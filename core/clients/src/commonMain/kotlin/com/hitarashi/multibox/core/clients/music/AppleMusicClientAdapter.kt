package com.hitarashi.multibox.core.clients.music

import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.clients.AppleMusicDeveloperTokenStore
import com.hitarashi.multibox.core.clients.AppleMusicStorefrontProvider
import com.hitarashi.multibox.core.clients.internal.HttpRawResponse
import com.hitarashi.multibox.core.clients.internal.buildUrl
import com.hitarashi.multibox.core.clients.internal.executeRaw
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicCatalogSearchResults
import com.hitarashi.multibox.core.model.applemusic.AppleMusicChartsResult
import com.hitarashi.multibox.core.model.applemusic.AppleMusicCuratorDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicCuratorSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicGenre
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicStationDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.utils.platformIoDispatcher
import io.ktor.client.HttpClient
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * On-device Apple Music MusicKit developer token scraper and catalog batch client. Fetches up to
 * [SONGS_BATCH_LIMIT] song IDs per request with dynamic storefront cascade and 401/403 token
 * invalidation + retry.
 */
@OptIn(ExperimentalTime::class)
class AppleMusicClientAdapter internal constructor(
    private val httpClient: HttpClient,
    private val tokenStore: AppleMusicDeveloperTokenStore,
    private val storefrontProvider: AppleMusicStorefrontProvider,
    private val json: Json = DEFAULT_JSON
) : AppleMusicCatalogClient {

    constructor(
        httpClient: HttpClient,
        tokenStore: AppleMusicDeveloperTokenStore,
        storefrontProvider: AppleMusicStorefrontProvider
    ) : this(
        httpClient = httpClient,
        tokenStore = tokenStore,
        storefrontProvider = storefrontProvider,
        json = DEFAULT_JSON
    )

    private val tokenMutex = Mutex()
    private fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

    override suspend fun getDeveloperToken(forceRefresh: Boolean): String {
        if (!forceRefresh) {
            tokenStore.getValidToken()?.let { return it }
        }
        return tokenMutex.withLock {
            if (!forceRefresh) {
                tokenStore.getValidToken()?.let { return@withLock it }
            }
            val scraped = scrapeDeveloperToken()
            tokenStore.saveToken(scraped, nowMs() + TOKEN_CACHE_MS)
            scraped
        }
    }

    override suspend fun fetchSongsByIds(
        trackIds: List<String>
    ): Map<String, AppleMusicTrackMetadata> = withContext(platformIoDispatcher) {
        val normalizedIds = trackIds
            .map { it.trim() }
            .filter { catalogIdRegex.matches(it) }
            .distinct()
        if (normalizedIds.isEmpty()) return@withContext emptyMap()

        val resolved = LinkedHashMap<String, AppleMusicTrackMetadata>(normalizedIds.size)
        val remaining = normalizedIds.toMutableSet()
        val storefronts = resolveStorefrontCascade().take(MAX_BATCH_STOREFRONTS)
        var anyServerResponse = false
        var lastError: IOException? = null
        var abortCascade = false

        for (storefront in storefronts) {
            if (remaining.isEmpty() || abortCascade) break
            val chunks = remaining.toList().chunked(SONGS_BATCH_LIMIT)
            for (chunk in chunks) {
                val chunkOutcome = fetchChunkAdaptive(storefront, chunk)
                if (chunkOutcome.anySuccess) {
                    anyServerResponse = true
                }
                if (chunkOutcome.lastError != null) {
                    lastError = chunkOutcome.lastError
                }
                chunkOutcome.tracks.forEach { meta ->
                    resolved[meta.trackId] = meta
                    remaining.remove(meta.trackId)
                }
                if (chunkOutcome.rateLimited) {
                    abortCascade = true
                    break
                }
            }
        }
        if (resolved.isEmpty() && !anyServerResponse && lastError != null) {
            throw lastError
        }
        resolved
    }

    private data class AdaptiveChunkResult(
        val tracks: List<AppleMusicTrackMetadata>,
        val anySuccess: Boolean,
        val lastError: IOException?,
        val rateLimited: Boolean = false
    )

    private suspend fun fetchChunkAdaptive(
        storefront: String,
        ids: List<String>
    ): AdaptiveChunkResult {
        return try {
            val fetched = fetchChunkFromStorefront(storefront, ids)
            AdaptiveChunkResult(tracks = fetched, anySuccess = true, lastError = null)
        } catch (err: IOException) {
            val code = (err as? AppleApiHttpException)?.code
            if (code == 429) {
                return AdaptiveChunkResult(
                    tracks = emptyList(),
                    anySuccess = false,
                    lastError = err,
                    rateLimited = true
                )
            }
            val retryableServer5xx = code?.let { it in 500..599 } == true
            if (!retryableServer5xx || ids.size <= RETRY_SUB_CHUNK_SIZE) {
                AdaptiveChunkResult(tracks = emptyList(), anySuccess = false, lastError = err)
            } else {
                val recovered = ArrayList<AppleMusicTrackMetadata>(ids.size)
                var anySubSuccess = false
                var subError: IOException? = null
                var rateLimited = false
                for (subChunk in ids.chunked(RETRY_SUB_CHUNK_SIZE)) {
                    try {
                        recovered += fetchChunkFromStorefront(storefront, subChunk)
                        anySubSuccess = true
                    } catch (subErr: IOException) {
                        subError = subErr
                        if ((subErr as? AppleApiHttpException)?.code == 429) {
                            rateLimited = true
                            break
                        }
                    }
                }
                AdaptiveChunkResult(
                    tracks = recovered,
                    anySuccess = anySubSuccess,
                    lastError = subError ?: err,
                    rateLimited = rateLimited
                )
            }
        }
    }

    override fun resolveStorefrontCascade(): List<String> {
        val detected = storefrontProvider.detectStorefront()
            ?.trim()
            ?.lowercase()
            ?.takeIf { storefrontRegex.matches(it) }
        val ordered = LinkedHashSet<String>()
        if (detected != null) ordered.add(detected)
        ordered.addAll(FALLBACK_STOREFRONTS)
        return ordered.toList()
    }

    private suspend fun fetchChunkFromStorefront(
        storefront: String,
        ids: List<String>
    ): List<AppleMusicTrackMetadata> {
        val url = buildUrl(
            "https://amp-api.music.apple.com/v1/catalog/$storefront",
            "ids[songs]" to ids.joinToString(","),
            "include" to "albums,artists",
            "extend" to "workName,movementName,movementNumber,movementCount"
        )
        return executeAuthorizedGet(url, storefront) { body ->
            parseCatalogSongsPayload(body, storefront, nowMs(), json)
        } ?: emptyList()
    }

    override suspend fun searchSongMetadata(
        query: String,
        hintTokens: Set<String>,
        targetDurationSec: Int
    ): AppleMusicTrackMetadata? = withContext(platformIoDispatcher) {
        val cleanedQuery = query.trim()
        if (cleanedQuery.isEmpty()) return@withContext null

        val normalizedHints = hintTokens
            .map { it.lowercase() }
            .filter { it.length >= 3 }
            .toSet()

        for (storefront in resolveStorefrontCascade().take(MAX_SEARCH_STOREFRONTS)) {
            val candidates = runCatching { searchChunkFromStorefront(storefront, cleanedQuery) }
                .getOrNull()
                .orEmpty()
            if (candidates.isEmpty()) continue
            val best = selectBestSearchMatch(candidates, normalizedHints, targetDurationSec)
            if (best != null) {
                if (best.artists.isEmpty() || best.artistCatalogIds.isEmpty()) {
                    val hydrated = runCatching { fetchSongsByIds(listOf(best.trackId))[best.trackId] }
                        .getOrNull()
                    if (hydrated != null) return@withContext hydrated
                }
                return@withContext best
            }
        }
        null
    }

    override suspend fun searchCatalog(
        query: String,
        limit: Int
    ): AppleMusicCatalogSearchResults = withContext(platformIoDispatcher) {
        val cleanedQuery = query.trim()
        if (cleanedQuery.isEmpty()) return@withContext AppleMusicCatalogSearchResults()
        val effectiveLimit = limit.coerceIn(1, 25)
        for (storefront in resolveStorefrontCascade().take(MAX_SEARCH_STOREFRONTS)) {
            val url = buildUrl(
                "https://amp-api.music.apple.com/v1/catalog/$storefront/search",
                "term" to cleanedQuery,
                "types" to "songs,albums,artists",
                "include[songs]" to "artists,albums",
                "include[albums]" to "artists",
                "limit" to effectiveLimit.toString()
            )
            val parsed = runCatching {
                executeAuthorizedGet(url, storefront) { body ->
                    parseCatalogSearchResultsPayload(body, storefront, nowMs(), json)
                }
            }.getOrNull()
            if (parsed != null &&
                (parsed.songs.isNotEmpty() || parsed.albums.isNotEmpty() || parsed.artists.isNotEmpty())
            ) {
                return@withContext parsed
            }
        }
        AppleMusicCatalogSearchResults()
    }

    override suspend fun fetchAlbumDetail(
        albumId: String,
        preferredStorefront: String?
    ): AppleMusicAlbumDetail? = withContext(platformIoDispatcher) {
        val normalizedId = albumId.trim().takeIf { catalogIdRegex.matches(it) } ?: return@withContext null
        for (storefront in orderedStorefronts(preferredStorefront)) {
            val url = buildUrl(
                "https://amp-api.music.apple.com/v1/catalog/$storefront/albums/$normalizedId",
                "include" to "artists,tracks",
                "extend" to "editorialNotes,workName,movementName,movementNumber,movementCount"
            )
            val detail = runCatching {
                executeAuthorizedGet(url, storefront) { body ->
                    parseAlbumDetailPayload(body, storefront, nowMs(), json)
                }
            }.getOrNull()
            if (detail != null) return@withContext detail
        }
        null
    }

    override suspend fun fetchPlaylistDetail(
        playlistId: String,
        preferredStorefront: String?
    ): AppleMusicPlaylistDetail? = withContext(platformIoDispatcher) {
        val normalizedId = playlistId.trim().takeIf { catalogIdRegex.matches(it) } ?: return@withContext null
        for (storefront in orderedStorefronts(preferredStorefront)) {
            val url = buildUrl(
                "https://amp-api.music.apple.com/v1/catalog/$storefront/playlists/$normalizedId",
                "include" to "curator,tracks",
                "extend" to "editorialNotes,workName,movementName,movementNumber,movementCount"
            )
            val parsed = runCatching {
                executeAuthorizedGet(url, storefront) { body ->
                    parsePlaylistDetailPayload(body, storefront, nowMs(), json)
                }
            }.getOrNull() ?: continue

            var combinedTracks = parsed.detail.tracks
            var nextPath = parsed.nextTracksPath
            var extraPages = 0
            while (!nextPath.isNullOrBlank() && extraPages < 2) {
                extraPages++
                val nextUrl = if (nextPath.startsWith("http", ignoreCase = true)) {
                    nextPath
                } else {
                    buildUrl(
                        "https://amp-api.music.apple.com${if (nextPath.startsWith("/")) "" else "/"}$nextPath",
                        "extend" to "workName,movementName,movementNumber,movementCount"
                    )
                }
                val page = runCatching {
                    executeAuthorizedGet(nextUrl, storefront) { body ->
                        parsePlaylistTracksPagePayload(body, storefront, nowMs(), json)
                    }
                }.getOrNull() ?: break
                combinedTracks = combinedTracks + page.first
                nextPath = page.second
            }
            return@withContext parsed.detail.copy(tracks = combinedTracks)
        }
        null
    }

    override suspend fun fetchCuratorDetail(
        curatorId: String,
        preferredStorefront: String?
    ): AppleMusicCuratorDetail? = withContext(platformIoDispatcher) {
        val normalizedId = curatorId.trim().takeIf { catalogIdRegex.matches(it) } ?: return@withContext null
        for (storefront in orderedStorefronts(preferredStorefront)) {
            for (segment in listOf("apple-curators", "curators")) {
                val url = buildUrl(
                    "https://amp-api.music.apple.com/v1/catalog/$storefront/$segment/$normalizedId",
                    "include" to "playlists",
                    "extend" to "editorialNotes"
                )
                val detail = runCatching {
                    executeAuthorizedGet(url, storefront) { body ->
                        parseCuratorDetailPayload(
                            rawJson = body,
                            storefront = storefront,
                            isAppleCurator = segment == "apple-curators",
                            fetchedAtMs = nowMs(),
                            json = json
                        )
                    }
                }.getOrNull()
                if (detail != null) return@withContext detail
            }
        }
        null
    }

    override suspend fun fetchCharts(
        genreId: String?,
        limit: Int,
        preferredStorefront: String?
    ): AppleMusicChartsResult = withContext(platformIoDispatcher) {
        val effectiveLimit = limit.coerceIn(1, 30)
        val cleanedGenreId = genreId?.trim()?.takeIf { catalogIdRegex.matches(it) }
        for (storefront in orderedStorefronts(preferredStorefront)) {
            val params = buildList {
                add("types" to "songs,albums,playlists")
                add("limit" to effectiveLimit.toString())
                if (cleanedGenreId != null) add("genre" to cleanedGenreId)
            }
            val url = buildUrl(
                "https://amp-api.music.apple.com/v1/catalog/$storefront/charts",
                queryParams = params
            )
            val parsed = runCatching {
                executeAuthorizedGet(url, storefront) { body ->
                    parseChartsPayload(body, storefront, cleanedGenreId, nowMs(), json)
                }
            }.getOrNull()
            if (parsed != null &&
                (parsed.songs.isNotEmpty() || parsed.albums.isNotEmpty() || parsed.playlists.isNotEmpty())
            ) {
                return@withContext parsed
            }
            // Apple Music's chart endpoint returns empty for Classical / sub-genres on some storefronts;
            // fall back cleanly to curated catalog search for that genre.
            if (cleanedGenreId != null) {
                val fallbackTerm = when (cleanedGenreId) {
                    "5" -> "classical essentials bach beethoven mozart"
                    "1269" -> "indian classical raga sitar carnatic"
                    else -> null
                }
                if (fallbackTerm != null) {
                    val searchUrl = buildUrl(
                        "https://amp-api.music.apple.com/v1/catalog/$storefront/search",
                        "term" to fallbackTerm,
                        "types" to "songs,albums,playlists",
                        "limit" to minOf(effectiveLimit, 15).toString()
                    )
                    val fallback = runCatching {
                        executeAuthorizedGet(searchUrl, storefront) { body ->
                            parseSearchAsChartsPayload(body, storefront, cleanedGenreId, nowMs(), json)
                        }
                    }.getOrNull()
                    if (fallback != null &&
                        (fallback.songs.isNotEmpty() || fallback.albums.isNotEmpty() || fallback.playlists.isNotEmpty())
                    ) {
                        return@withContext fallback
                    }
                }
            }
        }
        AppleMusicChartsResult(genreId = cleanedGenreId)
    }

    override suspend fun fetchGenres(
        preferredStorefront: String?
    ): List<AppleMusicGenre> = withContext(platformIoDispatcher) {
        for (storefront in orderedStorefronts(preferredStorefront)) {
            val url = buildUrl(
                "https://amp-api.music.apple.com/v1/catalog/$storefront/genres",
                "limit" to "40"
            )
            val genres = runCatching {
                executeAuthorizedGet(url, storefront) { body ->
                    parseGenresPayload(body, json)
                }
            }.getOrNull()
            if (!genres.isNullOrEmpty()) return@withContext genres
        }
        emptyList()
    }

    override suspend fun fetchStationDetail(
        stationId: String,
        preferredStorefront: String?
    ): AppleMusicStationDetail? = withContext(platformIoDispatcher) {
        val normalizedId = stationId.trim().takeIf { catalogIdRegex.matches(it) } ?: return@withContext null
        for (storefront in orderedStorefronts(preferredStorefront)) {
            val url = buildUrl(
                "https://amp-api.music.apple.com/v1/catalog/$storefront/stations/$normalizedId",
                "extend" to "editorialNotes"
            )
            val detail = runCatching {
                executeAuthorizedGet(url, storefront) { body ->
                    parseStationDetailPayload(body, storefront, json)
                }
            }.getOrNull()
            if (detail != null) return@withContext detail
        }
        null
    }

    override suspend fun fetchArtistDetail(
        artistId: String,
        preferredStorefront: String?
    ): AppleMusicArtistDetail? = withContext(platformIoDispatcher) {
        val normalizedId = artistId.trim().takeIf { catalogIdRegex.matches(it) } ?: return@withContext null
        for (storefront in orderedStorefronts(preferredStorefront)) {
            val url = buildUrl(
                "https://amp-api.music.apple.com/v1/catalog/$storefront/artists/$normalizedId",
                "extend" to "artistBio,editorialNotes",
                "views" to "latest-release,top-songs,featured-albums,full-albums,singles,playlists,featured-playlists,live-albums,compilation-albums,appears-on-albums,similar-artists"
            )
            val detail = runCatching {
                executeAuthorizedGet(url, storefront) { body ->
                    parseArtistDetailPayload(body, storefront, nowMs(), json)
                }
            }.getOrNull()
            if (detail != null) return@withContext detail
        }
        null
    }

    private fun orderedStorefronts(preferredStorefront: String?): List<String> {
        val cleaned = preferredStorefront
            ?.trim()
            ?.lowercase()
            ?.takeIf { storefrontRegex.matches(it) }
        val cascade = resolveStorefrontCascade()
        if (cleaned == null) return cascade
        return buildList {
            add(cleaned)
            cascade.forEach { if (it != cleaned) add(it) }
        }
    }

    private suspend fun searchChunkFromStorefront(
        storefront: String,
        term: String
    ): List<AppleMusicTrackMetadata> {
        val url = buildUrl(
            "https://amp-api.music.apple.com/v1/catalog/$storefront/search",
            "term" to term,
            "types" to "songs",
            "include[songs]" to "artists,albums",
            "limit" to SEARCH_RESULTS_LIMIT.toString()
        )
        return executeAuthorizedGet(url, storefront) { body ->
            parseCatalogSearchPayload(body, storefront, nowMs(), json)
        } ?: emptyList()
    }

    private suspend fun <T> executeAuthorizedGet(
        url: String,
        storefront: String,
        parseBody: (String) -> T
    ): T? {
        var token = getDeveloperToken()
        var response = executeBearerGet(url, token)

        if (response.code == 401 || response.code == 403) {
            tokenStore.invalidateToken(token)
            token = getDeveloperToken(forceRefresh = true)
            response = executeBearerGet(url, token)
        }

        if (response.code == 404) return null
        if (!response.isSuccessful) {
            throw AppleApiHttpException(
                code = response.code,
                message = "Apple Music API returned HTTP ${response.code} on storefront=$storefront"
            )
        }
        return parseBody(response.body)
    }

    private suspend fun executeBearerGet(url: String, token: String): HttpRawResponse =
        httpClient.executeRaw(
            url = url,
            headers = mapOf(
                "Accept" to "application/json",
                "Authorization" to "Bearer $token",
                "Origin" to APPLE_MUSIC_ORIGIN,
                "User-Agent" to APPLE_USER_AGENT
            )
        )

    private suspend fun scrapeDeveloperToken(): String = withContext(platformIoDispatcher) {
        val browseHtml = fetchText("https://music.apple.com/us/browse")
        val assetPath = findAssetPath(browseHtml)
            ?: throw IOException("No Apple Music index JS asset found on browse page.")
        val assetUrl = if (assetPath.startsWith("http", ignoreCase = true)) {
            assetPath
        } else {
            "https://music.apple.com${if (assetPath.startsWith("/")) "" else "/"}$assetPath"
        }
        val jsBundle = fetchText(assetUrl)
        extractTokenFromBundle(jsBundle)
            ?: throw IOException("No Apple Music developer JWT found in asset bundle.")
    }

    private suspend fun fetchText(url: String): String {
        val res = httpClient.executeRaw(
            url = url,
            headers = mapOf(
                "Accept" to "text/html,application/javascript",
                "User-Agent" to APPLE_USER_AGENT
            )
        )
        if (!res.isSuccessful) {
            throw IOException("Apple Music token source HTTP ${res.code} for $url")
        }
        return res.body
    }

    companion object {
        private val DEFAULT_JSON = Json { ignoreUnknownKeys = true; isLenient = true }
        private const val APPLE_MUSIC_ORIGIN = "https://music.apple.com"
        private const val APPLE_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private const val TOKEN_CACHE_MS = 24L * 60L * 60L * 1000L
        // Keep each batch bounded so amp-api `include=albums,artists` responses stay small and fast.
        const val SONGS_BATCH_LIMIT = 25
        private const val RETRY_SUB_CHUNK_SIZE = 10
        private const val MAX_BATCH_STOREFRONTS = 3
        private const val MAX_SEARCH_STOREFRONTS = 2
        private const val SEARCH_RESULTS_LIMIT = 10
        private val ALTERNATE_EDIT_KEYWORDS = listOf("trending", "slowed", "reverb", "lofi", "karaoke", "sped up")

        private class AppleApiHttpException(val code: Int, message: String) : IOException(message)

        private val FALLBACK_STOREFRONTS = listOf("us", "gb", "jp", "in")
        private val storefrontRegex = Regex("^[a-z]{2}$")
        private val catalogIdRegex = Regex("^[a-zA-Z0-9._-]{1,128}$")
        private val assetPathRegex = Regex("/assets/index[~._-][\\da-z_-]+\\.js", RegexOption.IGNORE_CASE)
        private val devTokenVarRegex = Regex("^\\s*([\\da-z_\$]+)", RegexOption.IGNORE_CASE)
        private val directJwtRegex = Regex("eyJh[\\da-zA-Z_-]*\\.[\\da-zA-Z_-]+\\.[\\da-zA-Z_-]+")

        fun findAssetPath(html: String): String? = assetPathRegex.find(html)?.value

        fun extractTokenFromBundle(js: String): String? {
            val variable = findDeveloperTokenVariable(js)
            if (variable != null) {
                findVariableAssignment(js, variable)?.let { return it }
            }
            return directJwtRegex.find(js)?.value
        }

        private fun findDeveloperTokenVariable(js: String): String? {
            val marker = "developerToken:"
            val idx = js.indexOf(marker)
            if (idx < 0) return null
            val tail = js.substring(idx + marker.length, minOf(js.length, idx + marker.length + 64))
            return devTokenVarRegex.find(tail)?.groupValues?.getOrNull(1)
        }

        private fun findVariableAssignment(js: String, variable: String): String? {
            var searchFrom = 0
            while (true) {
                val start = js.indexOf(variable, searchFrom)
                if (start < 0) return null
                var cursor = start + variable.length
                while (cursor < js.length && js[cursor].isWhitespace()) cursor++
                if (cursor < js.length && js[cursor] == '=') {
                    cursor++
                    while (cursor < js.length && js[cursor].isWhitespace()) cursor++
                    if (cursor < js.length && (js[cursor] == '"' || js[cursor] == '\'')) {
                        val quote = js[cursor]
                        val endQuote = js.indexOf(quote, cursor + 1)
                        if (endQuote > cursor + 1) {
                            val token = js.substring(cursor + 1, endQuote)
                            if (token.startsWith("eyJ")) return token
                        }
                    }
                }
                searchFrom = start + 1
            }
        }

        fun parseCatalogSongsPayload(
            rawJson: String,
            storefront: String,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): List<AppleMusicTrackMetadata> {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return emptyList()
            val resources = root["resources"] as? JsonObject
            val dataArray = root["data"] as? JsonArray ?: return emptyList()
            return dataArray.mapNotNull { elem ->
                (elem as? JsonObject)?.let {
                    parseSongObject(it, storefront, fetchedAtMs, resources = resources)
                }
            }
        }

        fun parseCatalogSearchPayload(
            rawJson: String,
            storefront: String,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): List<AppleMusicTrackMetadata> =
            parseCatalogSearchResultsPayload(rawJson, storefront, fetchedAtMs, json).songs

        fun parseCatalogSearchResultsPayload(
            rawJson: String,
            storefront: String,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): AppleMusicCatalogSearchResults {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return AppleMusicCatalogSearchResults()
            val resources = root["resources"] as? JsonObject
            val results = root["results"] as? JsonObject ?: return AppleMusicCatalogSearchResults()

            val songs = ((results["songs"] as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parseSongObject(obj, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()
            val albums = ((results["albums"] as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parseAlbumObject(obj, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()
            val artists = ((results["artists"] as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parseArtistObject(obj, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()

            return AppleMusicCatalogSearchResults(
                songs = songs,
                albums = albums,
                artists = artists
            )
        }

        fun parseAlbumDetailPayload(
            rawJson: String,
            storefront: String,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): AppleMusicAlbumDetail? {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return null
            val resources = root["resources"] as? JsonObject
            val albumObj = (root["data"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
            val album = parseAlbumObject(albumObj, storefront, fetchedAtMs, resources = resources) ?: return null
            val relationships = albumObj["relationships"] as? JsonObject

            val artists = ((relationships?.get("artists") as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parseArtistObject(obj, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()

            val tracks = ((relationships?.get("tracks") as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    parseSongObject(
                        res = obj,
                        storefront = storefront,
                        fetchedAtMs = fetchedAtMs,
                        fallbackAlbumId = album.albumId,
                        fallbackArtistIds = album.artistCatalogIds,
                        fallbackAlbumSummary = album,
                        fallbackArtists = artists,
                        resources = resources
                    )
                }
                .orEmpty()

            return AppleMusicAlbumDetail(
                album = album,
                artists = artists,
                tracks = tracks
            )
        }

        fun parseArtistDetailPayload(
            rawJson: String,
            storefront: String,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): AppleMusicArtistDetail? {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return null
            val resources = root["resources"] as? JsonObject
            val artistObj = (root["data"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
            val artist = parseArtistObject(artistObj, storefront, fetchedAtMs, resources = resources) ?: return null
            val views = artistObj["views"] as? JsonObject

            fun parseAlbumView(viewKey: String): List<AppleMusicAlbumSummary> {
                val arr = (views?.get(viewKey) as? JsonObject)?.get("data") as? JsonArray ?: return emptyList()
                return arr.mapNotNull {
                    (it as? JsonObject)?.let { obj ->
                        parseAlbumObject(obj, storefront, fetchedAtMs, resources = resources)
                    }
                }
            }

            fun parseSongView(viewKey: String): List<AppleMusicTrackMetadata> {
                val arr = (views?.get(viewKey) as? JsonObject)?.get("data") as? JsonArray ?: return emptyList()
                return arr.mapNotNull {
                    (it as? JsonObject)?.let { obj ->
                        parseSongObject(obj, storefront, fetchedAtMs, resources = resources)
                    }
                }
            }

            fun parseArtistView(viewKey: String): List<AppleMusicArtistSummary> {
                val arr = (views?.get(viewKey) as? JsonObject)?.get("data") as? JsonArray ?: return emptyList()
                return arr.mapNotNull {
                    (it as? JsonObject)?.let { obj ->
                        parseArtistObject(obj, storefront, fetchedAtMs, resources = resources)
                    }
                }
            }

            fun parsePlaylistView(viewKey: String): List<AppleMusicPlaylistSummary> {
                val arr = (views?.get(viewKey) as? JsonObject)?.get("data") as? JsonArray ?: return emptyList()
                return arr.mapNotNull {
                    (it as? JsonObject)?.let { obj ->
                        parsePlaylistObject(obj, storefront, resources = resources)
                    }
                }
            }

            return AppleMusicArtistDetail(
                artist = artist,
                latestRelease = parseAlbumView("latest-release").firstOrNull(),
                topSongs = parseSongView("top-songs"),
                essentialAlbums = parseAlbumView("featured-albums"),
                fullAlbums = parseAlbumView("full-albums"),
                singlesAndEps = parseAlbumView("singles"),
                playlists = (parsePlaylistView("featured-playlists") + parsePlaylistView("playlists"))
                    .distinctBy { it.playlistId },
                liveAlbums = parseAlbumView("live-albums"),
                compilations = parseAlbumView("compilation-albums"),
                appearsOnAlbums = parseAlbumView("appears-on-albums"),
                similarArtists = parseArtistView("similar-artists")
            )
        }

        internal fun selectBestSearchMatch(
            candidates: List<AppleMusicTrackMetadata>,
            hintTokens: Set<String>,
            targetDurationSec: Int
        ): AppleMusicTrackMetadata? {
            if (candidates.isEmpty()) return null
            val scored = candidates.mapNotNull { candidate ->
                val haystack = "${candidate.title} ${candidate.artistName} ${candidate.albumName}"
                    .lowercase()
                val tokenHits = hintTokens.count { token -> haystack.contains(token) }
                if (hintTokens.isNotEmpty() && tokenHits == 0) return@mapNotNull null

                val lowerTitle = candidate.title.lowercase()
                val unwantedVariant = ALTERNATE_EDIT_KEYWORDS.any { kw ->
                    kw in lowerTitle && hintTokens.none { it.contains(kw) }
                }
                val durPenalty = if (targetDurationSec > 0 && candidate.durationMs > 0L) {
                    kotlin.math.abs((candidate.durationMs / 1000.0) - targetDurationSec)
                } else {
                    0.0
                }
                val score = tokenHits * 40.0 - durPenalty - if (unwantedVariant) 100.0 else 0.0
                candidate to score
            }
            return scored.maxByOrNull { it.second }?.first
        }

        private fun resolveResourceObject(
            ref: JsonObject,
            defaultType: String,
            resources: JsonObject?
        ): JsonObject {
            if (ref["attributes"] is JsonObject) return ref
            val id = ref["id"]?.jsonPrimitive?.contentOrNull ?: return ref
            val type = ref["type"]?.jsonPrimitive?.contentOrNull ?: defaultType
            return (resources?.get(type) as? JsonObject)?.get(id) as? JsonObject ?: ref
        }

        private fun parseArtistObject(
            rawObj: JsonObject,
            storefront: String,
            fetchedAtMs: Long,
            resources: JsonObject? = null
        ): AppleMusicArtistSummary? {
            val res = resolveResourceObject(rawObj, "artists", resources)
            val id = res["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val attrs = res["attributes"] as? JsonObject ?: return null
            val name = attrs["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                ?: return null
            val artwork = attrs["artwork"] as? JsonObject
            val editorial = attrs["editorialNotes"] as? JsonObject
            val genres = (attrs["genreNames"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            return AppleMusicArtistSummary(
                artistId = id,
                name = name,
                artworkUrlTemplate = artwork?.get("url")?.jsonPrimitive?.contentOrNull,
                artworkBgColor = artwork?.get("bgColor")?.jsonPrimitive?.contentOrNull,
                artworkTextColor = artwork?.get("textColor1")?.jsonPrimitive?.contentOrNull,
                genres = genres,
                bio = cleanRichText(attrs["artistBio"]?.jsonPrimitive?.contentOrNull),
                editorialNotesShort = cleanRichText(editorial?.get("short")?.jsonPrimitive?.contentOrNull),
                editorialNotesStandard = cleanRichText(editorial?.get("standard")?.jsonPrimitive?.contentOrNull),
                origin = attrs["origin"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                url = attrs["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                storefront = storefront,
                fetchedAt = fetchedAtMs
            )
        }

        private fun parseAlbumObject(
            rawObj: JsonObject,
            storefront: String,
            fetchedAtMs: Long,
            resources: JsonObject? = null
        ): AppleMusicAlbumSummary? {
            val res = resolveResourceObject(rawObj, "albums", resources)
            val id = res["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val attrs = res["attributes"] as? JsonObject ?: return null
            val title = attrs["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                ?: return null
            val artwork = attrs["artwork"] as? JsonObject
            val editorial = attrs["editorialNotes"] as? JsonObject
            val genres = (attrs["genreNames"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            val audioTraits = (attrs["audioTraits"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            val relationships = res["relationships"] as? JsonObject
            val artistCatalogIds = ((relationships?.get("artists") as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }
                .orEmpty()
            return AppleMusicAlbumSummary(
                albumId = id,
                title = title,
                artistName = attrs["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                artistCatalogIds = artistCatalogIds,
                artworkUrlTemplate = artwork?.get("url")?.jsonPrimitive?.contentOrNull,
                artworkBgColor = artwork?.get("bgColor")?.jsonPrimitive?.contentOrNull,
                artworkTextColor = artwork?.get("textColor1")?.jsonPrimitive?.contentOrNull,
                releaseDate = attrs["releaseDate"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                trackCount = attrs["trackCount"]?.jsonPrimitive?.intOrNull ?: 0,
                genres = genres,
                recordLabel = attrs["recordLabel"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                copyright = attrs["copyright"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                editorialNotesShort = cleanRichText(editorial?.get("short")?.jsonPrimitive?.contentOrNull),
                editorialNotesStandard = cleanRichText(editorial?.get("standard")?.jsonPrimitive?.contentOrNull),
                audioTraits = audioTraits,
                isSingle = attrs["isSingle"]?.jsonPrimitive?.booleanOrNull ?: false,
                isCompilation = attrs["isCompilation"]?.jsonPrimitive?.booleanOrNull ?: false,
                isComplete = attrs["isComplete"]?.jsonPrimitive?.booleanOrNull ?: true,
                isMasteredForItunes = attrs["isMasteredForItunes"]?.jsonPrimitive?.booleanOrNull ?: false,
                contentRating = attrs["contentRating"]?.jsonPrimitive?.contentOrNull,
                upc = attrs["upc"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                url = attrs["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                storefront = storefront,
                fetchedAt = fetchedAtMs
            )
        }

        private fun parseSongObject(
            res: JsonObject,
            storefront: String,
            fetchedAtMs: Long,
            fallbackAlbumId: String? = null,
            fallbackArtistIds: List<String> = emptyList(),
            fallbackAlbumSummary: AppleMusicAlbumSummary? = null,
            fallbackArtists: List<AppleMusicArtistSummary> = emptyList(),
            resources: JsonObject? = null
        ): AppleMusicTrackMetadata? {
            val type = res["type"]?.jsonPrimitive?.contentOrNull
            if (type != "songs") return null
            val id = res["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
            val attrs = res["attributes"] as? JsonObject ?: return null
            val title = attrs["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: return null

            val artwork = attrs["artwork"] as? JsonObject
            val relationships = res["relationships"] as? JsonObject
            val albumRelObj = ((relationships?.get("albums") as? JsonObject)?.get("data") as? JsonArray)
                ?.firstOrNull() as? JsonObject
            val albumSummary = albumRelObj?.let {
                parseAlbumObject(it, storefront, fetchedAtMs, resources = resources)
            } ?: fallbackAlbumSummary
            val songUrl = attrs["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            val albumCatalogId = albumRelObj?.get("id")?.jsonPrimitive?.contentOrNull
                ?: albumSummary?.albumId
                ?: extractAlbumIdFromAppleUrl(songUrl)
                ?: fallbackAlbumId

            val artistRelArray = (relationships?.get("artists") as? JsonObject)?.get("data") as? JsonArray
            val parsedArtists = artistRelArray
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parseArtistObject(obj, storefront, fetchedAtMs, resources = resources) } }
                ?.takeIf { it.isNotEmpty() }
                ?: fallbackArtists
            val artistCatalogIds = artistRelArray
                ?.mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }
                ?.takeIf { it.isNotEmpty() }
                ?: parsedArtists.map { it.artistId }.takeIf { it.isNotEmpty() }
                ?: fallbackArtistIds

            val genres = (attrs["genreNames"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            val audioTraits = (attrs["audioTraits"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()

            val rawComposer = attrs["composerName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            val rawWork = attrs["workName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            val rawMovement = attrs["movementName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            val rawMovementNum = attrs["movementNumber"]?.jsonPrimitive?.intOrNull
            val rawMovementCount = attrs["movementCount"]?.jsonPrimitive?.intOrNull

            return AppleMusicTrackMetadata(
                trackId = id,
                title = title,
                artistName = attrs["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                albumName = attrs["albumName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                composerName = rawComposer,
                workName = rawWork,
                movementName = rawMovement,
                movementNumber = rawMovementNum,
                movementCount = rawMovementCount,
                genres = genres,
                releaseDate = attrs["releaseDate"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                trackNumber = attrs["trackNumber"]?.jsonPrimitive?.intOrNull ?: 0,
                discNumber = attrs["discNumber"]?.jsonPrimitive?.intOrNull ?: 1,
                durationMs = attrs["durationInMillis"]?.jsonPrimitive?.longOrNull ?: 0L,
                isrc = attrs["isrc"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                artworkUrlTemplate = artwork?.get("url")?.jsonPrimitive?.contentOrNull,
                artworkBgColor = artwork?.get("bgColor")?.jsonPrimitive?.contentOrNull,
                artworkTextColor = artwork?.get("textColor1")?.jsonPrimitive?.contentOrNull,
                audioTraits = audioTraits,
                contentRating = attrs["contentRating"]?.jsonPrimitive?.contentOrNull,
                hasLyrics = attrs["hasLyrics"]?.jsonPrimitive?.booleanOrNull ?: false,
                isAppleDigitalMaster = attrs["isAppleDigitalMaster"]?.jsonPrimitive?.booleanOrNull ?: false,
                albumCatalogId = albumCatalogId,
                artistCatalogIds = artistCatalogIds,
                storefront = storefront,
                fetchedAt = fetchedAtMs,
                url = songUrl,
                artists = parsedArtists,
                albumSummary = albumSummary
            )
        }

        internal data class ParsedPlaylistWithNext(
            val detail: AppleMusicPlaylistDetail,
            val nextTracksPath: String?
        )

        private fun parsePlaylistObject(
            rawObj: JsonObject,
            storefront: String,
            resources: JsonObject? = null
        ): AppleMusicPlaylistSummary? {
            val res = resolveResourceObject(rawObj, "playlists", resources)
            val id = res["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val attrs = res["attributes"] as? JsonObject ?: return null
            val name = attrs["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                ?: return null
            val artwork = attrs["artwork"] as? JsonObject
            val editorial = attrs["editorialNotes"] as? JsonObject
            val description = attrs["description"] as? JsonObject
            val rels = res["relationships"] as? JsonObject
            val curatorId = ((rels?.get("curator") as? JsonObject)?.get("data") as? JsonArray)
                ?.firstOrNull()
                ?.let { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }
            val audioTraits = (attrs["audioTraits"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            return AppleMusicPlaylistSummary(
                playlistId = id,
                name = name,
                curatorName = attrs["curatorName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                curatorId = curatorId,
                artworkUrlTemplate = artwork?.get("url")?.jsonPrimitive?.contentOrNull,
                descriptionShort = cleanRichText(
                    description?.get("short")?.jsonPrimitive?.contentOrNull
                        ?: editorial?.get("short")?.jsonPrimitive?.contentOrNull
                ),
                descriptionStandard = cleanRichText(
                    description?.get("standard")?.jsonPrimitive?.contentOrNull
                        ?: editorial?.get("standard")?.jsonPrimitive?.contentOrNull
                ),
                lastModifiedDate = attrs["lastModifiedDate"]?.jsonPrimitive?.contentOrNull,
                isChart = attrs["isChart"]?.jsonPrimitive?.booleanOrNull ?: false,
                audioTraits = audioTraits,
                url = attrs["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                storefront = storefront
            )
        }

        private fun parseCuratorObject(
            rawObj: JsonObject,
            storefront: String,
            defaultAppleCurator: Boolean = true,
            resources: JsonObject? = null
        ): AppleMusicCuratorSummary? {
            val type = rawObj["type"]?.jsonPrimitive?.contentOrNull ?: if (defaultAppleCurator) "apple-curators" else "curators"
            val res = resolveResourceObject(rawObj, type, resources)
            val id = res["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val attrs = res["attributes"] as? JsonObject ?: return null
            val name = attrs["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                ?: return null
            val artwork = attrs["artwork"] as? JsonObject
            val editorial = attrs["editorialNotes"] as? JsonObject
            return AppleMusicCuratorSummary(
                curatorId = id,
                name = name,
                isAppleCurator = type == "apple-curators",
                artworkUrlTemplate = artwork?.get("url")?.jsonPrimitive?.contentOrNull,
                editorialNotesShort = cleanRichText(editorial?.get("short")?.jsonPrimitive?.contentOrNull),
                editorialNotesStandard = cleanRichText(editorial?.get("standard")?.jsonPrimitive?.contentOrNull),
                url = attrs["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                storefront = storefront
            )
        }

        internal fun parsePlaylistDetailPayload(
            rawJson: String,
            storefront: String,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): ParsedPlaylistWithNext? {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
            val resources = root["resources"] as? JsonObject
            val obj = (root["data"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
            val playlist = parsePlaylistObject(obj, storefront, resources) ?: return null
            val rels = obj["relationships"] as? JsonObject
            val curator = ((rels?.get("curator") as? JsonObject)?.get("data") as? JsonArray)
                ?.firstOrNull()
                ?.let { (it as? JsonObject)?.let { c -> parseCuratorObject(c, storefront, resources = resources) } }
            val tracksRel = rels?.get("tracks") as? JsonObject
            val nextPath = tracksRel?.get("next")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val tracks = (tracksRel?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { t -> parseSongObject(t, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()
            return ParsedPlaylistWithNext(
                detail = AppleMusicPlaylistDetail(playlist = playlist, curator = curator, tracks = tracks),
                nextTracksPath = nextPath
            )
        }

        internal fun parsePlaylistTracksPagePayload(
            rawJson: String,
            storefront: String,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): Pair<List<AppleMusicTrackMetadata>, String?> {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return emptyList<AppleMusicTrackMetadata>() to null
            val resources = root["resources"] as? JsonObject
            val next = root["next"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val data = (root["data"] as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { t -> parseSongObject(t, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()
            return data to next
        }

        internal fun parseCuratorDetailPayload(
            rawJson: String,
            storefront: String,
            isAppleCurator: Boolean,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): AppleMusicCuratorDetail? {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
            val resources = root["resources"] as? JsonObject
            val obj = (root["data"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
            val curator = parseCuratorObject(obj, storefront, defaultAppleCurator = isAppleCurator, resources = resources)
                ?: return null
            val rels = obj["relationships"] as? JsonObject
            val playlists = ((rels?.get("playlists") as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { p -> parsePlaylistObject(p, storefront, resources = resources) } }
                .orEmpty()
            return AppleMusicCuratorDetail(curator = curator, playlists = playlists)
        }

        internal fun parseChartsPayload(
            rawJson: String,
            storefront: String,
            genreId: String?,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): AppleMusicChartsResult {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return AppleMusicChartsResult(storefront = storefront, genreId = genreId)
            val resources = root["resources"] as? JsonObject
            val results = root["results"] as? JsonObject
                ?: return AppleMusicChartsResult(storefront = storefront, genreId = genreId)

            val songs = (results["songs"] as? JsonArray)
                ?.flatMap { (it as? JsonObject)?.get("data") as? JsonArray ?: JsonArray(emptyList()) }
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parseSongObject(obj, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()
            val albums = (results["albums"] as? JsonArray)
                ?.flatMap { (it as? JsonObject)?.get("data") as? JsonArray ?: JsonArray(emptyList()) }
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parseAlbumObject(obj, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()
            val playlists = (results["playlists"] as? JsonArray)
                ?.flatMap { (it as? JsonObject)?.get("data") as? JsonArray ?: JsonArray(emptyList()) }
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parsePlaylistObject(obj, storefront, resources = resources) } }
                .orEmpty()

            return AppleMusicChartsResult(
                storefront = storefront,
                genreId = genreId,
                songs = songs,
                albums = albums,
                playlists = playlists
            )
        }

        internal fun parseSearchAsChartsPayload(
            rawJson: String,
            storefront: String,
            genreId: String?,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): AppleMusicChartsResult {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return AppleMusicChartsResult(storefront = storefront, genreId = genreId)
            val resources = root["resources"] as? JsonObject
            val results = root["results"] as? JsonObject
                ?: return AppleMusicChartsResult(storefront = storefront, genreId = genreId)
            val songs = ((results["songs"] as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parseSongObject(obj, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()
            val albums = ((results["albums"] as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parseAlbumObject(obj, storefront, fetchedAtMs, resources = resources) } }
                .orEmpty()
            val playlists = ((results["playlists"] as? JsonObject)?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { obj -> parsePlaylistObject(obj, storefront, resources = resources) } }
                .orEmpty()
            return AppleMusicChartsResult(
                storefront = storefront,
                genreId = genreId,
                songs = songs,
                albums = albums,
                playlists = playlists
            )
        }

        internal fun parseGenresPayload(
            rawJson: String,
            json: Json = DEFAULT_JSON
        ): List<AppleMusicGenre> {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return emptyList()
            val data = root["data"] as? JsonArray ?: return emptyList()
            return data.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = (obj["attributes"] as? JsonObject)
                    ?.get("name")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                AppleMusicGenre(genreId = id, name = name)
            }
        }

        internal fun parseStationDetailPayload(
            rawJson: String,
            storefront: String,
            json: Json = DEFAULT_JSON
        ): AppleMusicStationDetail? {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
            val obj = (root["data"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val attrs = obj["attributes"] as? JsonObject ?: return null
            val name = attrs["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                ?: return null
            val artwork = attrs["artwork"] as? JsonObject
            val editorial = attrs["editorialNotes"] as? JsonObject
            return AppleMusicStationDetail(
                stationId = id,
                name = name,
                providerName = attrs["stationProviderName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                isLive = attrs["isLive"]?.jsonPrimitive?.booleanOrNull ?: false,
                requiresSubscription = attrs["requiresSubscription"]?.jsonPrimitive?.booleanOrNull ?: true,
                artworkUrlTemplate = artwork?.get("url")?.jsonPrimitive?.contentOrNull,
                editorialNotesShort = cleanRichText(editorial?.get("short")?.jsonPrimitive?.contentOrNull),
                editorialNotesStandard = cleanRichText(editorial?.get("standard")?.jsonPrimitive?.contentOrNull),
                url = attrs["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
                storefront = storefront
            )
        }

        internal fun extractAlbumIdFromAppleUrl(url: String?): String? {
            if (url.isNullOrBlank()) return null
            val match = Regex("""/album/(?:[^/?]+/)?(\d+)(?:[?/]|$)""").find(url)
            return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        }

        internal fun cleanRichText(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            return raw
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
                .takeIf { it.isNotEmpty() }
        }
    }
}
