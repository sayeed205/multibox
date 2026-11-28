package com.hitarashi.multibox.presentation.viewmodel

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.data.media.SongMetadataEditor
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.network.lyrics.LrcLibResponse
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.LyricsSearchResult
import com.hitarashi.multibox.data.repository.LyricsSearchStreamEvent
import com.hitarashi.multibox.data.repository.MusicRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsStateHolderTest {

    @Test
    fun withPersistedLyrics_replacesAlbumArtUriWhenMetadataWriteRefreshesArtworkPath() {
        val originalSong = testSong(albumArtUriString = "file:///cache/song_art_1_old.jpg")

        val updatedSong = originalSong.withPersistedLyrics(
            rawLyrics = "New lyrics",
            refreshedAlbumArtUri = "file:///cache/song_art_1_new.jpg"
        )

        assertThat(updatedSong.lyrics).isEqualTo("New lyrics")
        assertThat(updatedSong.albumArtUriString).isEqualTo("file:///cache/song_art_1_new.jpg")
    }

    @Test
    fun withPersistedLyrics_keepsExistingAlbumArtUriWhenMetadataWriteDoesNotReturnOne() {
        val originalSong = testSong(albumArtUriString = "content://art/song_art_1.jpg")

        val updatedSong = originalSong.withPersistedLyrics(
            rawLyrics = "Imported lyrics",
            refreshedAlbumArtUri = null
        )

        assertThat(updatedSong.lyrics).isEqualTo("Imported lyrics")
        assertThat(updatedSong.albumArtUriString).isEqualTo("content://art/song_art_1.jpg")
    }

    @Test
    fun fetchLyricsForSong_usesStoredLyricsWithoutRemoteFetch() = runTest {
        val musicRepository = mockk<MusicRepository>(relaxed = true)
        val userPreferencesRepository = mockk<UserPreferencesRepository>(relaxed = true)
        val songMetadataEditor = mockk<SongMetadataEditor>(relaxed = true)
        val holder = LyricsStateHolder(
            musicRepository = musicRepository,
            userPreferencesRepository = userPreferencesRepository,
            songMetadataEditor = songMetadataEditor
        )
        val callback = RecordingLyricsLoadCallback()
        val state = MutableStateFlow(StablePlayerState())
        val song = testSong(albumArtUriString = "content://art/song_art_1.jpg").copy(
            lyrics = "Stored lyrics"
        )
        val storedLyrics = Lyrics(plain = listOf("Stored lyrics"), areFromRemote = false)

        holder.initialize(backgroundScope, callback, state)
        coEvery { musicRepository.getStoredLyrics(song) } returns (storedLyrics to "Stored lyrics")

        holder.searchUiState.test {
            assertThat(awaitItem()).isEqualTo(LyricsSearchUiState.Idle)

            holder.fetchLyricsForSong(
                song = song,
                forcePickResults = false,
                sourcePreference = com.hitarashi.multibox.data.model.LyricsSourcePreference.API_FIRST
            ) { "Lyrics already available" }

            assertThat(awaitItem()).isEqualTo(LyricsSearchUiState.Loading)
            assertThat(awaitItem()).isEqualTo(LyricsSearchUiState.Success(storedLyrics))
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(holder.searchUiState.value).isEqualTo(LyricsSearchUiState.Success(storedLyrics))
        coVerify(exactly = 1) { musicRepository.getStoredLyrics(song) }
        coVerify(exactly = 0) { musicRepository.getLyricsFromRemote(any()) }
        coVerify(exactly = 0) { musicRepository.searchRemoteLyrics(any()) }
    }

    @Test
    fun fetchLyricsForSong_forcePickResults_streamsCandidatesAndSavesSelected() = runTest {
        val musicRepository = mockk<MusicRepository>(relaxed = true)
        val userPreferencesRepository = mockk<UserPreferencesRepository>(relaxed = true)
        val songMetadataEditor = mockk<SongMetadataEditor>(relaxed = true)
        val holder = LyricsStateHolder(
            musicRepository = musicRepository,
            userPreferencesRepository = userPreferencesRepository,
            songMetadataEditor = songMetadataEditor
        )
        val callback = RecordingLyricsLoadCallback()
        val state = MutableStateFlow(StablePlayerState())
        val song = testSong(albumArtUriString = null)
        val candidateLyrics = Lyrics(plain = listOf("Streamed line"), areFromRemote = true, providerName = "BetterLyrics")
        val searchResult = LyricsSearchResult(
            record = LrcLibResponse(1, song.title, song.artist, song.album, 295.0, "Streamed line", null),
            lyrics = candidateLyrics,
            rawLyrics = "Streamed line",
            providerId = "betterlyrics",
            providerName = "BetterLyrics",
            timingTier = 3
        )

        holder.initialize(backgroundScope, callback, state)
        every { musicRepository.streamRemoteLyricsSearch(song, null, null) } returns flowOf(
            LyricsSearchStreamEvent.ProviderStarted("betterlyrics"),
            LyricsSearchStreamEvent.CandidateFound(searchResult),
            LyricsSearchStreamEvent.ProviderCompleted("betterlyrics", failed = false)
        )

        holder.searchUiState.test {
            assertThat(awaitItem()).isEqualTo(LyricsSearchUiState.Idle)

            holder.fetchLyricsForSong(
                song = song,
                forcePickResults = true
            ) { "Already available" }

            var latest: LyricsSearchUiState = awaitItem()
            while (latest !is LyricsSearchUiState.PickResult || latest.isSearchingMore) {
                latest = awaitItem()
            }
            val pickedState = latest as LyricsSearchUiState.PickResult
            assertThat(pickedState.results).hasSize(1)
            assertThat(pickedState.results.first().providerName).isEqualTo("BetterLyrics")

            holder.acceptLyricsSearchResult(searchResult, song)
            assertThat(awaitItem()).isInstanceOf(LyricsSearchUiState.Success::class.java)
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 1) { musicRepository.savePickedLyrics(song, searchResult) }
        io.mockk.verify { songMetadataEditor wasNot io.mockk.Called }
    }

    private fun testSong(albumArtUriString: String?): Song {
        return Song(
            id = "1",
            title = "Indian Summer",
            artist = "Blood Cultures",
            album = "Happy Birthday",
            path = "/music/indian-summer.mp3",
            contentUriString = "content://media/external/audio/media/1",
            albumArtUriString = albumArtUriString,
            duration = 295_000L,
            mimeType = "audio/mpeg",
            bitrate = 320_000,
            sampleRate = 44_100,
            artistId = 1L,
            albumId = 1L
        )
    }

    private class RecordingLyricsLoadCallback : LyricsLoadCallback {
        override fun onLoadingStarted(songId: String) = Unit

        override fun onLyricsLoaded(songId: String, lyrics: Lyrics?) = Unit
    }
}
