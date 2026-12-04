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
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.RateLimitRetryInterceptor
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.doubleOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Authenticated MangaDex Personal Client (`MDList`) tracker adapter:
 * OpenID password grant (`username`, `password`, `client_id`, `client_secret`) with auto refresh
 * via [TrackerOAuthSupport], reading status sync (`POST /manga/{uuid}/status`), two-way pull
 * (`GET /manga/status`), ratings (`POST /rating/{uuid}`), and public Bayesian ratings.
 */
@Singleton
class MangaDexTrackerClientAdapter internal constructor(
    private val baseClient: OkHttpClient,
    private val tokenStore: TrackerTokenStore,
    private val json: Json,
    private val authTokenUrl: String,
    private val apiBaseUrl: String
) : MediaScrobbleClient {

    @Inject
    constructor(
        baseClient: OkHttpClient,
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

    private val authClient: OkHttpClient = TrackerOAuthSupport.buildRefreshingBearerClient(
        baseClient = baseClient,
        provider = provider,
        tokenStore = tokenStore,
        rateLimitInterceptor = RateLimitRetryInterceptor(),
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
        withContext(Dispatchers.IO) {
            runCatching {
                val clientId = credentials.clientId.trim()
                val clientSecret = credentials.clientSecret.trim()
                if (clientId.isEmpty() || clientSecret.isEmpty()) {
                    throw IllegalArgumentException("MangaDex Personal Client ID and Secret are required.")
                }
                val form = FormBody.Builder()
                    .add("grant_type", "password")
                    .add("username", credentials.username.trim())
                    .add("password", credentials.password)
                    .add("client_id", clientId)
                    .add("client_secret", clientSecret)
                    .build()
                val tokenObj = baseClient.executeJsonObject(
                    Request.Builder()
                        .url(authTokenUrl)
                        .post(form)
                        .header("User-Agent", TRACKER_USER_AGENT)
                        .header("Accept", "application/json")
                        .build(),
                    json
                ).getOrThrow()

                val accessToken = tokenObj.strOrNull("access_token")
                    ?: error("Missing access_token in MangaDex token response")
                val refreshToken = tokenObj.strOrNull("refresh_token")
                val expiresIn = tokenObj.intOrNull("expires_in")?.toLong() ?: 900L
                val me = fetchCurrentUser(accessToken)
                val bundle = TrackerTokenBundle(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn,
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

    override suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            tokenStore.clearToken(provider)
            _authState.value = TrackerAuthState.Disconnected
        }
    }

    override suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit> = Result.success(Unit)
    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = Result.success(emptyList())

    override suspend fun scrobbleReading(event: ReadingScrobbleEvent): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val mdId = event.ids.md?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("Reading lacks MangaDex UUID.")
            val completedAll = event.totalChapters != null && event.chapterNumber >= event.totalChapters
            updateMangaStatus(mdId, if (completedAll) "completed" else "reading")
        }
    }

    override suspend fun pullReadingHistory(): Result<List<RemoteReadEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val root = authClient.executeJsonObject(
                Request.Builder()
                    .url("$apiBaseUrl/manga/status")
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("User-Agent", TRACKER_USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build(),
                json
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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val mdId = ids.md?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            updateMangaStatus(mdId, if (planned) "plan_to_read" else null)
        }
    }

    override suspend fun pushReadingRating(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val mdId = ids.md?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            val score = ratingOutOfTen?.takeIf { it > 0 }?.coerceIn(1, 10)
            val req = if (score != null) {
                val payload = buildJsonObject { put("rating", score) }.toString()
                Request.Builder()
                    .url("$apiBaseUrl/rating/$mdId")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("User-Agent", TRACKER_USER_AGENT)
                    .build()
            } else {
                Request.Builder()
                    .url("$apiBaseUrl/rating/$mdId")
                    .delete()
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("User-Agent", TRACKER_USER_AGENT)
                    .build()
            }
            authClient.executeText(req).getOrThrow()
            Unit
        }
    }

    override suspend fun fetchPublicReadingRatings(
        type: ReadingMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> {
        val mdId = ids.md?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val root = baseClient.executeJsonObject(
            Request.Builder()
                .url("$apiBaseUrl/statistics/manga/$mdId")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyList()
        val ratingObj = root.objOrNull("statistics")?.objOrNull(mdId)?.objOrNull("rating") ?: return emptyList()
        val score = (ratingObj.doubleOrNull("bayesian") ?: ratingObj.doubleOrNull("average"))?.toFloat()
            ?: return emptyList()
        return listOf(
            MediaProviderRating(
                provider = "mangadex",
                scoreText = String.format(Locale.US, "%.1f", score),
                normalizedTenScale = score,
                pageUrl = "https://mangadex.org/title/$mdId"
            )
        )
    }

    private suspend fun updateMangaStatus(mdId: String, status: String?) {
        val token = requireToken()
        val payload = buildJsonObject {
            if (status != null) put("status", status) else put("status", kotlinx.serialization.json.JsonNull)
        }.toString()
        authClient.executeText(
            Request.Builder()
                .url("$apiBaseUrl/manga/$mdId/status")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Authorization", "Bearer ${token.accessToken}")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .build()
        ).getOrThrow()
    }

    private fun fetchCurrentUser(accessToken: String): Pair<String, String>? {
        val root = baseClient.executeJsonObject(
            Request.Builder()
                .url("$apiBaseUrl/user/me")
                .header("Authorization", "Bearer $accessToken")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        val data = root.objOrNull("data") ?: return null
        val id = data.strOrNull("id") ?: return null
        val username = data.objOrNull("attributes")?.strOrNull("username") ?: "MangaDex User"
        return id to username
    }

    private fun refreshAccessToken(current: TrackerTokenBundle): TrackerTokenBundle? {
        val refreshToken = current.refreshToken?.takeIf { it.isNotBlank() } ?: return null
        val clientId = current.clientId?.takeIf { it.isNotBlank() } ?: return null
        val clientSecret = current.clientSecret?.takeIf { it.isNotBlank() } ?: return null
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .add("client_id", clientId)
            .add("client_secret", clientSecret)
            .build()
        val obj = baseClient.executeJsonObject(
            Request.Builder()
                .url(authTokenUrl)
                .post(form)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .build(),
            json
        ).getOrNull() ?: return null
        val newAccess = obj.strOrNull("access_token") ?: return null
        val expiresIn = obj.intOrNull("expires_in")?.toLong() ?: 900L
        return current.copy(
            accessToken = newAccess,
            refreshToken = obj.strOrNull("refresh_token") ?: refreshToken,
            expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn
        )
    }

    private suspend fun requireToken(): TrackerTokenBundle =
        tokenStore.loadToken(provider) ?: throw IllegalStateException("MangaDex account is not connected.")

    private fun fromMdStatus(raw: String): TrackerLibraryStatus = when (raw.lowercase(Locale.ROOT)) {
        "completed" -> TrackerLibraryStatus.COMPLETED
        "on_hold" -> TrackerLibraryStatus.PAUSED
        "dropped" -> TrackerLibraryStatus.DROPPED
        "plan_to_read" -> TrackerLibraryStatus.PLANNED
        "re_reading" -> TrackerLibraryStatus.REPEATING
        else -> TrackerLibraryStatus.CURRENT
    }

    private companion object {
        const val DEFAULT_AUTH_TOKEN_URL = "https://auth.mangadex.org/realms/mangadex/protocol/openid-connect/token"
        const val DEFAULT_API_URL = "https://api.mangadex.org"
    }
}
