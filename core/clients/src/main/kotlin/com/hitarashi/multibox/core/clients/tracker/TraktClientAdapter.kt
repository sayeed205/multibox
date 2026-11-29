package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.MultiboxClientDefaults
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.RemoteWatchlistEntry
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerOAuthClientConfig
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.RateLimitRetryInterceptor
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Authenticated Trakt v2 client adapted cleanly from `trakt/showly`:
 * OAuth 2 PKCE authorization, OkHttp auto-refresh `Authenticator`, 429 `Retry-After` backoff,
 * `/scrobble/start` & `/scrobble/stop`, and `/sync/watched` history pull.
 */
@Singleton
class TraktClientAdapter @Inject constructor(
    private val baseClient: OkHttpClient,
    private val tokenStore: TrackerTokenStore,
    private val clientIdProvider: TraktClientIdProvider,
    private val json: Json
) : MediaScrobbleClient {

    internal constructor(
        baseClient: OkHttpClient,
        tokenStore: TrackerTokenStore,
        json: Json
    ) : this(
        baseClient = baseClient,
        tokenStore = tokenStore,
        clientIdProvider = TraktClientIdProvider { "" },
        json = json
    )

    override val provider: MediaTrackerProvider = MediaTrackerProvider.TRAKT

    private val _authState = MutableStateFlow<TrackerAuthState>(TrackerAuthState.Disconnected)
    override val authState: StateFlow<TrackerAuthState> = _authState.asStateFlow()

    @Volatile
    private var activeClientConfig: TrackerOAuthClientConfig? = null

    private val authClient: OkHttpClient = baseClient.newBuilder()
        .addInterceptor(RateLimitRetryInterceptor())
        .authenticator(TraktRefreshAuthenticator())
        .build()

    suspend fun restoreSession(config: TrackerOAuthClientConfig? = null) {
        if (config != null) activeClientConfig = config
        val token = tokenStore.loadToken(provider)
        _authState.value = if (token != null) {
            TrackerAuthState.Connected(username = token.username ?: "Trakt User", avatarUrl = token.avatarUrl)
        } else {
            TrackerAuthState.Disconnected
        }
    }

    override suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String {
        activeClientConfig = config
        val verifierBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes)
        tokenStore.savePkceVerifier(provider, verifier)
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        )
        return buildString {
            append("https://trakt.tv/oauth/authorize?response_type=code")
            append("&client_id=").append(URLEncoder.encode(config.clientId, "UTF-8"))
            append("&redirect_uri=").append(URLEncoder.encode(config.redirectUri, "UTF-8"))
            append("&code_challenge=").append(challenge)
            append("&code_challenge_method=S256")
        }
    }

    override suspend fun completeAuthorization(
        callbackUriOrCode: String,
        config: TrackerOAuthClientConfig
    ): Result<TrackerAuthState> = withContext(Dispatchers.IO) {
        runCatching {
            activeClientConfig = config
            val code = extractAuthCode(callbackUriOrCode)
                ?: throw IllegalArgumentException("Missing Trakt authorization code.")
            val verifier = tokenStore.consumePkceVerifier(provider)

            val payload = buildJsonObject {
                put("code", code)
                put("client_id", config.clientId)
                if (config.clientSecret.isNotBlank()) put("client_secret", config.clientSecret)
                put("redirect_uri", config.redirectUri)
                put("grant_type", "authorization_code")
                if (!verifier.isNullOrBlank()) put("code_verifier", verifier)
            }.toString()

            val tokenObj = authClient.executeJsonObject(
                Request.Builder()
                    .url("$API_BASE/oauth/token")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .applyTraktHeaders(config.clientId)
                    .build(),
                json
            ).getOrThrow()

            val bundle = parseTokenBundle(tokenObj)
            tokenStore.saveToken(provider, bundle)

            val profile = fetchUserProfile(bundle.accessToken, config.clientId).getOrNull()
            val finalBundle = bundle.copy(
                username = profile?.first ?: "Trakt User",
                avatarUrl = profile?.second
            )
            tokenStore.saveToken(provider, finalBundle)
            val state = TrackerAuthState.Connected(
                username = finalBundle.username ?: "Trakt User",
                avatarUrl = finalBundle.avatarUrl
            )
            _authState.value = state
            state
        }
    }

    override suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
            val cfg = activeClientConfig
            if (token != null && cfg != null) {
                val payload = buildJsonObject {
                    put("token", token.accessToken)
                    put("client_id", cfg.clientId)
                    if (cfg.clientSecret.isNotBlank()) put("client_secret", cfg.clientSecret)
                }.toString()
                authClient.executeText(
                    Request.Builder()
                        .url("$API_BASE/oauth/revoke")
                        .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                        .applyTraktHeaders(cfg.clientId)
                        .build()
                )
            }
            tokenStore.clearToken(provider)
            _authState.value = TrackerAuthState.Disconnected
        }
    }

    private fun resolvedClientId(config: TrackerOAuthClientConfig? = activeClientConfig): String =
        config?.clientId?.trim()?.takeIf { it.isNotEmpty() } ?: clientIdProvider.getClientId()

    override suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("Trakt account is not connected.")
            val clientId = resolvedClientId()
            val payload = buildScrobblePayload(event)
                ?: throw IllegalArgumentException("Track lacks TMDB/IMDb/TVDB identifiers for Trakt.")
            val endpoint = when {
                event.isCompleted -> "scrobble/stop"
                event.isPaused -> "scrobble/pause"
                else -> "scrobble/start"
            }
            authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/$endpoint")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .applyTraktHeaders(clientId, token.accessToken)
                    .build()
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun pushWatchedHistory(entries: List<RemoteWatchedEntry>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (entries.isEmpty()) return@runCatching 0
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("Trakt account is not connected.")
            val clientId = resolvedClientId()
            val movies = mutableListOf<JsonObject>()
            val showGrouped = LinkedHashMap<MediaExternalIds, MutableMap<Int, MutableList<Pair<Int, Long>>>>()
            for (entry in entries) {
                if (!entry.ids.hasAnyId) continue
                val ts = Instant.ofEpochSecond(entry.watchedAtEpochSec.coerceAtLeast(1L)).toString()
                if (entry.type == VideoMediaType.MOVIE) {
                    val idsObj = TrackerOAuthSupport.buildMediaIdsObject(entry.ids, includeAnimeIds = false)
                    if (idsObj.isNotEmpty()) {
                        movies += buildJsonObject {
                            put("ids", idsObj)
                            put("watched_at", ts)
                        }
                    }
                } else {
                    val season = entry.seasonNumber ?: continue
                    val ep = entry.episodeNumber ?: continue
                    showGrouped.getOrPut(entry.ids) { linkedMapOf() }
                        .getOrPut(season) { mutableListOf() }
                        .add(ep to entry.watchedAtEpochSec)
                }
            }
            val shows = showGrouped.mapNotNull { (ids, seasons) ->
                val idsObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = false)
                if (idsObj.isEmpty()) return@mapNotNull null
                buildJsonObject {
                    put("ids", idsObj)
                    put("seasons", buildJsonArray {
                        for ((seasonNum, eps) in seasons) {
                            add(buildJsonObject {
                                put("number", seasonNum)
                                put("episodes", buildJsonArray {
                                    for ((epNum, epTs) in eps) {
                                        add(buildJsonObject {
                                            put("number", epNum)
                                            put("watched_at", Instant.ofEpochSecond(epTs.coerceAtLeast(1L)).toString())
                                        })
                                    }
                                })
                            })
                        }
                    })
                }
            }
            if (movies.isEmpty() && shows.isEmpty()) return@runCatching 0
            val body = buildJsonObject {
                if (movies.isNotEmpty()) put("movies", buildJsonArray { movies.forEach(::add) })
                if (shows.isNotEmpty()) put("shows", buildJsonArray { shows.forEach(::add) })
            }.toString()
            authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/sync/history")
                    .post(body.toRequestBody(JSON_MEDIA_TYPE))
                    .applyTraktHeaders(clientId, token.accessToken)
                    .build()
            ).getOrThrow()
            entries.size
        }
    }

    override suspend fun pullWatchlist(): Result<List<RemoteWatchlistEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("Trakt account is not connected.")
            val clientId = resolvedClientId()
            val text = authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/sync/watchlist/movies,shows")
                    .applyTraktHeaders(clientId, token.accessToken)
                    .get()
                    .build()
            ).getOrThrow()
            val arr = runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull().orEmpty()
            arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val kind = obj.strOrNull("type")
                val node = (obj["movie"] ?: obj["show"]) as? JsonObject ?: return@mapNotNull null
                val ids = parseTraktIds(node["ids"] as? JsonObject ?: return@mapNotNull null)
                if (!ids.hasAnyId) return@mapNotNull null
                RemoteWatchlistEntry(
                    ids = ids,
                    type = if (kind == "movie") VideoMediaType.MOVIE else VideoMediaType.SHOW,
                    addedAtEpochSec = parseIsoEpochSec(obj.strOrNull("listed_at"))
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
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("Trakt account is not connected.")
            val clientId = resolvedClientId()
            val idsObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = false)
            if (idsObj.isEmpty()) return@runCatching
            val bucket = if (type == VideoMediaType.MOVIE) "movies" else "shows"
            val body = buildJsonObject {
                put(bucket, buildJsonArray { add(buildJsonObject { put("ids", idsObj) }) })
            }.toString()
            val endpoint = if (inWatchlist) "sync/watchlist" else "sync/watchlist/remove"
            authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/$endpoint")
                    .post(body.toRequestBody(JSON_MEDIA_TYPE))
                    .applyTraktHeaders(clientId, token.accessToken)
                    .build()
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun pushRating(
        type: VideoMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("Trakt account is not connected.")
            val clientId = resolvedClientId()
            val idsObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = false)
            if (idsObj.isEmpty()) return@runCatching
            val bucket = if (type == VideoMediaType.MOVIE) "movies" else "shows"
            val body = buildJsonObject {
                put(bucket, buildJsonArray {
                    add(buildJsonObject {
                        put("ids", idsObj)
                        if (ratingOutOfTen != null) put("rating", ratingOutOfTen.coerceIn(1, 10))
                    })
                })
            }.toString()
            val endpoint = if (ratingOutOfTen != null) "sync/ratings" else "sync/ratings/remove"
            authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/$endpoint")
                    .post(body.toRequestBody(JSON_MEDIA_TYPE))
                    .applyTraktHeaders(clientId, token.accessToken)
                    .build()
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("Trakt account is not connected.")
            val clientId = resolvedClientId()
            val moviesText = authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/sync/watched/movies")
                    .applyTraktHeaders(clientId, token.accessToken)
                    .get()
                    .build()
            ).getOrThrow()
            val showsText = authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/sync/watched/shows")
                    .applyTraktHeaders(clientId, token.accessToken)
                    .get()
                    .build()
            ).getOrThrow()

            parseWatchedHistory(moviesText, showsText)
        }
    }

    internal fun buildScrobblePayload(event: MediaScrobbleEvent): JsonObject? {
        val idsObj = buildJsonObject {
            event.ids.tmdb?.toIntOrNull()?.let { put("tmdb", it) }
            event.ids.imdb?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
            event.ids.tvdb?.toIntOrNull()?.let { put("tvdb", it) }
        }
        if (idsObj.isEmpty()) return null

        val progressValue = event.progressPercent.coerceIn(0f, 100f)
        return if (event.type == VideoMediaType.MOVIE) {
            buildJsonObject {
                put("movie", buildJsonObject { put("ids", idsObj) })
                put("progress", progressValue)
            }
        } else {
            buildJsonObject {
                put("show", buildJsonObject { put("ids", idsObj) })
                put("episode", buildJsonObject {
                    put("season", event.seasonNumber)
                    put("number", event.episodeNumber)
                })
                put("progress", progressValue)
            }
        }
    }

    internal fun parseWatchedHistory(moviesJson: String, showsJson: String): List<RemoteWatchedEntry> {
        val out = mutableListOf<RemoteWatchedEntry>()
        val movieArr = runCatching { json.parseToJsonElement(moviesJson) as? JsonArray }.getOrNull().orEmpty()
        for (elem in movieArr) {
            val obj = elem as? JsonObject ?: continue
            val idsObj = (obj["movie"] as? JsonObject)?.get("ids") as? JsonObject ?: continue
            val ids = parseTraktIds(idsObj)
            if (!ids.hasAnyId) continue
            val watchedAt = parseIsoEpochSec(obj.strOrNull("last_watched_at"))
            out += RemoteWatchedEntry(ids = ids, type = VideoMediaType.MOVIE, watchedAtEpochSec = watchedAt)
        }

        val showArr = runCatching { json.parseToJsonElement(showsJson) as? JsonArray }.getOrNull().orEmpty()
        for (elem in showArr) {
            val obj = elem as? JsonObject ?: continue
            val idsObj = (obj["show"] as? JsonObject)?.get("ids") as? JsonObject ?: continue
            val ids = parseTraktIds(idsObj)
            if (!ids.hasAnyId) continue
            val seasons = obj["seasons"] as? JsonArray ?: continue
            for (sElem in seasons) {
                val sObj = sElem as? JsonObject ?: continue
                val seasonNum = (sObj["number"] as? JsonPrimitive)?.intOrNull ?: continue
                val episodes = sObj["episodes"] as? JsonArray ?: continue
                for (eElem in episodes) {
                    val eObj = eElem as? JsonObject ?: continue
                    val epNum = (eObj["number"] as? JsonPrimitive)?.intOrNull ?: continue
                    val watchedAt = parseIsoEpochSec(eObj.strOrNull("last_watched_at"))
                    out += RemoteWatchedEntry(
                        ids = ids,
                        type = VideoMediaType.SHOW,
                        seasonNumber = seasonNum,
                        episodeNumber = epNum,
                        watchedAtEpochSec = watchedAt
                    )
                }
            }
        }
        return out
    }

    private fun parseTraktIds(idsObj: JsonObject): MediaExternalIds = MediaExternalIds(
        tmdb = (idsObj["tmdb"] as? JsonPrimitive)?.intOrNull?.toString(),
        imdb = idsObj.strOrNull("imdb"),
        tvdb = (idsObj["tvdb"] as? JsonPrimitive)?.intOrNull?.toString()
    )

    private fun parseIsoEpochSec(iso: String?): Long =
        runCatching { if (iso != null) Instant.parse(iso).epochSecond else 0L }.getOrDefault(0L)

    private fun fetchUserProfile(accessToken: String, clientId: String): Result<Pair<String, String?>> {
        return authClient.executeJsonObject(
            Request.Builder()
                .url("$API_BASE/users/settings")
                .applyTraktHeaders(clientId, accessToken)
                .get()
                .build(),
            json
        ).map { root ->
            val user = root["user"] as? JsonObject
            val name = user?.strOrNull("name") ?: user?.strOrNull("username") ?: "Trakt User"
            val avatar = ((user?.get("images") as? JsonObject)?.get("avatar") as? JsonObject)?.strOrNull("full")
            name to avatar
        }
    }

    private fun parseTokenBundle(obj: JsonObject): TrackerTokenBundle {
        val access = obj.strOrNull("access_token") ?: error("Missing access_token in Trakt OAuth reply")
        val refresh = obj.strOrNull("refresh_token")
        val createdAt = (obj["created_at"] as? JsonPrimitive)?.longOrNull ?: (System.currentTimeMillis() / 1000L)
        val expiresIn = (obj["expires_in"] as? JsonPrimitive)?.longOrNull
        return TrackerTokenBundle(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochSec = expiresIn?.let { createdAt + it }
        )
    }

    private fun extractAuthCode(input: String): String? {
        val trimmed = input.trim()
        if (!trimmed.contains("://")) return trimmed.takeIf { it.isNotEmpty() }
        return runCatching { trimmed.toHttpUrl().queryParameter("code") }.getOrNull()
            ?: Regex("[?&]code=([^&]+)").find(trimmed)?.groupValues?.getOrNull(1)
    }

    private fun Request.Builder.applyTraktHeaders(clientId: String, bearerToken: String? = null) = apply {
        header("Content-Type", "application/json")
        header("trakt-api-version", "2")
        if (clientId.isNotBlank()) header("trakt-api-key", clientId)
        if (!bearerToken.isNullOrBlank()) header("Authorization", "Bearer $bearerToken")
    }

    private inner class TraktRefreshAuthenticator : Authenticator {
        @Synchronized
        override fun authenticate(route: Route?, response: Response): Request? {
            if (responseCount(response) >= 2) return null
            val current = runBlocking { tokenStore.loadToken(provider) } ?: return null
            val refresh = current.refreshToken ?: return null
            val headerAuth = response.request.header("Authorization")
            if (headerAuth != null && !headerAuth.endsWith(current.accessToken)) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${current.accessToken}")
                    .build()
            }
            val cfg = activeClientConfig
            val clientId = resolvedClientId(cfg)
            val payload = buildJsonObject {
                put("refresh_token", refresh)
                put("client_id", clientId)
                cfg?.clientSecret?.takeIf { it.isNotBlank() }?.let { put("client_secret", it) }
                put("redirect_uri", cfg?.redirectUri ?: MultiboxClientDefaults.TRAKT_REDIRECT_URI)
                put("grant_type", "refresh_token")
            }.toString()

            val refreshed = baseClient.executeJsonObject(
                Request.Builder()
                    .url("$API_BASE/oauth/token")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .applyTraktHeaders(clientId)
                    .build(),
                json
            ).getOrNull()?.let { parseTokenBundle(it) } ?: run {
                runBlocking {
                    tokenStore.clearToken(provider)
                    _authState.value = TrackerAuthState.Disconnected
                }
                return null
            }

            val merged = refreshed.copy(username = current.username, avatarUrl = current.avatarUrl)
            runBlocking { tokenStore.saveToken(provider, merged) }
            return response.request.newBuilder()
                .header("Authorization", "Bearer ${merged.accessToken}")
                .build()
        }

        private fun responseCount(response: Response): Int {
            var count = 1
            var prior = response.priorResponse
            while (prior != null) {
                count++
                prior = prior.priorResponse
            }
            return count
        }
    }

    private companion object {
        const val API_BASE = "https://api.trakt.tv"
    }
}
