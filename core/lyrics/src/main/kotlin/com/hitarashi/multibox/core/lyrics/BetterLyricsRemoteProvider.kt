/*
 * ArchiveTune (2026)
 * Derived from Rukamori — github.com/rukamori (GPL-3.0)
 * Adapted for Multibox's shared OkHttp pipeline.
 */
package com.hitarashi.multibox.core.lyrics

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.io.IOException

class BetterLyricsRemoteProvider(
    private val httpClient: OkHttpClient,
    override val id: LyricsProviderId = LyricsProviderId.BETTER_LYRICS,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val endpoints: List<String> = when (id) {
        LyricsProviderId.BETTER_LYRICS_PORTATO -> listOf("qq/getLyrics")
        else -> listOf("getLyrics", "kugou/getLyrics")
    }
) : RemoteLyricsProvider {

    override suspend fun fetchCandidates(
        query: LyricsTrackQuery,
        limit: Int
    ): List<RemoteLyricsCandidate> {
        val cleanTitle = query.title.trim()
        val cleanArtist = query.artist.trim()
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) return emptyList()
        val cleanAlbum = query.album?.trim().orEmpty()

        val candidates = mutableListOf<RemoteLyricsCandidate>()
        var lastNetworkError: IOException? = null

        for (endpoint in endpoints) {
            if (candidates.size >= limit) break
            val urlBuilder = "$baseUrl$endpoint".toHttpUrl().newBuilder()
                .addQueryParameter("s", cleanTitle)
                .addQueryParameter("a", cleanArtist)
            if (cleanAlbum.isNotBlank()) urlBuilder.addQueryParameter("al", cleanAlbum)
            if (query.durationSeconds > 0) urlBuilder.addQueryParameter("d", query.durationSeconds.toString())

            val response = try {
                httpClient.getText(urlBuilder.build())
            } catch (io: IOException) {
                lastNetworkError = io
                continue
            }

            if (response.code == 404 || response.code == 204) continue
            if (!response.isSuccessful) {
                if (response.code >= 500 || response.code == 429) {
                    lastNetworkError = IOException("BetterLyrics HTTP ${response.code} on $endpoint")
                }
                continue
            }

            val decoded = decodeLyrics(response.body) ?: continue
            val content = decoded.content.trim().takeIf { it.isNotEmpty() } ?: continue
            candidates += RemoteLyricsCandidate(
                providerId = id,
                providerDisplayName = id.displayName,
                rawLyrics = content,
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum.takeIf { it.isNotBlank() },
                durationSeconds = query.durationSeconds.takeIf { it > 0 },
                providerUrl = id.websiteUrl,
                timingHint = if (LyricsHttpSupport.looksLikeTtml(content)) {
                    LyricsTimingTier.WORD_SYNCED
                } else {
                    LyricsTimingTier.LINE_SYNCED
                },
                matchScore = ((decoded.score ?: 0.9) * 100.0).toInt()
            )
            // First hit from primary TTML endpoint is normally best; keep secondary only if different
            if (candidates.isNotEmpty()) break
        }

        if (candidates.isEmpty() && lastNetworkError != null) {
            throw lastNetworkError
        }
        return candidates
    }

    private fun decodeLyrics(responseText: String): DecodedLyrics? {
        val raw = responseText.removePrefix("\uFEFF")
        if (raw.trimStart().startsWith("<") && LyricsHttpSupport.looksLikeTtml(raw)) {
            return DecodedLyrics(content = raw.trim(), score = null)
        }

        val root = runCatching { LyricsHttpSupport.json.parseToJsonElement(responseText) }.getOrNull() ?: return null
        val direct = runCatching {
            LyricsHttpSupport.json.decodeFromJsonElement(TtmlResponse.serializer(), root)
        }.getOrNull()
        if (direct != null && LyricsHttpSupport.looksLikeTtml(direct.ttml)) {
            return DecodedLyrics(content = direct.ttml, score = direct.score)
        }
        val nested = decodeLyricsElement(root, depth = 0) ?: return null
        return nested.copy(score = direct?.score ?: nested.score)
    }

    private fun decodeLyricsElement(element: JsonElement, depth: Int): DecodedLyrics? {
        if (depth > MAX_RESPONSE_UNWRAP_DEPTH) return null
        return when (element) {
            is JsonObject -> {
                val score = (element["score"] as? JsonPrimitive)?.doubleOrNull
                val payload = element["ttml"]
                    ?: element["lyrics"]
                    ?: element["data"]
                    ?: element["result"]
                    ?: element["response"]
                    ?: return null
                val decoded = decodeLyricsElement(payload, depth + 1) ?: return null
                decoded.copy(score = score ?: decoded.score)
            }
            is JsonPrimitive -> {
                val content = element.contentOrNull ?: return null
                when {
                    LyricsHttpSupport.looksLikeTtml(content) -> DecodedLyrics(content = content, score = null)
                    depth < MAX_RESPONSE_UNWRAP_DEPTH -> {
                        val nested = runCatching { LyricsHttpSupport.json.parseToJsonElement(content) }.getOrNull()
                            ?: return null
                        decodeLyricsElement(nested, depth + 1)
                    }
                    else -> null
                }
            }
            else -> null
        }
    }

    private data class DecodedLyrics(val content: String, val score: Double?)

    @Serializable
    private data class TtmlResponse(
        val ttml: String = "",
        val score: Double? = null
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://lyrics-api.boidu.dev/"
        private const val MAX_RESPONSE_UNWRAP_DEPTH = 2
    }
}
