package com.hitarashi.multibox.core.clients.tracker

import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.RemoteWatchlistEntry
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerOAuthClientConfig
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.RateLimitRetryInterceptor
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.metadata.AniListMetadataAdapter
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Authenticated AniList GraphQL client adapted from `aniyomiorg/aniyomi`'s `AnilistApi`:
 * OAuth token management, `Viewer` lookup, `SaveMediaListEntry` progress/completion sync,
 * and `MediaListCollection` history pull.
 */
@Singleton
class AniListTrackerClientAdapter @Inject constructor(
    baseClient: OkHttpClient,
    private val tokenStore: TrackerTokenStore,
    private val aniListMetadata: AniListMetadataAdapter,
    private val json: Json
) : MediaScrobbleClient {

    override val provider: MediaTrackerProvider = MediaTrackerProvider.ANILIST

    private val _authState = MutableStateFlow<TrackerAuthState>(TrackerAuthState.Disconnected)
    override val authState: StateFlow<TrackerAuthState> = _authState.asStateFlow()

    private val authClient: OkHttpClient = baseClient.newBuilder()
        .addInterceptor(RateLimitRetryInterceptor())
        .build()

    suspend fun restoreSession() {
        val token = tokenStore.loadToken(provider)
        _authState.value = if (token != null) {
            TrackerAuthState.Connected(username = token.username ?: "AniList User", avatarUrl = token.avatarUrl)
        } else {
            TrackerAuthState.Disconnected
        }
    }

    override suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String {
        val responseType = if (config.clientSecret.isBlank()) "token" else "code"
        return buildString {
            append("https://anilist.co/api/v2/oauth/authorize?client_id=")
            append(URLEncoder.encode(config.clientId, "UTF-8"))
            append("&response_type=").append(responseType)
            if (config.redirectUri.isNotBlank() && responseType == "code") {
                append("&redirect_uri=").append(URLEncoder.encode(config.redirectUri, "UTF-8"))
            }
        }
    }

    override suspend fun completeAuthorization(
        callbackUriOrCode: String,
        config: TrackerOAuthClientConfig
    ): Result<TrackerAuthState> = withContext(Dispatchers.IO) {
        runCatching {
            val implicitToken = extractFragmentOrParam(callbackUriOrCode, "access_token")
            val accessToken = if (!implicitToken.isNullOrBlank()) {
                implicitToken
            } else {
                val code = extractFragmentOrParam(callbackUriOrCode, "code") ?: callbackUriOrCode.trim()
                val payload = buildJsonObject {
                    put("grant_type", "authorization_code")
                    put("client_id", config.clientId)
                    put("client_secret", config.clientSecret)
                    put("redirect_uri", config.redirectUri)
                    put("code", code)
                }.toString()
                val obj = authClient.executeJsonObject(
                    Request.Builder()
                        .url("https://anilist.co/api/v2/oauth/token")
                        .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                        .header("Accept", "application/json")
                        .build(),
                    json
                ).getOrThrow()
                obj.strOrNull("access_token") ?: error("Missing access_token in AniList OAuth reply")
            }

            val viewer = fetchViewer(accessToken).getOrNull()
            val bundle = TrackerTokenBundle(
                accessToken = accessToken,
                username = viewer?.first ?: "AniList User",
                avatarUrl = viewer?.second
            )
            tokenStore.saveToken(provider, bundle)
            val state = TrackerAuthState.Connected(
                username = bundle.username ?: "AniList User",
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
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("AniList account is not connected.")
            val mediaId = resolveAniListMediaId(event.ids)
                ?: throw IllegalArgumentException("Track lacks AniList or MAL ID.")
            val progress = if (event.type == VideoMediaType.MOVIE) 1 else event.episodeNumber.coerceAtLeast(1)

            val payload = buildSaveProgressMutation(mediaId = mediaId, progress = progress)
            authClient.executeJsonObject(
                Request.Builder()
                    .url(GRAPHQL_URL)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("Accept", "application/json")
                    .build(),
                json
            ).getOrThrow()
            Unit
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("AniList account is not connected.")
            val username = token.username ?: fetchViewer(token.accessToken).getOrNull()?.first
                ?: throw IllegalStateException("Unable to determine AniList username.")

            val query = """
                query (${'$'}userName: String) {
                  MediaListCollection(userName: ${'$'}userName, type: ANIME) {
                    lists {
                      entries {
                        progress
                        updatedAt
                        status
                        media { id idMal format }
                      }
                    }
                  }
                }
            """.trimIndent()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") { put("userName", username) }
            }.toString()
            val root = authClient.executeJsonObject(
                Request.Builder()
                    .url(GRAPHQL_URL)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("Accept", "application/json")
                    .build(),
                json
            ).getOrThrow()
            parseWatchedCollection(root)
        }
    }

    internal fun buildSaveProgressMutation(mediaId: Int, progress: Int): JsonObject {
        val mutation = """
            mutation SaveEntry(${'$'}mediaId: Int, ${'$'}progress: Int, ${'$'}status: MediaListStatus) {
              SaveMediaListEntry(mediaId: ${'$'}mediaId, progress: ${'$'}progress, status: ${'$'}status) {
                id
                progress
                status
              }
            }
        """.trimIndent()
        return buildJsonObject {
            put("query", mutation)
            putJsonObject("variables") {
                put("mediaId", mediaId)
                put("progress", progress)
                put("status", "CURRENT")
            }
        }
    }

    internal fun parseWatchedCollection(root: JsonObject): List<RemoteWatchedEntry> {
        val lists = (((root["data"] as? JsonObject)
            ?.get("MediaListCollection") as? JsonObject)
            ?.get("lists") as? JsonArray).orEmpty()
        val results = mutableListOf<RemoteWatchedEntry>()
        for (listElem in lists) {
            val entries = (listElem as? JsonObject)?.get("entries") as? JsonArray ?: continue
            for (entryElem in entries) {
                val entry = entryElem as? JsonObject ?: continue
                val progress = (entry["progress"] as? JsonPrimitive)?.intOrNull ?: 0
                if (progress <= 0) continue
                val updatedAt = (entry["updatedAt"] as? JsonPrimitive)?.longOrNull ?: 0L
                val media = entry["media"] as? JsonObject ?: continue
                val alId = (media["id"] as? JsonPrimitive)?.intOrNull?.toString() ?: continue
                val malId = (media["idMal"] as? JsonPrimitive)?.intOrNull?.toString()
                val type = if (media.strOrNull("format").equals("MOVIE", true)) {
                    VideoMediaType.MOVIE
                } else {
                    VideoMediaType.ANIME
                }
                val ids = MediaExternalIds(anilist = alId, mal = malId)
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
        }
        return results
    }

    override suspend fun pullWatchlist(): Result<List<RemoteWatchlistEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.loadToken(provider)
                ?: throw IllegalStateException("AniList account is not connected.")
            val username = token.username ?: fetchViewer(token.accessToken).getOrNull()?.first
                ?: throw IllegalStateException("Unable to determine AniList username.")

            val query = """
                query (${'$'}userName: String) {
                  MediaListCollection(userName: ${'$'}userName, type: ANIME, status: PLANNING) {
                    lists {
                      entries {
                        updatedAt
                        media { id idMal format }
                      }
                    }
                  }
                }
            """.trimIndent()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") { put("userName", username) }
            }.toString()
            val root = authClient.executeJsonObject(
                Request.Builder()
                    .url(GRAPHQL_URL)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("Accept", "application/json")
                    .build(),
                json
            ).getOrThrow()
            val lists = (((root["data"] as? JsonObject)
                ?.get("MediaListCollection") as? JsonObject)
                ?.get("lists") as? JsonArray).orEmpty()
            buildList {
                for (listElem in lists) {
                    val entries = (listElem as? JsonObject)?.get("entries") as? JsonArray ?: continue
                    for (entryElem in entries) {
                        val entry = entryElem as? JsonObject ?: continue
                        val media = entry["media"] as? JsonObject ?: continue
                        val alId = (media["id"] as? JsonPrimitive)?.intOrNull?.toString() ?: continue
                        val malId = (media["idMal"] as? JsonPrimitive)?.intOrNull?.toString()
                        val updatedAt = (entry["updatedAt"] as? JsonPrimitive)?.longOrNull ?: 0L
                        val type = if (media.strOrNull("format").equals("MOVIE", true)) {
                            VideoMediaType.MOVIE
                        } else {
                            VideoMediaType.ANIME
                        }
                        add(
                            RemoteWatchlistEntry(
                                ids = MediaExternalIds(anilist = alId, mal = malId),
                                type = type,
                                addedAtEpochSec = updatedAt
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
                ?: throw IllegalStateException("AniList account is not connected.")
            val mediaId = resolveAniListMediaId(ids) ?: return@runCatching
            val mutation = """
                mutation SaveWatchlist(${'$'}mediaId: Int, ${'$'}status: MediaListStatus) {
                  SaveMediaListEntry(mediaId: ${'$'}mediaId, status: ${'$'}status) { id }
                }
            """.trimIndent()
            val payload = buildJsonObject {
                put("query", mutation)
                putJsonObject("variables") {
                    put("mediaId", mediaId)
                    put("status", if (inWatchlist) "PLANNING" else "DROPPED")
                }
            }.toString()
            authClient.executeJsonObject(
                Request.Builder()
                    .url(GRAPHQL_URL)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("Accept", "application/json")
                    .build(),
                json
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
                ?: throw IllegalStateException("AniList account is not connected.")
            val mediaId = resolveAniListMediaId(ids) ?: return@runCatching
            val mutation = """
                mutation SaveScore(${'$'}mediaId: Int, ${'$'}scoreRaw: Int) {
                  SaveMediaListEntry(mediaId: ${'$'}mediaId, scoreRaw: ${'$'}scoreRaw) { id }
                }
            """.trimIndent()
            val score100 = (ratingOutOfTen ?: 0).coerceIn(0, 10) * 10
            val payload = buildJsonObject {
                put("query", mutation)
                putJsonObject("variables") {
                    put("mediaId", mediaId)
                    put("scoreRaw", score100)
                }
            }.toString()
            authClient.executeJsonObject(
                Request.Builder()
                    .url(GRAPHQL_URL)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .header("Authorization", "Bearer ${token.accessToken}")
                    .header("Accept", "application/json")
                    .build(),
                json
            ).getOrThrow()
            Unit
        }
    }

    private fun resolveAniListMediaId(ids: MediaExternalIds): Int? {
        ids.anilist?.toIntOrNull()?.let { return it }
        val malOnly = MediaExternalIds(mal = ids.mal?.takeIf { it.isNotBlank() } ?: return null)
        return aniListMetadata.resolve(malOnly)?.anilistId?.toIntOrNull()
    }

    private fun fetchViewer(accessToken: String): Result<Pair<String, String?>> {
        val payload = buildJsonObject {
            put("query", "query { Viewer { name avatar { large } } }")
        }.toString()
        return authClient.executeJsonObject(
            Request.Builder()
                .url(GRAPHQL_URL)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .build(),
            json
        ).map { root ->
            val viewer = (root["data"] as? JsonObject)?.get("Viewer") as? JsonObject
            val name = viewer?.strOrNull("name") ?: "AniList User"
            val avatar = (viewer?.get("avatar") as? JsonObject)?.strOrNull("large")
            name to avatar
        }
    }

    private fun extractFragmentOrParam(input: String, key: String): String? =
        Regex("[?&#]$key=([^&#]+)").find(input)?.groupValues?.getOrNull(1)

    private companion object {
        const val GRAPHQL_URL = "https://graphql.anilist.co"
    }
}
