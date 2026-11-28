/*
 * ArchiveTune (2026)
 * Derived from Rukamori — github.com/rukamori (GPL-3.0)
 * Adapted for Multibox's shared OkHttp pipeline.
 */
package com.hitarashi.multibox.core.lyrics

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.io.IOException
import java.text.Normalizer
import kotlin.math.abs

class LrcRedRemoteProvider(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val userAgent: String = DEFAULT_USER_AGENT
) : RemoteLyricsProvider {

    override val id: LyricsProviderId = LyricsProviderId.LRC_RED

    override suspend fun fetchCandidates(
        query: LyricsTrackQuery,
        limit: Int
    ): List<RemoteLyricsCandidate> {
        val queryTitle = query.title.trim()
        val queryArtist = query.artist.trim()
        if (queryTitle.isBlank() || queryArtist.isBlank()) return emptyList()

        val cleanIsrc = query.isrc?.trim()?.uppercase()
        if (cleanIsrc != null && isrcRegex.matches(cleanIsrc)) {
            fetchTtmlByIsrc(cleanIsrc)?.let { ttml ->
                return listOf(
                    RemoteLyricsCandidate(
                        providerId = id,
                        providerDisplayName = id.displayName,
                        rawLyrics = ttml,
                        title = queryTitle,
                        artist = queryArtist,
                        album = query.album,
                        durationSeconds = query.durationSeconds.takeIf { it > 0 },
                        providerUrl = "https://lrc.red",
                        timingHint = LyricsTimingTier.WORD_SYNCED,
                        matchScore = 110
                    )
                )
            }
        }

        val cleanedTitle = cleanTitle(queryTitle)
        val searchUrl = "${baseUrl}search.json".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$cleanedTitle ${primaryArtist(queryArtist)}".trim())
            .build()

        val searchRes = httpClient.getText(
            url = searchUrl,
            headers = mapOf(
                "User-Agent" to userAgent,
                "Accept" to "application/json"
            )
        )
        if (searchRes.code == 404 || searchRes.code == 204) return emptyList()
        if (!searchRes.isSuccessful) {
            if (searchRes.code >= 500 || searchRes.code == 429) {
                throw IOException("lrc.red HTTP ${searchRes.code}")
            }
            return emptyList()
        }

        val hits = runCatching {
            LyricsHttpSupport.json.decodeFromString<SearchResponse>(searchRes.body).hits
        }.getOrDefault(emptyList())

        val wantedTitle = normalize(cleanedTitle)
        val wantedArtists = splitArtists(queryArtist)
        if (wantedTitle.isEmpty() || wantedArtists.isEmpty()) return emptyList()

        val ranked = hits.asSequence()
            .filter { isrcRegex.matches(it.isrc) }
            .mapNotNull { hit ->
                val tScore = titleScore(wantedTitle, normalize(cleanTitle(hit.title)))
                if (tScore == 0 || !artistMatches(wantedArtists, hit.artist)) return@mapNotNull null
                val delta = if (query.durationSeconds > 0 && hit.duration != null) {
                    abs(hit.duration - query.durationSeconds)
                } else {
                    null
                }
                if (delta != null && delta > MAX_DURATION_DELTA_SECONDS) return@mapNotNull null
                RankedHit(hit, tScore, delta ?: Double.MAX_VALUE)
            }
            .sortedWith(
                compareByDescending<RankedHit> { it.titleScore }
                    .thenBy { it.hit.byModel }
                    .thenBy { it.durationDelta }
            )
            .map { it.hit }
            .distinctBy { it.isrc }
            .take(limit.coerceIn(1, MAX_RESULTS))
            .toList()

        if (ranked.isEmpty()) return emptyList()

        val candidates = mutableListOf<RemoteLyricsCandidate>()
        for (hit in ranked) {
            val ttml = fetchTtmlByIsrc(hit.isrc) ?: continue

            candidates += RemoteLyricsCandidate(
                providerId = id,
                providerDisplayName = id.displayName,
                rawLyrics = ttml,
                title = hit.title,
                artist = hit.artist,
                durationSeconds = hit.duration?.toInt(),
                providerUrl = "https://lrc.red",
                timingHint = LyricsTimingTier.WORD_SYNCED,
                matchScore = hit.let { 90 + (if (!it.byModel) 10 else 0) }
            )
        }
        return candidates
    }

    private suspend fun fetchTtmlByIsrc(isrc: String): String? {
        val ttmlRes = try {
            httpClient.getText(
                url = "${baseUrl}s/$isrc.ttml".toHttpUrl(),
                headers = mapOf(
                    "User-Agent" to userAgent,
                    "Accept" to "application/ttml+xml, application/xml, text/xml"
                )
            )
        } catch (_: IOException) {
            return null
        }
        if (!ttmlRes.isSuccessful) return null
        val ttml = ttmlRes.body.trim()
        return ttml.takeIf { LyricsHttpSupport.looksLikeTtml(it) }
    }

    private fun titleScore(wanted: String, candidate: String): Int = when {
        candidate.isEmpty() -> 0
        candidate == wanted -> 2
        candidate.contains(wanted) || wanted.contains(candidate) -> 1
        else -> 0
    }

    private fun artistMatches(wantedArtists: List<String>, candidateArtist: String): Boolean {
        val candidates = splitArtists(candidateArtist)
        val joinedCandidate = normalize(candidateArtist)
        return wantedArtists.any { wanted ->
            joinedCandidate.contains(wanted) ||
                candidates.any { candidate -> candidate.contains(wanted) || wanted.contains(candidate) }
        }
    }

    private fun primaryArtist(artist: String): String =
        artist.split(artistSeparatorRegex).firstOrNull { it.isNotBlank() }?.trim() ?: artist

    private fun splitArtists(artist: String): List<String> =
        artist.split(artistSeparatorRegex).map(::normalize).filter { it.isNotEmpty() }.distinct()

    private fun cleanTitle(title: String): String =
        title
            .replace(bracketRegex, "")
            .replace(featuringRegex, "")
            .substringBefore(" - ")
            .trim()
            .ifEmpty { title.trim() }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKD)
            .replace(diacriticsRegex, "")
            .lowercase()
            .replace(nonWordRegex, "")

    private data class RankedHit(
        val hit: SearchHit,
        val titleScore: Int,
        val durationDelta: Double
    )

    @Serializable
    private data class SearchResponse(val hits: List<SearchHit> = emptyList())

    @Serializable
    private data class SearchHit(
        val isrc: String,
        val title: String,
        val artist: String,
        val duration: Double? = null,
        val byModel: Boolean = false
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://lrc.red/"
        private const val DEFAULT_USER_AGENT = "Multibox/1.0 (+https://github.com/hitarashi/multibox)"
        private const val MAX_DURATION_DELTA_SECONDS = 3.0
        private const val MAX_RESULTS = 3

        private val isrcRegex = Regex("^[A-Z0-9]{12}$")
        private val bracketRegex = Regex("""\s*[(\[【][^)\]】]*[)\]】]""")
        private val featuringRegex = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
        private val artistSeparatorRegex =
            Regex("""\s*(?:,|&|/|\band\b|\bx\b|\bwith\b|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)
        private val nonWordRegex = Regex("""[^\p{L}\p{N}]+""")
        private val diacriticsRegex = Regex("""\p{Mn}+""")
    }
}
