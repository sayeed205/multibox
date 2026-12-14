package com.hitarashi.multibox.core.clients

import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.parseUrl

data class ListenBrainzTrackMetadata(
    val artistName: String,
    val trackName: String,
    val releaseName: String? = null,
    val durationMs: Long? = null,
    val recordingMbid: String? = null,
    val mediaPlayer: String = "Multibox",
    val submissionClient: String = "Multibox"
)

data class ListenBrainzListenPayload(
    val listenedAtSec: Long,
    val trackMetadata: ListenBrainzTrackMetadata
)

/**
 * Profile numbers surfaced by connected ListenBrainz-compatible servers. Null [listenCount] or a
 * false [playingNowAvailable] means the server (e.g. Maloja) does not expose that endpoint.
 */
data class ListenBrainzProfileStats(
    val listenCount: Long? = null,
    val playingNowAvailable: Boolean = false,
    val nowPlayingTrack: String? = null,
    val nowPlayingArtist: String? = null
)

fun buildListenBrainzProfileStats(
    listenCount: Long?,
    playingNowAvailable: Boolean,
    nowPlaying: ListenBrainzTrackMetadata?
): ListenBrainzProfileStats? {
    if (listenCount == null && !playingNowAvailable) return null
    return ListenBrainzProfileStats(
        listenCount = listenCount,
        playingNowAvailable = playingNowAvailable,
        nowPlayingTrack = nowPlaying?.trackName,
        nowPlayingArtist = nowPlaying?.artistName
    )
}

/** Connection state surfaced to the Accounts screen. */
data class ListenBrainzAccountState(
    val isConnected: Boolean = false,
    val userName: String? = null,
    /** True when the stored token was rejected (HTTP 401); flushing pauses until reconnect. */
    val needsReauth: Boolean = false,
    /** Custom ListenBrainz-compatible API root; null means the official endpoint. */
    val serverUrl: String? = null
)

sealed interface ListenBrainzSubmitResult {
    data object Success : ListenBrainzSubmitResult
    data object AuthFailed : ListenBrainzSubmitResult
    data object InvalidPayload : ListenBrainzSubmitResult
    data class TransientError(val retryAfterSeconds: Long? = null) : ListenBrainzSubmitResult
}

/**
 * Pure URL-rewriting helper for custom self-hosted ListenBrainz / Maloja roots.
 */
object ListenBrainzEndpoints {
    const val DEFAULT_BASE_URL = "https://api.listenbrainz.org/"

    fun parseBaseUrl(input: String): Url? {
        val trimmed = input.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
        val parsed = parseUrl("$withScheme/") ?: return null
        val scheme = parsed.protocol.name.lowercase()
        return parsed.takeIf { scheme == "http" || scheme == "https" }
    }

    fun rewrite(requestUrl: Url, customBaseUrl: Url?): Url {
        val base = customBaseUrl ?: return requestUrl
        val baseSegments = base.rawSegments.filter { it.isNotEmpty() }
        val requestSegments = requestUrl.rawSegments.filter { it.isNotEmpty() }
        return URLBuilder(base).apply {
            pathSegments = baseSegments + requestSegments
            parameters.clear()
            parameters.appendAll(requestUrl.parameters)
        }.build()
    }
}

/**
 * Deep-module interface for ListenBrainz (and Maloja/ListenBrainz-compatible) API operations.
 */
interface ListenBrainzClient {
    suspend fun validateToken(token: String, serverUrl: String? = null): Result<String>

    suspend fun fetchProfileStats(
        token: String,
        userName: String,
        serverUrl: String? = null
    ): ListenBrainzProfileStats?

    suspend fun submitListens(
        token: String,
        listens: List<ListenBrainzListenPayload>,
        serverUrl: String? = null
    ): ListenBrainzSubmitResult

    suspend fun submitPlayingNow(
        token: String,
        track: ListenBrainzTrackMetadata,
        serverUrl: String? = null
    ): ListenBrainzSubmitResult
}
