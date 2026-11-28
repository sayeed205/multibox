package com.hitarashi.multibox.data.repository

import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.LyricsSourcePreference
import com.hitarashi.multibox.data.model.Song
import kotlinx.coroutines.flow.Flow

sealed interface LyricsSearchStreamEvent {
    val providerId: String

    data class ProviderStarted(override val providerId: String) : LyricsSearchStreamEvent
    data class CandidateFound(
        val result: LyricsSearchResult
    ) : LyricsSearchStreamEvent {
        override val providerId: String get() = result.providerId
    }
    data class ProviderCompleted(
        override val providerId: String,
        val failed: Boolean
    ) : LyricsSearchStreamEvent
}

interface LyricsRepository {
    /**
     * Returns already-persisted cached lyrics without performing any network request.
     */
    suspend fun getStoredLyrics(song: Song): Pair<Lyrics, String>?

    /**
     * Resolves cached or online lyrics for [song], prioritizing online providers and persistent Room caching.
     */
    suspend fun getLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference = LyricsSourcePreference.API_FIRST,
        forceRefresh: Boolean = false
    ): Lyrics?

    /**
     * Resolves cached or online lyrics, emitting an intermediate [onIntermediateLyrics] update if a
     * fast provider answers before a higher-tier word-synced provider finishes the race window.
     */
    suspend fun getLyricsWithUpdates(
        song: Song,
        forceRefresh: Boolean = false,
        onIntermediateLyrics: suspend (Lyrics) -> Unit = {}
    ): Lyrics? = getLyrics(song, LyricsSourcePreference.API_FIRST, forceRefresh)

    /**
     * Fetch lyrics from enabled online providers and persist the best match in Room.
     */
    suspend fun fetchFromRemote(song: Song): Result<Pair<Lyrics, String>>

    /**
     * Search across enabled online providers for [song] and return ranked candidates.
     */
    suspend fun searchRemote(song: Song): Result<Pair<String, List<LyricsSearchResult>>>

    /**
     * Search across enabled online providers using manual query [title] and [artist].
     */
    suspend fun searchRemoteByQuery(title: String, artist: String? = null): Result<Pair<String, List<LyricsSearchResult>>>

    /**
     * Stream candidates live as each enabled provider resolves for [song] or manual query overrides.
     */
    fun streamRemoteSearch(
        song: Song? = null,
        titleOverride: String? = null,
        artistOverride: String? = null
    ): Flow<LyricsSearchStreamEvent>

    /**
     * Persist a user-selected remote candidate cleanly with provider attribution.
     */
    suspend fun savePickedLyrics(song: Song, result: LyricsSearchResult)

    /**
     * Update lyrics for a song in the database (manual import / edit).
     */
    suspend fun updateLyrics(songId: Long, lyricsContent: String)

    /**
     * Translate [lyrics] into [targetLanguageCode] and persist the translated lyrics cleanly.
     */
    suspend fun translateLyrics(
        song: Song,
        lyrics: Lyrics,
        targetLanguageCode: String
    ): Result<Lyrics>

    /**
     * Reset cached lyrics for a song.
     */
    suspend fun resetLyrics(songId: Long)

    /**
     * Reset all cached lyrics (clear database and RAM/disk cache).
     */
    suspend fun resetAllLyrics()

    /**
     * Clear in-memory cache only.
     */
    fun clearCache()

    /**
     * Online-only mode keeps this as a no-op returning 0 for legacy sync callers.
     */
    suspend fun scanAndAssignLocalLrcFiles(
        songs: List<Song>,
        onProgress: suspend (current: Int, total: Int) -> Unit
    ): Int = 0
}
