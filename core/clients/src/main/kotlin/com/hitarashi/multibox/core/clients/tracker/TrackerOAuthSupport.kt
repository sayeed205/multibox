package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64

internal object TrackerOAuthSupport {

    fun generatePkcePair(): Pair<String, String> {
        val verifierBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes)
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        )
        return verifier to challenge
    }

    fun generatePlainPkcePair(): Pair<String, String> {
        val verifierBytes = ByteArray(48).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes)
        return verifier to verifier
    }

    fun extractAuthCode(input: String): String? {
        val trimmed = input.trim()
        if (!trimmed.contains("://")) return trimmed.takeIf { it.isNotEmpty() }
        return runCatching { trimmed.toHttpUrl().queryParameter("code") }.getOrNull()
            ?: Regex("[?&#]code=([^&#]+)").find(trimmed)?.groupValues?.getOrNull(1)
    }

    fun extractFragmentOrParam(input: String, key: String): String? =
        Regex("[?&#]$key=([^&#]+)").find(input)?.groupValues?.getOrNull(1)

    fun parseIsoEpochSec(iso: String?): Long =
        runCatching {
            if (iso.isNullOrBlank()) 0L
            else {
                val normalized = iso.trim().replace(' ', 'T').let {
                    if (it.endsWith("Z") || it.contains('+') || it.lastIndexOf('-') > 9) it else "${it}Z"
                }
                Instant.parse(normalized).epochSecond
            }
        }.getOrDefault(0L)

    fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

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

    /**
     * Builds an [OkHttpClient] with 429 backoff and synchronized Bearer auto-refresh on 401,
     * eliminating duplicate OkHttp `Authenticator` plumbing across OAuth2 trackers.
     */
    fun buildRefreshingBearerClient(
        baseClient: OkHttpClient,
        provider: MediaTrackerProvider,
        tokenStore: TrackerTokenStore,
        rateLimitInterceptor: okhttp3.Interceptor,
        onRefreshToken: (current: TrackerTokenBundle) -> TrackerTokenBundle?
    ): OkHttpClient {
        val refreshLock = Any()
        val authenticator = object : Authenticator {
            override fun authenticate(route: Route?, response: Response): Request? {
                if (responseCount(response) >= 3) return null
                synchronized(refreshLock) {
                    val current = runBlocking { tokenStore.loadToken(provider) } ?: return null
                    val failedHeader = response.request.header("Authorization").orEmpty()
                    if (current.accessToken.isNotBlank() &&
                        failedHeader != "Bearer ${current.accessToken}" &&
                        !current.isExpired()
                    ) {
                        return response.request.newBuilder()
                            .header("Authorization", "Bearer ${current.accessToken}")
                            .build()
                    }
                    val refreshed = onRefreshToken(current) ?: return null
                    runBlocking { tokenStore.saveToken(provider, refreshed) }
                    return response.request.newBuilder()
                        .header("Authorization", "Bearer ${refreshed.accessToken}")
                        .build()
                }
            }
        }
        return baseClient.newBuilder()
            .addInterceptor(rateLimitInterceptor)
            .authenticator(authenticator)
            .build()
    }
}
