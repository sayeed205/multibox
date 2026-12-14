package com.hitarashi.multibox.data.network.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json

class LrcLibHttpException(
    val statusCode: Int,
    override val message: String
) : Exception(message)

/**
 * KMP client contract for interacting with the LRCLIB API.
 */
interface LrcLibApiService {

    suspend fun getLyrics(
        trackName: String,
        artistName: String,
        albumName: String,
        duration: Int
    ): LrcLibResponse?

    suspend fun searchLyrics(
        query: String? = null,
        trackName: String? = null,
        artistName: String? = null,
        albumName: String? = null
    ): Array<LrcLibResponse>?
}

class KtorLrcLibApiService(
    private val httpClient: HttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = DefaultJson
) : LrcLibApiService {

    override suspend fun getLyrics(
        trackName: String,
        artistName: String,
        albumName: String,
        duration: Int
    ): LrcLibResponse? {
        val cleanBase = baseUrl.trimEnd('/')
        val response = httpClient.get("$cleanBase/api/get") {
            parameter("track_name", trackName)
            parameter("artist_name", artistName)
            parameter("album_name", albumName)
            parameter("duration", duration)
        }
        if (response.status.value == 404) return null
        if (!response.status.isSuccess()) {
            throw LrcLibHttpException(response.status.value, "LRCLIB get failed: HTTP ${response.status.value}")
        }
        val body = response.bodyAsText()
        if (body.isBlank()) return null
        return json.decodeFromString<LrcLibResponse>(body)
    }

    override suspend fun searchLyrics(
        query: String?,
        trackName: String?,
        artistName: String?,
        albumName: String?
    ): Array<LrcLibResponse>? {
        val cleanBase = baseUrl.trimEnd('/')
        val response = httpClient.get("$cleanBase/api/search") {
            query?.let { parameter("q", it) }
            trackName?.let { parameter("track_name", it) }
            artistName?.let { parameter("artist_name", it) }
            albumName?.let { parameter("album_name", it) }
        }
        if (response.status.value == 404) return null
        if (!response.status.isSuccess()) {
            throw LrcLibHttpException(response.status.value, "LRCLIB search failed: HTTP ${response.status.value}")
        }
        val body = response.bodyAsText()
        if (body.isBlank()) return null
        return json.decodeFromString<List<LrcLibResponse>>(body).toTypedArray()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://lrclib.net"

        private val DefaultJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }
    }
}
