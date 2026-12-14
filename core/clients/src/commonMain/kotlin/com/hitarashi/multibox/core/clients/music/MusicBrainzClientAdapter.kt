package com.hitarashi.multibox.core.clients.music

import com.hitarashi.multibox.core.clients.MusicBrainzClient
import com.hitarashi.multibox.core.clients.MusicBrainzMatch
import com.hitarashi.multibox.core.clients.MusicBrainzUserAgentProvider
import com.hitarashi.multibox.core.clients.internal.buildUrl
import com.hitarashi.multibox.core.clients.internal.executeRaw
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.utils.platformIoDispatcher
import io.ktor.client.HttpClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs
import kotlin.time.DurationUnit
import kotlin.time.TimeSource

class MusicBrainzClientAdapter internal constructor(
    private val httpClient: HttpClient,
    private val userAgentProvider: MusicBrainzUserAgentProvider,
    private val json: Json = DEFAULT_JSON
) : MusicBrainzClient {

    constructor(
        httpClient: HttpClient,
        userAgentProvider: MusicBrainzUserAgentProvider
    ) : this(
        httpClient = httpClient,
        userAgentProvider = userAgentProvider,
        json = DEFAULT_JSON
    )

    private val requestMutex = Mutex()
    private val timeSource = TimeSource.Monotonic
    private var lastRequestMark: TimeSource.Monotonic.ValueTimeMark? = null

    override suspend fun searchRecording(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long?
    ): List<MusicBrainzMatch> = withContext(platformIoDispatcher) {
        requestMutex.withLock {
            lastRequestMark?.let { mark ->
                val elapsed = mark.elapsedNow().toLong(DurationUnit.MILLISECONDS)
                if (elapsed in 0 until MIN_REQUEST_INTERVAL_MS) {
                    delay(MIN_REQUEST_INTERVAL_MS - elapsed)
                }
            }
            lastRequestMark = timeSource.markNow()

            val query = buildRecordingQuery(title, artist, album)
            val url = buildUrl(
                baseUrl = API_ROOT,
                pathSegments = listOf("recording"),
                queryParams = listOf(
                    "query" to query,
                    "fmt" to "json",
                    "limit" to MAX_RESULTS.toString()
                )
            )
            val response = httpClient.executeRaw(
                url = url,
                headers = mapOf(
                    "User-Agent" to userAgentProvider.userAgent(),
                    "Accept" to "application/json"
                )
            )
            if (!response.isSuccessful) {
                throw IOException("MusicBrainz returned HTTP ${response.code}")
            }
            val root = json.parseToJsonElement(response.body) as? JsonObject
                ?: JsonObject(emptyMap())
            parseSearchResponse(
                root = root,
                expectedTitle = title,
                expectedArtist = artist,
                expectedAlbum = album,
                expectedDurationMs = durationMs
            )
        }
    }

    companion object {
        private const val API_ROOT = "https://musicbrainz.org/ws/2/"
        private const val MAX_RESULTS = 8
        private const val MIN_REQUEST_INTERVAL_MS = 1_100L
        private val DEFAULT_JSON = Json { ignoreUnknownKeys = true; isLenient = true }

        private val LUCENE_SPECIAL_CHARS = setOf(
            '+', '-', '&', '|', '!', '(', ')', '{', '}', '[', ']', '^', '"', '~', '*', '?', ':', '\\', '/'
        )

        fun buildRecordingQuery(title: String, artist: String, album: String?): String {
            val terms = mutableListOf(
                "recording:\"${escapeLucene(title)}\"",
                "artist:\"${escapeLucene(artist)}\""
            )
            album?.takeIf { it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true) }
                ?.let { terms += "release:\"${escapeLucene(it)}\"" }
            return terms.joinToString(" AND ")
        }

        private fun escapeLucene(value: String): String = buildString(value.length) {
            value.trim().forEach { char ->
                if (char in LUCENE_SPECIAL_CHARS) append('\\')
                append(char)
            }
        }

        fun parseSearchResponse(
            root: JsonObject,
            expectedTitle: String,
            expectedArtist: String,
            expectedAlbum: String?,
            expectedDurationMs: Long?
        ): List<MusicBrainzMatch> {
            val recordings = root["recordings"] as? JsonArray ?: return emptyList()
            return recordings.mapNotNull { elem ->
                val recording = elem as? JsonObject ?: return@mapNotNull null
                val recordingId = recording.strOrNull("id") ?: return@mapNotNull null
                val title = recording.strOrNull("title") ?: return@mapNotNull null
                val credits = recording["artist-credit"] as? JsonArray
                val artist = artistCreditName(credits).ifBlank { "Unknown Artist" }
                val firstArtist = (credits?.firstOrNull() as? JsonObject)?.get("artist") as? JsonObject
                val artistId = firstArtist?.strOrNull("id")
                val release = chooseRelease(recording["releases"] as? JsonArray, expectedAlbum)
                val releaseId = release?.strOrNull("id")
                val album = release?.strOrNull("title") ?: expectedAlbum.orEmpty()
                val date = recording.strOrNull("first-release-date")
                    ?: release?.strOrNull("date")
                    ?: ""
                val year = date.take(4).toIntOrNull() ?: 0
                val duration = recording["length"]?.jsonPrimitive?.longOrNull?.takeIf { it >= 0L }
                val baseScore = recording["score"]?.jsonPrimitive?.intOrNull ?: 0
                val adjusted = adjustedScore(
                    baseScore = baseScore,
                    resultTitle = title,
                    resultArtist = artist,
                    resultAlbum = album,
                    resultDurationMs = duration,
                    expectedTitle = expectedTitle,
                    expectedArtist = expectedArtist,
                    expectedAlbum = expectedAlbum,
                    expectedDurationMs = expectedDurationMs
                )
                MusicBrainzMatch(
                    recordingId = recordingId,
                    releaseId = releaseId,
                    artistId = artistId,
                    title = title,
                    artist = artist,
                    album = album,
                    year = year,
                    durationMs = duration,
                    score = adjusted,
                    disambiguation = recording.strOrNull("disambiguation")
                )
            }.sortedByDescending { it.score }
        }

        private fun artistCreditName(credits: JsonArray?): String {
            if (credits == null) return ""
            return buildString {
                for (elem in credits) {
                    val credit = elem as? JsonObject ?: continue
                    val name = credit.strOrNull("name")
                        ?: (credit["artist"] as? JsonObject)?.strOrNull("name")
                        ?: ""
                    append(name)
                    append(credit["joinphrase"]?.jsonPrimitive?.contentOrNull.orEmpty())
                }
            }
        }

        private fun chooseRelease(releases: JsonArray?, expectedAlbum: String?): JsonObject? {
            if (releases == null || releases.isEmpty()) return null
            val candidates = releases.mapNotNull { it as? JsonObject }
            val expected = normalize(expectedAlbum.orEmpty())
            return candidates.maxByOrNull { release ->
                var score = 0
                if (normalize(release.strOrNull("title").orEmpty()) == expected && expected.isNotBlank()) score += 10
                if (release.strOrNull("status").equals("Official", ignoreCase = true)) score += 2
                if (!release.strOrNull("date").isNullOrBlank()) score += 1
                score
            }
        }

        private fun adjustedScore(
            baseScore: Int,
            resultTitle: String,
            resultArtist: String,
            resultAlbum: String,
            resultDurationMs: Long?,
            expectedTitle: String,
            expectedArtist: String,
            expectedAlbum: String?,
            expectedDurationMs: Long?
        ): Int {
            var score = baseScore
            if (normalize(resultTitle) == normalize(expectedTitle)) score += 8
            if (normalize(resultArtist) == normalize(expectedArtist)) score += 8
            if (!expectedAlbum.isNullOrBlank() && normalize(resultAlbum) == normalize(expectedAlbum)) score += 6
            if (resultDurationMs != null && expectedDurationMs != null) {
                val delta = abs(resultDurationMs - expectedDurationMs)
                score += when {
                    delta <= 2_000L -> 8
                    delta <= 5_000L -> 4
                    delta >= 30_000L -> -12
                    else -> 0
                }
            }
            return score.coerceIn(0, 100)
        }

        private fun normalize(value: String): String =
            value.lowercase().filter(Char::isLetterOrDigit)
    }
}
