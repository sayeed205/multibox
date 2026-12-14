package com.hitarashi.multibox.core.clients.tracker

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
import com.hitarashi.multibox.core.clients.TrackerPasswordCredentials
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.internal.TRACKER_USER_AGENT
import com.hitarashi.multibox.core.clients.internal.VND_API_JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.arrOrNull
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
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Authenticated Kitsu JSON:API client adapted from `aniyomi`:
 * Username/email + password OAuth2 login, auto refresh via [TrackerOAuthSupport],
 * `libraryEntries` upsert & pull across BOTH Anime and Manga/LN, `ratingTwenty` scoring, and public ratings.
 */
@OptIn(ExperimentalTime::class)
class KitsuTrackerClientAdapter internal constructor(
    private val baseClient: HttpClient,
    private val tokenStore: TrackerTokenStore,
    private val json: Json,
    private val oauthTokenUrl: String,
    private val apiEdgeUrl: String
) : MediaScrobbleClient {

    constructor(
        baseClient: HttpClient,
        tokenStore: TrackerTokenStore,
        json: Json
    ) : this(
        baseClient = baseClient,
        tokenStore = tokenStore,
        json = json,
        oauthTokenUrl = DEFAULT_OAUTH_TOKEN_URL,
        apiEdgeUrl = DEFAULT_EDGE_URL
    )

    override val provider: MediaTrackerProvider = MediaTrackerProvider.KITSU

    private val _authState = MutableStateFlow<TrackerAuthState>(TrackerAuthState.Disconnected)
    override val authState: StateFlow<TrackerAuthState> = _authState.asStateFlow()

    private val authClient = TrackerOAuthSupport.BearerSessionExecutor(
        httpClient = baseClient,
        provider = provider,
        tokenStore = tokenStore,
        onRefreshToken = ::refreshAccessToken
    )

    suspend fun restoreSession() {
        val token = tokenStore.loadToken(provider)
        _authState.value = if (token != null) {
            TrackerAuthState.Connected(username = token.username ?: "Kitsu User", avatarUrl = token.avatarUrl)
        } else {
            TrackerAuthState.Disconnected
        }
    }

    override suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String =
        throw UnsupportedOperationException("Kitsu uses username/email & password authentication.")

    override suspend fun completeAuthorization(
        callbackUriOrCode: String,
        config: TrackerOAuthClientConfig
    ): Result<TrackerAuthState> =
        Result.failure(UnsupportedOperationException("Use signInWithPassword for Kitsu."))

    override suspend fun signInWithPassword(credentials: TrackerPasswordCredentials): Result<TrackerAuthState> =
        withContext(platformIoDispatcher) {
            runCatching {
                val tokenObj = baseClient.executeFormJsonObject(
                    url = oauthTokenUrl,
                    json = json,
                    formParams = listOf(
                        "username" to credentials.username.trim(),
                        "password" to credentials.password,
                        "grant_type" to "password",
                        "client_id" to PUBLIC_CLIENT_ID,
                        "client_secret" to PUBLIC_CLIENT_SECRET
                    ),
                    headers = mapOf(
                        "User-Agent" to TRACKER_USER_AGENT,
                        "Accept" to "application/json"
                    ),
                    retryOn429 = true
                ).getOrThrow()
                val accessToken = tokenObj.strOrNull("access_token")
                    ?: error("Invalid Kitsu credentials or missing access_token")
                val refreshToken = tokenObj.strOrNull("refresh_token")
                val expiresIn = tokenObj.intOrNull("expires_in")?.toLong() ?: 2_592_000L
                val self = fetchSelfUser(accessToken)
                val bundle = TrackerTokenBundle(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtEpochSec = (Clock.System.now().toEpochMilliseconds() / 1000L) + expiresIn,
                    username = self?.second ?: credentials.username.trim(),
                    avatarUrl = self?.third,
                    userId = self?.first
                )
                tokenStore.saveToken(provider, bundle)
                val state = TrackerAuthState.Connected(
                    username = bundle.username ?: "Kitsu User",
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
            val kitsuId = event.ids.kitsu?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("Item lacks Kitsu ID.")
            val progress = if (event.type == VideoMediaType.MOVIE) 1 else event.episodeNumber.coerceAtLeast(1)
            upsertLibraryEntry(mediaKind = "anime", kitsuMediaId = kitsuId, progress = progress, status = "current")
        }
    }

    override suspend fun scrobbleReading(event: ReadingScrobbleEvent): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val kitsuId = event.ids.kitsu?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("Reading lacks Kitsu ID.")
            val progress = floor(event.chapterNumber.toDouble()).toInt().coerceAtLeast(1)
            val status = if (event.totalChapters != null && progress >= event.totalChapters) "completed" else "current"
            upsertLibraryEntry(mediaKind = "manga", kitsuMediaId = kitsuId, progress = progress, status = status)
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            val (_, userId) = requireUserId()
            val url = buildUrl(
                "$apiEdgeUrl/library-entries",
                "filter[userId]" to userId,
                "filter[kind]" to "anime",
                "page[limit]" to "500",
                "include" to "anime"
            )
            val root = authClient.executeJsonObject(
                url = url,
                json = json,
                headers = mapOf("Accept" to VND_API_JSON_MEDIA_TYPE)
            ).getOrThrow()
            val includedTypes = buildIncludedSubtypeMap(root)
            val results = mutableListOf<RemoteWatchedEntry>()
            for (elem in root.arrOrNull("data").orEmpty()) {
                val entry = elem as? JsonObject ?: continue
                val attr = entry.objOrNull("attributes") ?: continue
                val progress = attr.intOrNull("progress") ?: 0
                if (progress <= 0) continue
                val animeId = entry.objOrNull("relationships")?.objOrNull("anime")?.objOrNull("data")?.strOrNull("id")
                    ?: entry.objOrNull("relationships")?.objOrNull("media")?.objOrNull("data")?.strOrNull("id")
                    ?: continue
                val subtype = includedTypes[animeId]
                val type = if (subtype.equals("movie", true)) VideoMediaType.MOVIE else VideoMediaType.ANIME
                val updatedAt = TrackerOAuthSupport.parseIsoEpochSec(attr.strOrNull("progressedAt") ?: attr.strOrNull("updatedAt"))
                val ids = MediaExternalIds(kitsu = animeId)
                if (type == VideoMediaType.MOVIE) {
                    results += RemoteWatchedEntry(ids = ids, type = type, watchedAtEpochSec = updatedAt)
                } else {
                    for (ep in 1..progress) {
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
            results
        }
    }

    override suspend fun pullReadingHistory(): Result<List<RemoteReadEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            val (_, userId) = requireUserId()
            val url = buildUrl(
                "$apiEdgeUrl/library-entries",
                "filter[userId]" to userId,
                "filter[kind]" to "manga",
                "page[limit]" to "500",
                "include" to "manga"
            )
            val root = authClient.executeJsonObject(
                url = url,
                json = json,
                headers = mapOf("Accept" to VND_API_JSON_MEDIA_TYPE)
            ).getOrThrow()
            val includedTypes = buildIncludedSubtypeMap(root)
            root.arrOrNull("data").orEmpty().mapNotNull { elem ->
                val entry = elem as? JsonObject ?: return@mapNotNull null
                val attr = entry.objOrNull("attributes") ?: return@mapNotNull null
                val mangaId = entry.objOrNull("relationships")?.objOrNull("manga")?.objOrNull("data")?.strOrNull("id")
                    ?: entry.objOrNull("relationships")?.objOrNull("media")?.objOrNull("data")?.strOrNull("id")
                    ?: return@mapNotNull null
                val progress = attr.intOrNull("progress") ?: 0
                val ratingTwenty = attr.intOrNull("ratingTwenty")
                val updatedAt = TrackerOAuthSupport.parseIsoEpochSec(attr.strOrNull("progressedAt") ?: attr.strOrNull("updatedAt"))
                RemoteReadEntry(
                    ids = MediaExternalIds(kitsu = mangaId),
                    type = ReadingMediaType.fromWire(includedTypes[mangaId]) ?: ReadingMediaType.MANGA,
                    chaptersRead = progress.toFloat(),
                    status = fromKitsuStatus(attr.strOrNull("status")),
                    scoreOutOfTen = ratingTwenty?.takeIf { it > 0 }?.let { (it / 2.0f).roundToInt() },
                    updatedAtEpochSec = updatedAt
                )
            }
        }
    }

    override suspend fun pushReadingHistory(entries: List<RemoteReadEntry>): Result<Int> = withContext(platformIoDispatcher) {
        runCatching {
            var pushed = 0
            for (entry in entries) {
                val kitsuId = entry.ids.kitsu?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                upsertLibraryEntry(
                    mediaKind = "manga",
                    kitsuMediaId = kitsuId,
                    progress = entry.chaptersRead.toInt().coerceAtLeast(0),
                    status = toKitsuStatus(entry.status),
                    ratingTwenty = entry.scoreOutOfTen?.let { it.coerceIn(1, 10) * 2 }
                )
                pushed++
            }
            pushed
        }
    }

    override suspend fun syncWatchlistItem(
        type: VideoMediaType,
        ids: MediaExternalIds,
        inWatchlist: Boolean
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val kitsuId = ids.kitsu?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            upsertLibraryEntry("anime", kitsuId, progress = null, status = if (inWatchlist) "planned" else "dropped")
        }
    }

    override suspend fun syncReadingPlan(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        planned: Boolean
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val kitsuId = ids.kitsu?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            upsertLibraryEntry("manga", kitsuId, progress = null, status = if (planned) "planned" else "dropped")
        }
    }

    override suspend fun pushRating(
        type: VideoMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val kitsuId = ids.kitsu?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            val ratingTwenty = ratingOutOfTen?.takeIf { it > 0 }?.coerceIn(1, 10)?.times(2)
            upsertLibraryEntry("anime", kitsuId, progress = null, status = null, ratingTwenty = ratingTwenty)
        }
    }

    override suspend fun pushReadingRating(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val kitsuId = ids.kitsu?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching
            val ratingTwenty = ratingOutOfTen?.takeIf { it > 0 }?.coerceIn(1, 10)?.times(2)
            upsertLibraryEntry("manga", kitsuId, progress = null, status = null, ratingTwenty = ratingTwenty)
        }
    }

    override suspend fun fetchPublicRatings(
        type: VideoMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> = fetchPublicKitsuRating("anime", ids.kitsu)

    override suspend fun fetchPublicReadingRatings(
        type: ReadingMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> = fetchPublicKitsuRating("manga", ids.kitsu)

    private suspend fun fetchPublicKitsuRating(kind: String, kitsuId: String?): List<MediaProviderRating> {
        val id = kitsuId?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val root = baseClient.executeJsonObject(
            url = "$apiEdgeUrl/$kind/$id",
            json = json,
            headers = mapOf("Accept" to VND_API_JSON_MEDIA_TYPE)
        ).getOrNull() ?: return emptyList()
        val score10 = root.objOrNull("data")?.objOrNull("attributes")?.strOrNull("averageRating")?.toFloatOrNull()?.div(10f)
            ?: return emptyList()
        return listOf(
            MediaProviderRating(
                provider = "kitsu",
                scoreText = formatOneDecimal(score10.toDouble()),
                normalizedTenScale = score10,
                pageUrl = "https://kitsu.app/$kind/$id"
            )
        )
    }

    private suspend fun upsertLibraryEntry(
        mediaKind: String,
        kitsuMediaId: String,
        progress: Int?,
        status: String?,
        ratingTwenty: Int? = null
    ) {
        val (_, userId) = requireUserId()
        val existingId = findExistingLibraryEntryId(userId, mediaKind, kitsuMediaId)
        val payload = buildJsonObject {
            putJsonObject("data") {
                if (existingId != null) put("id", existingId)
                put("type", "libraryEntries")
                putJsonObject("attributes") {
                    if (status != null) put("status", status)
                    if (progress != null) put("progress", progress)
                    if (ratingTwenty != null) put("ratingTwenty", ratingTwenty)
                }
                if (existingId == null) {
                    putJsonObject("relationships") {
                        putJsonObject("user") {
                            putJsonObject("data") {
                                put("id", userId)
                                put("type", "users")
                            }
                        }
                        putJsonObject(mediaKind) {
                            putJsonObject("data") {
                                put("id", kitsuMediaId)
                                put("type", mediaKind)
                            }
                        }
                    }
                }
            }
        }.toString()

        authClient.executeJsonObject(
            url = if (existingId != null) "$apiEdgeUrl/library-entries/$existingId" else "$apiEdgeUrl/library-entries",
            json = json,
            method = if (existingId != null) HttpMethod.Patch else HttpMethod.Post,
            headers = mapOf("Accept" to VND_API_JSON_MEDIA_TYPE),
            bodyText = payload,
            contentType = VND_API_JSON_MEDIA_TYPE
        ).getOrThrow()
    }

    private suspend fun findExistingLibraryEntryId(
        userId: String,
        mediaKind: String,
        kitsuMediaId: String
    ): String? {
        val filterField = if (mediaKind == "manga") "filter[mangaId]" else "filter[animeId]"
        val url = buildUrl(
            "$apiEdgeUrl/library-entries",
            "filter[userId]" to userId,
            filterField to kitsuMediaId
        )
        val root = authClient.executeJsonObject(
            url = url,
            json = json,
            headers = mapOf("Accept" to VND_API_JSON_MEDIA_TYPE)
        ).getOrNull() ?: return null
        return (root.arrOrNull("data")?.firstOrNull() as? JsonObject)?.strOrNull("id")
    }

    private fun buildIncludedSubtypeMap(root: JsonObject): Map<String, String> =
        buildMap {
            root.arrOrNull("included").orEmpty().forEach { elem ->
                val obj = elem as? JsonObject ?: return@forEach
                val id = obj.strOrNull("id") ?: return@forEach
                val subtype = obj.objOrNull("attributes")?.strOrNull("subtype") ?: return@forEach
                put(id, subtype)
            }
        }

    private suspend fun fetchSelfUser(accessToken: String): Triple<String, String, String?>? {
        val root = baseClient.executeJsonObject(
            url = "$apiEdgeUrl/users?filter[self]=true",
            json = json,
            headers = mapOf(
                "Authorization" to "Bearer $accessToken",
                "Accept" to VND_API_JSON_MEDIA_TYPE
            )
        ).getOrNull() ?: return null
        val user = root.arrOrNull("data")?.firstOrNull() as? JsonObject ?: return null
        val id = user.strOrNull("id") ?: return null
        val attr = user.objOrNull("attributes")
        val name = attr?.strOrNull("name") ?: attr?.strOrNull("slug") ?: "Kitsu User"
        val avatar = attr?.objOrNull("avatar")?.let { it.strOrNull("medium") ?: it.strOrNull("original") }
        return Triple(id, name, avatar)
    }

    private suspend fun refreshAccessToken(current: TrackerTokenBundle): TrackerTokenBundle? {
        val refreshToken = current.refreshToken?.takeIf { it.isNotBlank() } ?: return null
        val obj = baseClient.executeFormJsonObject(
            url = oauthTokenUrl,
            json = json,
            formParams = listOf(
                "grant_type" to "refresh_token",
                "refresh_token" to refreshToken,
                "client_id" to PUBLIC_CLIENT_ID,
                "client_secret" to PUBLIC_CLIENT_SECRET
            ),
            headers = mapOf("Accept" to "application/json")
        ).getOrNull() ?: return null
        val newAccess = obj.strOrNull("access_token") ?: return null
        val expiresIn = obj.intOrNull("expires_in")?.toLong() ?: 2_592_000L
        return current.copy(
            accessToken = newAccess,
            refreshToken = obj.strOrNull("refresh_token") ?: refreshToken,
            expiresAtEpochSec = (Clock.System.now().toEpochMilliseconds() / 1000L) + expiresIn
        )
    }

    private suspend fun requireUserId(): Pair<TrackerTokenBundle, String> {
        val token = tokenStore.loadToken(provider) ?: throw IllegalStateException("Kitsu account is not connected.")
        val userId = token.userId?.takeIf { it.isNotBlank() } ?: fetchSelfUser(token.accessToken)?.first
            ?: throw IllegalStateException("Unable to determine Kitsu user ID.")
        return token to userId
    }

    private fun toKitsuStatus(status: TrackerLibraryStatus): String = when (status) {
        TrackerLibraryStatus.CURRENT, TrackerLibraryStatus.REPEATING -> "current"
        TrackerLibraryStatus.COMPLETED -> "completed"
        TrackerLibraryStatus.PAUSED -> "on_hold"
        TrackerLibraryStatus.DROPPED -> "dropped"
        TrackerLibraryStatus.PLANNED -> "planned"
    }

    private fun fromKitsuStatus(raw: String?): TrackerLibraryStatus = when (raw?.lowercase()) {
        "completed" -> TrackerLibraryStatus.COMPLETED
        "on_hold" -> TrackerLibraryStatus.PAUSED
        "dropped" -> TrackerLibraryStatus.DROPPED
        "planned" -> TrackerLibraryStatus.PLANNED
        else -> TrackerLibraryStatus.CURRENT
    }

    private companion object {
        const val PUBLIC_CLIENT_ID = "dd031b32d2f56c990b1425efe6c42ad847e7fe3ab46bf1299f05ecd856bdb7dd"
        const val PUBLIC_CLIENT_SECRET = "54d7307928f63414defd96399fc31ba847961ceaecef3a5fd93144e960c0e151"
        const val DEFAULT_OAUTH_TOKEN_URL = "https://kitsu.app/api/oauth/token"
        const val DEFAULT_EDGE_URL = "https://kitsu.app/api/edge"
    }
}
