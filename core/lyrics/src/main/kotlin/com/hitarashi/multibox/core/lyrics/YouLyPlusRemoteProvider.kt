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
import java.util.Locale

class YouLyPlusRemoteProvider(
    private val httpClient: OkHttpClient,
    private val mirrorBaseUrls: List<String> = DEFAULT_MIRRORS
) : RemoteLyricsProvider {

    override val id: LyricsProviderId = LyricsProviderId.YOULY_PLUS

    override suspend fun fetchCandidates(
        query: LyricsTrackQuery,
        limit: Int
    ): List<RemoteLyricsCandidate> {
        val cleanTitle = query.title.trim()
        val cleanArtist = query.artist.trim()
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) return emptyList()
        val cleanAlbum = query.album?.trim().orEmpty()

        val cleanIsrc = query.isrc?.trim()?.uppercase()?.takeIf { it.isNotBlank() }

        val ttmlHit = fetchFromMirrors(TTML_PATH, cleanTitle, cleanArtist, cleanAlbum, query.durationSeconds, cleanIsrc) { body ->
            val trimmed = body.trim()
            val candidate = when {
                trimmed.startsWith("<") -> trimmed
                else -> runCatching {
                    LyricsHttpSupport.json.decodeFromString<YouLyPlusTtmlResponse>(body).ttml?.trim()
                }.getOrNull()
            }
            candidate?.takeIf { it.isNotBlank() && LyricsHttpSupport.looksLikeTtml(it) }
                ?.let { raw -> raw to LyricsTimingTier.WORD_SYNCED }
        }
        if (ttmlHit != null) {
            return listOf(
                RemoteLyricsCandidate(
                    providerId = id,
                    providerDisplayName = id.displayName,
                    rawLyrics = ttmlHit.first,
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = cleanAlbum.takeIf { it.isNotBlank() },
                    durationSeconds = query.durationSeconds.takeIf { it > 0 },
                    providerUrl = ttmlHit.third,
                    timingHint = ttmlHit.second
                )
            )
        }

        val lrcHit = fetchFromMirrors(LYRICS_PATH, cleanTitle, cleanArtist, cleanAlbum, query.durationSeconds, cleanIsrc) { body ->
            val decoded = runCatching {
                LyricsHttpSupport.json.decodeFromString<YouLyPlusLyricsResponse>(body)
            }.getOrNull() ?: return@fetchFromMirrors null
            val text = decoded.toLyricsText() ?: return@fetchFromMirrors null
            val tier = when {
                decoded.type.equals("Word", ignoreCase = true) && decoded.hasSyllables() -> LyricsTimingTier.WORD_SYNCED
                decoded.lyrics.any { it.time != null } -> LyricsTimingTier.LINE_SYNCED
                else -> LyricsTimingTier.PLAIN
            }
            text to tier
        } ?: return emptyList()

        return listOf(
            RemoteLyricsCandidate(
                providerId = id,
                providerDisplayName = id.displayName,
                rawLyrics = lrcHit.first,
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum.takeIf { it.isNotBlank() },
                durationSeconds = query.durationSeconds.takeIf { it > 0 },
                providerUrl = lrcHit.third,
                timingHint = lrcHit.second
            )
        )
    }

    private suspend fun fetchFromMirrors(
        path: String,
        title: String,
        artist: String,
        album: String,
        durationSeconds: Int,
        isrc: String? = null,
        decode: (String) -> Pair<String, LyricsTimingTier>?
    ): Triple<String, LyricsTimingTier, String>? {
        var lastError: IOException? = null
        var anyNonErrorMiss = false

        for (baseUrl in mirrorBaseUrls) {
            val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
            val urlBuilder = (normalizedBase + path).toHttpUrl().newBuilder()
                .addQueryParameter("title", title)
                .addQueryParameter("artist", artist)
            if (album.isNotBlank()) urlBuilder.addQueryParameter("album", album)
            if (durationSeconds > 0) urlBuilder.addQueryParameter("duration", durationSeconds.toString())
            if (!isrc.isNullOrBlank()) urlBuilder.addQueryParameter("isrc", isrc)

            val response = try {
                httpClient.getText(
                    url = urlBuilder.build(),
                    headers = mapOf("Accept" to "application/json")
                )
            } catch (io: IOException) {
                lastError = io
                continue
            }

            if (response.code == 404 || response.code == 204) {
                anyNonErrorMiss = true
                continue
            }
            if (!response.isSuccessful) {
                if (response.code >= 500 || response.code == 429) {
                    lastError = IOException("YouLyPlus HTTP ${response.code} on $normalizedBase")
                } else {
                    anyNonErrorMiss = true
                }
                continue
            }

            val parsed = decode(response.body)
            if (parsed != null) {
                return Triple(parsed.first, parsed.second, normalizedBase.trimEnd('/'))
            }
            anyNonErrorMiss = true
        }

        if (!anyNonErrorMiss && lastError != null) {
            throw lastError
        }
        return null
    }

    @Serializable
    private data class YouLyPlusTtmlResponse(val ttml: String? = null)

    @Serializable
    private data class YouLyPlusLyricsResponse(
        val type: String? = null,
        val lyrics: List<YouLyPlusLine> = emptyList()
    ) {
        fun hasSyllables(): Boolean =
            lyrics.any { line -> line.syllabus.orEmpty().any { !it.text.isNullOrBlank() && it.time != null } }

        fun toLyricsText(): String? {
            if (lyrics.isEmpty()) return null
            val timedLines = lyrics.filter { it.time != null }
            if (timedLines.isNotEmpty()) {
                return timedLines.joinToString("\n") { line ->
                    buildString {
                        append(formatLrcTimestamp(line.time ?: 0L, bracketed = true))
                        val syllables = line.syllabus.orEmpty().filter { !it.text.isNullOrBlank() && it.time != null }
                        if (type.equals("Word", ignoreCase = true) && syllables.isNotEmpty()) {
                            syllables.forEach { syllable ->
                                append(formatLrcTimestamp(syllable.time ?: 0L, bracketed = false))
                                append(syllable.text.orEmpty())
                            }
                        } else {
                            append(line.text.orEmpty())
                        }
                    }
                }.takeIf { it.isNotBlank() }
            }
            return lyrics
                .mapNotNull { it.text?.trim() }
                .filter { it.isNotBlank() }
                .joinToString("\n")
                .takeIf { it.isNotBlank() }
        }
    }

    @Serializable
    private data class YouLyPlusLine(
        val time: Long? = null,
        val duration: Long? = null,
        val text: String? = null,
        val syllabus: List<YouLyPlusSyllable>? = null
    )

    @Serializable
    private data class YouLyPlusSyllable(
        val time: Long? = null,
        val duration: Long? = null,
        val text: String? = null,
        val isBackground: Boolean = false
    )

    companion object {
        private const val TTML_PATH = "v1/ttml/get"
        private const val LYRICS_PATH = "v2/lyrics/get"
        val DEFAULT_MIRRORS = listOf(
            "https://lyricsplus.binimum.org/",
            "https://lyricsplus.prjktla.my.id/",
            "https://lyricsplus.prjktla.workers.dev/",
            "https://lyricsplus.atomix.one/",
            "https://lyricsplus-seven.vercel.app/"
        )

        private fun formatLrcTimestamp(timeMs: Long, bracketed: Boolean): String {
            val safeTime = timeMs.coerceAtLeast(0L)
            val minutes = safeTime / 60000L
            val seconds = (safeTime % 60000L) / 1000L
            val millis = safeTime % 1000L
            val timestamp = String.format(Locale.US, "%02d:%02d.%03d", minutes, seconds, millis)
            return if (bracketed) "[$timestamp]" else "<$timestamp>"
        }
    }
}
