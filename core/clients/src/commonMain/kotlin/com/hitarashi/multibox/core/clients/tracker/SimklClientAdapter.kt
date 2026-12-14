package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.RemoteWatchlistEntry
import com.hitarashi.multibox.core.clients.SimklClientIdProvider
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
 * Authenticated Simkl Auth V2 client supporting PKCE browser OAuth (`multibox://oauth/callback/simkl`),
 * RFC 8628 device-code flow (`POST /oauth2/device`), token auto-refresh, real-time playback
 * scrobbling, two-way watched & watchlist sync, user ratings sync, and public `/ratings` lookup.
 */
class SimklClientAdapter(
    private val baseClient: HttpClient,
    private val tokenStore: TrackerTokenStore,
    private val clientIdProvider: SimklClientIdProvider,
    private val json: Json
) : MediaScrobbleClient {

    internal constructor(
        baseClient: HttpClient,
        tokenStore: TrackerTokenStore,
        json: Json
    ) : this(
        baseClient = baseClient,
        tokenStore = tokenStore,
        clientIdProvider = SimklClientIdProvider { "" },
        json = json
    )

    override val provider: MediaTrackerProvider = MediaTrackerProvider.SIMKL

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
            TrackerAuthState.Connected(username = token.username ?: "Simkl User", avatarUrl = token.avatarUrl)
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
            "$WEB_BASE/oauth2/authorize",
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
                ?: throw IllegalArgumentException("Missing Simkl authorization code.")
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
                url = "$API_BASE/oauth2/token",
                json = json,
                formParams = params,
                headers = mapOf("Accept" to "application/json"),
                retryOn429 = true
            ).getOrThrow()

            saveConnectedBundle(tokenObj, clientId)
        }
    }

    override suspend fun startDeviceAuthorization(
        config: TrackerOAuthClientConfig
    ): Result<TrackerDeviceCodeSession> = withContext(platformIoDispatcher) {
        runCatching {
            activeClientConfig = config
            val clientId = resolvedClientId(config)
            require(clientId.isNotBlank()) { "SIMKL_CLIENT_ID is not configured." }
            val body = buildJsonObject {
                put("client_id", clientId)
                put("scope", OAUTH_SCOPE)
            }.toString()
            val obj = baseClient.executeJsonObject(
                url = "$API_BASE/oauth2/device",
                json = json,
                method = HttpMethod.Post,
                headers = mapOf("Accept" to "application/json"),
                bodyText = body,
                contentType = JSON_MEDIA_TYPE,
                retryOn429 = true
            ).getOrThrow()

            TrackerDeviceCodeSession(
                deviceCode = obj.strOrNull("device_code") ?: error("Missing device_code from Simkl."),
                userCode = obj.strOrNull("user_code") ?: error("Missing user_code from Simkl."),
                verificationUri = obj.strOrNull("verification_uri") ?: "$WEB_BASE/pin",
                verificationUriComplete = obj.strOrNull("verification_uri_complete"),
                intervalSeconds = (obj["interval"] as? JsonPrimitive)?.intOrNull ?: 5,
                expiresInSeconds = (obj["expires_in"] as? JsonPrimitive)?.intOrNull ?: 900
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
            url = "$API_BASE/oauth2/token",
            json = json,
            formParams = listOf(
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                "client_id" to clientId,
                "device_code" to session.deviceCode
            ),
            headers = mapOf("Accept" to "application/json"),
            retryOn429 = true
        )
        result.fold(
            onSuccess = { tokenObj ->
                runCatching { saveConnectedBundle(tokenObj, clientId) }
                    .fold(
                        onSuccess = { TrackerDevicePollResult.Connected(it) },
                        onFailure = { TrackerDevicePollResult.Failed(it.message ?: "Simkl token error") }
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
                    else -> TrackerDevicePollResult.Failed(err.message ?: "Simkl polling failed")
                }
            }
        )
    }

    private suspend fun saveConnectedBundle(
        tokenObj: JsonObject,
        clientId: String
    ): TrackerAuthState {
        val bundle = parseTokenBundle(tokenObj)
        tokenStore.saveToken(provider, bundle)
        val profile = fetchUserProfile(bundle.accessToken, clientId).getOrNull()
        val finalBundle = bundle.copy(
            username = profile?.first ?: "Simkl User",
            avatarUrl = profile?.second
        )
        tokenStore.saveToken(provider, finalBundle)
        val state = TrackerAuthState.Connected(
            username = finalBundle.username ?: "Simkl User",
            avatarUrl = finalBundle.avatarUrl
        )
        _authState.value = state
        return state
    }

    override suspend fun logout(): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val token = tokenStore.loadToken(provider)
            val clientId = resolvedClientId()
            if (token != null && clientId.isNotBlank()) {
                baseClient.executeFormText(
                    url = "$API_BASE/oauth2/revoke",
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
                ?: throw IllegalStateException("Simkl account is not connected.")
            val clientId = resolvedClientId()
            val payload = buildScrobblePayload(event)
                ?: throw IllegalArgumentException("Track lacks identifiers for Simkl.")
            val endpoint = when {
                event.isCompleted -> "scrobble/stop"
                event.isPaused -> "scrobble/pause"
                else -> "scrobble/start"
            }
            val url = buildUrl(
                "$API_BASE/$endpoint",
                queryParams = buildList {
                    add("client_id" to clientId)
                    if (endpoint != "scrobble/pause") add("min_progress" to "80")
                }
            )
            authClient.executeText(
                url = url,
                method = HttpMethod.Post,
                headers = simklHeaders(clientId),
                bodyText = payload.toString()
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            tokenStore.loadToken(provider)
                ?: throw IllegalStateException("Simkl account is not connected.")
            val clientId = resolvedClientId()
            val text = authClient.executeText(
                url = "$API_BASE/sync/all-items?extended=full",
                headers = simklHeaders(clientId)
            ).getOrThrow()
            parseWatchedHistory(text)
        }
    }

    override suspend fun pushWatchedHistory(entries: List<RemoteWatchedEntry>): Result<Int> = withContext(platformIoDispatcher) {
        runCatching {
            if (entries.isEmpty()) return@runCatching 0
            tokenStore.loadToken(provider)
                ?: throw IllegalStateException("Simkl account is not connected.")
            val clientId = resolvedClientId()
            val payload = buildHistoryBatchPayload(entries) ?: return@runCatching 0
            authClient.executeText(
                url = "$API_BASE/sync/history",
                method = HttpMethod.Post,
                headers = simklHeaders(clientId),
                bodyText = payload.toString()
            ).getOrThrow()
            entries.size
        }
    }

    override suspend fun pullWatchlist(): Result<List<RemoteWatchlistEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            tokenStore.loadToken(provider)
                ?: throw IllegalStateException("Simkl account is not connected.")
            val clientId = resolvedClientId()
            val buckets = listOf(
                "movies" to VideoMediaType.MOVIE,
                "shows" to VideoMediaType.SHOW,
                "anime" to VideoMediaType.ANIME
            )
            buildList {
                for ((bucket, defaultType) in buckets) {
                    val text = authClient.executeText(
                        url = "$API_BASE/sync/all-items/$bucket/plantowatch",
                        headers = simklHeaders(clientId)
                    ).getOrNull() ?: continue
                    val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: continue
                    val arr = (root[bucket] as? JsonArray).orEmpty()
                    for (elem in arr) {
                        val row = elem as? JsonObject ?: continue
                        val node = (row["movie"] ?: row["show"] ?: row["anime"]) as? JsonObject ?: row
                        val ids = parseSimklIds(node["ids"] as? JsonObject)
                        if (!ids.hasAnyId) continue
                        val addedAt = TrackerOAuthSupport.parseIsoEpochSec(row.strOrNull("added_to_watchlist_at"))
                        add(RemoteWatchlistEntry(ids = ids, type = defaultType, addedAtEpochSec = addedAt))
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
                ?: throw IllegalStateException("Simkl account is not connected.")
            val clientId = resolvedClientId()
            val idsObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = true)
            if (idsObj.isEmpty()) return@runCatching
            val bucket = when (type) {
                VideoMediaType.MOVIE -> "movies"
                VideoMediaType.SHOW -> "shows"
                VideoMediaType.ANIME -> "shows"
            }
            val body = buildJsonObject {
                put(
                    bucket,
                    buildJsonArray {
                        add(buildJsonObject {
                            if (inWatchlist) put("to", "plantowatch")
                            put("ids", idsObj)
                        })
                    }
                )
            }.toString()
            val endpoint = if (inWatchlist) "sync/add-to-list" else "sync/history/remove"
            authClient.executeText(
                url = "$API_BASE/$endpoint",
                method = HttpMethod.Post,
                headers = simklHeaders(clientId),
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
                ?: throw IllegalStateException("Simkl account is not connected.")
            val clientId = resolvedClientId()
            val idsObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = true)
            if (idsObj.isEmpty()) return@runCatching
            val bucket = if (type == VideoMediaType.MOVIE) "movies" else "shows"
            val body = buildJsonObject {
                put(
                    bucket,
                    buildJsonArray {
                        add(buildJsonObject {
                            put("ids", idsObj)
                            if (ratingOutOfTen != null) {
                                put("rating", ratingOutOfTen.coerceIn(1, 10))
                            }
                        })
                    }
                )
            }.toString()
            val endpoint = if (ratingOutOfTen != null) "sync/ratings" else "sync/ratings/remove"
            authClient.executeText(
                url = "$API_BASE/$endpoint",
                method = HttpMethod.Post,
                headers = simklHeaders(clientId),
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
        val clientId = resolvedClientId().takeIf { it.isNotBlank() } ?: return@withContext emptyList()
        val idParam = when {
            !ids.imdb.isNullOrBlank() -> "imdb" to ids.imdb!!.trim()
            !ids.tmdb.isNullOrBlank() -> "tmdb" to ids.tmdb!!.trim()
            !ids.tvdb.isNullOrBlank() -> "tvdb" to ids.tvdb!!.trim()
            !ids.mal.isNullOrBlank() -> "mal" to ids.mal!!.trim()
            !ids.anilist.isNullOrBlank() -> "anilist" to ids.anilist!!.trim()
            else -> return@withContext emptyList()
        }
        val url = buildUrl(
            "$API_BASE/ratings",
            "fields" to "simkl,rank",
            idParam
        )
        val root = authClient.executeJsonObject(
            url = url,
            json = json,
            headers = simklHeaders(clientId)
        ).getOrNull() ?: return@withContext emptyList()

        val simklObj = root["simkl"] as? JsonObject ?: return@withContext emptyList()
        val rating = (simklObj["rating"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
            ?: return@withContext emptyList()
        val votes = (simklObj["votes"] as? JsonPrimitive)?.intOrNull
        val simklId = (root["id"] as? JsonPrimitive)?.intOrNull?.toString()
        val link = root.strOrNull("link")
            ?: simklId?.let {
                val seg = when (type) {
                    VideoMediaType.MOVIE -> "movies"
                    VideoMediaType.SHOW -> "tv"
                    VideoMediaType.ANIME -> "anime"
                }
                "$WEB_BASE/$seg/$it"
            }

        listOf(
            MediaProviderRating(
                provider = "simkl",
                scoreText = formatOneDecimal(rating.toDouble()),
                normalizedTenScale = rating,
                voteCount = votes,
                pageUrl = link
            )
        )
    }

    internal fun buildScrobblePayload(event: MediaScrobbleEvent): JsonObject? {
        val idsObj = TrackerOAuthSupport.buildMediaIdsObject(event.ids, includeAnimeIds = true)
        if (idsObj.isEmpty()) return null
        val progressValue = event.progressPercent.coerceIn(0f, 100f)
        return when (event.type) {
            VideoMediaType.MOVIE -> buildJsonObject {
                put("movie", buildJsonObject { put("ids", idsObj) })
                put("progress", progressValue)
            }
            VideoMediaType.ANIME -> buildJsonObject {
                put("anime", buildJsonObject { put("ids", idsObj) })
                put("episode", buildJsonObject {
                    put("season", event.seasonNumber)
                    put("number", event.episodeNumber)
                })
                put("progress", progressValue)
            }
            VideoMediaType.SHOW -> buildJsonObject {
                put("show", buildJsonObject { put("ids", idsObj) })
                put("episode", buildJsonObject {
                    put("season", event.seasonNumber)
                    put("number", event.episodeNumber)
                })
                put("progress", progressValue)
            }
        }
    }

    internal fun buildHistoryBatchPayload(entries: List<RemoteWatchedEntry>): JsonObject? {
        val movies = mutableListOf<JsonObject>()
        val showGrouped = LinkedHashMap<MediaExternalIds, MutableMap<Int, MutableList<Pair<Int, Long>>>>()
        for (entry in entries) {
            if (!entry.ids.hasAnyId) continue
            val ts = TrackerOAuthSupport.formatIsoEpochSec(entry.watchedAtEpochSec)
            if (entry.type == VideoMediaType.MOVIE) {
                val idsObj = TrackerOAuthSupport.buildMediaIdsObject(entry.ids, includeAnimeIds = true)
                if (idsObj.isNotEmpty()) {
                    movies += buildJsonObject {
                        put("ids", idsObj)
                        put("watched_at", ts)
                    }
                }
            } else {
                val season = entry.seasonNumber ?: continue
                val ep = entry.episodeNumber ?: continue
                val seasonMap = showGrouped.getOrPut(entry.ids) { linkedMapOf() }
                seasonMap.getOrPut(season) { mutableListOf() }.add(ep to entry.watchedAtEpochSec)
            }
        }
        val shows = buildList {
            for ((ids, seasons) in showGrouped) {
                val idsObj = TrackerOAuthSupport.buildMediaIdsObject(ids, includeAnimeIds = true)
                if (idsObj.isEmpty()) continue
                add(
                    buildJsonObject {
                        put("ids", idsObj)
                        put(
                            "seasons",
                            buildJsonArray {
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
                            }
                        )
                    }
                )
            }
        }
        if (movies.isEmpty() && shows.isEmpty()) return null
        return buildJsonObject {
            if (movies.isNotEmpty()) put("movies", buildJsonArray { movies.forEach(::add) })
            if (shows.isNotEmpty()) put("shows", buildJsonArray { shows.forEach(::add) })
        }
    }

    internal fun parseWatchedHistory(allItemsJson: String): List<RemoteWatchedEntry> {
        val root = runCatching { json.parseToJsonElement(allItemsJson) as? JsonObject }.getOrNull()
            ?: return emptyList()
        val out = mutableListOf<RemoteWatchedEntry>()

        (root["movies"] as? JsonArray).orEmpty().forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val status = obj.strOrNull("status")
            if (status != null && !status.equals("completed", ignoreCase = true)) return@forEach
            val movieObj = obj["movie"] as? JsonObject ?: return@forEach
            val ids = parseSimklIds(movieObj["ids"] as? JsonObject)
            if (!ids.hasAnyId) return@forEach
            val watchedAt = TrackerOAuthSupport.parseIsoEpochSec(obj.strOrNull("last_watched_at"))
            out += RemoteWatchedEntry(ids = ids, type = VideoMediaType.MOVIE, watchedAtEpochSec = watchedAt)
        }

        fun parseEpisodicBucket(key: String, type: VideoMediaType) {
            (root[key] as? JsonArray).orEmpty().forEach { elem ->
                val obj = elem as? JsonObject ?: return@forEach
                val mediaObj = (obj["show"] ?: obj["anime"]) as? JsonObject ?: return@forEach
                val ids = parseSimklIds(mediaObj["ids"] as? JsonObject)
                if (!ids.hasAnyId) return@forEach
                val fallbackWatched = TrackerOAuthSupport.parseIsoEpochSec(obj.strOrNull("last_watched_at"))
                val seasons = obj["seasons"] as? JsonArray
                if (seasons != null) {
                    seasons.forEach { sElem ->
                        val sObj = sElem as? JsonObject ?: return@forEach
                        val seasonNum = (sObj["number"] as? JsonPrimitive)?.intOrNull ?: return@forEach
                        (sObj["episodes"] as? JsonArray).orEmpty().forEach { eElem ->
                            val eObj = eElem as? JsonObject ?: return@forEach
                            val epNum = (eObj["number"] as? JsonPrimitive)?.intOrNull ?: return@forEach
                            out += RemoteWatchedEntry(
                                ids = ids,
                                type = type,
                                seasonNumber = seasonNum,
                                episodeNumber = epNum,
                                watchedAtEpochSec = fallbackWatched
                            )
                        }
                    }
                } else {
                    (obj["episodes"] as? JsonArray).orEmpty().forEach { eElem ->
                        val eObj = eElem as? JsonObject ?: return@forEach
                        val epNum = (eObj["number"] as? JsonPrimitive)?.intOrNull ?: return@forEach
                        out += RemoteWatchedEntry(
                            ids = ids,
                            type = type,
                            seasonNumber = 1,
                            episodeNumber = epNum,
                            watchedAtEpochSec = fallbackWatched
                        )
                    }
                }
            }
        }
        parseEpisodicBucket("shows", VideoMediaType.SHOW)
        parseEpisodicBucket("anime", VideoMediaType.ANIME)
        return out
    }

    private fun parseSimklIds(idsObj: JsonObject?): MediaExternalIds = MediaExternalIds(
        tmdb = (idsObj?.get("tmdb") as? JsonPrimitive)?.intOrNull?.toString() ?: idsObj?.strOrNull("tmdb"),
        imdb = idsObj?.strOrNull("imdb"),
        anilist = (idsObj?.get("anilist") as? JsonPrimitive)?.intOrNull?.toString() ?: idsObj?.strOrNull("anilist"),
        mal = (idsObj?.get("mal") as? JsonPrimitive)?.intOrNull?.toString() ?: idsObj?.strOrNull("mal"),
        tvdb = (idsObj?.get("tvdb") as? JsonPrimitive)?.intOrNull?.toString() ?: idsObj?.strOrNull("tvdb")
    )

    private suspend fun fetchUserProfile(accessToken: String, clientId: String): Result<Pair<String, String?>> {
        val url = buildUrl("$API_BASE/users/settings", "client_id" to clientId)
        return baseClient.executeJsonObject(
            url = url,
            json = json,
            headers = simklHeaders(clientId, accessToken),
            retryOn429 = true
        ).map { root ->
            val user = root["user"] as? JsonObject
            val name = user?.strOrNull("name") ?: user?.strOrNull("username") ?: "Simkl User"
            val avatar = user?.strOrNull("avatar")
            name to avatar
        }
    }

    @OptIn(ExperimentalTime::class)
    private fun parseTokenBundle(obj: JsonObject): TrackerTokenBundle {
        val access = obj.strOrNull("access_token") ?: error("Missing access_token in Simkl OAuth reply")
        val refresh = obj.strOrNull("refresh_token")
        val nowSec = Clock.System.now().toEpochMilliseconds() / 1000L
        val expiresIn = (obj["expires_in"] as? JsonPrimitive)?.longOrNull
        return TrackerTokenBundle(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochSec = expiresIn?.let { nowSec + it }
        )
    }

    private fun simklHeaders(clientId: String, bearerToken: String? = null): Map<String, String> =
        buildMap {
            put("Accept", "application/json")
            put("Content-Type", "application/json")
            if (clientId.isNotBlank()) put("simkl-api-key", clientId)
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
            url = "$API_BASE/oauth2/token",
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
        const val API_BASE = "https://api.simkl.com"
        const val WEB_BASE = "https://simkl.com"
        const val OAUTH_SCOPE = "media:read media:write"
    }
}
