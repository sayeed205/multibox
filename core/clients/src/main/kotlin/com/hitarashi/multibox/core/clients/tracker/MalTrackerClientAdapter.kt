package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.MalClientIdProvider
import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.ReadingScrobbleEvent
import com.hitarashi.multibox.core.clients.RemoteReadEntry
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.RemoteWatchlistEntry
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerLibraryStatus
import com.hitarashi.multibox.core.clients.TrackerOAuthClientConfig
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.internal.RateLimitRetryInterceptor
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.doubleOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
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
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.floor

/**
 * Authenticated MyAnimeList v2 API client adapted from `aniyomi`:
 * Plain PKCE browser OAuth (`https://myanimelist.net/v1/oauth2`), Bearer auto-refresh via
 * [TrackerOAuthSupport], Anime & Manga/LN progress, volume, status, and score sync.
 */
@Singleton
class MalTrackerClientAdapter internal constructor(
    private val baseClient: OkHttpClient,
    private val tokenStore: TrackerTokenStore,
    private val clientIdProvider: MalClientIdProvider,
    private val json: Json,
    private val oauthBaseUrl: String,
    private val apiBaseUrl: String,
    private val jikanBaseUrl: String
) : MediaScrobbleClient {

    @Inject
    constructor(
        baseClient: OkHttpClient,
        tokenStore: TrackerTokenStore,
        clientIdProvider: MalClientIdProvider,
        json: Json
    ) : this(
        baseClient = baseClient,
        tokenStore = tokenStore,
        clientIdProvider = clientIdProvider,
        json = json,
        oauthBaseUrl = DEFAULT_OAUTH_URL,
        apiBaseUrl = DEFAULT_API_URL,
        jikanBaseUrl = DEFAULT_JIKAN_URL
    )

    override val provider: MediaTrackerProvider = MediaTrackerProvider.MAL

    private val _authState = MutableStateFlow<TrackerAuthState>(TrackerAuthState.Disconnected)
    override val authState: StateFlow<TrackerAuthState> = _authState.asStateFlow()

    @Volatile
    private var activeClientId: String = clientIdProvider.getClientId()

    private val authClient: OkHttpClient = TrackerOAuthSupport.buildRefreshingBearerClient(
        baseClient = baseClient,
        provider = provider,
        tokenStore = tokenStore,
        rateLimitInterceptor = RateLimitRetryInterceptor(),
        onRefreshToken = ::refreshAccessToken
    )

    suspend fun restoreSession(config: TrackerOAuthClientConfig? = null) {
        if (config != null && config.clientId.isNotBlank()) {
            activeClientId = config.clientId
        }
        val token = tokenStore.loadToken(provider)
        _authState.value = if (token != null) {
            TrackerAuthState.Connected(username = token.username ?: "MAL User", avatarUrl = token.avatarUrl)
        } else {
            TrackerAuthState.Disconnected
        }
    }

    override suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String {
        val clientId = effectiveClientId(config.clientId)
        activeClientId = clientId
        // MAL API v2 uses PKCE "plain" code_challenge == code_verifier
        val (verifier, challenge) = TrackerOAuthSupport.generatePlainPkcePair()
        tokenStore.savePkceVerifier(provider, verifier)
        return buildString {
            append("$oauthBaseUrl/authorize?response_type=code")
            append("&client_id=").append(URLEncoder.encode(clientId, "UTF-8"))
            append("&code_challenge=").append(URLEncoder.encode(challenge, "UTF-8"))
            append("&code_challenge_method=plain")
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
            val clientId = effectiveClientId(config.clientId)
            activeClientId = clientId
            val code = TrackerOAuthSupport.extractAuthCode(callbackUriOrCode)
                ?: throw IllegalArgumentException("Missing authorization code in callback URI.")
            val verifier = tokenStore.consumePkceVerifier(provider)
                ?: throw IllegalStateException("Missing PKCE verifier for MyAnimeList.")

            val formBody = FormBody.Builder()
                .add("client_id", clientId)
                .add("code", code)
                .add("code_verifier", verifier)
                .add("grant_type", "authorization_code")
                .apply {
                    if (config.redirectUri.isNotBlank()) add("redirect_uri", config.redirectUri)
                }
                .build()

            val tokenJson = baseClient.executeJsonObject(
                Request.Builder()
                    .url("$oauthBaseUrl/token")
                    .post(formBody)
                    .header("Accept", "application/json")
                    .build(),
                json
            ).getOrThrow()

            val accessToken = tokenJson.strOrNull("access_token")
                ?: error("Missing access_token in MyAnimeList token response")
            val refreshToken = tokenJson.strOrNull("refresh_token")
            val expiresIn = tokenJson.intOrNull("expires_in")?.toLong() ?: 2_678_400L
            val userInfo = fetchCurrentUser(accessToken).getOrNull()

            val bundle = TrackerTokenBundle(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn,
                username = userInfo?.first ?: "MAL User",
                avatarUrl = userInfo?.second,
                clientId = clientId
            )
            tokenStore.saveToken(provider, bundle)
            val state = TrackerAuthState.Connected(
                username = bundle.username ?: "MAL User",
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
            val token = requireToken()
            val malId = event.ids.mal?.trim()?.toIntOrNull()
                ?: throw IllegalArgumentException("Item lacks MyAnimeList ID.")
            val episodesWatched = if (event.type == VideoMediaType.MOVIE) 1 else event.episodeNumber.coerceAtLeast(1)
            patchAnimeListStatus(
                token = token.accessToken,
                malId = malId,
                episodesWatched = episodesWatched,
                status = "watching"
            )
        }
    }

    override suspend fun scrobbleReading(event: ReadingScrobbleEvent): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val token = requireToken()
            val malId = event.ids.mal?.trim()?.toIntOrNull()
                ?: throw IllegalArgumentException("Reading lacks MyAnimeList ID.")
            val chapters = floor(event.chapterNumber.toDouble()).toInt().coerceAtLeast(1)
            val status = if (event.totalChapters != null && chapters >= event.totalChapters) "completed" else "reading"
            patchMangaListStatus(
                token = token.accessToken,
                malId = malId,
                chaptersRead = chapters,
                volumesRead = event.volumeNumber,
                status = status,
                score = null
            )
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val results = mutableListOf<RemoteWatchedEntry>()
            var nextUrl: String? = "$apiBaseUrl/users/@me/animelist?fields=list_status,media_type&limit=250"
            while (!nextUrl.isNullOrBlank()) {
                val page = authClient.executeJsonObject(
                    Request.Builder()
                        .url(nextUrl)
                        .header("Authorization", "Bearer ${token.accessToken}")
                        .header("Accept", "application/json")
                        .get()
                        .build(),
                    json
                ).getOrThrow()
                for (elem in page.arrOrNull("data").orEmpty()) {
                    val item = elem as? JsonObject ?: continue
                    val node = item.objOrNull("node") ?: continue
                    val listStatus = item.objOrNull("list_status") ?: continue
                    val malId = node.intOrNull("id")?.toString() ?: continue
                    val epsWatched = listStatus.intOrNull("num_episodes_watched") ?: 0
                    if (epsWatched <= 0) continue
                    val updatedAt = TrackerOAuthSupport.parseIsoEpochSec(listStatus.strOrNull("updated_at"))
                    val type = if (node.strOrNull("media_type").equals("movie", true)) {
                        VideoMediaType.MOVIE
                    } else {
                        VideoMediaType.ANIME
                    }
                    val ids = MediaExternalIds(mal = malId)
                    if (type == VideoMediaType.MOVIE) {
                        results += RemoteWatchedEntry(ids = ids, type = type, watchedAtEpochSec = updatedAt)
                    } else {
                        for (ep in 1..epsWatched) {
                            results += RemoteWatchedEntry(
                                ids = ids,
                                type = type,
                                seasonNumber = 1,
                                episodeNumber = ep,
                                watchedAtEpochSec = updatedAt
                            )
                        }
                    }
                }
                nextUrl = page.objOrNull("paging")?.strOrNull("next")
            }
            results
        }
    }

    override suspend fun pullReadingHistory(): Result<List<RemoteReadEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val results = mutableListOf<RemoteReadEntry>()
            var nextUrl: String? = "$apiBaseUrl/users/@me/mangalist?fields=list_status,media_type&limit=250"
            while (!nextUrl.isNullOrBlank()) {
                val page = authClient.executeJsonObject(
                    Request.Builder()
                        .url(nextUrl)
                        .header("Authorization", "Bearer ${token.accessToken}")
                        .header("Accept", "application/json")
                        .get()
                        .build(),
                    json
                ).getOrThrow()
                for (elem in page.arrOrNull("data").orEmpty()) {
                    val item = elem as? JsonObject ?: continue
                    val node = item.objOrNull("node") ?: continue
                    val listStatus = item.objOrNull("list_status") ?: continue
                    val malId = node.intOrNull("id")?.toString() ?: continue
                    val chaptersRead = listStatus.intOrNull("num_chapters_read") ?: 0
                    val volumesRead = listStatus.intOrNull("num_volumes_read")
                    val score = listStatus.intOrNull("score")?.takeIf { it > 0 }
                    val updatedAt = TrackerOAuthSupport.parseIsoEpochSec(listStatus.strOrNull("updated_at"))
                    val type = ReadingMediaType.fromWire(node.strOrNull("media_type")) ?: ReadingMediaType.MANGA
                    results += RemoteReadEntry(
                        ids = MediaExternalIds(mal = malId),
                        type = type,
                        chaptersRead = chaptersRead.toFloat(),
                        volumesRead = volumesRead,
                        status = fromMalStatus(listStatus.strOrNull("status")),
                        scoreOutOfTen = score,
                        updatedAtEpochSec = updatedAt
                    )
                }
                nextUrl = page.objOrNull("paging")?.strOrNull("next")
            }
            results
        }
    }

    override suspend fun pushReadingHistory(entries: List<RemoteReadEntry>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            var pushed = 0
            for (entry in entries) {
                val malId = entry.ids.mal?.trim()?.toIntOrNull() ?: continue
                patchMangaListStatus(
                    token = token.accessToken,
                    malId = malId,
                    chaptersRead = entry.chaptersRead.toInt().coerceAtLeast(0),
                    volumesRead = entry.volumesRead,
                    status = toMalMangaStatus(entry.status),
                    score = entry.scoreOutOfTen
                )
                pushed++
            }
            pushed
        }
    }

    override suspend fun pullWatchlist(): Result<List<RemoteWatchlistEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val root = authClient.executeJsonObject(
                Request.Builder()
                    .url("$apiBaseUrl/users/@me/animelist?status=plan_to_watch&fields=list_status,media_type&limit=250")
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("Accept", "application/json")
                    .get()
                    .build(),
                json
            ).getOrThrow()
            root.arrOrNull("data").orEmpty().mapNotNull { elem ->
                val item = elem as? JsonObject ?: return@mapNotNull null
                val node = item.objOrNull("node") ?: return@mapNotNull null
                val malId = node.intOrNull("id")?.toString() ?: return@mapNotNull null
                val type = if (node.strOrNull("media_type").equals("movie", true)) {
                    VideoMediaType.MOVIE
                } else {
                    VideoMediaType.ANIME
                }
                val updatedAt = TrackerOAuthSupport.parseIsoEpochSec(
                    item.objOrNull("list_status")?.strOrNull("updated_at")
                )
                RemoteWatchlistEntry(ids = MediaExternalIds(mal = malId), type = type, addedAtEpochSec = updatedAt)
            }
        }
    }

    override suspend fun syncWatchlistItem(
        type: VideoMediaType,
        ids: MediaExternalIds,
        inWatchlist: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val malId = ids.mal?.trim()?.toIntOrNull() ?: return@runCatching
            patchAnimeListStatus(
                token = token.accessToken,
                malId = malId,
                episodesWatched = null,
                status = if (inWatchlist) "plan_to_watch" else "dropped"
            )
        }
    }

    override suspend fun syncReadingPlan(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        planned: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val malId = ids.mal?.trim()?.toIntOrNull() ?: return@runCatching
            patchMangaListStatus(
                token = token.accessToken,
                malId = malId,
                chaptersRead = null,
                volumesRead = null,
                status = if (planned) "plan_to_read" else "dropped",
                score = null
            )
        }
    }

    override suspend fun pushRating(
        type: VideoMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val malId = ids.mal?.trim()?.toIntOrNull() ?: return@runCatching
            val body = FormBody.Builder()
                .add("score", (ratingOutOfTen ?: 0).coerceIn(0, 10).toString())
                .build()
            authClient.executeJsonObject(
                Request.Builder()
                    .url("$apiBaseUrl/anime/$malId/my_list_status")
                    .patch(body)
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .build(),
                json
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun pushReadingRating(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val malId = ids.mal?.trim()?.toIntOrNull() ?: return@runCatching
            patchMangaListStatus(
                token = token.accessToken,
                malId = malId,
                chaptersRead = null,
                volumesRead = null,
                status = null,
                score = (ratingOutOfTen ?: 0).coerceIn(0, 10)
            )
        }
    }

    override suspend fun fetchPublicRatings(
        type: VideoMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> {
        val malId = ids.mal?.trim()?.toIntOrNull() ?: return emptyList()
        return fetchJikanRating("anime", malId)
    }

    override suspend fun fetchPublicReadingRatings(
        type: ReadingMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> {
        val malId = ids.mal?.trim()?.toIntOrNull() ?: return emptyList()
        return fetchJikanRating("manga", malId)
    }

    private fun fetchJikanRating(kind: String, malId: Int): List<MediaProviderRating> {
        val root = baseClient.executeJsonObject(
            Request.Builder()
                .url("$jikanBaseUrl/$kind/$malId")
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyList()
        val score = root.objOrNull("data")?.doubleOrNull("score")?.toFloat() ?: return emptyList()
        return listOf(
            MediaProviderRating(
                provider = "mal",
                scoreText = String.format(Locale.US, "%.1f", score),
                normalizedTenScale = score,
                pageUrl = "https://myanimelist.net/$kind/$malId"
            )
        )
    }

    private fun patchAnimeListStatus(
        token: String,
        malId: Int,
        episodesWatched: Int?,
        status: String
    ) {
        val form = FormBody.Builder().apply {
            add("status", status)
            if (episodesWatched != null) add("num_watched_episodes", episodesWatched.toString())
        }.build()
        authClient.executeJsonObject(
            Request.Builder()
                .url("$apiBaseUrl/anime/$malId/my_list_status")
                .patch(form)
                .header("Authorization", "Bearer $token")
                .build(),
            json
        ).getOrThrow()
    }

    private fun patchMangaListStatus(
        token: String,
        malId: Int,
        chaptersRead: Int?,
        volumesRead: Int?,
        status: String?,
        score: Int?
    ) {
        val form = FormBody.Builder().apply {
            if (!status.isNullOrBlank()) add("status", status)
            if (chaptersRead != null) add("num_chapters_read", chaptersRead.toString())
            if (volumesRead != null && volumesRead >= 0) add("num_volumes_read", volumesRead.toString())
            if (score != null) add("score", score.coerceIn(0, 10).toString())
        }.build()
        authClient.executeJsonObject(
            Request.Builder()
                .url("$apiBaseUrl/manga/$malId/my_list_status")
                .patch(form)
                .header("Authorization", "Bearer $token")
                .build(),
            json
        ).getOrThrow()
    }

    private fun fetchCurrentUser(accessToken: String): Result<Pair<String, String?>> =
        baseClient.executeJsonObject(
            Request.Builder()
                .url("$apiBaseUrl/users/@me")
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).map { user ->
            val name = user.strOrNull("name") ?: "MAL User"
            val pic = user.strOrNull("picture")
            name to pic
        }

    private fun refreshAccessToken(current: TrackerTokenBundle): TrackerTokenBundle? {
        val refreshToken = current.refreshToken?.takeIf { it.isNotBlank() } ?: return null
        val clientId = current.clientId?.takeIf { it.isNotBlank() } ?: activeClientId.takeIf { it.isNotBlank() } ?: return null
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("refresh_token", refreshToken)
            .add("grant_type", "refresh_token")
            .build()
        val obj = baseClient.executeJsonObject(
            Request.Builder()
                .url("$oauthBaseUrl/token")
                .post(body)
                .header("Accept", "application/json")
                .build(),
            json
        ).getOrNull() ?: return null
        val newAccess = obj.strOrNull("access_token") ?: return null
        val expiresIn = obj.intOrNull("expires_in")?.toLong() ?: 2_678_400L
        return current.copy(
            accessToken = newAccess,
            refreshToken = obj.strOrNull("refresh_token") ?: refreshToken,
            expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn
        )
    }

    private suspend fun requireToken(): TrackerTokenBundle =
        tokenStore.loadToken(provider) ?: throw IllegalStateException("MyAnimeList account is not connected.")

    private fun effectiveClientId(configId: String): String =
        configId.trim().takeIf { it.isNotEmpty() }
            ?: activeClientId.trim().takeIf { it.isNotEmpty() }
            ?: clientIdProvider.getClientId().trim().takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("MyAnimeList Client ID is not configured.")

    private fun toMalMangaStatus(status: TrackerLibraryStatus): String = when (status) {
        TrackerLibraryStatus.CURRENT, TrackerLibraryStatus.REPEATING -> "reading"
        TrackerLibraryStatus.COMPLETED -> "completed"
        TrackerLibraryStatus.PAUSED -> "on_hold"
        TrackerLibraryStatus.DROPPED -> "dropped"
        TrackerLibraryStatus.PLANNED -> "plan_to_read"
    }

    private fun fromMalStatus(raw: String?): TrackerLibraryStatus = when (raw?.lowercase(Locale.ROOT)) {
        "completed" -> TrackerLibraryStatus.COMPLETED
        "on_hold" -> TrackerLibraryStatus.PAUSED
        "dropped" -> TrackerLibraryStatus.DROPPED
        "plan_to_read", "plan_to_watch" -> TrackerLibraryStatus.PLANNED
        else -> TrackerLibraryStatus.CURRENT
    }

    private companion object {
        const val DEFAULT_OAUTH_URL = "https://myanimelist.net/v1/oauth2"
        const val DEFAULT_API_URL = "https://api.myanimelist.net/v2"
        const val DEFAULT_JIKAN_URL = "https://api.jikan.moe/v4"
    }
}
