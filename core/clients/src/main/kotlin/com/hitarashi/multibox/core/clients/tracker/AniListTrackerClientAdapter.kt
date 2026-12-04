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
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.RateLimitRetryInterceptor
import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.intOrNull
import com.hitarashi.multibox.core.clients.internal.longOrNull
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.metadata.AniListMetadataAdapter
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
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.floor

/**
 * Authenticated AniList GraphQL client adapted from `aniyomiorg/aniyomi`'s `AnilistApi`:
 * OAuth token management (both implicit token & auth-code exchange), `Viewer` lookup,
 * `SaveMediaListEntry` progress/volume/completion/score sync for BOTH Anime and Manga/LN,
 * and `MediaListCollection` history & planning pull.
 */
@Singleton
class AniListTrackerClientAdapter internal constructor(
    baseClient: OkHttpClient,
    private val tokenStore: TrackerTokenStore,
    private val aniListMetadata: AniListMetadataAdapter,
    private val json: Json,
    private val graphqlUrl: String,
    private val oauthAuthorizeUrl: String,
    private val oauthTokenUrl: String
) : MediaScrobbleClient {

    @Inject
    constructor(
        baseClient: OkHttpClient,
        tokenStore: TrackerTokenStore,
        aniListMetadata: AniListMetadataAdapter,
        json: Json
    ) : this(
        baseClient = baseClient,
        tokenStore = tokenStore,
        aniListMetadata = aniListMetadata,
        json = json,
        graphqlUrl = DEFAULT_GRAPHQL_URL,
        oauthAuthorizeUrl = DEFAULT_OAUTH_AUTHORIZE_URL,
        oauthTokenUrl = DEFAULT_OAUTH_TOKEN_URL
    )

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
            append("$oauthAuthorizeUrl?client_id=")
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
            val trimmed = callbackUriOrCode.trim()
            val implicitToken = TrackerOAuthSupport.extractFragmentOrParam(trimmed, "access_token")
                ?: trimmed.takeIf { config.clientSecret.isBlank() && !trimmed.contains("://") && trimmed.length > 40 }
            val accessToken = if (!implicitToken.isNullOrBlank()) {
                implicitToken
            } else {
                val code = TrackerOAuthSupport.extractAuthCode(trimmed) ?: trimmed
                val payload = buildJsonObject {
                    put("grant_type", "authorization_code")
                    put("client_id", config.clientId)
                    put("client_secret", config.clientSecret)
                    put("redirect_uri", config.redirectUri)
                    put("code", code)
                }.toString()
                val obj = authClient.executeJsonObject(
                    Request.Builder()
                        .url(oauthTokenUrl)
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
            val token = requireToken()
            val mediaId = resolveAniListMediaId(event.ids, isReading = false)
                ?: throw IllegalArgumentException("Track lacks AniList or MAL ID.")
            val progress = if (event.type == VideoMediaType.MOVIE) 1 else event.episodeNumber.coerceAtLeast(1)

            postGraphql(token.accessToken, buildSaveProgressMutation(mediaId = mediaId, progress = progress))
            Unit
        }
    }

    override suspend fun scrobbleReading(event: ReadingScrobbleEvent): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!event.isCompleted) return@runCatching
            val token = requireToken()
            val mediaId = resolveAniListMediaId(event.ids, isReading = true)
                ?: throw IllegalArgumentException("Reading lacks AniList or MAL ID.")
            val chapterInt = floor(event.chapterNumber.toDouble()).toInt().coerceAtLeast(1)
            val status = if (event.totalChapters != null && chapterInt >= event.totalChapters) {
                "COMPLETED"
            } else {
                "CURRENT"
            }
            val payload = buildSaveReadingMutation(
                mediaId = mediaId,
                progress = chapterInt,
                progressVolumes = event.volumeNumber,
                status = status
            )
            postGraphql(token.accessToken, payload)
            Unit
        }
    }

    override suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val (token, username) = requireUsername()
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
            val root = postGraphql(token.accessToken, buildJsonObject {
                put("query", query)
                putJsonObject("variables") { put("userName", username) }
            })
            parseWatchedCollection(root)
        }
    }

    override suspend fun pullReadingHistory(): Result<List<RemoteReadEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val (token, username) = requireUsername()
            val query = """
                query (${'$'}userName: String) {
                  MediaListCollection(userName: ${'$'}userName, type: MANGA) {
                    lists {
                      entries {
                        progress
                        progressVolumes
                        score(format: POINT_10)
                        updatedAt
                        status
                        media { id idMal format countryOfOrigin }
                      }
                    }
                  }
                }
            """.trimIndent()
            val root = postGraphql(token.accessToken, buildJsonObject {
                put("query", query)
                putJsonObject("variables") { put("userName", username) }
            })
            parseReadingCollection(root)
        }
    }

    override suspend fun pushReadingHistory(entries: List<RemoteReadEntry>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            var pushed = 0
            for (entry in entries) {
                val mediaId = resolveAniListMediaId(entry.ids, isReading = true) ?: continue
                val payload = buildSaveReadingMutation(
                    mediaId = mediaId,
                    progress = entry.chaptersRead.toInt().coerceAtLeast(0),
                    progressVolumes = entry.volumesRead,
                    status = toAniListStatus(entry.status)
                )
                postGraphql(token.accessToken, payload)
                pushed++
            }
            pushed
        }
    }

    override suspend fun pullWatchlist(): Result<List<RemoteWatchlistEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val (token, username) = requireUsername()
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
            val root = postGraphql(token.accessToken, buildJsonObject {
                put("query", query)
                putJsonObject("variables") { put("userName", username) }
            })
            val lists = root.objOrNull("data")?.objOrNull("MediaListCollection")?.arrOrNull("lists").orEmpty()
            buildList {
                for (listElem in lists) {
                    val entries = (listElem as? JsonObject)?.arrOrNull("entries") ?: continue
                    for (entryElem in entries) {
                        val entry = entryElem as? JsonObject ?: continue
                        val media = entry.objOrNull("media") ?: continue
                        val alId = media.intOrNull("id")?.toString() ?: continue
                        val malId = media.intOrNull("idMal")?.toString()
                        val updatedAt = entry.longOrNull("updatedAt") ?: 0L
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
    ): Result<Unit> = syncStatusInternal(ids, isReading = false, planned = inWatchlist)

    override suspend fun syncReadingPlan(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        planned: Boolean
    ): Result<Unit> = syncStatusInternal(ids, isReading = true, planned = planned)

    override suspend fun pushRating(
        type: VideoMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = pushRatingInternal(ids, isReading = false, ratingOutOfTen = ratingOutOfTen)

    override suspend fun pushReadingRating(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = pushRatingInternal(ids, isReading = true, ratingOutOfTen = ratingOutOfTen)

    override suspend fun fetchPublicRatings(
        type: VideoMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> =
        if (type == VideoMediaType.ANIME) aniListMetadata.resolve(ids)?.providerRatings.orEmpty() else emptyList()

    override suspend fun fetchPublicReadingRatings(
        type: ReadingMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> =
        aniListMetadata.resolveReading(ids)?.providerRatings.orEmpty()

    private suspend fun syncStatusInternal(
        ids: MediaExternalIds,
        isReading: Boolean,
        planned: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val mediaId = resolveAniListMediaId(ids, isReading = isReading) ?: return@runCatching
            val mutation = """
                mutation SaveWatchlist(${'$'}mediaId: Int, ${'$'}status: MediaListStatus) {
                  SaveMediaListEntry(mediaId: ${'$'}mediaId, status: ${'$'}status) { id }
                }
            """.trimIndent()
            postGraphql(token.accessToken, buildJsonObject {
                put("query", mutation)
                putJsonObject("variables") {
                    put("mediaId", mediaId)
                    put("status", if (planned) "PLANNING" else "DROPPED")
                }
            })
            Unit
        }
    }

    private suspend fun pushRatingInternal(
        ids: MediaExternalIds,
        isReading: Boolean,
        ratingOutOfTen: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireToken()
            val mediaId = resolveAniListMediaId(ids, isReading = isReading) ?: return@runCatching
            val mutation = """
                mutation SaveScore(${'$'}mediaId: Int, ${'$'}scoreRaw: Int) {
                  SaveMediaListEntry(mediaId: ${'$'}mediaId, scoreRaw: ${'$'}scoreRaw) { id }
                }
            """.trimIndent()
            val score100 = (ratingOutOfTen ?: 0).coerceIn(0, 10) * 10
            postGraphql(token.accessToken, buildJsonObject {
                put("query", mutation)
                putJsonObject("variables") {
                    put("mediaId", mediaId)
                    put("scoreRaw", score100)
                }
            })
            Unit
        }
    }

    internal fun buildSaveProgressMutation(mediaId: Int, progress: Int): JsonObject =
        buildSaveReadingMutation(mediaId = mediaId, progress = progress, progressVolumes = null, status = "CURRENT")

    internal fun buildSaveReadingMutation(
        mediaId: Int,
        progress: Int,
        progressVolumes: Int?,
        status: String
    ): JsonObject {
        val mutation = """
            mutation SaveEntry(${'$'}mediaId: Int, ${'$'}progress: Int, ${'$'}progressVolumes: Int, ${'$'}status: MediaListStatus) {
              SaveMediaListEntry(mediaId: ${'$'}mediaId, progress: ${'$'}progress, progressVolumes: ${'$'}progressVolumes, status: ${'$'}status) {
                id
                progress
                progressVolumes
                status
              }
            }
        """.trimIndent()
        return buildJsonObject {
            put("query", mutation)
            putJsonObject("variables") {
                put("mediaId", mediaId)
                put("progress", progress)
                if (progressVolumes != null && progressVolumes > 0) {
                    put("progressVolumes", progressVolumes)
                }
                put("status", status)
            }
        }
    }

    internal fun parseWatchedCollection(root: JsonObject): List<RemoteWatchedEntry> {
        val lists = root.objOrNull("data")?.objOrNull("MediaListCollection")?.arrOrNull("lists").orEmpty()
        val results = mutableListOf<RemoteWatchedEntry>()
        for (listElem in lists) {
            val entries = (listElem as? JsonObject)?.arrOrNull("entries") ?: continue
            for (entryElem in entries) {
                val entry = entryElem as? JsonObject ?: continue
                val progress = entry.intOrNull("progress") ?: 0
                if (progress <= 0) continue
                val updatedAt = entry.longOrNull("updatedAt") ?: 0L
                val media = entry.objOrNull("media") ?: continue
                val alId = media.intOrNull("id")?.toString() ?: continue
                val malId = media.intOrNull("idMal")?.toString()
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

    internal fun parseReadingCollection(root: JsonObject): List<RemoteReadEntry> {
        val lists = root.objOrNull("data")?.objOrNull("MediaListCollection")?.arrOrNull("lists").orEmpty()
        val results = mutableListOf<RemoteReadEntry>()
        for (listElem in lists) {
            val entries = (listElem as? JsonObject)?.arrOrNull("entries") ?: continue
            for (entryElem in entries) {
                val entry = entryElem as? JsonObject ?: continue
                val progress = entry.intOrNull("progress") ?: 0
                val volumes = entry.intOrNull("progressVolumes")
                val score = entry.intOrNull("score")
                val updatedAt = entry.longOrNull("updatedAt") ?: 0L
                val status = fromAniListStatus(entry.strOrNull("status"))
                val media = entry.objOrNull("media") ?: continue
                val alId = media.intOrNull("id")?.toString() ?: continue
                val malId = media.intOrNull("idMal")?.toString()
                val country = media.strOrNull("countryOfOrigin")
                val format = media.strOrNull("format")
                val type = when {
                    format.equals("NOVEL", true) -> ReadingMediaType.LIGHT_NOVEL
                    format.equals("ONE_SHOT", true) -> ReadingMediaType.ONESHOT
                    country.equals("KR", true) -> ReadingMediaType.MANHWA
                    country.equals("CN", true) || country.equals("TW", true) -> ReadingMediaType.MANHUA
                    else -> ReadingMediaType.MANGA
                }
                results += RemoteReadEntry(
                    ids = MediaExternalIds(anilist = alId, mal = malId),
                    type = type,
                    chaptersRead = progress.toFloat(),
                    volumesRead = volumes,
                    status = status,
                    scoreOutOfTen = score?.takeIf { it > 0 },
                    updatedAtEpochSec = updatedAt
                )
            }
        }
        return results
    }

    private fun resolveAniListMediaId(ids: MediaExternalIds, isReading: Boolean): Int? {
        ids.anilist?.toIntOrNull()?.let { return it }
        val malOnly = MediaExternalIds(mal = ids.mal?.takeIf { it.isNotBlank() } ?: return null)
        return if (isReading) {
            aniListMetadata.resolveReading(malOnly)?.ids?.anilist?.toIntOrNull()
        } else {
            aniListMetadata.resolve(malOnly)?.anilistId?.toIntOrNull()
        }
    }

    private suspend fun requireToken(): TrackerTokenBundle =
        tokenStore.loadToken(provider) ?: throw IllegalStateException("AniList account is not connected.")

    private suspend fun requireUsername(): Pair<TrackerTokenBundle, String> {
        val token = requireToken()
        val username = token.username ?: fetchViewer(token.accessToken).getOrNull()?.first
            ?: throw IllegalStateException("Unable to determine AniList username.")
        return token to username
    }

    private fun postGraphql(accessToken: String, payload: JsonObject): JsonObject =
        authClient.executeJsonObject(
            Request.Builder()
                .url(graphqlUrl)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .build(),
            json
        ).getOrThrow()

    private fun fetchViewer(accessToken: String): Result<Pair<String, String?>> {
        val payload = buildJsonObject {
            put("query", "query { Viewer { name avatar { large } } }")
        }.toString()
        return authClient.executeJsonObject(
            Request.Builder()
                .url(graphqlUrl)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .build(),
            json
        ).map { root ->
            val viewer = root.objOrNull("data")?.objOrNull("Viewer")
            val name = viewer?.strOrNull("name") ?: "AniList User"
            val avatar = viewer?.objOrNull("avatar")?.strOrNull("large")
            name to avatar
        }
    }

    private fun toAniListStatus(status: TrackerLibraryStatus): String = when (status) {
        TrackerLibraryStatus.CURRENT -> "CURRENT"
        TrackerLibraryStatus.COMPLETED -> "COMPLETED"
        TrackerLibraryStatus.PAUSED -> "PAUSED"
        TrackerLibraryStatus.DROPPED -> "DROPPED"
        TrackerLibraryStatus.PLANNED -> "PLANNING"
        TrackerLibraryStatus.REPEATING -> "REPEATING"
    }

    private fun fromAniListStatus(raw: String?): TrackerLibraryStatus = when (raw?.uppercase()) {
        "COMPLETED" -> TrackerLibraryStatus.COMPLETED
        "PAUSED" -> TrackerLibraryStatus.PAUSED
        "DROPPED" -> TrackerLibraryStatus.DROPPED
        "PLANNING" -> TrackerLibraryStatus.PLANNED
        "REPEATING" -> TrackerLibraryStatus.REPEATING
        else -> TrackerLibraryStatus.CURRENT
    }

    private companion object {
        const val DEFAULT_GRAPHQL_URL = "https://graphql.anilist.co"
        const val DEFAULT_OAUTH_AUTHORIZE_URL = "https://anilist.co/api/v2/oauth/authorize"
        const val DEFAULT_OAUTH_TOKEN_URL = "https://anilist.co/api/v2/oauth/token"
    }
}
