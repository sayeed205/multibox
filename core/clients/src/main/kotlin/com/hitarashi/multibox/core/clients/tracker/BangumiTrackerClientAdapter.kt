package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.BangumiOAuthCredentialsProvider
import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.ReadingScrobbleEvent
import com.hitarashi.multibox.core.clients.RemoteReadEntry
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerLibraryStatus
import com.hitarashi.multibox.core.clients.TrackerOAuthClientConfig
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.RateLimitRetryInterceptor
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.doubleOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.floor

/**
 * Authenticated Bangumi (`bgm.tv`) v0 API client adapted from `aniyomi`:
 * OAuth2 authorization code + refresh token, `POST`/`PATCH /v0/users/-/collections/{subjectId}`
 * for Anime & Book/Manga/Light Novel tracking, score sync, and public subject ratings.
 */
@Singleton
class BangumiTrackerClientAdapter internal constructor(
    private val baseClient: OkHttpClient,
    private val tokenStore: TrackerTokenStore,
    private val credentialsProvider: BangumiOAuthCredentialsProvider,
    private val json: Json,
    private val apiBaseUrl: String,
    private val webBaseUrl: String
) : MediaScrobbleClient {

    @Inject
    constructor(
        baseClient: OkHttpClient,
        tokenStore: TrackerTokenStore,
        credentialsProvider: BangumiOAuthCredentialsProvider,
        json: Json
    ) : this(
        baseClient = baseClient,
        tokenStore = tokenStore,
        credentialsProvider = credentialsProvider,
        json = json,
        apiBaseUrl = DEFAULT_API_URL,
        webBaseUrl = DEFAULT_WEB_URL
    )

    override val provider: MediaTrackerProvider = MediaTrackerProvider.BANGUMI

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
            TrackerAuthState.Connected(username = token.username ?: "Bangumi User", avatarUrl = token.avatarUrl)
        } else {
            TrackerAuthState.Disconnected
        }
    }

    override suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String {
        val creds = resolveCredentials(config)
        return buildString {
            append("$webBaseUrl/oauth/authorize?response_type=code")
            append("&client_id=").append(URLEncoder.encode(creds.first, "UTF-8"))
            if (config.redirectUri.isNotBlank()) {
                append("&redirect_uri=").append(URLEncoder.encode(config.redirectUri, "UTF-8"))
            }
        }
    }

    override suspend fun completeAuthorization(
        callbackUriOrCode: String,
        config: TrackerOAuthClientConfig
    ): Result<TrackerAuthState> = withContext(Dispatchers.IO) {
        runCatching {
            val (clientId, clientSecret) = resolveCredentials(config)
            val code = TrackerOAuthSupport.extractAuthCode(callbackUriOrCode)
                ?: throw IllegalArgumentException("Missing Bangumi authorization code.")
            val body = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("client_id", clientId)
                .add("client_secret", clientSecret)
                .add("code", code)
                .add("redirect_uri", config.redirectUri)
                .build()
            val tokenObj = baseClient.executeJsonObject(
                Request.Builder()
                    .url("$webBaseUrl/oauth/access_token")
                    .post(body)
                    .header("User-Agent", TRACKER_USER_AGENT)
                    .header("Accept", "application/json")
                    .build(),
                json
            ).getOrThrow()

            val accessToken = tokenObj.strOrNull("access_token")
                ?: error("Missing access_token in Bangumi token response")
            val refreshToken = tokenObj.strOrNull("refresh_token")
            val expiresIn = tokenObj.intOrNull("expires_in")?.toLong() ?: 604_800L
            val me = fetchCurrentUser(accessToken)
            val bundle = TrackerTokenBundle(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn,
                username = me?.first ?: tokenObj.intOrNull("user_id")?.toString() ?: "Bangumi User",
                avatarUrl = me?.second,
                userId = me?.first ?: tokenObj.intOrNull("user_id")?.toString(),
                clientId = clientId,
                clientSecret = clientSecret
            )
            tokenStore.saveToken(provider, bundle)
            val state = TrackerAuthState.Connected(
                username = bundle.username ?: "Bangumi User",
                avatarUrl = bundle.avatarUrl
            )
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

    override suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val subjectId = event.ids.bangumi?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("Item lacks Bangumi subject ID.")
            val eps = if (event.type == VideoMediaType.MOVIE) 1 else event.episodeNumber.coerceAtLeast(1)
            upsertCollection(subjectId, typeCode = TYPE_DOING, epStatus = eps, volStatus = null, rate = null)
        }
    }

    override suspend fun scrobbleReading(event: ReadingScrobbleEvent): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val subjectId = event.ids.bangumi?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("Reading lacks Bangumi subject ID.")
            val chapters = floor(event.chapterNumber.toDouble()).toInt().coerceAtLeast(1)
            val statusCode = if (event.totalChapters != null && chapters >= event.totalChapters) TYPE_DONE else TYPE_DOING
            upsertCollection(subjectId, typeCode = statusCode, epStatus = chapters, volStatus = event.volumeNumber, rate = null)
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val (token, username) = requireUsername()
            val root = authClient.executeJsonObject(
                Request.Builder()
                    .url("$apiBaseUrl/v0/users/$username/collections?subject_type=2&limit=100")
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("User-Agent", TRACKER_USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build(),
                json
            ).getOrThrow()
            val results = mutableListOf<RemoteWatchedEntry>()
            for (elem in root.arrOrNull("data").orEmpty()) {
                val item = elem as? JsonObject ?: continue
                val subjectId = item.intOrNull("subject_id")?.toString() ?: continue
                val epStatus = item.intOrNull("ep_status") ?: 0
                if (epStatus <= 0) continue
                val updatedAt = TrackerOAuthSupport.parseIsoEpochSec(item.strOrNull("updated_at"))
                val ids = MediaExternalIds(bangumi = subjectId)
                for (ep in 1..epStatus) {
                    results += RemoteWatchedEntry(
                        ids = ids,
                        type = VideoMediaType.ANIME,
                        seasonNumber = 1,
                        episodeNumber = ep,
                        watchedAtEpochSec = updatedAt
                    )
                }
            }
            results
        }
    }

    override suspend fun pullReadingHistory(): Result<List<RemoteReadEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val (token, username) = requireUsername()
            val root = authClient.executeJsonObject(
                Request.Builder()
                    .url("$apiBaseUrl/v0/users/$username/collections?subject_type=1&limit=100")
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("User-Agent", TRACKER_USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build(),
                json
            ).getOrThrow()
            root.arrOrNull("data").orEmpty().mapNotNull { elem ->
                val item = elem as? JsonObject ?: return@mapNotNull null
                val subjectId = item.intOrNull("subject_id")?.toString() ?: return@mapNotNull null
                RemoteReadEntry(
                    ids = MediaExternalIds(bangumi = subjectId),
                    type = ReadingMediaType.MANGA,
                    chaptersRead = (item.intOrNull("ep_status") ?: 0).toFloat(),
                    volumesRead = item.intOrNull("vol_status"),
                    status = fromBgmType(item.intOrNull("type")),
                    scoreOutOfTen = item.intOrNull("rate")?.takeIf { it > 0 },
                    updatedAtEpochSec = TrackerOAuthSupport.parseIsoEpochSec(item.strOrNull("updated_at"))
                )
            }
        }
    }

    override suspend fun syncWatchlistItem(
        type: VideoMediaType,
        ids: MediaExternalIds,
        inWatchlist: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val subjectId = ids.bangumi?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            upsertCollection(subjectId, typeCode = if (inWatchlist) TYPE_WISH else TYPE_DROPPED, epStatus = null, volStatus = null, rate = null)
        }
    }

    override suspend fun syncReadingPlan(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        planned: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val subjectId = ids.bangumi?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            upsertCollection(subjectId, typeCode = if (planned) TYPE_WISH else TYPE_DROPPED, epStatus = null, volStatus = null, rate = null)
        }
    }

    override suspend fun pushRating(type: VideoMediaType, ids: MediaExternalIds, ratingOutOfTen: Int?): Result<Unit> =
        pushRateInternal(ids, ratingOutOfTen)

    override suspend fun pushReadingRating(type: ReadingMediaType, ids: MediaExternalIds, ratingOutOfTen: Int?): Result<Unit> =
        pushRateInternal(ids, ratingOutOfTen)

    override suspend fun fetchPublicRatings(type: VideoMediaType, ids: MediaExternalIds): List<MediaProviderRating> =
        fetchPublicBgmRating(ids.bangumi)

    override suspend fun fetchPublicReadingRatings(type: ReadingMediaType, ids: MediaExternalIds): List<MediaProviderRating> =
        fetchPublicBgmRating(ids.bangumi)

    private suspend fun pushRateInternal(ids: MediaExternalIds, ratingOutOfTen: Int?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val subjectId = ids.bangumi?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
                upsertCollection(subjectId, typeCode = null, epStatus = null, volStatus = null, rate = (ratingOutOfTen ?: 0).coerceIn(0, 10))
            }
        }

    private fun fetchPublicBgmRating(subjectId: String?): List<MediaProviderRating> {
        val cleanId = subjectId?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val obj = baseClient.executeJsonObject(
            Request.Builder()
                .url("$apiBaseUrl/v0/subjects/$cleanId")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyList()
        val score = obj.objOrNull("rating")?.doubleOrNull("score")?.toFloat() ?: return emptyList()
        return listOf(
            MediaProviderRating(
                provider = "bangumi",
                scoreText = String.format(Locale.US, "%.1f", score),
                normalizedTenScale = score,
                pageUrl = "$webBaseUrl/subject/$cleanId"
            )
        )
    }

    private suspend fun upsertCollection(
        subjectId: String,
        typeCode: Int?,
        epStatus: Int?,
        volStatus: Int?,
        rate: Int?
    ) {
        val token = tokenStore.loadToken(provider) ?: throw IllegalStateException("Bangumi account is not connected.")
        val body = buildJsonObject {
            if (typeCode != null) put("type", typeCode)
            if (epStatus != null) put("ep_status", epStatus)
            if (volStatus != null && volStatus >= 0) put("vol_status", volStatus)
            if (rate != null) put("rate", rate.coerceIn(0, 10))
        }.toString().toRequestBody(JSON_MEDIA_TYPE)

        authClient.executeText(
            Request.Builder()
                .url("$apiBaseUrl/v0/users/-/collections/$subjectId")
                .post(body)
                .header("Authorization", "Bearer ${token.accessToken}")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .build()
        ).getOrThrow()
    }

    private fun fetchCurrentUser(accessToken: String): Pair<String, String?>? {
        val obj = baseClient.executeJsonObject(
            Request.Builder()
                .url("$apiBaseUrl/v0/me")
                .header("Authorization", "Bearer $accessToken")
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        val username = obj.strOrNull("username") ?: obj.strOrNull("nickname") ?: return null
        val avatar = obj.objOrNull("avatar")?.let { it.strOrNull("large") ?: it.strOrNull("medium") }
        return username to avatar
    }

    private fun refreshAccessToken(current: TrackerTokenBundle): TrackerTokenBundle? {
        val refreshToken = current.refreshToken?.takeIf { it.isNotBlank() } ?: return null
        val creds = credentialsProvider.getCredentials()
        val clientId = current.clientId?.takeIf { it.isNotBlank() } ?: creds.clientId
        val clientSecret = current.clientSecret?.takeIf { it.isNotBlank() } ?: creds.clientSecret
        if (clientId.isBlank() || clientSecret.isBlank()) return null

        val body = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", clientId)
            .add("client_secret", clientSecret)
            .add("refresh_token", refreshToken)
            .build()
        val obj = baseClient.executeJsonObject(
            Request.Builder()
                .url("$webBaseUrl/oauth/access_token")
                .post(body)
                .header("User-Agent", TRACKER_USER_AGENT)
                .header("Accept", "application/json")
                .build(),
            json
        ).getOrNull() ?: return null
        val newAccess = obj.strOrNull("access_token") ?: return null
        val expiresIn = obj.intOrNull("expires_in")?.toLong() ?: 604_800L
        return current.copy(
            accessToken = newAccess,
            refreshToken = obj.strOrNull("refresh_token") ?: refreshToken,
            expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn
        )
    }

    private suspend fun requireUsername(): Pair<TrackerTokenBundle, String> {
        val token = tokenStore.loadToken(provider) ?: throw IllegalStateException("Bangumi account is not connected.")
        val username = token.username?.takeIf { it.isNotBlank() } ?: token.userId
            ?: throw IllegalStateException("Unable to determine Bangumi username.")
        return token to username
    }

    private fun resolveCredentials(config: TrackerOAuthClientConfig): Pair<String, String> {
        val fallback = credentialsProvider.getCredentials()
        val id = config.clientId.ifBlank { fallback.clientId }
        val secret = config.clientSecret.ifBlank { fallback.clientSecret }
        if (id.isBlank() || secret.isBlank()) {
            throw IllegalStateException("Bangumi OAuth Client ID and Secret are not configured.")
        }
        return id to secret
    }

    private fun fromBgmType(typeCode: Int?): TrackerLibraryStatus = when (typeCode) {
        TYPE_WISH -> TrackerLibraryStatus.PLANNED
        TYPE_DONE -> TrackerLibraryStatus.COMPLETED
        TYPE_ON_HOLD -> TrackerLibraryStatus.PAUSED
        TYPE_DROPPED -> TrackerLibraryStatus.DROPPED
        else -> TrackerLibraryStatus.CURRENT
    }

    private companion object {
        const val DEFAULT_API_URL = "https://api.bgm.tv"
        const val DEFAULT_WEB_URL = "https://bgm.tv"
        const val TYPE_WISH = 1
        const val TYPE_DONE = 2
        const val TYPE_DOING = 3
        const val TYPE_ON_HOLD = 4
        const val TYPE_DROPPED = 5
    }
}
