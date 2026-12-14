package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.internal.HttpRawResponse
import com.hitarashi.multibox.core.clients.internal.HttpStatusException
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.executeRaw
import com.hitarashi.multibox.core.clients.internal.runSuspendCatching
import com.hitarashi.multibox.core.clients.internal.secureRandomBytes
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import io.ktor.client.HttpClient
import io.ktor.http.HttpMethod
import io.ktor.http.parseUrl
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.ByteString.Companion.toByteString
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

internal object TrackerOAuthSupport {

    @OptIn(ExperimentalEncodingApi::class)
    private val base64UrlNoPad = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

    @OptIn(ExperimentalEncodingApi::class)
    fun generatePkcePair(): Pair<String, String> {
        val verifierBytes = secureRandomBytes(32)
        val verifier = base64UrlNoPad.encode(verifierBytes)
        val sha256 = verifier.encodeToByteArray().toByteString().sha256().toByteArray()
        val challenge = base64UrlNoPad.encode(sha256)
        return verifier to challenge
    }

    @OptIn(ExperimentalEncodingApi::class)
    fun generatePlainPkcePair(): Pair<String, String> {
        val verifierBytes = secureRandomBytes(48)
        val verifier = base64UrlNoPad.encode(verifierBytes)
        return verifier to verifier
    }

    fun extractAuthCode(input: String): String? {
        val trimmed = input.trim()
        if (!trimmed.contains("://")) return trimmed.takeIf { it.isNotEmpty() }
        return parseUrl(trimmed)?.parameters?.get("code")?.takeIf { it.isNotBlank() }
            ?: Regex("[?&#]code=([^&#]+)").find(trimmed)?.groupValues?.getOrNull(1)
    }

    fun extractFragmentOrParam(input: String, key: String): String? =
        Regex("[?&#]$key=([^&#]+)").find(input)?.groupValues?.getOrNull(1)

    @OptIn(ExperimentalTime::class)
    fun parseIsoEpochSec(iso: String?): Long =
        runCatching {
            if (iso.isNullOrBlank()) 0L
            else {
                val normalized = iso.trim().replace(' ', 'T').let {
                    if (it.endsWith("Z") || it.contains('+') || it.lastIndexOf('-') > 9) it else "${it}Z"
                }
                Instant.parse(normalized).epochSeconds
            }
        }.getOrDefault(0L)

    @OptIn(ExperimentalTime::class)
    fun formatIsoEpochSec(epochSec: Long): String =
        Instant.fromEpochSeconds(epochSec.coerceAtLeast(1L)).toString()

    fun buildMediaIdsObject(
        ids: MediaExternalIds,
        includeAnimeIds: Boolean = true
    ): JsonObject = buildJsonObject {
        ids.tmdb?.trim()?.toIntOrNull()?.let { put("tmdb", it) }
        ids.imdb?.trim()?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
        ids.tvdb?.trim()?.toIntOrNull()?.let { put("tvdb", it) }
        if (includeAnimeIds) {
            ids.mal?.trim()?.toIntOrNull()?.let { put("mal", it) }
            ids.anilist?.trim()?.toIntOrNull()?.let { put("anilist", it) }
        }
    }

    internal class BearerSessionExecutor(
        private val httpClient: HttpClient,
        private val provider: MediaTrackerProvider,
        private val tokenStore: TrackerTokenStore,
        private val onRefreshToken: suspend (current: TrackerTokenBundle) -> TrackerTokenBundle?
    ) {
        private val refreshMutex = Mutex()

        suspend fun executeRaw(
            url: String,
            method: HttpMethod = HttpMethod.Get,
            headers: Map<String, String> = emptyMap(),
            bodyText: String? = null,
            contentType: String = JSON_MEDIA_TYPE,
            retryOn429: Boolean = true
        ): HttpRawResponse {
            val initialToken = tokenStore.loadToken(provider)
            val authHeaders = if (initialToken != null && initialToken.accessToken.isNotBlank()) {
                headers + ("Authorization" to "Bearer ${initialToken.accessToken}")
            } else {
                headers
            }
            val first = httpClient.executeRaw(
                url = url,
                method = method,
                headers = authHeaders,
                bodyText = bodyText,
                contentType = contentType,
                retryOn429 = retryOn429
            )
            if (first.code != 401 || initialToken == null) return first

            val refreshedToken = refreshMutex.withLock {
                val current = tokenStore.loadToken(provider) ?: return@withLock null
                if (current.accessToken.isNotBlank() &&
                    current.accessToken != initialToken.accessToken &&
                    !current.isExpired()
                ) {
                    current
                } else {
                    onRefreshToken(current)?.also { tokenStore.saveToken(provider, it) }
                }
            } ?: return first

            return httpClient.executeRaw(
                url = url,
                method = method,
                headers = headers + ("Authorization" to "Bearer ${refreshedToken.accessToken}"),
                bodyText = bodyText,
                contentType = contentType,
                retryOn429 = retryOn429
            )
        }

        suspend fun executeText(
            url: String,
            method: HttpMethod = HttpMethod.Get,
            headers: Map<String, String> = emptyMap(),
            bodyText: String? = null,
            contentType: String = JSON_MEDIA_TYPE,
            retryOn429: Boolean = true
        ): Result<String> = runSuspendCatching {
            val response = executeRaw(
                url = url,
                method = method,
                headers = headers,
                bodyText = bodyText,
                contentType = contentType,
                retryOn429 = retryOn429
            )
            if (!response.isSuccessful) {
                throw HttpStatusException(response.code, "HTTP ${response.code} for $url", response.body)
            }
            response.body
        }

        suspend fun executeJsonObject(
            url: String,
            json: Json,
            method: HttpMethod = HttpMethod.Get,
            headers: Map<String, String> = emptyMap(),
            bodyText: String? = null,
            contentType: String = JSON_MEDIA_TYPE,
            retryOn429: Boolean = true
        ): Result<JsonObject> = executeText(
            url = url,
            method = method,
            headers = headers,
            bodyText = bodyText,
            contentType = contentType,
            retryOn429 = retryOn429
        ).mapCatching { body ->
            json.parseToJsonElement(body) as JsonObject
        }

        suspend fun executeJsonArray(
            url: String,
            json: Json,
            method: HttpMethod = HttpMethod.Get,
            headers: Map<String, String> = emptyMap(),
            bodyText: String? = null,
            contentType: String = JSON_MEDIA_TYPE,
            retryOn429: Boolean = true
        ): Result<JsonArray> = executeText(
            url = url,
            method = method,
            headers = headers,
            bodyText = bodyText,
            contentType = contentType,
            retryOn429 = retryOn429
        ).mapCatching { body ->
            json.parseToJsonElement(body) as JsonArray
        }
    }
}
