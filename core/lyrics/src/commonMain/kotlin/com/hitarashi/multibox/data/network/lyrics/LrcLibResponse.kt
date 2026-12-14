package com.hitarashi.multibox.data.network.lyrics

import kotlinx.serialization.Serializable

/**
 * Represents the response from the LRCLIB API.
 * Contains the song's lyrics in both plain and synced formats.
 */
@Serializable
data class LrcLibResponse(
    val id: Int,
    val name: String,
    val artistName: String,
    val albumName: String,
    val duration: Double,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val lyricsfile: String? = null,
) {
    val hasSyncedContent: Boolean
        get() = !lyricsfile.isNullOrBlank() || !syncedLyrics.isNullOrBlank()

    fun preferredLyricsContent(): String? =
        LyricsfileParser.toEnhancedLrc(lyricsfile)
            ?: syncedLyrics?.takeIf { it.isNotBlank() }
            ?: plainLyrics?.takeIf { it.isNotBlank() }
}
