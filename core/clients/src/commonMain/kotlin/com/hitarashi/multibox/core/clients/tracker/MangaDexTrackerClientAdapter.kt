package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.ReadingScrobbleEvent
import com.hitarashi.multibox.core.clients.RemoteReadEntry
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerLibraryStatus
import com.hitarashi.multibox.core.clients.TrackerOAuthClientConfig
import com.hitarashi.multibox.core.clients.TrackerPasswordCredentials
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.doubleOrNull
import com.hitarashi.multibox.core.clients.internal.executeFormJsonObject
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.formatOneDecimal
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.utils.platformIoDispatcher
import io.ktor.client.HttpClient
import io.ktor.http.HttpMethod
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Authenticated MangaDex Personal Client (`MDList`) tracker adapter:
 * OpenID password grant (`username`, `password`, `client_id`, `client_secret`) with auto refresh
 * via [TrackerOAuthSupport], reading status sync (`POST /manga/{uuid}/status`), two-way pull
 * (`GET /manga/status`), ratings (`POST /rating/{uuid}`), and public Bayesian ratings.
 */
@OptIn(ExperimentalTime::class)
class MangaDexTrackerClientAdapter internal constructor(
    private val baseClient: HttpClient,
    private val tokenStore: TrackerTokenStore,
    private val json: Json,
    private val authTokenUrl: String,
    private val apiBaseUrl: String
) : MediaScrobbleClient {

    constructor(
        baseClient: HttpClient,
        tokenStore: TrackerTokenStore,
        json: Json
    ) : this(
        baseClient = baseClient,
        tokenStore = tokenStore,
        json = json,
        authTokenUrl = DEFAULT_AUTH_TOKEN_URL,
        apiBaseUrl = DEFAULT_API_URL
    )

    override val provider: MediaTrackerProvider = MediaTrackerProvider.MANGADEX

    private val _authState = MutableStateFlow<TrackerAuthState>(TrackerAuthState.Disconnected)
    override val authState: StateFlow<TrackerAuthState> = _authState.asStateFlow()

    private val authClient: TrackerOAuthSupport.BearerSessionExecutor =
        TrackerOAuthSupport.BearerSessionExecutor(
            httpClient = baseClient,
            provider = provider,
            tokenStore = tokenStore,
            onRefreshToken = ::refreshAccessToken
        )

    suspend fun restoreSession() {
        val token = tokenStore.loadToken(provider)
        _authState.value = if (token != null) {
            TrackerAuthState.Connected(username = token.username ?: "MangaDex User", avatarUrl = token.avatarUrl)
        } else {
            TrackerAuthState.Disconnected
        }
    }

    override suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String =
        throw UnsupportedOperationException("MangaDex MDList uses Personal Client credentials sign-in.")

    override suspend fun completeAuthorization(
        callbackUriOrCode: String,
        config: TrackerOAuthClientConfig
    ): Result<TrackerAuthState> =
        Result.failure(UnsupportedOperationException("Use signInWithPassword for MangaDex."))

    override suspend fun signInWithPassword(credentials: TrackerPasswordCredentials): Result<TrackerAuthState> =
        withContext(platformIoDispatcher) {
            runCatching {
                val clientId = credentials.clientId.trim()
                val clientSecret = credentials.clientSecret.trim()
                if (clientId.isEmpty() || clientSecret.isEmpty()) {
                    throw IllegalArgumentException("MangaDex Personal Client ID and Secret are required.")
                }
                val tokenObj = baseClient.executeFormJsonObject(
                    url = authTokenUrl,
                    json = json,
                    formParams = listOf(
                        "grant_type" to "password",
                        "username" to credentials.username.trim(),
                        "password" to credentials.password,
                        "client_id" to clientId,
                        "client_secret" to clientSecret
                    ),
                    headers = defaultHeaders()
                ).getOrThrow()

                val accessToken = tokenObj.strOrNull("access_token")
                    ?: error("Missing access_token in MangaDex token response")
                val refreshToken = tokenObj.strOrNull("refresh_token")
                val expiresIn = tokenObj.intOrNull("expires_in")?.toLong() ?: 900L
                val me = fetchCurrentUser(accessToken)
                val bundle = TrackerTokenBundle(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtEpochSec = Clock.System.now().epochSeconds + expiresIn,
                    username = me?.second ?: credentials.username.trim(),
                    userId = me?.first,
                    clientId = clientId,
                    clientSecret = clientSecret
                )
                tokenStore.saveToken(provider, bundle)
                val state = TrackerAuthState.Connected(username = bundle.username ?: "MangaDex User")
                _authState.value = state
                state
            }
        }

    override suspend fun logout(): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            tokenStore.clearToken(provider)
            _authState.value = TrackerAuthState.Disconnected
        }
    }

    override suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit> = Result.success(Unit)
    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = Result.success(emptyList())

    override suspend fun scrobbleReading(event: ReadingScrobbleEvent): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val mdId = event.ids.md?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("Reading lacks MangaDex UUID.")
            val completedAll = event.totalChapters != null && event.chapterNumber >= event.totalChapters
            updateMangaStatus(mdId, if (completedAll) "completed" else "reading")
        }
    }

    override suspend fun pullReadingHistory(): Result<List<RemoteReadEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            requireToken()
            val root = authClient.executeJsonObject(
                url = "$apiBaseUrl/manga/status",
                json = json,
                headers = defaultHeaders()
            ).getOrThrow()
            val statuses = root.objOrNull("statuses") ?: return@runCatching emptyList()
            statuses.entries.mapNotNull { (mdId, rawVal) ->
                val rawStatus = (rawVal as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                RemoteReadEntry(
                    ids = MediaExternalIds(md = mdId),
                    type = ReadingMediaType.MANGA,
                    chaptersRead = 0f,
                    status = fromMdStatus(rawStatus)
                )
            }
        }
    }

    override suspend fun syncReadingPlan(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        planned: Boolean
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val mdId = ids.md?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            updateMangaStatus(mdId, if (planned) "plan_to_read" else null)
        }
    }

    override suspend fun pushReadingRating(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            requireToken()
            val mdId = ids.md?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            val score = ratingOutOfTen?.takeIf { it > 0 }?.coerceIn(1, 10)
            if (score != null) {
                val payload = buildJsonObject { put("rating", score) }.toString()
                authClient.executeText(
                    url = "$apiBaseUrl/rating/$mdId",
                    method = HttpMethod.Post,
                    headers = mapOf("User-Agent" to TRACKER_USER_AGENT),
                    bodyText = payload
                ).getOrThrow()
            } else {
                authClient.executeText(
                    url = "$apiBaseUrl/rating/$mdId",
                    method = HttpMethod.Delete,
                    headers = mapOf("User-Agent" to TRACKER_USER_AGENT)
                ).getOrThrow()
            }
            Unit
        }
    }

    override suspend fun fetchPublicReadingRatings(
        type: ReadingMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> {
        val mdId = ids.md?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val root = baseClient.executeJsonObject(
            url = "$apiBaseUrl/statistics/manga/$mdId",
            json = json,
            headers = defaultHeaders()
        ).getOrNull() ?: return emptyList()
        val ratingObj = root.objOrNull("statistics")?.objOrNull(mdId)?.objOrNull("rating") ?: return emptyList()
        val score = (ratingObj.doubleOrNull("bayesian") ?: ratingObj.doubleOrNull("average"))?.toFloat()
            ?: return emptyList()
        return listOf(
            MediaProviderRating(
                provider = "mangadex",
                scoreText = formatOneDecimal(score.toDouble()),
                normalizedTenScale = score,
                pageUrl = "https://mangadex.org/title/$mdId"
            )
        )
    }

    private suspend fun updateMangaStatus(mdId: String, status: String?) {
        requireToken()
        val payload = buildJsonObject {
            if (status != null) put("status", status) else put("status", JsonNull)
        }.toString()
        authClient.executeText(
            url = "$apiBaseUrl/manga/$mdId/status",
            method = HttpMethod.Post,
            headers = defaultHeaders(),
            bodyText = payload
        ).getOrThrow()
    }

    private suspend fun fetchCurrentUser(accessToken: String): Pair<String, String>? {
        val root = baseClient.executeJsonObject(
            url = "$apiBaseUrl/user/me",
            json = json,
            headers = defaultHeaders() + ("Authorization" to "Bearer $accessToken")
        ).getOrNull() ?: return null
        val data = root.objOrNull("data") ?: return null
        val id = data.strOrNull("id") ?: return null
        val username = data.objOrNull("attributes")?.strOrNull("username") ?: "MangaDex User"
        return id to username
    }

    private suspend fun refreshAccessToken(current: TrackerTokenBundle): TrackerTokenBundle? {
        val refreshToken = current.refreshToken?.takeIf { it.isNotBlank() } ?: return null
        val clientId = current.clientId?.takeIf { it.isNotBlank() } ?: return null
        val clientSecret = current.clientSecret?.takeIf { it.isNotBlank() } ?: return null
        val obj = baseClient.executeFormJsonObject(
            url = authTokenUrl,
            json = json,
            formParams = listOf(
                "grant_type" to "refresh_token",
                "refresh_token" to refreshToken,
                "client_id" to clientId,
                "client_secret" to clientSecret
            ),
            headers = defaultHeaders()
        ).getOrNull() ?: return null
        val newAccess = obj.strOrNull("access_token") ?: return null
        val expiresIn = obj.intOrNull("expires_in")?.toLong() ?: 900L
        return current.copy(
            accessToken = newAccess,
            refreshToken = obj.strOrNull("refresh_token") ?: refreshToken,
            expiresAtEpochSec = Clock.System.now().epochSeconds + expiresIn
        )
    }

    private suspend fun requireToken(): TrackerTokenBundle =
        tokenStore.loadToken(provider) ?: throw IllegalStateException("MangaDex account is not connected.")

    private fun fromMdStatus(raw: String): TrackerLibraryStatus = when (raw.lowercase()) {
        "completed" -> TrackerLibraryStatus.COMPLETED
        "on_hold" -> TrackerLibraryStatus.PAUSED
        "dropped" -> TrackerLibraryStatus.DROPPED
        "plan_to_read" -> TrackerLibraryStatus.PLANNED
        "re_reading" -> TrackerLibraryStatus.REPEATING
        else -> TrackerLibraryStatus.CURRENT
    }

    private fun defaultHeaders(): Map<String, String> = mapOf(
        "User-Agent" to TRACKER_USER_AGENT,
        "Accept" to "application/json"
    )

    private companion object {
        const val DEFAULT_AUTH_TOKEN_URL = "https://auth.mangadex.org/realms/mangadex/protocol/openid-connect/token"
        const val DEFAULT_API_URL = "https://api.mangadex.org"
    }
}
