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
import com.hitarashi.multibox.core.clients.internal.buildUrl
import com.hitarashi.multibox.core.clients.internal.executeFormJsonObject
import com.hitarashi.multibox.core.clients.internal.executeFormText
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.formatOneDecimal
import com.hitarashi.multibox.core.clients.internal.formatTwoDecimals
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.utils.platformIoDispatcher
import io.ktor.client.HttpClient
import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Authenticated MDBList OAuth 2.0 client using Device Code authorization (`POST /oauth/device-authorization/`),
 * automatic Bearer token refresh (`POST /oauth/token/`), playback scrobbling, watched-history
 * two-way sync, watchlist & rating sync, and multi-source public rating enrichment.
 */
class MdblistClientAdapter(
    private val baseClient: HttpClient,
    private val tokenStore: TrackerTokenStore,
    private val clientIdProvider: MdblistClientIdProvider,
    private val json: Json
) : MediaScrobbleClient {

    internal constructor(
        baseClient: HttpClient,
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

    private val authClient = TrackerOAuthSupport.BearerSessionExecutor(
        httpClient = baseClient,
        provider = provider,
        tokenStore = tokenStore,
        onRefreshToken = ::refreshAccessToken
    )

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
        return buildUrl(
            "$WEB_BASE/oauth/authorize/",
            "response_type" to "code",
            "client_id" to resolvedClientId(config),
            "redirect_uri" to config.redirectUri,
            "scope" to OAUTH_SCOPE,
            "code_challenge" to challenge,
            "code_challenge_method" to "S256"
        )
    }

    override suspend fun completeAuthorization(
        callbackUriOrCode: String,
        config: TrackerOAuthClientConfig
    ): Result<TrackerAuthState> = withContext(platformIoDispatcher) {
        runCatching {
            activeClientConfig = config
            val code = TrackerOAuthSupport.extractAuthCode(callbackUriOrCode)
                ?: throw IllegalArgumentException("Missing MDBList authorization code.")
            val verifier = tokenStore.consumePkceVerifier(provider)
            val clientId = resolvedClientId(config)
            val params = buildList {
                add("grant_type" to "authorization_code")
                add("client_id" to clientId)
                if (config.clientSecret.isNotBlank()) add("client_secret" to config.clientSecret)
                add("redirect_uri" to config.redirectUri)
                add("code" to code)
                if (!verifier.isNullOrBlank()) add("code_verifier" to verifier)
            }
            val tokenObj = baseClient.executeFormJsonObject(
                url = "$API_BASE/oauth/token/",
                json = json,
                formParams = params,
                headers = mapOf("Accept" to "application/json"),
                retryOn429 = true
            ).getOrThrow()

            saveConnectedBundle(tokenObj)
        }
    }

    override suspend fun startDeviceAuthorization(
        config: TrackerOAuthClientConfig
    ): Result<TrackerDeviceCodeSession> = withContext(platformIoDispatcher) {
        runCatching {
            activeClientConfig = config
            val clientId = resolvedClientId(config)
            require(clientId.isNotBlank()) { "MDBLIST_CLIENT_ID is not configured." }
            val obj = baseClient.executeFormJsonObject(
                url = "$API_BASE/oauth/device-authorization/",
                json = json,
                formParams = listOf("client_id" to clientId, "scope" to OAUTH_SCOPE),
                headers = mapOf("Accept" to "application/json"),
                retryOn429 = true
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
    ): TrackerDevicePollResult = withContext(platformIoDispatcher) {
        activeClientConfig = config
        val clientId = resolvedClientId(config)
        val result = baseClient.executeFormJsonObject(
            url = "$API_BASE/oauth/token/",
            json = json,
            formParams = listOf(
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                "device_code" to session.deviceCode,
                "client_id" to clientId
            ),
            headers = mapOf("Accept" to "application/json"),
            retryOn429 = true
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

    override suspend fun logout(): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val token = tokenStore.loadToken(provider)
            val clientId = resolvedClientId()
            if (token != null && clientId.isNotBlank()) {
                baseClient.executeFormText(
                    url = "$API_BASE/oauth/revoke_token/",
                    formParams = listOf(
                        "token" to (token.refreshToken ?: token.accessToken),
                        "client_id" to clientId
                    ),
                    headers = mapOf("Accept" to "application/json"),
                    retryOn429 = true
                )
            }
            tokenStore.clearToken(provider)
            _authState.value = TrackerAuthState.Disconnected
        }
    }

    override suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            tokenStore.loadToken(provider)
                ?: throw IllegalStateException("MDBList account is not connected.")
            val payload = buildScrobblePayload(event)
                ?: throw IllegalArgumentException("Track lacks identifiers for MDBList.")
            val endpoint = when {
                event.isCompleted -> "scrobble/stop"
                event.isPaused -> "scrobble/pause"
                else -> "scrobble/start"
            }
            authClient.executeText(
                url = "$API_BASE/$endpoint",
                method = HttpMethod.Post,
                headers = mdblistHeaders(),
                bodyText = payload.toString()
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            tokenStore.loadToken(provider)
                ?: throw IllegalStateException("MDBList account is not connected.")
            val text = authClient.executeText(
                url = "$API_BASE/sync/watched?limit=1000",
                headers = mdblistHeaders()
            ).getOrThrow()
            parseWatchedHistory(text)
        }
    }

    override suspend fun pushWatchedHistory(entries: List<RemoteWatchedEntry>): Result<Int> = withContext(platformIoDispatcher) {
        runCatching {
            if (entries.isEmpty()) return@runCatching 0
            tokenStore.loadToken(provider)
                ?: throw IllegalStateException("MDBList account is not connected.")
            val payload = buildWatchedBatchPayload(entries) ?: return@runCatching 0
            authClient.executeText(
                url = "$API_BASE/sync/watched",
                method = HttpMethod.Post,
                headers = mdblistHeaders(),
                bodyText = payload.toString()
            ).getOrThrow()
            entries.size
        }
    }

    override suspend fun pullWatchlist(): Result<List<RemoteWatchlistEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            tokenStore.loadToken(provider)
                ?: throw IllegalStateException("MDBList account is not connected.")
            val root = authClient.executeJsonObject(
                url = "$API_BASE/watchlist/items?limit=500",
                json = json,
                headers = mdblistHeaders()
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
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            tokenStore.loadToken(provider)
                ?: throw IllegalStateException("MDBList account is not connected.")
            val itemObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = false)
            if (itemObj.isEmpty()) return@runCatching
            val bucket = if (type == VideoMediaType.MOVIE) "movies" else "shows"
            val body = buildJsonObject {
                put(bucket, buildJsonArray { add(itemObj) })
            }.toString()
            val action = if (inWatchlist) "add" else "remove"
            authClient.executeText(
                url = "$API_BASE/watchlist/items/$action",
                method = HttpMethod.Post,
                headers = mdblistHeaders(),
                bodyText = body
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun pushRating(
        type: VideoMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            tokenStore.loadToken(provider)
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
                url = "$API_BASE/$endpoint",
                method = HttpMethod.Post,
                headers = mdblistHeaders(),
                bodyText = body
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun fetchPublicRatings(
        type: VideoMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> = withContext(platformIoDispatcher) {
        tokenStore.loadToken(provider) ?: return@withContext emptyList()
        val mediaTypeSegment = if (type == VideoMediaType.MOVIE) "movie" else "show"
        val (providerSeg, mediaId) = when {
            !ids.imdb.isNullOrBlank() -> "imdb" to ids.imdb!!.trim()
            !ids.tmdb.isNullOrBlank() -> "tmdb" to ids.tmdb!!.trim()
            !ids.tvdb.isNullOrBlank() -> "tvdb" to ids.tvdb!!.trim()
            !ids.mal.isNullOrBlank() -> "mal" to ids.mal!!.trim()
            else -> return@withContext emptyList()
        }
        val root = authClient.executeJsonObject(
            url = "$API_BASE/$providerSeg/$mediaTypeSegment/$mediaId",
            json = json,
            headers = mdblistHeaders()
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
            val source = r.strOrNull("source")?.lowercase() ?: return@forEach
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
                        scoreText = formatOneDecimal(score5.toDouble()),
                        normalizedTenScale = norm10,
                        voteCount = votes,
                        pageUrl = pathOrUrl?.let { if (it.startsWith("http")) it else "https://letterboxd.com$it" }
                    )
                }
                "tmdb" -> {
                    val ten = (value?.let { if (it > 10f) it / 10f else it } ?: scorePct?.div(10f)) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "tmdb",
                        scoreText = formatOneDecimal(ten.toDouble()),
                        normalizedTenScale = ten,
                        voteCount = votes
                    )
                }
                "imdb" -> {
                    val ten = value ?: scorePct?.div(10f) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "imdb",
                        scoreText = formatOneDecimal(ten.toDouble()),
                        normalizedTenScale = ten,
                        voteCount = votes
                    )
                }
                "trakt" -> {
                    val ten = (scorePct ?: value)?.div(10f) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "trakt",
                        scoreText = formatOneDecimal(ten.toDouble()),
                        normalizedTenScale = ten,
                        voteCount = votes
                    )
                }
                "myanimelist" -> {
                    val ten = value ?: scorePct?.div(10f) ?: return@forEach
                    results += MediaProviderRating(
                        provider = "mal",
                        scoreText = formatTwoDecimals(ten.toDouble()),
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
            val ts = TrackerOAuthSupport.formatIsoEpochSec(entry.watchedAtEpochSec)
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
                                            put("watched_at", TrackerOAuthSupport.formatIsoEpochSec(epTs))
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

    private suspend fun fetchUserProfile(accessToken: String): Result<String> {
        return baseClient.executeJsonObject(
            url = "$API_BASE/user",
            json = json,
            headers = mdblistHeaders(accessToken),
            retryOn429 = true
        ).map { obj ->
            obj.strOrNull("username") ?: obj.strOrNull("user_id") ?: "MDBList User"
        }
    }

    @OptIn(ExperimentalTime::class)
    private fun parseTokenBundle(obj: JsonObject): TrackerTokenBundle {
        val access = obj.strOrNull("access_token") ?: error("Missing access_token in MDBList OAuth reply")
        val refresh = obj.strOrNull("refresh_token")
        val nowSec = Clock.System.now().toEpochMilliseconds() / 1000L
        val expiresIn = (obj["expires_in"] as? JsonPrimitive)?.longOrNull
        return TrackerTokenBundle(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochSec = expiresIn?.let { nowSec + it }
        )
    }

    private fun mdblistHeaders(bearerToken: String? = null): Map<String, String> =
        buildMap {
            put("Accept", "application/json")
            put("Content-Type", "application/json")
            if (!bearerToken.isNullOrBlank()) put("Authorization", "Bearer $bearerToken")
        }

    private suspend fun refreshAccessToken(current: TrackerTokenBundle): TrackerTokenBundle? {
        val refresh = current.refreshToken ?: return null
        val clientId = resolvedClientId()
        val params = buildList {
            add("grant_type" to "refresh_token")
            add("refresh_token" to refresh)
            add("client_id" to clientId)
            activeClientConfig?.clientSecret?.takeIf { it.isNotBlank() }?.let { add("client_secret" to it) }
        }
        val refreshed = baseClient.executeFormJsonObject(
            url = "$API_BASE/oauth/token/",
            json = json,
            formParams = params,
            headers = mapOf("Accept" to "application/json"),
            retryOn429 = true
        ).getOrNull()?.let { parseTokenBundle(it) }
        if (refreshed == null) {
            tokenStore.clearToken(provider)
            _authState.value = TrackerAuthState.Disconnected
            return null
        }
        return refreshed.copy(username = current.username, avatarUrl = current.avatarUrl)
    }

    private companion object {
        const val API_BASE = "https://api.mdblist.com"
        const val WEB_BASE = "https://mdblist.com"
        const val OAUTH_SCOPE = "read write"
    }
}
