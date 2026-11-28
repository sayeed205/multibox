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

class UnisonRemoteProvider(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL
) : RemoteLyricsProvider {

    override val id: LyricsProviderId = LyricsProviderId.UNISON

    override suspend fun fetchCandidates(
        query: LyricsTrackQuery,
        limit: Int
    ): List<RemoteLyricsCandidate> {
        val cleanTitle = query.title.trim()
        val cleanArtist = query.artist.trim()
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) return emptyList()

        val results = mutableListOf<RemoteLyricsCandidate>()
        val seenIds = mutableSetOf<Long>()

        val exactEntry = fetchSingle(cleanTitle, cleanArtist, query.album, query.durationSeconds)
        if (exactEntry != null && seenIds.add(exactEntry.id)) {
            exactEntry.toCandidate(cleanTitle, cleanArtist, query.album, query.durationSeconds)?.let { results += it }
        }

        if (results.size < limit) {
            val searched = fetchSearchList(cleanTitle, cleanArtist, query.album, query.durationSeconds, limit)
            for (entry in searched) {
                if (results.size >= limit) break
                if (!seenIds.add(entry.id)) continue
                entry.toCandidate(cleanTitle, cleanArtist, query.album, query.durationSeconds)?.let { results += it }
            }
        }

        return results
    }

    private suspend fun fetchSingle(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int
    ): UnisonEntry? {
        val builder = "${baseUrl}lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("song", title)
            .addQueryParameter("artist", artist)
        album?.trim()?.takeIf { it.isNotEmpty() }?.let { builder.addQueryParameter("album", it) }
        if (durationSeconds > 0) builder.addQueryParameter("duration", durationSeconds.toString())

        val res = httpClient.getText(builder.build())
        if (res.code == 404 || res.code == 204) return null
        if (!res.isSuccessful) {
            if (res.code >= 500 || res.code == 429) throw IOException("Unison HTTP ${res.code}")
            return null
        }
        val parsed = runCatching {
            LyricsHttpSupport.json.decodeFromString<UnisonResponse>(res.body)
        }.getOrNull() ?: return null
        return if (parsed.success) parsed.data else null
    }

    private suspend fun fetchSearchList(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int,
        limit: Int
    ): List<UnisonEntry> {
        val builder = "${baseUrl}lyrics/search".toHttpUrl().newBuilder()
            .addQueryParameter("song", title)
            .addQueryParameter("artist", artist)
            .addQueryParameter("limit", limit.coerceIn(1, MAX_RESULTS).toString())
        album?.trim()?.takeIf { it.isNotEmpty() }?.let { builder.addQueryParameter("album", it) }
        if (durationSeconds > 0) builder.addQueryParameter("duration", durationSeconds.toString())

        val res = httpClient.getText(builder.build())
        if (res.code == 404 || res.code == 204) return emptyList()
        if (!res.isSuccessful) return emptyList()
        val parsed = runCatching {
            LyricsHttpSupport.json.decodeFromString<UnisonListResponse>(res.body)
        }.getOrNull() ?: return emptyList()
        return if (parsed.success) parsed.data.orEmpty() else emptyList()
    }

    private fun UnisonEntry.toCandidate(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int
    ): RemoteLyricsCandidate? {
        if (hidden) return null
        val body = lyrics?.takeIf { it.isNotBlank() } ?: return null
        val submitterName = submitter?.displayName?.trim()?.takeIf { it.isNotEmpty() }
        val keyId = submitter?.keyId?.trim()?.takeIf { it.isNotEmpty() }
        val tier = when {
            syncType.equals("WORD", ignoreCase = true) ||
                syncType.equals("syllable", ignoreCase = true) ||
                LyricsHttpSupport.looksLikeTtml(body) -> LyricsTimingTier.WORD_SYNCED
            syncType.equals("LINE", ignoreCase = true) || format.equals("lrc", ignoreCase = true) -> LyricsTimingTier.LINE_SYNCED
            else -> LyricsTimingTier.PLAIN
        }
        return RemoteLyricsCandidate(
            providerId = idProvider,
            providerDisplayName = submitterName?.let { "${idProvider.displayName} - $it" } ?: idProvider.displayName,
            rawLyrics = body,
            title = title,
            artist = artist,
            album = album,
            durationSeconds = durationSeconds.takeIf { it > 0 },
            providerUrl = "${baseUrl}lyrics/$id",
            author = submitterName,
            authorUrl = keyId?.let { "${baseUrl}u/$it" },
            timingHint = tier
        )
    }

    private val idProvider: LyricsProviderId get() = LyricsProviderId.UNISON

    @Serializable
    private data class UnisonSubmitter(
        val keyId: String? = null,
        val displayName: String? = null
    )

    @Serializable
    private data class UnisonEntry(
        val id: Long,
        val lyrics: String? = null,
        val format: String? = null,
        val syncType: String? = null,
        val hidden: Boolean = false,
        val submitter: UnisonSubmitter? = null
    )

    @Serializable
    private data class UnisonResponse(
        val success: Boolean = false,
        val data: UnisonEntry? = null
    )

    @Serializable
    private data class UnisonListResponse(
        val success: Boolean = false,
        val data: List<UnisonEntry>? = null
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://unison.betterlyrics.org/"
        private const val MAX_RESULTS = 5
    }
}
