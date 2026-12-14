package com.hitarashi.multibox.core.clients.music

import com.hitarashi.multibox.core.clients.ListenBrainzClient
import com.hitarashi.multibox.core.clients.ListenBrainzEndpoints
import com.hitarashi.multibox.core.clients.ListenBrainzListenPayload
import com.hitarashi.multibox.core.clients.ListenBrainzProfileStats
import com.hitarashi.multibox.core.clients.ListenBrainzSubmitResult
import com.hitarashi.multibox.core.clients.ListenBrainzTrackMetadata
import com.hitarashi.multibox.core.clients.buildListenBrainzProfileStats
import com.hitarashi.multibox.core.clients.internal.HttpRawResponse
import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.executeRaw
import com.hitarashi.multibox.core.clients.internal.runSuspendCatching
import com.hitarashi.multibox.utils.platformIoDispatcher
import io.ktor.client.HttpClient
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.appendPathSegments
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ListenBrainzClientAdapter internal constructor(
    private val httpClient: HttpClient,
    private val json: Json = DEFAULT_JSON
) : ListenBrainzClient {

    constructor(httpClient: HttpClient) : this(httpClient = httpClient, json = DEFAULT_JSON)

    override suspend fun validateToken(token: String, serverUrl: String?): Result<String> =
        withContext(platformIoDispatcher) {
            runSuspendCatching {
                val url = buildUrl(serverUrl, "1", "validate-token")
                val res = httpClient.executeRaw(
                    url = url.toString(),
                    headers = mapOf(
                        "Authorization" to "Token $token",
                        "Accept" to "application/json"
                    )
                )
                if (!res.isSuccessful) {
                    throw IllegalStateException("Token rejected by ListenBrainz (HTTP ${res.code})")
                }
                val parsed = json.decodeFromString<TokenValidationDto>(res.body)
                if (!parsed.valid) {
                    throw IllegalStateException("Token rejected by ListenBrainz")
                }
                // Maloja's validate-token replies without a user_name; treat empty string as connected.
                parsed.userName.orEmpty()
            }
        }

    override suspend fun fetchProfileStats(
        token: String,
        userName: String,
        serverUrl: String?
    ): ListenBrainzProfileStats? = withContext(platformIoDispatcher) {
        if (userName.isBlank()) return@withContext null
        val auth = "Token $token"

        val listenCount = runSuspendCatching {
            val url = buildUrl(serverUrl, "1", "user", userName, "listen-count")
            val res = httpClient.executeRaw(
                url = url.toString(),
                headers = mapOf("Authorization" to auth)
            )
            if (!res.isSuccessful) null
            else json.decodeFromString<ListenCountResponseDto>(res.body).payload?.count
        }.getOrNull()

        val playingNowTuple: Pair<Boolean, ListenBrainzTrackMetadata?> = runSuspendCatching {
            val url = buildUrl(serverUrl, "1", "user", userName, "playing-now")
            val res = httpClient.executeRaw(
                url = url.toString(),
                headers = mapOf("Authorization" to auth)
            )
            if (!res.isSuccessful) {
                false to null
            } else {
                val first = json.decodeFromString<PlayingNowResponseDto>(res.body)
                    .payload?.listens?.firstOrNull()?.trackMetadata
                true to first?.let {
                    ListenBrainzTrackMetadata(
                        artistName = it.artistName,
                        trackName = it.trackName,
                        releaseName = it.releaseName
                    )
                }
            }
        }.getOrElse { false to null }

        buildListenBrainzProfileStats(
            listenCount = listenCount,
            playingNowAvailable = playingNowTuple.first,
            nowPlaying = playingNowTuple.second
        )
    }

    override suspend fun submitListens(
        token: String,
        listens: List<ListenBrainzListenPayload>,
        serverUrl: String?
    ): ListenBrainzSubmitResult {
        val submission = SubmissionDto(
            listenType = "import",
            payload = listens.map { item ->
                ListenDto(
                    listenedAt = item.listenedAtSec,
                    trackMetadata = item.trackMetadata.toDto()
                )
            }
        )
        return postSubmission(token, serverUrl, submission)
    }

    override suspend fun submitPlayingNow(
        token: String,
        track: ListenBrainzTrackMetadata,
        serverUrl: String?
    ): ListenBrainzSubmitResult {
        val submission = SubmissionDto(
            listenType = "playing_now",
            payload = listOf(
                ListenDto(
                    listenedAt = null,
                    trackMetadata = track.toDto()
                )
            )
        )
        return postSubmission(token, serverUrl, submission)
    }

    private suspend fun postSubmission(
        token: String,
        serverUrl: String?,
        submission: SubmissionDto
    ): ListenBrainzSubmitResult = withContext(platformIoDispatcher) {
        runSuspendCatching {
            val url = buildUrl(serverUrl, "1", "submit-listens")
            val payload = json.encodeToString(submission)
            val res = httpClient.executeRaw(
                url = url.toString(),
                method = HttpMethod.Post,
                headers = mapOf(
                    "Authorization" to "Token $token",
                    "Accept" to "application/json"
                ),
                bodyText = payload,
                contentType = JSON_MEDIA_TYPE
            )
            when {
                res.isSuccessful -> ListenBrainzSubmitResult.Success
                res.code == 401 -> ListenBrainzSubmitResult.AuthFailed
                res.code == 400 -> ListenBrainzSubmitResult.InvalidPayload
                res.code == 429 -> ListenBrainzSubmitResult.TransientError(
                    retryAfterSeconds = res.retryAfterSeconds()
                )
                else -> ListenBrainzSubmitResult.TransientError()
            }
        }.getOrElse {
            ListenBrainzSubmitResult.TransientError()
        }
    }

    private fun buildUrl(serverUrl: String?, vararg segments: String): Url {
        val defaultUrl = URLBuilder(ListenBrainzEndpoints.DEFAULT_BASE_URL).apply {
            appendPathSegments(segments.toList())
        }.build()
        val custom = serverUrl?.let(ListenBrainzEndpoints::parseBaseUrl)
        return ListenBrainzEndpoints.rewrite(defaultUrl, custom)
    }

    private fun HttpRawResponse.retryAfterSeconds(): Long? =
        header("Retry-After")?.toLongOrNull()
            ?: header("X-RateLimit-Reset-In")?.toLongOrNull()

    private fun ListenBrainzTrackMetadata.toDto(): TrackMetadataDto = TrackMetadataDto(
        artistName = artistName,
        trackName = trackName,
        releaseName = releaseName,
        additionalInfo = AdditionalInfoDto(
            mediaPlayer = mediaPlayer,
            submissionClient = submissionClient,
            durationMs = durationMs,
            recordingMbid = recordingMbid
        )
    )

    @Serializable
    private data class SubmissionDto(
        @SerialName("listen_type") val listenType: String,
        @SerialName("payload") val payload: List<ListenDto>
    )

    @Serializable
    private data class ListenDto(
        @SerialName("listened_at") val listenedAt: Long? = null,
        @SerialName("track_metadata") val trackMetadata: TrackMetadataDto
    )

    @Serializable
    private data class TrackMetadataDto(
        @SerialName("artist_name") val artistName: String,
        @SerialName("track_name") val trackName: String,
        @SerialName("release_name") val releaseName: String? = null,
        @SerialName("additional_info") val additionalInfo: AdditionalInfoDto? = null
    )

    @Serializable
    private data class AdditionalInfoDto(
        @SerialName("media_player") val mediaPlayer: String? = null,
        @SerialName("submission_client") val submissionClient: String? = null,
        @SerialName("duration_ms") val durationMs: Long? = null,
        @SerialName("recording_mbid") val recordingMbid: String? = null
    )

    @Serializable
    private data class TokenValidationDto(
        @SerialName("valid") val valid: Boolean = false,
        @SerialName("user_name") val userName: String? = null
    )

    @Serializable
    private data class ListenCountResponseDto(
        @SerialName("payload") val payload: ListenCountPayloadDto? = null
    )

    @Serializable
    private data class ListenCountPayloadDto(
        @SerialName("count") val count: Long = 0L
    )

    @Serializable
    private data class PlayingNowResponseDto(
        @SerialName("payload") val payload: PlayingNowPayloadDto? = null
    )

    @Serializable
    private data class PlayingNowPayloadDto(
        @SerialName("listens") val listens: List<PlayingNowListenDto> = emptyList()
    )

    @Serializable
    private data class PlayingNowListenDto(
        @SerialName("track_metadata") val trackMetadata: TrackMetadataDto
    )

    companion object {
        private val DEFAULT_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = false
        }
    }
}
