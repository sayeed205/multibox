/*
 * ArchiveTune (2026)
 * Derived from Rukamori — github.com/rukamori (GPL-3.0)
 * Adapted for Multibox's shared OkHttp pipeline.
 */
package com.hitarashi.multibox.core.lyrics

import io.ktor.client.HttpClient
import io.ktor.http.parseUrl
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs

class BinimumRemoteProvider(
    private val httpClient: HttpClient,
    private val lookupUrl: String = DEFAULT_LOOKUP_URL,
    private val allowHttpInTests: Boolean = false
) : RemoteLyricsProvider {

    override val id: LyricsProviderId = LyricsProviderId.BINIMUM

    override suspend fun fetchCandidates(
        query: LyricsTrackQuery,
        limit: Int
    ): List<RemoteLyricsCandidate> {
        val cleanTitle = query.title.trim()
        val cleanArtist = query.artist.trim()
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) return emptyList()
        val cleanAlbum = query.album?.trim().orEmpty()

        val queryParams = buildList {
            add("track" to cleanTitle)
            add("artist" to cleanArtist)
            if (cleanAlbum.isNotBlank()) add("album" to cleanAlbum)
            if (query.durationSeconds > 0) add("duration" to query.durationSeconds.toString())
        }
        val requestUrl = LyricsHttpSupport.buildUrl(lookupUrl, *queryParams.toTypedArray())

        val lookupRes = httpClient.getText(
            url = requestUrl,
            headers = mapOf("Accept" to "application/json")
        )
        if (lookupRes.code == 404 || lookupRes.code == 204) return emptyList()
        if (!lookupRes.isSuccessful) {
            if (lookupRes.code >= 500 || lookupRes.code == 429) {
                throw IOException("Binimum HTTP ${lookupRes.code}")
            }
            return emptyList()
        }

        val matches = runCatching {
            LyricsHttpSupport.json.decodeFromString<LookupResponse>(lookupRes.body).results
        }.getOrDefault(emptyList())
            .sortedWith(
                compareByDescending<TrackMatch> { it.timingType == "word" }
                    .thenBy {
                        if (query.durationSeconds > 0 && it.duration != null) {
                            abs(it.duration - query.durationSeconds)
                        } else {
                            Double.MAX_VALUE
                        }
                    }
            )
            .distinctBy { it.lyricsUrl }
            .take(limit.coerceAtLeast(1))

        if (matches.isEmpty()) return emptyList()

        val candidates = mutableListOf<RemoteLyricsCandidate>()
        for (match in matches) {
            val targetUrl = parseUrl(match.lyricsUrl) ?: continue
            val scheme = targetUrl.protocol.name.lowercase()
            val validScheme = scheme == "https" || (allowHttpInTests && scheme == "http")
            if (!validScheme || targetUrl.host.isBlank()) continue

            val ttmlRes = try {
                httpClient.getText(
                    url = match.lyricsUrl,
                    headers = mapOf("Accept" to "application/ttml+xml, application/xml, text/xml")
                )
            } catch (_: IOException) {
                continue
            }
            if (!ttmlRes.isSuccessful) continue
            val ttml = ttmlRes.body.trim()
            if (ttml.isEmpty()) continue

            candidates += RemoteLyricsCandidate(
                providerId = id,
                providerDisplayName = id.displayName,
                rawLyrics = ttml,
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum.takeIf { it.isNotBlank() },
                durationSeconds = match.duration?.toInt() ?: query.durationSeconds.takeIf { it > 0 },
                providerUrl = id.websiteUrl,
                timingHint = if (match.timingType.equals("word", ignoreCase = true) ||
                    LyricsHttpSupport.looksLikeTtml(ttml)
                ) {
                    LyricsTimingTier.WORD_SYNCED
                } else {
                    LyricsTimingTier.LINE_SYNCED
                }
            )
        }
        return candidates
    }

    @Serializable
    private data class LookupResponse(val results: List<TrackMatch> = emptyList())

    @Serializable
    private data class TrackMatch(
        val lyricsUrl: String,
        @SerialName("timing_type") val timingType: String? = null,
        val duration: Double? = null
    )

    companion object {
        const val DEFAULT_LOOKUP_URL = "https://lyrics-api.binimum.org/"
    }
}
