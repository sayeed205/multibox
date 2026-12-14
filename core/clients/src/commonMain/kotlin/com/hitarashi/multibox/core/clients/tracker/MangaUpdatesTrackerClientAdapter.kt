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
import com.hitarashi.multibox.core.clients.internal.VND_API_JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.doubleOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.formatOneDecimal
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.longOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.utils.platformIoDispatcher
import io.ktor.client.HttpClient
import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.math.floor

/**
 * Authenticated MangaUpdates REST v1 client adapted from `aniyomi`:
 * Session token login (`PUT /v1/account/login`), Readings list progress/volume push,
 * two-way list pull, wish-list plan sync, series rating sync, and public Bayesian ratings.
 */
class MangaUpdatesTrackerClientAdapter internal constructor(
    private val httpClient: HttpClient,
    private val tokenStore: TrackerTokenStore,
    private val json: Json,
    private val baseApiUrl: String
) : MediaScrobbleClient {

    constructor(
        httpClient: HttpClient,
        tokenStore: TrackerTokenStore,
        json: Json
    ) : this(httpClient = httpClient, tokenStore = tokenStore, json = json, baseApiUrl = DEFAULT_API_URL)

    override val provider: MediaTrackerProvider = MediaTrackerProvider.MANGAUPDATES

    private val _authState = MutableStateFlow<TrackerAuthState>(TrackerAuthState.Disconnected)
    override val authState: StateFlow<TrackerAuthState> = _authState.asStateFlow()

    suspend fun restoreSession() {
        val token = tokenStore.loadToken(provider)
        _authState.value = if (token != null) {
            TrackerAuthState.Connected(username = token.username ?: "MangaUpdates User", avatarUrl = token.avatarUrl)
        } else {
            TrackerAuthState.Disconnected
        }
    }

    override suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String =
        throw UnsupportedOperationException("MangaUpdates uses username & password login.")

    override suspend fun completeAuthorization(
        callbackUriOrCode: String,
        config: TrackerOAuthClientConfig
    ): Result<TrackerAuthState> =
        Result.failure(UnsupportedOperationException("Use signInWithPassword for MangaUpdates."))

    override suspend fun signInWithPassword(credentials: TrackerPasswordCredentials): Result<TrackerAuthState> =
        withContext(platformIoDispatcher) {
            runCatching {
                val payload = buildJsonObject {
                    put("username", credentials.username.trim())
                    put("password", credentials.password)
                }.toString()
                val obj = httpClient.executeJsonObject(
                    url = "$baseApiUrl/account/login",
                    json = json,
                    method = HttpMethod.Put,
                    headers = mapOf("User-Agent" to TRACKER_USER_AGENT, "Accept" to "application/json"),
                    bodyText = payload,
                    contentType = VND_API_JSON_MEDIA_TYPE,
                    retryOn429 = true
                ).getOrThrow()
                val ctx = obj.objOrNull("context") ?: error("Missing session context in MangaUpdates login response")
                val sessionToken = ctx.strOrNull("session_token") ?: error("Missing session_token in MangaUpdates response")
                val uid = ctx.longOrNull("uid")?.toString()
                val bundle = TrackerTokenBundle(
                    accessToken = sessionToken,
                    username = credentials.username.trim(),
                    userId = uid
                )
                tokenStore.saveToken(provider, bundle)
                val state = TrackerAuthState.Connected(username = bundle.username ?: "MangaUpdates User")
                _authState.value = state
                state
            }
        }

    override suspend fun logout(): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val token = tokenStore.loadToken(provider)
            if (token != null) {
                runCatching {
                    httpClient.executeText(
                        url = "$baseApiUrl/account/logout",
                        method = HttpMethod.Post,
                        headers = mapOf("Authorization" to "Bearer ${token.accessToken}"),
                        bodyText = "",
                        contentType = VND_API_JSON_MEDIA_TYPE,
                        retryOn429 = true
                    )
                }
            }
            tokenStore.clearToken(provider)
            _authState.value = TrackerAuthState.Disconnected
        }
    }

    override suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit> = Result.success(Unit)
    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = Result.success(emptyList())

    override suspend fun scrobbleReading(event: ReadingScrobbleEvent): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val token = requireToken()
            val muId = event.ids.mu?.trim()?.toLongOrNull()
                ?: throw IllegalArgumentException("Reading lacks MangaUpdates series ID.")
            val chapters = floor(event.chapterNumber.toDouble()).toInt().coerceAtLeast(1)
            val listId = if (event.totalChapters != null && chapters >= event.totalChapters) LIST_COMPLETE else LIST_READING
            upsertSeriesProgress(
                accessToken = token.accessToken,
                seriesId = muId,
                listId = listId,
                chapter = chapters,
                volume = event.volumeNumber
            )
        }
    }

    override suspend fun pullReadingHistory(): Result<List<RemoteReadEntry>> = withContext(platformIoDispatcher) {
        runCatching {
            val token = requireToken()
            val entries = mutableListOf<RemoteReadEntry>()
            val listTargets = listOf(
                LIST_READING to TrackerLibraryStatus.CURRENT,
                LIST_COMPLETE to TrackerLibraryStatus.COMPLETED,
                LIST_WISH to TrackerLibraryStatus.PLANNED,
                LIST_ON_HOLD to TrackerLibraryStatus.PAUSED,
                LIST_UNFINISHED to TrackerLibraryStatus.DROPPED
            )
            for ((listId, mappedStatus) in listTargets) {
                val root = httpClient.executeJsonObject(
                    url = "$baseApiUrl/lists/$listId/search",
                    json = json,
                    method = HttpMethod.Post,
                    headers = mapOf(
                        "Authorization" to "Bearer ${token.accessToken}",
                        "Accept" to "application/json"
                    ),
                    bodyText = "{\"perpage\":100,\"page\":1}",
                    contentType = VND_API_JSON_MEDIA_TYPE,
                    retryOn429 = true
                ).getOrNull() ?: continue
                for (elem in root.arrOrNull("results").orEmpty()) {
                    val rec = (elem as? JsonObject)?.objOrNull("record") ?: continue
                    val seriesId = rec.objOrNull("series")?.longOrNull("id")?.toString() ?: continue
                    val statusObj = rec.objOrNull("status")
                    val chapter = statusObj?.intOrNull("chapter") ?: 0
                    val volume = statusObj?.intOrNull("volume")
                    val updatedAt = rec.objOrNull("time_added")?.longOrNull("timestamp") ?: 0L
                    entries += RemoteReadEntry(
                        ids = MediaExternalIds(mu = seriesId),
                        type = ReadingMediaType.MANGA,
                        chaptersRead = chapter.toFloat(),
                        volumesRead = volume,
                        status = mappedStatus,
                        updatedAtEpochSec = updatedAt
                    )
                }
            }
            entries
        }
    }

    override suspend fun pushReadingHistory(entries: List<RemoteReadEntry>): Result<Int> = withContext(platformIoDispatcher) {
        runCatching {
            val token = requireToken()
            var pushed = 0
            for (entry in entries) {
                val muId = entry.ids.mu?.trim()?.toLongOrNull() ?: continue
                upsertSeriesProgress(
                    accessToken = token.accessToken,
                    seriesId = muId,
                    listId = toMuListId(entry.status),
                    chapter = entry.chaptersRead.toInt().coerceAtLeast(0),
                    volume = entry.volumesRead
                )
                pushed++
            }
            pushed
        }
    }

    override suspend fun syncReadingPlan(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        planned: Boolean
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val token = requireToken()
            val muId = ids.mu?.trim()?.toLongOrNull() ?: return@runCatching
            if (planned) {
                upsertSeriesProgress(token.accessToken, muId, LIST_WISH, chapter = 0, volume = null)
            } else {
                httpClient.executeText(
                    url = "$baseApiUrl/lists/series/delete",
                    method = HttpMethod.Post,
                    headers = mapOf("Authorization" to "Bearer ${token.accessToken}"),
                    bodyText = "[$muId]",
                    contentType = VND_API_JSON_MEDIA_TYPE,
                    retryOn429 = true
                ).getOrThrow()
            }
            Unit
        }
    }

    override suspend fun pushReadingRating(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val token = requireToken()
            val muId = ids.mu?.trim()?.toLongOrNull() ?: return@runCatching
            val score = ratingOutOfTen?.takeIf { it > 0 }?.coerceIn(1, 10)
            if (score != null) {
                val body = buildJsonObject { put("rating", score.toDouble()) }.toString()
                httpClient.executeText(
                    url = "$baseApiUrl/series/$muId/rating",
                    method = HttpMethod.Put,
                    headers = mapOf("Authorization" to "Bearer ${token.accessToken}"),
                    bodyText = body,
                    contentType = VND_API_JSON_MEDIA_TYPE,
                    retryOn429 = true
                ).getOrThrow()
            } else {
                httpClient.executeText(
                    url = "$baseApiUrl/series/$muId/rating",
                    method = HttpMethod.Delete,
                    headers = mapOf("Authorization" to "Bearer ${token.accessToken}"),
                    retryOn429 = true
                ).getOrThrow()
            }
            Unit
        }
    }

    override suspend fun fetchPublicReadingRatings(
        type: ReadingMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> {
        val muId = ids.mu?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val obj = httpClient.executeJsonObject(
            url = "$baseApiUrl/series/$muId",
            json = json,
            headers = mapOf("Accept" to "application/json"),
            retryOn429 = true
        ).getOrNull() ?: return emptyList()
        val rating = (obj.doubleOrNull("bayesian_rating") ?: obj.doubleOrNull("rating"))?.toFloat() ?: return emptyList()
        return listOf(
            MediaProviderRating(
                provider = "mangaupdates",
                scoreText = formatOneDecimal(rating.toDouble()),
                normalizedTenScale = rating,
                pageUrl = "https://www.mangaupdates.com/series/$muId"
            )
        )
    }

    private suspend fun upsertSeriesProgress(
        accessToken: String,
        seriesId: Long,
        listId: Int,
        chapter: Int,
        volume: Int?
    ) {
        val updatePayload = buildJsonArray {
            addJsonObject {
                putJsonObject("series") { put("id", seriesId) }
                put("list_id", listId)
                putJsonObject("status") {
                    put("chapter", chapter)
                    if (volume != null && volume >= 0) put("volume", volume)
                }
            }
        }.toString()
        val headers = mapOf(
            "Authorization" to "Bearer $accessToken",
            "Accept" to "application/json"
        )
        val updateResult = httpClient.executeText(
            url = "$baseApiUrl/lists/series/update",
            method = HttpMethod.Post,
            headers = headers,
            bodyText = updatePayload,
            contentType = VND_API_JSON_MEDIA_TYPE,
            retryOn429 = true
        )
        if (updateResult.isFailure) {
            val addPayload = buildJsonArray {
                addJsonObject {
                    putJsonObject("series") { put("id", seriesId) }
                    put("list_id", listId)
                }
            }.toString()
            httpClient.executeText(
                url = "$baseApiUrl/lists/series",
                method = HttpMethod.Post,
                headers = headers,
                bodyText = addPayload,
                contentType = VND_API_JSON_MEDIA_TYPE,
                retryOn429 = true
            ).getOrThrow()
            httpClient.executeText(
                url = "$baseApiUrl/lists/series/update",
                method = HttpMethod.Post,
                headers = headers,
                bodyText = updatePayload,
                contentType = VND_API_JSON_MEDIA_TYPE,
                retryOn429 = true
            ).getOrThrow()
        }
    }

    private suspend fun requireToken(): TrackerTokenBundle =
        tokenStore.loadToken(provider) ?: throw IllegalStateException("MangaUpdates account is not connected.")

    private fun toMuListId(status: TrackerLibraryStatus): Int = when (status) {
        TrackerLibraryStatus.CURRENT, TrackerLibraryStatus.REPEATING -> LIST_READING
        TrackerLibraryStatus.COMPLETED -> LIST_COMPLETE
        TrackerLibraryStatus.PLANNED -> LIST_WISH
        TrackerLibraryStatus.PAUSED -> LIST_ON_HOLD
        TrackerLibraryStatus.DROPPED -> LIST_UNFINISHED
    }

    private companion object {
        const val DEFAULT_API_URL = "https://api.mangaupdates.com/v1"
        const val LIST_READING = 0
        const val LIST_WISH = 1
        const val LIST_COMPLETE = 2
        const val LIST_UNFINISHED = 3
        const val LIST_ON_HOLD = 4
    }
}
