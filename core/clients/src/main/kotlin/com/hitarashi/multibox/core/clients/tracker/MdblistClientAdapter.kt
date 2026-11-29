package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.MdblistClientIdProvider
import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.RemoteWatchlistEntry
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerDeviceCodeSession
import com.hitarashi.multibox.core.clients.TrackerDevicePollResult
import com.hitarashi.multibox.core.clients.TrackerOAuthClientConfig
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.internal.HttpStatusException
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.RateLimitRetryInterceptor
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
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
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Authenticator
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import java.net.URLEncoder
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Authenticated MDBList OAuth 2.0 client using Device Code authorization (`POST /oauth/device-authorization/`),
 * automatic Bearer token refresh (`POST /oauth/token/`), playback scrobbling, watched-history
 * two-way sync, watchlist & rating sync, and multi-source public rating enrichment.
 */
@Singleton
class MdblistClientAdapter @Inject constructor(
    private val baseClient: OkHttpClient,
    private val tokenStore: TrackerTokenStore,
    private val clientIdProvider: MdblistClientIdProvider,
    private val json: Json
) : MediaScrobbleClient {

    internal constructor(
        baseClient: OkHttpClient,
        tokenStore: TrackerTokenStore,
        json: Json
    ) : this(
        baseClient = baseClient,
        tokenStore = tokenStore,
        clientIdProvider = MdblistClientIdProvider { "" },
        json = json
    )

    override val provider: MediaTrackerProvider = MediaTrackerProvider.MDBLIST

    private val _authState = MutableStateFlow<TrackerAuthState>(TrackerAuthState.Disconnected)
    override val authState: StateFlow<TrackerAuthState> = _authState.asStateFlow()

    @Volatile
    private var activeClientConfig: TrackerOAuthClientConfig? = null

    private val authClient: OkHttpClient = baseClient.newBuilder()
        .addInterceptor(RateLimitRetryInterceptor())
        .authenticator(MdblistRefreshAuthenticator())
        .build()

    suspend fun restoreSession(config: TrackerOAuthClientConfig? = null) {
        if (config != null) activeClientConfig = config
        val token = tokenStore.loadToken(provider)
        _authState.value = if (token != null) {
            TrackerAuthState.Connected(username = token.username ?: "MDBList User", avatarUrl = token.avatarUrl)
        } else {
            TrackerAuthState.Disconnected
        }
    }

    private fun resolvedClientId(config: TrackerOAuthClientConfig? = activeClientConfig): String =
        config?.clientId?.trim()?.takeIf { it.isNotEmpty() } ?: clientIdProvider.getClientId().trim()

    override suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String {
        activeClientConfig = config
        val (verifier, challenge) = TrackerOAuthSupport.generatePkcePair()
        tokenStore.savePkceVerifier(provider, verifier)
        return buildString {
            append("$WEB_BASE/oauth/authorize/?response_type=code")
            append("&client_id=").append(URLEncoder.encode(resolvedClientId(config), "UTF-8"))
            append("&redirect_uri=").append(URLEncoder.encode(config.redirectUri, "UTF-8"))
            append("&scope=").append(URLEncoder.encode(OAUTH_SCOPE, "UTF-8"))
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
            val code = TrackerOAuthSupport.extractAuthCode(callbackUriOrCode)
                ?: throw IllegalArgumentException("Missing MDBList authorization code.")
            val verifier = tokenStore.consumePkceVerifier(provider)
            val clientId = resolvedClientId(config)
            val form = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("client_id", clientId)
                .apply {
                    if (config.clientSecret.isNotBlank()) add("client_secret", config.clientSecret)
                    add("redirect_uri", config.redirectUri)
                    add("code", code)
                    if (!verifier.isNullOrBlank()) add("code_verifier", verifier)
                }
                .build()

            val tokenObj = authClient.executeJsonObject(
                Request.Builder()
                    .url("$API_BASE/oauth/token/")
                    .post(form)
                    .header("Accept", "application/json")
                    .build(),
                json
            ).getOrThrow()

            saveConnectedBundle(tokenObj)
        }
    }

    override suspend fun startDeviceAuthorization(
        config: TrackerOAuthClientConfig
    ): Result<TrackerDeviceCodeSession> = withContext(Dispatchers.IO) {
        runCatching {
            activeClientConfig = config
            val clientId = resolvedClientId(config)
            require(clientId.isNotBlank()) { "MDBLIST_CLIENT_ID is not configured." }
            val form = FormBody.Builder()
                .add("client_id", clientId)
                .add("scope", OAUTH_SCOPE)
                .build()
            val obj = authClient.executeJsonObject(
                Request.Builder()
                    .url("$API_BASE/oauth/device-authorization/")
                    .post(form)
                    .header("Accept", "application/json")
                    .build(),
                json
            ).getOrThrow()

            TrackerDeviceCodeSession(
                deviceCode = obj.strOrNull("device_code") ?: error("Missing device_code from MDBList."),
                userCode = obj.strOrNull("user_code") ?: error("Missing user_code from MDBList."),
                verificationUri = obj.strOrNull("verification_uri") ?: "$WEB_BASE/oauth/device/",
                verificationUriComplete = obj.strOrNull("verification_uri_complete"),
                intervalSeconds = (obj["interval"] as? JsonPrimitive)?.intOrNull ?: 5,
                expiresInSeconds = (obj["expires_in"] as? JsonPrimitive)?.intOrNull ?: 1800
            )
        }
    }

    override suspend fun pollDeviceAuthorization(
        session: TrackerDeviceCodeSession,
        config: TrackerOAuthClientConfig
    ): TrackerDevicePollResult = withContext(Dispatchers.IO) {
        activeClientConfig = config
        val clientId = resolvedClientId(config)
        val form = FormBody.Builder()
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .add("device_code", session.deviceCode)
            .add("client_id", clientId)
            .build()

        val result = authClient.executeJsonObject(
            Request.Builder()
                .url("$API_BASE/oauth/token/")
                .post(form)
                .header("Accept", "application/json")
                .build(),
            json
        )
        result.fold(
            onSuccess = { tokenObj ->
                runCatching { saveConnectedBundle(tokenObj) }
                    .fold(
                        onSuccess = { TrackerDevicePollResult.Connected(it) },
                        onFailure = { TrackerDevicePollResult.Failed(it.message ?: "MDBList token error") }
                    )
            },
            onFailure = { err ->
                val errorCode = (err as? HttpStatusException)?.let { httpErr ->
                    runCatching {
                        (json.parseToJsonElement(httpErr.responseBody) as? JsonObject)?.strOrNull("error")
                    }.getOrNull()
                }
                when (errorCode) {
                    "authorization_pending" -> TrackerDevicePollResult.Pending
                    "slow_down" -> TrackerDevicePollResult.SlowDown
                    "expired_token" -> TrackerDevicePollResult.Expired
                    "access_denied" -> TrackerDevicePollResult.Failed("Authorization denied by user.")
                    else -> TrackerDevicePollResult.Failed(err.message ?: "MDBList polling failed")
                }
            }
        )
    }

    private suspend fun saveConnectedBundle(tokenObj: JsonObject): TrackerAuthState {
        val bundle = parseTokenBundle(tokenObj)
        tokenStore.saveToken(provider, bundle)
        val profile = fetchUserProfile(bundle.accessToken).getOrNull()
        val finalBundle = bundle.copy(username = profile ?: "MDBList User")
        tokenStore.saveToken(provider, finalBundle)
        val state = TrackerAuthState.Connected(username = finalBundle.username ?: "MDBList User")
        _authState.value = state
        return state
    }

    override suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
            val clientId = resolvedClientId()
            if (token != null && clientId.isNotBlank()) {
                val form = FormBody.Builder()
                    .add("token", token.refreshToken ?: token.accessToken)
                    .add("client_id", clientId)
                    .build()
                authClient.executeText(
                    Request.Builder()
                        .url("$API_BASE/oauth/revoke_token/")
                        .post(form)
                        .header("Accept", "application/json")
                        .build()
                )
            }
            tokenStore.clearToken(provider)
            _authState.value = TrackerAuthState.Disconnected
        }
    }

    override suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("MDBList account is not connected.")
            val payload = buildScrobblePayload(event)
                ?: throw IllegalArgumentException("Track lacks identifiers for MDBList.")
            val endpoint = when {
                event.isCompleted -> "scrobble/stop"
                event.isPaused -> "scrobble/pause"
                else -> "scrobble/start"
            }
            authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/$endpoint")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .applyMdblistHeaders(token.accessToken)
                    .build()
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("MDBList account is not connected.")
            val text = authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/sync/watched?limit=1000")
                    .applyMdblistHeaders(token.accessToken)
                    .get()
                    .build()
            ).getOrThrow()
            parseWatchedHistory(text)
        }
    }

    override suspend fun pushWatchedHistory(entries: List<RemoteWatchedEntry>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (entries.isEmpty()) return@runCatching 0
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("MDBList account is not connected.")
            val payload = buildWatchedBatchPayload(entries) ?: return@runCatching 0
            authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/sync/watched")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .applyMdblistHeaders(token.accessToken)
                    .build()
            ).getOrThrow()
            entries.size
        }
    }

    override suspend fun pullWatchlist(): Result<List<RemoteWatchlistEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("MDBList account is not connected.")
            val root = authClient.executeJsonObject(
                Request.Builder()
                    .url("$API_BASE/watchlist/items?limit=500")
                    .applyMdblistHeaders(token.accessToken)
                    .get()
                    .build(),
                json
            ).getOrThrow()
            buildList {
                (root["movies"] as? JsonArray).orEmpty().forEach { elem ->
                    val obj = elem as? JsonObject ?: return@forEach
                    val ids = MediaExternalIds(
                        tmdb = (obj["id"] as? JsonPrimitive)?.intOrNull?.toString(),
                        imdb = obj.strOrNull("imdb_id"),
                        tvdb = (obj["tvdb_id"] as? JsonPrimitive)?.intOrNull?.toString()
                    )
                    if (ids.hasAnyId) {
                        add(
                            RemoteWatchlistEntry(
                                ids = ids,
                                type = VideoMediaType.MOVIE,
                                addedAtEpochSec = TrackerOAuthSupport.parseIsoEpochSec(obj.strOrNull("watchlist_at"))
                            )
                        )
                    }
                }
                (root["shows"] as? JsonArray).orEmpty().forEach { elem ->
                    val obj = elem as? JsonObject ?: return@forEach
                    val ids = MediaExternalIds(
                        tmdb = (obj["id"] as? JsonPrimitive)?.intOrNull?.toString(),
                        imdb = obj.strOrNull("imdb_id"),
                        tvdb = (obj["tvdb_id"] as? JsonPrimitive)?.intOrNull?.toString()
                    )
                    if (ids.hasAnyId) {
                        add(
                            RemoteWatchlistEntry(
                                ids = ids,
                                type = VideoMediaType.SHOW,
                                addedAtEpochSec = TrackerOAuthSupport.parseIsoEpochSec(obj.strOrNull("watchlist_at"))
                            )
                        )
                    }
                }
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
                ?: throw IllegalStateException("MDBList account is not connected.")
            val itemObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = false)
            if (itemObj.isEmpty()) return@runCatching
            val bucket = if (type == VideoMediaType.MOVIE) "movies" else "shows"
            val body = buildJsonObject {
                put(bucket, buildJsonArray { add(itemObj) })
            }.toString()
            val action = if (inWatchlist) "add" else "remove"
            authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/watchlist/items/$action")
                    .post(body.toRequestBody(JSON_MEDIA_TYPE))
                    .applyMdblistHeaders(token.accessToken)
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
                ?: throw IllegalStateException("MDBList account is not connected.")
            val idsObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = false)
            if (idsObj.isEmpty()) return@runCatching
            val bucket = if (type == VideoMediaType.MOVIE) "movies" else "shows"
            val body = buildJsonObject {
                put(
                    bucket,
                    buildJsonArray {
                        add(buildJsonObject {
                            put("ids", idsObj)
                            if (ratingOutOfTen != null) put("rating", ratingOutOfTen.coerceIn(1, 10))
                        })
                    }
                )
            }.toString()
            val endpoint = if (ratingOutOfTen != null) "sync/ratings" else "sync/ratings/remove"
            authClient.executeText(
                Request.Builder()
                    .url("$API_BASE/$endpoint")
                    .post(body.toRequestBody(JSON_MEDIA_TYPE))
                    .applyMdblistHeaders(token.accessToken)
                    .build()
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun fetchPublicRatings(
        type: VideoMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> = withContext(Dispatchers.IO) {
        val token = tokenStore.loadToken(provider) ?: return@withContext emptyList()
        val mediaTypeSegment = if (type == VideoMediaType.MOVIE) "movie" else "show"
        val (providerSeg, mediaId) = when {
            !ids.imdb.isNullOrBlank() -> "imdb" to ids.imdb!!.trim()
            !ids.tmdb.isNullOrBlank() -> "tmdb" to ids.tmdb!!.trim()
            !ids.tvdb.isNullOrBlank() -> "tvdb" to ids.tvdb!!.trim()
            !ids.mal.isNullOrBlank() -> "mal" to ids.mal!!.trim()
            else -> return@withContext emptyList()
        }
        val root = authClient.executeJsonObject(
            Request.Builder()
                .url("$API_BASE/$providerSeg/$mediaTypeSegment/$mediaId")
                .applyMdblistHeaders(token.accessToken)
                .get()
                .build(),
            json
        ).getOrNull() ?: return@withContext emptyList()

        val mdblistSlug = (root["ids"] as? JsonObject)?.strOrNull("mdblist")
        val mdblistScore = (root["score"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
        val results = mutableListOf<MediaProviderRating>()

        mdblistScore?.let { scorePct ->
            results += MediaProviderRating(
                provider = "mdblist",
                scoreText = "${scorePct.toInt()}%",
                normalizedTenScale = scorePct / 10f,
                pageUrl = mdblistSlug?.let { "https://mdblist.com/${if (type == VideoMediaType.MOVIE) "movie" else "show"}/$it" }
            )
        }

        (root["ratings"] as? JsonArray).orEmpty().forEach { elem ->
            val r = elem as? JsonObject ?: return@forEach
            val source = r.strOrNull("source")?.lowercase(Locale.ROOT) ?: return@forEach
            val value = (r["value"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            val scorePct = (r["score"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            val votes = (r["votes"] as? JsonPrimitive)?.intOrNull
            val pathOrUrl = r.strOrNull("url")
            when (source) {
                "tomatoes" -> {
                    val pct = (scorePct ?: value) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "rotten_tomatoes",
                        scoreText = "${pct.toInt()}%",
                        normalizedTenScale = pct / 10f,
                        voteCount = votes,
                        pageUrl = pathOrUrl?.let { if (it.startsWith("http")) it else "https://www.rottentomatoes.com$it" }
                    )
                }
                "metacritic" -> {
                    val pct = (value ?: scorePct) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "metacritic",
                        scoreText = "${pct.toInt()}%",
                        normalizedTenScale = pct / 10f,
                        voteCount = votes,
                        pageUrl = pathOrUrl?.let { if (it.startsWith("http")) it else "https://www.metacritic.com${if (type == VideoMediaType.MOVIE) "/movie" else "/tv"}$it" }
                    )
                }
                "letterboxd" -> {
                    val norm10 = scorePct?.div(10f) ?: value?.let { if (it <= 5f) it * 2f else it } ?: return@forEach
                    val score5 = value?.let { if (it > 5f) it / 2f else it } ?: (norm10 / 2f)
                    results += MediaProviderRating(
                        provider = "letterboxd",
                        scoreText = String.format(Locale.US, "%.1f", score5),
                        normalizedTenScale = norm10,
                        voteCount = votes,
                        pageUrl = pathOrUrl?.let { if (it.startsWith("http")) it else "https://letterboxd.com$it" }
                    )
                }
                "tmdb" -> {
                    val ten = (value?.let { if (it > 10f) it / 10f else it } ?: scorePct?.div(10f)) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "tmdb",
                        scoreText = String.format(Locale.US, "%.1f", ten),
                        normalizedTenScale = ten,
                        voteCount = votes
                    )
                }
                "imdb" -> {
                    val ten = value ?: scorePct?.div(10f) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "imdb",
                        scoreText = String.format(Locale.US, "%.1f", ten),
                        normalizedTenScale = ten,
                        voteCount = votes
                    )
                }
                "trakt" -> {
                    val ten = (scorePct ?: value)?.div(10f) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "trakt",
                        scoreText = String.format(Locale.US, "%.1f", ten),
                        normalizedTenScale = ten,
                        voteCount = votes
                    )
                }
                "myanimelist" -> {
                    val ten = value ?: scorePct?.div(10f) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "mal",
                        scoreText = String.format(Locale.US, "%.2f", ten),
                        normalizedTenScale = ten,
                        voteCount = votes
                    )
                }
            }
        }
        return@withContext results.distinctBy { it.provider }
    }

    internal fun buildScrobblePayload(event: MediaScrobbleEvent): JsonObject? {
        val idsObj = TrackerOAuthSupport.buildMediaIdsObject(event.ids, includeAnimeIds = false)
        if (idsObj.isEmpty()) return null
        val progressValue = event.progressPercent.coerceIn(0f, 100f)
        return if (event.type == VideoMediaType.MOVIE) {
            buildJsonObject {
                put("movie", buildJsonObject { put("ids", idsObj) })
                put("progress", progressValue)
            }
        } else {
            buildJsonObject {
                put("show", buildJsonObject {
                    put("ids", idsObj)
                    put("season", buildJsonObject {
                        put("number", event.seasonNumber)
                        put("episode", buildJsonObject { put("number", event.episodeNumber) })
                    })
                })
                put("progress", progressValue)
            }
        }
    }

    internal fun buildWatchedBatchPayload(entries: List<RemoteWatchedEntry>): JsonObject? {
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
        val shows = buildList {
            for ((ids, seasons) in showGrouped) {
                val idsObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = false)
                if (idsObj.isEmpty()) continue
                add(buildJsonObject {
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
                })
            }
        }
        if (movies.isEmpty() && shows.isEmpty()) return null
        return buildJsonObject {
            if (movies.isNotEmpty()) put("movies", buildJsonArray { movies.forEach(::add) })
            if (shows.isNotEmpty()) put("shows", buildJsonArray { shows.forEach(::add) })
        }
    }

    internal fun parseWatchedHistory(watchedJson: String): List<RemoteWatchedEntry> {
        val root = runCatching { json.parseToJsonElement(watchedJson) as? JsonObject }.getOrNull()
            ?: return emptyList()
        val out = mutableListOf<RemoteWatchedEntry>()

        (root["movies"] as? JsonArray).orEmpty().forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val ids = parseMdblistIds((obj["movie"] as? JsonObject)?.get("ids") as? JsonObject)
            if (!ids.hasAnyId) return@forEach
            val watchedAt = TrackerOAuthSupport.parseIsoEpochSec(obj.strOrNull("last_watched_at"))
            out += RemoteWatchedEntry(ids = ids, type = VideoMediaType.MOVIE, watchedAtEpochSec = watchedAt)
        }

        (root["episodes"] as? JsonArray).orEmpty().forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val epObj = obj["episode"] as? JsonObject ?: return@forEach
            val seasonNum = (epObj["season"] as? JsonPrimitive)?.intOrNull ?: return@forEach
            val epNum = (epObj["number"] as? JsonPrimitive)?.intOrNull ?: return@forEach
            val ids = parseMdblistIds((epObj["show"] as? JsonObject)?.get("ids") as? JsonObject)
            if (!ids.hasAnyId) return@forEach
            val watchedAt = TrackerOAuthSupport.parseIsoEpochSec(obj.strOrNull("last_watched_at"))
            out += RemoteWatchedEntry(
                ids = ids,
                type = VideoMediaType.SHOW,
                seasonNumber = seasonNum,
                episodeNumber = epNum,
                watchedAtEpochSec = watchedAt
            )
        }
        return out
    }

    private fun parseMdblistIds(idsObj: JsonObject?): MediaExternalIds = MediaExternalIds(
        tmdb = (idsObj?.get("tmdb") as? JsonPrimitive)?.intOrNull?.toString() ?: idsObj?.strOrNull("tmdb"),
        imdb = idsObj?.strOrNull("imdb"),
        tvdb = (idsObj?.get("tvdb") as? JsonPrimitive)?.intOrNull?.toString() ?: idsObj?.strOrNull("tvdb")
    )

    private fun fetchUserProfile(accessToken: String): Result<String> {
        return authClient.executeJsonObject(
            Request.Builder()
                .url("$API_BASE/user")
                .applyMdblistHeaders(accessToken)
                .get()
                .build(),
            json
        ).map { obj ->
            obj.strOrNull("username") ?: obj.strOrNull("user_id") ?: "MDBList User"
        }
    }

    private fun parseTokenBundle(obj: JsonObject): TrackerTokenBundle {
        val access = obj.strOrNull("access_token") ?: error("Missing access_token in MDBList OAuth reply")
        val refresh = obj.strOrNull("refresh_token")
        val nowSec = System.currentTimeMillis() / 1000L
        val expiresIn = (obj["expires_in"] as? JsonPrimitive)?.longOrNull
        return TrackerTokenBundle(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochSec = expiresIn?.let { nowSec + it }
        )
    }

    private fun Request.Builder.applyMdblistHeaders(bearerToken: String) = apply {
        header("Accept", "application/json")
        header("Content-Type", "application/json")
        header("Authorization", "Bearer $bearerToken")
    }

    private inner class MdblistRefreshAuthenticator : Authenticator {
        @Synchronized
        override fun authenticate(route: Route?, response: Response): Request? {
            if (TrackerOAuthSupport.responseCount(response) >= 2) return null
            val current = runBlocking { tokenStore.loadToken(provider) } ?: return null
            val refresh = current.refreshToken ?: return null
            val headerAuth = response.request.header("Authorization")
            if (headerAuth != null && !headerAuth.endsWith(current.accessToken)) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${current.accessToken}")
                    .build()
            }
            val clientId = resolvedClientId()
            val form = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refresh)
                .add("client_id", clientId)
                .apply {
                    activeClientConfig?.clientSecret?.takeIf { it.isNotBlank() }?.let { add("client_secret", it) }
                }
                .build()

            val refreshed = baseClient.executeJsonObject(
                Request.Builder()
                    .url("$API_BASE/oauth/token/")
                    .post(form)
                    .header("Accept", "application/json")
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
    }

    private companion object {
        const val API_BASE = "https://api.mdblist.com"
        const val WEB_BASE = "https://mdblist.com"
        const val OAUTH_SCOPE = "read write"
    }
}
