/*
 * ArchiveTune (2026) / ViMusic
 * Derived from Rukamori — github.com/rukamori (GPL-3.0)
 * Adapted for Multibox's shared OkHttp pipeline.
 */
package com.hitarashi.multibox.core.lyrics

import io.ktor.client.HttpClient
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs
import kotlin.math.min

class KuGouRemoteProvider(
    private val httpClient: HttpClient,
    private val songSearchBaseUrl: String = DEFAULT_SONG_SEARCH_URL,
    private val lyricsBaseUrl: String = DEFAULT_LYRICS_BASE_URL
) : RemoteLyricsProvider {

    override val id: LyricsProviderId = LyricsProviderId.KUGOU

    override suspend fun fetchCandidates(
        query: LyricsTrackQuery,
        limit: Int
    ): List<RemoteLyricsCandidate> {
        val cleanTitle = normalizeTitle(query.title.trim())
        val cleanArtist = normalizeArtist(query.artist.trim())
        if (cleanTitle.isBlank()) return emptyList()
        val keyword = if (cleanArtist.isBlank()) cleanTitle else "$cleanTitle - $cleanArtist"

        val candidates = mutableListOf<RemoteLyricsCandidate>()
        val seenIds = mutableSetOf<Long>()

        val songs = searchSongs(keyword)
        for (song in songs) {
            if (candidates.size >= limit) break
            if (query.durationSeconds > 0 && abs(song.duration - query.durationSeconds) > DURATION_TOLERANCE) {
                continue
            }
            val lyricMatch = searchLyrics(hash = song.hash).firstOrNull() ?: continue
            if (!seenIds.add(lyricMatch.id)) continue
            val content = downloadLyricsText(lyricMatch.id, lyricMatch.accesskey) ?: continue
            candidates += RemoteLyricsCandidate(
                providerId = id,
                providerDisplayName = id.displayName,
                rawLyrics = content,
                title = query.title,
                artist = query.artist,
                durationSeconds = song.duration,
                providerUrl = id.websiteUrl,
                timingHint = LyricsTimingTier.LINE_SYNCED
            )
        }

        if (candidates.size < limit) {
            val fallbackMatches = searchLyrics(keyword = keyword, durationSec = query.durationSeconds)
            for (lyricMatch in fallbackMatches) {
                if (candidates.size >= limit) break
                if (!seenIds.add(lyricMatch.id)) continue
                val content = downloadLyricsText(lyricMatch.id, lyricMatch.accesskey) ?: continue
                candidates += RemoteLyricsCandidate(
                    providerId = id,
                    providerDisplayName = id.displayName,
                    rawLyrics = content,
                    title = query.title,
                    artist = query.artist,
                    durationSeconds = (lyricMatch.duration / 1000L).toInt().takeIf { it > 0 },
                    providerUrl = id.websiteUrl,
                    timingHint = LyricsTimingTier.LINE_SYNCED
                )
            }
        }

        return candidates
    }

    private suspend fun searchSongs(keyword: String): List<SongInfo> {
        val url = LyricsHttpSupport.buildUrl(
            "${songSearchBaseUrl}api/v3/search/song",
            "version" to "9108",
            "plat" to "0",
            "pagesize" to PAGE_SIZE.toString(),
            "showtype" to "0",
            "keyword" to keyword
        )
        val res = httpClient.getText(url)
        if (!res.isSuccessful) {
            if (res.code >= 500 || res.code == 429) throw IOException("KuGou search HTTP ${res.code}")
            return emptyList()
        }
        return runCatching {
            LyricsHttpSupport.json.decodeFromString<SearchSongResponse>(res.body).data.info
        }.getOrDefault(emptyList())
    }

    private suspend fun searchLyrics(
        hash: String? = null,
        keyword: String? = null,
        durationSec: Int = -1
    ): List<LyricCandidate> {
        val queryParams = buildList {
            add("ver" to "1")
            add("man" to "yes")
            add("client" to "pc")
            if (!hash.isNullOrBlank()) add("hash" to hash)
            if (!keyword.isNullOrBlank()) add("keyword" to keyword)
            if (durationSec > 0) add("duration" to (durationSec * 1000).toString())
        }
        val url = LyricsHttpSupport.buildUrl("${lyricsBaseUrl}search", *queryParams.toTypedArray())

        val res = httpClient.getText(url)
        if (!res.isSuccessful) return emptyList()
        return runCatching {
            LyricsHttpSupport.json.decodeFromString<SearchLyricsResponse>(res.body).candidates
        }.getOrDefault(emptyList())
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun downloadLyricsText(id: Long, accessKey: String): String? {
        val url = LyricsHttpSupport.buildUrl(
            "${lyricsBaseUrl}download",
            "fmt" to "lrc",
            "charset" to "utf8",
            "client" to "pc",
            "ver" to "1",
            "id" to id.toString(),
            "accesskey" to accessKey
        )
        val res = httpClient.getText(url)
        if (!res.isSuccessful) return null
        val encoded = runCatching {
            LyricsHttpSupport.json.decodeFromString<DownloadLyricsResponse>(res.body).content
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null

        val raw = runCatching {
            Base64.decode(encoded).decodeToString()
        }.getOrNull() ?: return null
        return normalizeKuGouLrc(raw).takeIf { it.isNotBlank() }
    }

    private fun normalizeKuGouLrc(raw: String): String =
        raw.replace("&apos;", "'")
            .lines()
            .filter { line -> ACCEPTED_REGEX.matches(line) }
            .let { lines ->
                if (lines.isEmpty()) return@let ""
                var headCutLine = 0
                for (i in min(HEAD_CUT_LIMIT, lines.lastIndex) downTo 0) {
                    if (BANNED_REGEX.matches(lines[i])) {
                        headCutLine = i + 1
                        break
                    }
                }
                val filteredLines = lines.drop(headCutLine)
                var tailCutLine = 0
                for (i in min(lines.size - HEAD_CUT_LIMIT, lines.lastIndex) downTo 0) {
                    val idx = lines.lastIndex - i
                    if (idx in filteredLines.indices && BANNED_REGEX.matches(lines[idx])) {
                        tailCutLine = i + 1
                        break
                    }
                }
                filteredLines.dropLast(tailCutLine).joinToString("\n")
            }

    private fun normalizeTitle(title: String): String =
        title.replace("\\(.*\\)".toRegex(), "")
            .replace("（.*）".toRegex(), "")
            .replace("「.*」".toRegex(), "")
            .replace("『.*』".toRegex(), "")
            .replace("<.*>".toRegex(), "")
            .replace("《.*》".toRegex(), "")
            .replace("〈.*〉".toRegex(), "")
            .replace("＜.*＞".toRegex(), "")
            .trim()

    private fun normalizeArtist(artist: String): String =
        artist.replace(", ", "、")
            .replace(" & ", "、")
            .replace(".", "")
            .replace("和", "、")
            .replace("\\(.*\\)".toRegex(), "")
            .replace("（.*）".toRegex(), "")
            .trim()

    @Serializable
    private data class SearchSongResponse(val data: SearchSongData = SearchSongData())

    @Serializable
    private data class SearchSongData(val info: List<SongInfo> = emptyList())

    @Serializable
    private data class SongInfo(val duration: Int = 0, val hash: String = "")

    @Serializable
    private data class SearchLyricsResponse(val candidates: List<LyricCandidate> = emptyList())

    @Serializable
    private data class LyricCandidate(
        val id: Long,
        @SerialName("product_from") val productFrom: String = "",
        val duration: Long = 0L,
        val accesskey: String = ""
    )

    @Serializable
    private data class DownloadLyricsResponse(val content: String = "")

    companion object {
        const val DEFAULT_SONG_SEARCH_URL = "https://mobileservice.kugou.com/"
        const val DEFAULT_LYRICS_BASE_URL = "https://lyrics.kugou.com/"
        private const val PAGE_SIZE = 8
        private const val HEAD_CUT_LIMIT = 30
        private const val DURATION_TOLERANCE = 8
        private val ACCEPTED_REGEX = Regex("""\[(\d\d):(\d\d)\.(\d{2,3})\].*""")
        private val BANNED_REGEX = Regex(""".+].+[:：].+""")
    }
}
