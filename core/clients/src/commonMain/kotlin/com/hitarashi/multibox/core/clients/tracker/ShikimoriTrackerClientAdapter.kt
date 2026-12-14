package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.ReadingScrobbleEvent
import com.hitarashi.multibox.core.clients.RemoteReadEntry
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.RemoteWatchlistEntry
import com.hitarashi.multibox.core.clients.ShikimoriOAuthCredentialsProvider
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerLibraryStatus
import com.hitarashi.multibox.core.clients.TrackerOAuthClientConfig
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.buildUrl
import com.hitarashi.multibox.core.clients.internal.executeFormJsonObject
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.formatOneDecimal
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.utils.platformIoDispatcher
import io.ktor.client.HttpClient
import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.concurrent.Volatile
import kotlin.math.floor
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Authenticated Shikimori API v2 client adapted from `aniyomi`:
 * Browser OAuth2 authorization-code + Bearer auto-refresh via [TrackerOAuthSupport],
 * `user_rates` sync across BOTH Anime and Manga/Ranobe, scoring, and public ratings.
 */
@OptIn(ExperimentalTime::class)
class ShikimoriTrackerClientAdapter internal constructor(
    private val baseClient: HttpClient,
    private val tokenStore: TrackerTokenStore,
    private val credentialsProvider: ShikimoriOAuthCredentialsProvider,
    private val json: Json,
    private val baseUrl: String
) : MediaScrobbleClient {

    constructor(
        baseClient: HttpClient,
        tokenStore: TrackerTokenStore,
        credentialsProvider: ShikimoriOAuthCredentialsProvider,
        json: Json
    ) : this(
        baseClient = baseClient,
        tokenStore = tokenStore,
        credentialsProvider = credentialsProvider,
        json = json,
        baseUrl = DEFAULT_BASE_URL
    )

    override val provider: MediaTrackerProvider = MediaTrackerProvider.SHIKIMORI

    private val _authState = MutableStateFlow<TrackerAuthState>(TrackerAuthState.Disconnected)
    override val authState: StateFlow<TrackerAuthState> = _authState.asStateFlow()

    @Volatile
    private var activeConfig: TrackerOAuthClientConfig? = null

    private val authClient = TrackerOAuthSupport.BearerSessionExecutor(
        httpClient = baseClient,
        provider = provider,
        tokenStore = tokenStore,
        onRefreshToken = ::refreshAccessToken
    )

    suspend fun restoreSession(config: TrackerOAuthClientConfig? = null) {
        if (config != null) activeConfig = config
        val token = tokenStore.loadToken(provider)
        _authState.value = if (token != null) {
            TrackerAuthState.Connected(username = token.username ?: "Shikimori User", avatarUrl = token.avatarUrl)
        } else {
            TrackerAuthState.Disconnected
        }
    }

    override suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String {
        val creds = resolveCredentials(config)
        activeConfig = config
        val params = buildList {
            add("response_type" to "code")
            add("client_id" to creds.first)
            if (config.redirectUri.isNotBlank()) add("redirect_uri" to config.redirectUri)
        }
        return buildUrl("$baseUrl/oauth/authorize", queryParams = params)
    }

    override suspend fun completeAuthorization(
        callbackUriOrCode: String,
        config: TrackerOAuthClientConfig
    ): Result<TrackerAuthState> = withContext(platformIoDispatcher) {
        runCatching {
            val (clientId, clientSecret) = resolveCredentials(config)
            activeConfig = config
            val code = TrackerOAuthSupport.extractAuthCode(callbackUriOrCode)
                ?: throw IllegalArgumentException("Missing Shikimori authorization code.")
            val tokenObj = baseClient.executeFormJsonObject(
                url = "$baseUrl/oauth/token",
                json = json,
                formParams = listOf(
                    "grant_type" to "authorization_code",
                    "client_id" to clientId,
                    "client_secret" to clientSecret,
                    "code" to code,
                    "redirect_uri" to config.redirectUri
                ),
                headers = mapOf(
                    "User-Agent" to TRACKER_USER_AGENT,
                    "Accept" to "application/json"
                )
            ).getOrThrow()

            val accessToken = tokenObj.strOrNull("access_token")
                ?: error("Missing access_token in Shikimori token response")
            val refreshToken = tokenObj.strOrNull("refresh_token")
            val expiresIn = tokenObj.intOrNull("expires_in")?.toLong() ?: 86_400L
            val whoami = fetchWhoAmI(accessToken)
            val bundle = TrackerTokenBundle(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochSec = (Clock.System.now().toEpochMilliseconds() / 1000L) + expiresIn,
                username = whoami?.second ?: "Shikimori User",
                avatarUrl = whoami?.third,
                userId = whoami?.first,
                clientId = clientId,
                clientSecret = clientSecret
            )
            tokenStore.saveToken(provider, bundle)
            val state = TrackerAuthState.Connected(
                username = bundle.username ?: "Shikimori User",
                avatarUrl = bundle.avatarUrl
            )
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

    override suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val targetId = resolveShikimoriId(event.ids)
                ?: throw IllegalArgumentException("Item lacks Shikimori or MAL ID.")
            val eps = if (event.type == VideoMediaType.MOVIE) 1 else event.episodeNumber.coerceAtLeast(1)
            upsertUserRate(targetId = targetId, targetType = "Anime", progress = eps, volumes = null, status = "watching", score = null)
        }
    }

    override suspend fun scrobbleReading(event: ReadingScrobbleEvent): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val targetId = resolveShikimoriId(event.ids)
                ?: throw IllegalArgumentException("Reading lacks Shikimori or MAL ID.")
            val ch = floor(event.chapterNumber.toDouble()).toInt().coerceAtLeast(1)
            val status = if (event.totalChapters != null && ch >= event.totalChapters) "completed" else "watching"
            upsertUserRate(targetId = targetId, targetType = "Manga", progress = ch, volumes = event.volumeNumber, status = status, score = null)
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            val (_, userId) = requireUserId()
            val arr = authClient.executeJsonArray(
                url = "$baseUrl/api/v2/user_rates?user_id=$userId&target_type=Anime&limit=500",
                json = json,
                headers = mapOf(
                    "User-Agent" to TRACKER_USER_AGENT,
                    "Accept" to "application/json"
                )
            ).getOrThrow()
            val results = mutableListOf<RemoteWatchedEntry>()
            for (elem in arr) {
                val obj = elem as? JsonObject ?: continue
                val targetId = obj.intOrNull("target_id")?.toString() ?: continue
                val eps = obj.intOrNull("episodes") ?: 0
                if (eps <= 0) continue
                val updatedAt = TrackerOAuthSupport.parseIsoEpochSec(obj.strOrNull("updated_at"))
                val ids = MediaExternalIds(mal = targetId, shikimori = targetId)
                for (ep in 1..eps) {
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

    override suspend fun pullReadingHistory(): Result<List<RemoteReadEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            val (_, userId) = requireUserId()
            val arr = authClient.executeJsonArray(
                url = "$baseUrl/api/v2/user_rates?user_id=$userId&target_type=Manga&limit=500",
                json = json,
                headers = mapOf(
                    "User-Agent" to TRACKER_USER_AGENT,
                    "Accept" to "application/json"
                )
            ).getOrThrow()
            arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val targetId = obj.intOrNull("target_id")?.toString() ?: return@mapNotNull null
                RemoteReadEntry(
                    ids = MediaExternalIds(mal = targetId, shikimori = targetId),
                    type = ReadingMediaType.MANGA,
                    chaptersRead = (obj.intOrNull("chapters") ?: 0).toFloat(),
                    volumesRead = obj.intOrNull("volumes"),
                    status = fromShikiStatus(obj.strOrNull("status")),
                    scoreOutOfTen = obj.intOrNull("score")?.takeIf { it > 0 },
                    updatedAtEpochSec = TrackerOAuthSupport.parseIsoEpochSec(obj.strOrNull("updated_at"))
                )
            }
        }
    }

    override suspend fun syncWatchlistItem(
        type: VideoMediaType,
        ids: MediaExternalIds,
        inWatchlist: Boolean
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val id = resolveShikimoriId(ids) ?: return@runCatching
            upsertUserRate(id, "Anime", null, null, if (inWatchlist) "planned" else "dropped", null)
        }
    }

    override suspend fun syncReadingPlan(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        planned: Boolean
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val id = resolveShikimoriId(ids) ?: return@runCatching
            upsertUserRate(id, "Manga", null, null, if (planned) "planned" else "dropped", null)
        }
    }

    override suspend fun pushRating(
        type: VideoMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val id = resolveShikimoriId(ids) ?: return@runCatching
            upsertUserRate(id, "Anime", null, null, null, (ratingOutOfTen ?: 0).coerceIn(0, 10))
        }
    }

    override suspend fun pushReadingRating(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val id = resolveShikimoriId(ids) ?: return@runCatching
            upsertUserRate(id, "Manga", null, null, null, (ratingOutOfTen ?: 0).coerceIn(0, 10))
        }
    }

    override suspend fun fetchPublicRatings(type: VideoMediaType, ids: MediaExternalIds): List<MediaProviderRating> =
        fetchPublicShikiRating("animes", resolveShikimoriId(ids))

    override suspend fun fetchPublicReadingRatings(type: ReadingMediaType, ids: MediaExternalIds): List<MediaProviderRating> =
        fetchPublicShikiRating("mangas", resolveShikimoriId(ids))

    private suspend fun fetchPublicShikiRating(kindPath: String, id: Int?): List<MediaProviderRating> {
        if (id == null) return emptyList()
        val obj = baseClient.executeJsonObject(
            url = "$baseUrl/api/$kindPath/$id",
            json = json,
            headers = mapOf(
                "User-Agent" to TRACKER_USER_AGENT,
                "Accept" to "application/json"
            )
        ).getOrNull() ?: return emptyList()
        val score = obj.strOrNull("score")?.toFloatOrNull()?.takeIf { it > 0f } ?: return emptyList()
        return listOf(
            MediaProviderRating(
                provider = "shikimori",
                scoreText = formatOneDecimal(score.toDouble()),
                normalizedTenScale = score,
                pageUrl = "$baseUrl/$kindPath/$id"
            )
        )
    }

    private suspend fun upsertUserRate(
        targetId: Int,
        targetType: String,
        progress: Int?,
        volumes: Int?,
        status: String?,
        score: Int?
    ) {
        val (_, userId) = requireUserId()
        val payload = buildJsonObject {
            putJsonObject("user_rate") {
                put("user_id", userId)
                put("target_id", targetId)
                put("target_type", targetType)
                if (status != null) put("status", status)
                if (score != null) put("score", score)
                if (progress != null) {
                    put(if (targetType == "Anime") "episodes" else "chapters", progress)
                }
                if (volumes != null && volumes >= 0 && targetType == "Manga") {
                    put("volumes", volumes)
                }
            }
        }.toString()
        authClient.executeJsonObject(
            url = "$baseUrl/api/v2/user_rates",
            json = json,
            method = HttpMethod.Post,
            headers = mapOf(
                "User-Agent" to TRACKER_USER_AGENT,
                "Accept" to "application/json"
            ),
            bodyText = payload,
            contentType = JSON_MEDIA_TYPE
        ).getOrThrow()
    }

    private suspend fun fetchWhoAmI(accessToken: String): Triple<String, String, String?>? {
        val obj = baseClient.executeJsonObject(
            url = "$baseUrl/api/users/whoami",
            json = json,
            headers = mapOf(
                "Authorization" to "Bearer $accessToken",
                "User-Agent" to TRACKER_USER_AGENT,
                "Accept" to "application/json"
            )
        ).getOrNull() ?: return null
        val id = obj.intOrNull("id")?.toString() ?: return null
        val nick = obj.strOrNull("nickname") ?: "Shikimori User"
        val avatar = obj.objOrNull("image")?.strOrNull("x160") ?: obj.strOrNull("avatar")
        return Triple(id, nick, avatar)
    }

    private suspend fun refreshAccessToken(current: TrackerTokenBundle): TrackerTokenBundle? {
        val refreshToken = current.refreshToken?.takeIf { it.isNotBlank() } ?: return null
        val creds = credentialsProvider.getCredentials()
        val clientId = current.clientId?.takeIf { it.isNotBlank() } ?: creds.clientId
        val clientSecret = current.clientSecret?.takeIf { it.isNotBlank() } ?: creds.clientSecret
        if (clientId.isBlank() || clientSecret.isBlank()) return null

        val obj = baseClient.executeFormJsonObject(
            url = "$baseUrl/oauth/token",
            json = json,
            formParams = listOf(
                "grant_type" to "refresh_token",
                "client_id" to clientId,
                "client_secret" to clientSecret,
                "refresh_token" to refreshToken
            ),
            headers = mapOf(
                "User-Agent" to TRACKER_USER_AGENT,
                "Accept" to "application/json"
            )
        ).getOrNull() ?: return null
        val newAccess = obj.strOrNull("access_token") ?: return null
        val expiresIn = obj.intOrNull("expires_in")?.toLong() ?: 86_400L
        return current.copy(
            accessToken = newAccess,
            refreshToken = obj.strOrNull("refresh_token") ?: refreshToken,
            expiresAtEpochSec = (Clock.System.now().toEpochMilliseconds() / 1000L) + expiresIn
        )
    }

    private suspend fun requireUserId(): Pair<TrackerTokenBundle, String> {
        val token = tokenStore.loadToken(provider) ?: throw IllegalStateException("Shikimori account is not connected.")
        val uid = token.userId?.takeIf { it.isNotBlank() } ?: fetchWhoAmI(token.accessToken)?.first
            ?: throw IllegalStateException("Unable to resolve Shikimori user ID.")
        return token to uid
    }

    private fun resolveCredentials(config: TrackerOAuthClientConfig): Pair<String, String> {
        val fallback = credentialsProvider.getCredentials()
        val id = config.clientId.ifBlank { fallback.clientId }
        val secret = config.clientSecret.ifBlank { fallback.clientSecret }
        if (id.isBlank() || secret.isBlank()) {
            throw IllegalStateException("Shikimori OAuth Client ID and Secret are not configured.")
        }
        return id to secret
    }

    private fun resolveShikimoriId(ids: MediaExternalIds): Int? =
        ids.shikimori?.trim()?.toIntOrNull() ?: ids.mal?.trim()?.toIntOrNull()

    private fun fromShikiStatus(raw: String?): TrackerLibraryStatus = when (raw?.lowercase()) {
        "completed" -> TrackerLibraryStatus.COMPLETED
        "on_hold" -> TrackerLibraryStatus.PAUSED
        "dropped" -> TrackerLibraryStatus.DROPPED
        "planned" -> TrackerLibraryStatus.PLANNED
        "rewatching" -> TrackerLibraryStatus.REPEATING
        else -> TrackerLibraryStatus.CURRENT
    }

    private companion object {
        const val DEFAULT_BASE_URL = "https://shikimori.one"
    }
}
