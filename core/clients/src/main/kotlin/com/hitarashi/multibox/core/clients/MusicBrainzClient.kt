package com.hitarashi.multibox.core.clients

data class MusicBrainzMatch(
    val recordingId: String,
    val releaseId: String?,
    val artistId: String?,
    val title: String,
    val artist: String,
    val album: String,
    val year: Int,
    val durationMs: Long?,
    val score: Int,
    val disambiguation: String?
)

/**
 * Provides the User-Agent string sent to MusicBrainz (their API requires a descriptive app UA).
 */
fun interface MusicBrainzUserAgentProvider {
    fun userAgent(): String
}

/**
 * Deep-module interface for MusicBrainz recording search and tag matching with rate-limit
 * compliance (<= 1 req/s).
 */
interface MusicBrainzClient {
    suspend fun searchRecording(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long?
    ): List<MusicBrainzMatch>
}
