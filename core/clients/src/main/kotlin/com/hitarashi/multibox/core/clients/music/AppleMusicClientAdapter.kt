package com.hitarashi.multibox.core.clients.music

import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.clients.AppleMusicDeveloperTokenStore
import com.hitarashi.multibox.core.clients.AppleMusicStorefrontProvider
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-device Apple Music MusicKit developer token scraper and catalog batch client. Fetches up to
 * [SONGS_BATCH_LIMIT] song IDs per request with dynamic storefront cascade and 401/403 token
 * invalidation + retry.
 */
@Singleton
class AppleMusicClientAdapter internal constructor(
    private val okHttpClient: OkHttpClient,
    private val tokenStore: AppleMusicDeveloperTokenStore,
    private val storefrontProvider: AppleMusicStorefrontProvider,
    private val json: Json = DEFAULT_JSON
) : AppleMusicCatalogClient {

    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        tokenStore: AppleMusicDeveloperTokenStore,
        storefrontProvider: AppleMusicStorefrontProvider
    ) : this(
        okHttpClient = okHttpClient,
        tokenStore = tokenStore,
        storefrontProvider = storefrontProvider,
        json = DEFAULT_JSON
    )

    private val tokenMutex = Mutex()

    override suspend fun getDeveloperToken(forceRefresh: Boolean): String {
        if (!forceRefresh) {
            tokenStore.getValidToken()?.let { return it }
        }
        return tokenMutex.withLock {
            if (!forceRefresh) {
                tokenStore.getValidToken()?.let { return@withLock it }
            }
            val scraped = scrapeDeveloperToken()
            tokenStore.saveToken(scraped, System.currentTimeMillis() + TOKEN_CACHE_MS)
            scraped
        }
    }

    override suspend fun fetchSongsByIds(
        trackIds: List<String>
    ): Map<String, AppleMusicTrackMetadata> = withContext(Dispatchers.IO) {
        val normalizedIds = trackIds
            .map { it.trim() }
            .filter { catalogIdRegex.matches(it) }
            .distinct()
        if (normalizedIds.isEmpty()) return@withContext emptyMap()

        val resolved = LinkedHashMap<String, AppleMusicTrackMetadata>(normalizedIds.size)
        val remaining = normalizedIds.toMutableSet()
        val storefronts = resolveStorefrontCascade()
        var anyServerResponse = false
        var lastError: IOException? = null

        for (storefront in storefronts) {
            if (remaining.isEmpty()) break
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
        val lastError: IOException?
    )

    private suspend fun fetchChunkAdaptive(
        storefront: String,
        ids: List<String>
    ): AdaptiveChunkResult {
        return try {
            val fetched = fetchChunkFromStorefront(storefront, ids)
            AdaptiveChunkResult(tracks = fetched, anySuccess = true, lastError = null)
        } catch (err: IOException) {
            val retryable = (err as? AppleApiHttpException)?.code?.let { it in 500..599 || it == 429 } == true
            if (!retryable || ids.size <= RETRY_SUB_CHUNK_SIZE) {
                AdaptiveChunkResult(tracks = emptyList(), anySuccess = false, lastError = err)
            } else {
                val recovered = ArrayList<AppleMusicTrackMetadata>(ids.size)
                var anySubSuccess = false
                var subError: IOException? = null
                for (subChunk in ids.chunked(RETRY_SUB_CHUNK_SIZE)) {
                    try {
                        recovered += fetchChunkFromStorefront(storefront, subChunk)
                        anySubSuccess = true
                    } catch (subErr: IOException) {
                        subError = subErr
                    }
                }
                AdaptiveChunkResult(
                    tracks = recovered,
                    anySuccess = anySubSuccess,
                    lastError = subError ?: err
                )
            }
        }
    }

    override fun resolveStorefrontCascade(): List<String> {
        val detected = storefrontProvider.detectStorefront()
            ?.trim()
            ?.lowercase(Locale.ROOT)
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
        var token = getDeveloperToken()
        var response = executeCatalogCall(storefront, ids, token)

        if (response.code == 401 || response.code == 403) {
            response.close()
            tokenStore.invalidateToken(token)
            token = getDeveloperToken(forceRefresh = true)
            response = executeCatalogCall(storefront, ids, token)
        }

        response.use { res ->
            if (res.code == 404) return emptyList()
            if (!res.isSuccessful) {
                throw AppleApiHttpException(
                    code = res.code,
                    message = "Apple Music API returned HTTP ${res.code} on storefront=$storefront"
                )
            }
            val body = res.body.string()
            return parseCatalogSongsPayload(body, storefront, System.currentTimeMillis(), json)
        }
    }

    override suspend fun searchSongMetadata(
        query: String,
        hintTokens: Set<String>,
        targetDurationSec: Int
    ): AppleMusicTrackMetadata? = withContext(Dispatchers.IO) {
        val cleanedQuery = query.trim()
        if (cleanedQuery.isEmpty()) return@withContext null

        val normalizedHints = hintTokens
            .map { it.lowercase(Locale.ROOT) }
            .filter { it.length >= 3 }
            .toSet()

        for (storefront in resolveStorefrontCascade()) {
            val candidates = runCatching { searchChunkFromStorefront(storefront, cleanedQuery) }
                .getOrNull()
                .orEmpty()
            if (candidates.isEmpty()) continue
            val best = selectBestSearchMatch(candidates, normalizedHints, targetDurationSec)
            if (best != null) return@withContext best
        }
        null
    }

    private suspend fun searchChunkFromStorefront(
        storefront: String,
        term: String
    ): List<AppleMusicTrackMetadata> {
        var token = getDeveloperToken()
        var response = executeSearchCall(storefront, term, token)

        if (response.code == 401 || response.code == 403) {
            response.close()
            tokenStore.invalidateToken(token)
            token = getDeveloperToken(forceRefresh = true)
            response = executeSearchCall(storefront, term, token)
        }

        response.use { res ->
            if (!res.isSuccessful) return emptyList()
            val body = res.body.string()
            return parseCatalogSearchPayload(body, storefront, System.currentTimeMillis(), json)
        }
    }

    private fun executeSearchCall(
        storefront: String,
        term: String,
        token: String
    ): Response {
        val url = "https://amp-api.music.apple.com/v1/catalog/$storefront/search"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("types", "songs")
            .addQueryParameter("limit", SEARCH_RESULTS_LIMIT.toString())
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer $token")
            .header("Origin", APPLE_MUSIC_ORIGIN)
            .header("User-Agent", APPLE_USER_AGENT)
            .get()
            .build()

        return okHttpClient.newCall(request).execute()
    }

    private fun executeCatalogCall(
        storefront: String,
        ids: List<String>,
        token: String
    ): Response {
        val url = "https://amp-api.music.apple.com/v1/catalog/$storefront"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("ids[songs]", ids.joinToString(","))
            .addQueryParameter("include", "albums,artists")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer $token")
            .header("Origin", APPLE_MUSIC_ORIGIN)
            .header("User-Agent", APPLE_USER_AGENT)
            .get()
            .build()

        return okHttpClient.newCall(request).execute()
    }

    private suspend fun scrapeDeveloperToken(): String = withContext(Dispatchers.IO) {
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

    private fun fetchText(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "text/html,application/javascript")
            .header("User-Agent", APPLE_USER_AGENT)
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("Apple Music token source HTTP ${res.code} for $url")
            }
            return res.body.string()
        }
    }

    companion object {
        private val DEFAULT_JSON = Json { ignoreUnknownKeys = true; isLenient = true }
        private const val APPLE_MUSIC_ORIGIN = "https://music.apple.com"
        private const val APPLE_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private const val TOKEN_CACHE_MS = 24L * 60L * 60L * 1000L
        // Apple Music's amp-api periodically returns HTTP 500 for oversized 300-ID batches
        // on regional storefronts; smaller batches with adaptive splitting prevent whole-batch loss.
        const val SONGS_BATCH_LIMIT = 50
        private const val RETRY_SUB_CHUNK_SIZE = 10
        private const val SEARCH_RESULTS_LIMIT = 10
        private val ALTERNATE_EDIT_KEYWORDS = listOf("trending", "slowed", "reverb", "lofi", "karaoke", "sped up")

        private class AppleApiHttpException(val code: Int, message: String) : IOException(message)

        private val FALLBACK_STOREFRONTS = listOf("us", "gb", "jp", "in", "ca", "au", "de")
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
            val dataArray = root["data"] as? JsonArray ?: return emptyList()
            return dataArray.mapNotNull { elem ->
                (elem as? JsonObject)?.let { parseSongObject(it, storefront, fetchedAtMs) }
            }
        }

        fun parseCatalogSearchPayload(
            rawJson: String,
            storefront: String,
            fetchedAtMs: Long,
            json: Json = DEFAULT_JSON
        ): List<AppleMusicTrackMetadata> {
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: return emptyList()
            val results = root["results"] as? JsonObject ?: return emptyList()
            val songs = results["songs"] as? JsonObject ?: return emptyList()
            val dataArray = songs["data"] as? JsonArray ?: return emptyList()
            return dataArray.mapNotNull { elem ->
                (elem as? JsonObject)?.let { parseSongObject(it, storefront, fetchedAtMs) }
            }
        }

        internal fun selectBestSearchMatch(
            candidates: List<AppleMusicTrackMetadata>,
            hintTokens: Set<String>,
            targetDurationSec: Int
        ): AppleMusicTrackMetadata? {
            if (candidates.isEmpty()) return null
            val scored = candidates.mapNotNull { candidate ->
                val haystack = "${candidate.title} ${candidate.artistName} ${candidate.albumName}"
                    .lowercase(Locale.ROOT)
                val tokenHits = hintTokens.count { token -> haystack.contains(token) }
                if (hintTokens.isNotEmpty() && tokenHits == 0) return@mapNotNull null

                val lowerTitle = candidate.title.lowercase(Locale.ROOT)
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

        private fun parseSongObject(
            res: JsonObject,
            storefront: String,
            fetchedAtMs: Long
        ): AppleMusicTrackMetadata? {
            val type = res["type"]?.jsonPrimitive?.contentOrNull
            if (type != "songs") return null
            val id = res["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
            val attrs = res["attributes"] as? JsonObject ?: return null
            val title = attrs["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: return null

            val artwork = attrs["artwork"] as? JsonObject
            val relationships = res["relationships"] as? JsonObject
            val albumCatalogId = ((relationships?.get("albums") as? JsonObject)
                ?.get("data") as? JsonArray)
                ?.firstOrNull()
                ?.let { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }
            val artistCatalogIds = ((relationships?.get("artists") as? JsonObject)
                ?.get("data") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }
                .orEmpty()

            val genres = (attrs["genreNames"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            val audioTraits = (attrs["audioTraits"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()

            return AppleMusicTrackMetadata(
                trackId = id,
                title = title,
                artistName = attrs["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                albumName = attrs["albumName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                composerName = attrs["composerName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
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
                fetchedAt = fetchedAtMs
            )
        }
    }
}
