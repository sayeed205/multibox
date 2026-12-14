package com.hitarashi.multibox.data.repository

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.lyrics.LyricsProviderId
import com.hitarashi.multibox.core.lyrics.LyricsTimingTier
import com.hitarashi.multibox.core.lyrics.LyricsTrackQuery
import com.hitarashi.multibox.core.lyrics.RemoteLyricsCandidate
import com.hitarashi.multibox.core.lyrics.RemoteLyricsProvider
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.AppleTrackEntity
import com.hitarashi.multibox.data.database.LyricsEntity
import com.hitarashi.multibox.data.database.LyricsDao
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.LyricsSourcePreference
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SyncedLine
import com.hitarashi.multibox.data.model.SyncedWord
import com.hitarashi.multibox.data.network.lyrics.LrcLibApiService
import com.hitarashi.multibox.data.network.lyrics.LrcLibResponse
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.LyricsUtils
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import io.ktor.client.HttpClient
import java.io.File
import java.nio.file.Files
import org.junit.jupiter.api.Test

class LyricsRepositoryImplTest {

    @Test
    fun getLyrics_ignoresLegacyEmbeddedSongLyricsAndFetchesOnline() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(12L) } returns null
        coEvery { apiService.searchLyrics(any(), any(), any(), any()) } returns arrayOf(
            lrcResponse(name = "Track", artistName = "Artist", duration = 180.0).copy(
                syncedLyrics = "[00:01.00]Online fresh line"
            )
        )
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        )
        val song = Song(
            id = "12",
            title = "Track",
            artist = "Artist",
            artistId = 5L,
            album = "Album",
            albumId = 8L,
            path = "",
            contentUriString = "",
            albumArtUriString = null,
            duration = 180_000L,
            lyrics = "[00:01.00]Embedded tag line",
            mimeType = "audio/mpeg",
            bitrate = 320_000,
            sampleRate = 44_100
        )

        val lyrics = repository.getLyrics(song, LyricsSourcePreference.API_FIRST)

        assertThat(lyrics).isNotNull()
        assertThat(lyrics!!.areFromRemote).isTrue()
        assertThat(lyrics.synced!!.first().line).isEqualTo("Online fresh line")
        coVerify(atLeast = 1) { apiService.searchLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun getLyrics_returnsRoomCachedLyricsBeforeCallingOnlineProviders() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(45L) } returns LyricsEntity(
            songId = 45L,
            content = "[00:01.00]Cached online line",
            isSynced = true,
            source = "betterlyrics",
            timingTier = LyricsTimingTier.WORD_SYNCED.tierValue
        )
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        )
        val song = Song(
            id = "45",
            title = "Already Here",
            artist = "Artist",
            artistId = 5L,
            album = "Album",
            albumId = 8L,
            path = "",
            contentUriString = "",
            albumArtUriString = null,
            duration = 180_000L,
            lyrics = "Ignored embedded lyrics",
            mimeType = "audio/mpeg",
            bitrate = 320_000,
            sampleRate = 44_100
        )

        val lyrics = repository.getLyrics(song, LyricsSourcePreference.API_FIRST)

        assertThat(lyrics).isNotNull()
        assertThat(lyrics!!.synced!!.single().line).isEqualTo("Cached online line")
        assertThat(lyrics.providerName).isEqualTo("BetterLyrics")
        coVerify(exactly = 0) { apiService.searchLyrics(any(), any(), any(), any()) }
        coVerify(exactly = 0) { apiService.getLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun fetchFromRemote_returnsStoredLyricsWithoutCallingApi() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(77L) } returns LyricsEntity(
            songId = 77L,
            content = "[00:01.00]Stored line",
            isSynced = true,
            source = "manual"
        )
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        )
        val song = Song(
            id = "77",
            title = "Stored Track",
            artist = "Artist",
            artistId = 5L,
            album = "Album",
            albumId = 8L,
            path = "",
            contentUriString = "",
            albumArtUriString = null,
            duration = 180_000L,
            lyrics = null,
            mimeType = "audio/mpeg",
            bitrate = 320_000,
            sampleRate = 44_100
        )

        val result = repository.fetchFromRemote(song)

        assertThat(result.isSuccess).isTrue()
        val (lyrics, rawLyrics) = result.getOrThrow()
        assertThat(rawLyrics).isEqualTo("[00:01.00]Stored line")
        assertThat(lyrics.synced).isNotEmpty()
        assertThat(lyrics.areFromRemote).isFalse()
        coVerify(exactly = 0) { apiService.searchLyrics(any(), any(), any(), any()) }
        coVerify(exactly = 0) { apiService.getLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun fetchFromRemote_whenExternalLyricsDisabled_doesNotCallLrcLib() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(105L) } returns null
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(externalLyricsEnabled = false)
        )
        val song = testSong(
            id = "105",
            title = "Remote Track",
            artist = "Remote Artist",
            duration = 180_000L
        )

        val result = repository.fetchFromRemote(song)

        assertThat(result.isFailure).isTrue()
        coVerify(exactly = 0) { apiService.searchLyrics(any(), any(), any(), any()) }
        coVerify(exactly = 0) { apiService.getLyrics(any(), any(), any(), any()) }
        coVerify(exactly = 0) { lyricsDao.insert(any()) }
    }

    @Test
    fun fetchFromRemote_rejectsDurationOnlySearchMatch() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(101L) } returns null
        coEvery { apiService.searchLyrics(any(), any(), any(), any()) } returns arrayOf(
            lrcResponse(
                name = "Completely Different Song",
                artistName = "Different Artist",
                duration = 180.0
            )
        )
        coEvery { apiService.getLyrics(any(), any(), any(), any()) } returns null

        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        )
        val song = testSong(
            id = "101",
            title = "Actual Song",
            artist = "Actual Artist",
            duration = 180_000L
        )

        val result = repository.fetchFromRemote(song)

        assertThat(result.isFailure).isTrue()
        coVerify(exactly = 0) { lyricsDao.insert(match { it.content.isNotBlank() }) }
        coVerify(exactly = 1) { lyricsDao.insert(match { it.source == LyricsEntity.SOURCE_NOT_FOUND }) }
    }

    @Test
    fun fetchFromRemote_rejectsOriginalLyricsForRemix() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        val originalSongLyrics = lrcResponse(
            name = "Midnight City",
            artistName = "M83",
            duration = 242.0
        )
        coEvery { lyricsDao.getLyrics(102L) } returns null
        coEvery { apiService.searchLyrics(any(), any(), any(), any()) } returns arrayOf(originalSongLyrics)
        coEvery { apiService.getLyrics(any(), any(), any(), any()) } returns originalSongLyrics

        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        )
        val song = testSong(
            id = "102",
            title = "Midnight City (Remix)",
            artist = "M83",
            path = "/music/Midnight City (Remix).mp3",
            duration = 242_000L
        )

        val result = repository.fetchFromRemote(song)

        assertThat(result.isFailure).isTrue()
        coVerify(exactly = 0) { lyricsDao.insert(match { it.content.isNotBlank() }) }
        coVerify(exactly = 1) { lyricsDao.insert(match { it.source == LyricsEntity.SOURCE_NOT_FOUND }) }
    }

    @Test
    fun fetchFromRemote_acceptsMatchingRemixVariant() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        val remixLyrics = lrcResponse(
            name = "Midnight City (Eric Prydz Remix)",
            artistName = "M83",
            duration = 242.0
        )
        coEvery { lyricsDao.getLyrics(103L) } returns null
        coEvery { apiService.searchLyrics(any(), any(), any(), any()) } returns arrayOf(remixLyrics)

        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        )
        val song = testSong(
            id = "103",
            title = "Midnight City (Eric Prydz Remix)",
            artist = "M83",
            path = "/music/Midnight City (Eric Prydz Remix).mp3",
            duration = 242_000L
        )

        val result = repository.fetchFromRemote(song)

        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow().first.areFromRemote).isTrue()
        coVerify(exactly = 1) { lyricsDao.insert(any()) }
    }

    @Test
    fun fetchFromRemote_acceptsRomanizedTitleMatchForNonLatinSong() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        val romanizedLyrics = lrcResponse(
            name = "Nabi",
            artistName = "IU",
            duration = 200.0
        )
        coEvery { lyricsDao.getLyrics(107L) } returns null
        coEvery { apiService.searchLyrics(any(), any(), any(), any()) } returns arrayOf(romanizedLyrics)

        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        )
        val song = testSong(
            id = "107",
            title = "나비",
            artist = "IU",
            duration = 200_000L
        )

        val result = repository.fetchFromRemote(song)

        assertThat(result.isSuccess).isTrue()
        coVerify(exactly = 1) { lyricsDao.insert(any()) }
    }

    @Test
    fun fetchFromRemote_prefersLrclibWordSyncedLyricsfile() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        val wordSynced = lrcResponse(
            name = "Word Song",
            artistName = "Word Artist",
            duration = 180.0,
            lyricsfile = """
                version: '1.0'
                lines:
                  - text: 'Hello world'
                    start_ms: 1000
                    end_ms: 3000
                    words:
                      - text: 'Hello '
                        start_ms: 1000
                        end_ms: 1800
                      - text: 'world'
                        start_ms: 1800
                        end_ms: 3000
            """.trimIndent(),
        )
        coEvery { lyricsDao.getLyrics(106L) } returns null
        coEvery { apiService.searchLyrics(any(), any(), any(), any()) } returns arrayOf(wordSynced)

        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(),
        )
        val song = testSong(
            id = "106",
            title = "Word Song",
            artist = "Word Artist",
            duration = 180_000L,
        )

        val result = repository.fetchFromRemote(song)

        assertThat(result.isSuccess).isTrue()
        val (lyrics, rawLyrics) = result.getOrThrow()
        assertThat(lyrics.synced!!.single().words).hasSize(2)
        assertThat(lyrics.synced!!.single().words!!.map { it.time })
            .containsExactly(1000, 1800).inOrder()
        assertThat(rawLyrics).contains("<00:01.00>Hello ")
        coVerify(exactly = 1) {
            lyricsDao.insert(match { it.isSynced && it.content == rawLyrics })
        }
    }

    @Test
    fun fetchFromRemote_doesNotTreatArtistNameInFilePathAsVariant() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        val lyrics = lrcResponse(
            name = "Black Magic",
            artistName = "Little Mix",
            duration = 211.0
        )
        coEvery { lyricsDao.getLyrics(104L) } returns null
        coEvery { apiService.searchLyrics(any(), any(), any(), any()) } returns arrayOf(lyrics)

        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        )
        val song = testSong(
            id = "104",
            title = "Black Magic",
            artist = "Little Mix",
            path = "/music/Little Mix - Black Magic.mp3",
            duration = 211_000L
        )

        val result = repository.fetchFromRemote(song)

        assertThat(result.isSuccess).isTrue()
        coVerify(exactly = 1) { lyricsDao.insert(any()) }
    }

    @Test
    fun getLyrics_prefersACleanStoredCopyOverOneDamagedIntoReplacementCharacters() = runTest {
        // Builds before 0.3.0-alpha.19 could save Vietnamese lyrics back with U+FFFD in place
        // of letters; a clean copy elsewhere must win over the damaged one.
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(131L) } returns LyricsEntity(
            songId = 131L,
            content = "[00:01.00]Anh vẫn nhớ thân em",
            isSynced = true,
            source = "manual"
        )
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = mockk<LrcLibApiService>(relaxed = true),
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(externalLyricsEnabled = false)
        )
        val song = testSong(id = "131", title = "Mùa Thu", artist = "Sài Gòn Echo", duration = 180_000L)
            .copy(lyrics = "[00:01.00]Anh v\uFFFDn nh? th\uFFFDn em")

        val lyrics = repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced!!.single().line).isEqualTo("Anh vẫn nhớ thân em")
    }

    @Test
    fun getLyrics_ignoresSidecarLrcFilesInOnlineOnlyMode() = runTest {
        val musicDir = Files.createTempDirectory("multibox-music").toFile()
        File(musicDir, "Mua Thu.lrc").writeText("[00:01.00]Sidecar file line")
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(132L) } returns null
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(externalLyricsEnabled = false)
        )
        val song = testSong(
            id = "132",
            title = "Mùa Thu",
            artist = "Sài Gòn Echo",
            path = File(musicDir, "Mua Thu.flac").path,
            duration = 180_000L
        ).copy(lyrics = "[00:01.00]Embedded line")

        val lyrics = repository.getLyrics(song, LyricsSourcePreference.API_FIRST)

        assertThat(lyrics).isNull()
        coVerify(exactly = 0) { apiService.searchLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun getLyrics_enrichesTelegramQueryFromAppleCatalogAndSkipsRepeatMissWithinTtl() = runTest {
        val appleCatalogDao = mockk<AppleCatalogDao>(relaxed = true)
        coEvery { appleCatalogDao.findTrackByTelegramMessage(-100777L, 55L) } returns AppleTrackEntity(
            trackId = "am-55",
            title = "Clean Apple Title",
            artistName = "Clean Apple Artist",
            albumName = "Clean Apple Album",
            durationMs = 215_000L
        )
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        var savedMiss: LyricsEntity? = null
        coEvery { lyricsDao.getLyrics(900L) } answers { savedMiss }
        coEvery { lyricsDao.insert(any()) } answers { savedMiss = firstArg<LyricsEntity>() }

        val capturedQueries = mutableListOf<LyricsTrackQuery>()
        val emptyProvider = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.BETTER_LYRICS
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int): List<RemoteLyricsCandidate> {
                capturedQueries += query
                return emptyList()
            }
        }
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = mockk<LrcLibApiService>(relaxed = true),
            lyricsDao = lyricsDao,
            appleCatalogDao = appleCatalogDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(
                providerOrder = listOf(LyricsProviderId.BETTER_LYRICS),
                enabledProviders = setOf(LyricsProviderId.BETTER_LYRICS)
            ),
            nowMs = { 10_000L },
            customRemoteProviders = listOf(emptyProvider)
        )
        val tgSong = Song(
            id = "900",
            title = "01 - messy_filename.m4a",
            artist = "Unknown Artist",
            artistId = 1L,
            album = "",
            albumId = 1L,
            path = "",
            contentUriString = "tg://chat/-100777/msg/55?file=9",
            albumArtUriString = null,
            duration = 215_000L,
            mimeType = "audio/mp4",
            bitrate = 1600_000,
            sampleRate = 48_000
        )

        assertThat(repository.getLyrics(tgSong)).isNull()
        assertThat(capturedQueries).hasSize(1)
        assertThat(capturedQueries.single().title).isEqualTo("Clean Apple Title")
        assertThat(capturedQueries.single().artist).isEqualTo("Clean Apple Artist")
        assertThat(savedMiss?.source).isEqualTo(LyricsEntity.SOURCE_NOT_FOUND)

        assertThat(repository.getLyrics(tgSong)).isNull()
        assertThat(capturedQueries).hasSize(1)
    }

    @Test
    fun getLyricsWithUpdates_upgradesFromLineSyncedToWordSyncedAndCachesWinner() = runTest {
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(901L) } returns null
        val savedRows = mutableListOf<LyricsEntity>()
        coEvery { lyricsDao.insert(any()) } answers { savedRows += firstArg<LyricsEntity>() }

        val fastLine = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.LRCLIB
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int) = listOf(
                RemoteLyricsCandidate(id, "LRCLIB", "[00:01.00]Fast line")
            )
        }
        val wordTtml = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.BETTER_LYRICS
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int) = listOf(
                RemoteLyricsCandidate(
                    id,
                    "BetterLyrics",
                    """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="00:01.000" end="00:03.000"><span begin="00:01.000" end="00:02.000">Word</span> <span begin="00:02.000" end="00:03.000">sync</span></p></div></body></tt>"""
                )
            )
        }

        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = mockk<LrcLibApiService>(relaxed = true),
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(
                providerOrder = listOf(LyricsProviderId.LRCLIB, LyricsProviderId.BETTER_LYRICS),
                enabledProviders = setOf(LyricsProviderId.LRCLIB, LyricsProviderId.BETTER_LYRICS)
            ),
            customRemoteProviders = listOf(fastLine, wordTtml)
        )

        val result = repository.getLyricsWithUpdates(
            testSong(id = "901", title = "Song", artist = "Artist", duration = 180_000L)
        )

        assertThat(result).isNotNull()
        assertThat(result!!.providerName).isEqualTo("BetterLyrics")
        assertThat(result.timingTier).isEqualTo(LyricsTimingTier.WORD_SYNCED.tierValue)
        assertThat(savedRows.last().source).isEqualTo("betterlyrics")
        assertThat(savedRows.last().timingTier).isEqualTo(LyricsTimingTier.WORD_SYNCED.tierValue)
    }

    @Test
    fun getLyrics_keepsDamagedStoredLyricsWhenNoCleanCopyExists() = runTest {
        // Lyrics the user imported or picked stay visible, and no automatic search replaces them.
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(133L) } returns LyricsEntity(
            songId = 133L,
            content = "[00:01.00]Anh v�n nh� em",
            isSynced = true,
            source = "manual"
        )
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(externalLyricsEnabled = true)
        )
        val song = testSong(id = "133", title = "Mùa Thu", artist = "Sài Gòn Echo", duration = 180_000L)

        val lyrics = repository.getLyrics(song, LyricsSourcePreference.API_FIRST)

        assertThat(lyrics!!.synced!!.single().line).isEqualTo("Anh v�n nh� em")
        coVerify(exactly = 0) { apiService.searchLyrics(any(), any(), any(), any()) }
        coVerify(exactly = 0) { lyricsDao.insert(any()) }
    }

    @Test
    fun containsReplacementCharacter_findsDamageInBackingVocalsUnderACleanLine() {
        val timedBacking = LyricsUtils.parseLyrics(
            "[00:01.00]<00:01.00>Anh <00:01.40>vẫn <00:01.80>nhớ\n[bg:<00:02.20>(v�n <00:02.60>nh�)]"
        )
        val untimedBacking = LyricsUtils.parseLyrics("[00:01.00]Anh vẫn nhớ\n[bg:(v�n nh�)]")

        assertThat(timedBacking.plain!!.single()).doesNotContain("�")
        assertThat(timedBacking.containsReplacementCharacter()).isTrue()
        assertThat(untimedBacking.containsReplacementCharacter()).isTrue()
    }

    @Test
    fun containsReplacementCharacter_findsDamageInTimedWordsAndTranslations() {
        val damagedWord = Lyrics(
            synced = listOf(
                SyncedLine(
                    time = 1_000,
                    line = "Anh vẫn nhớ",
                    words = listOf(SyncedWord(1_000, "Anh "), SyncedWord(1_400, "v�n"))
                )
            )
        )
        val damagedTranslation = LyricsUtils.parseLyrics("[00:01.00]Anh vẫn nhớ\n[00:01.00]I still rem�mber")

        assertThat(damagedWord.containsReplacementCharacter()).isTrue()
        assertThat(damagedTranslation.containsReplacementCharacter()).isTrue()
    }

    @Test
    fun containsReplacementCharacter_acceptsCleanLyricsWithBackingVocals() {
        val lyrics = LyricsUtils.parseLyrics(
            "[00:01.00]v1:<00:01.00>Anh <00:01.40>vẫn <00:01.80>nhớ\n[bg:<00:02.20>(vẫn <00:02.60>nhớ)]"
        )

        assertThat(lyrics.containsReplacementCharacter()).isFalse()
    }

    @Test
    fun getLyrics_doesNotReturnLegacyEmbeddedLyricsWhenCacheIsEmpty() = runTest {
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(134L) } returns null
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = mockk<LrcLibApiService>(relaxed = true),
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(externalLyricsEnabled = false)
        )
        val song = testSong(
            id = "134",
            title = "Mùa Thu",
            artist = "Sài Gòn Echo",
            path = "/music/Mua Thu.flac",
            duration = 180_000L
        ).copy(lyrics = "[00:01.00]Embedded line")

        val lyrics = repository.getLyrics(song, LyricsSourcePreference.LOCAL_FIRST)

        assertThat(lyrics).isNull()
    }

    @Test
    fun fetchFromRemote_diskCacheKeepsSingersAndBackgroundVocals() = runTest {
        val filesDir = Files.createTempDirectory("multibox-lyrics-test").toFile()
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(107L) } returns null
        coEvery { apiService.searchLyrics(any(), any(), any(), any()) } returns arrayOf(
            lrcResponse(name = "Bones", artistName = "Neon Duo", duration = 180.0).copy(
                syncedLyrics = """
                    [00:02.00]v1:<00:02.00>There's <00:02.60>a <00:03.00>whis<00:03.40>per<00:04.00>
                    [bg:<00:04.20>(whis<00:04.60>per)]
                    [00:07.00]v2:<00:07.00>Kee<00:07.40>ping <00:07.90>me
                """.trimIndent()
            )
        )
        val song = testSong(id = "107", title = "Bones", artist = "Neon Duo", duration = 180_000L)
        LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(filesDir),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        ).fetchFromRemote(song).getOrThrow()

        // A fresh repository has no memory cache, so this reads the JSON written above.
        val cached = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(filesDir),
            lrcLibApiService = mockk<LrcLibApiService>(relaxed = true),
            lyricsDao = mockk<LyricsDao>(relaxed = true),
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(externalLyricsEnabled = false)
        ).getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)

        val lines = cached!!.synced!!
        assertThat(lines.map { it.voice }).containsExactly(1, 2).inOrder()
        assertThat(lines.first().words!!.map { it.word }).containsExactly("There's", "a", "whis", "per").inOrder()
        assertThat(lines.first().words!!.last().endTime).isEqualTo(4_000)
        assertThat(lines.first().background!!.text).isEqualTo("(whisper)")
        assertThat(lines[1].words!!.map { it.startsNewWord }).containsExactly(true, false, true).inOrder()
    }

    @Test
    fun fetchFromRemote_diskCacheKeepsABackingOnlyLinesTranslationApartFromALineSungWithIt() = runTest {
        val filesDir = Files.createTempDirectory("multibox-lyrics-test").toFile()
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(108L) } returns null
        coEvery { apiService.searchLyrics(any(), any(), any(), any()) } returns arrayOf(
            lrcResponse(name = "Echoes", artistName = "Neon Duo", duration = 180.0).copy(
                syncedLyrics = """
                    [00:10.00]v2:
                    [bg:<00:10.00>(Ooh <00:10.50>ooh)]
                    [tr:(Uh uh)]
                    [00:10.00]v2:<00:10.00>Sung <00:10.50>line
                    [00:14.00]v2:
                    [bg:<00:14.00>(Aah)]
                    [00:14.00]v2:<00:14.00>Next <00:14.50>line
                """.trimIndent()
            )
        )
        val song = testSong(id = "108", title = "Echoes", artist = "Neon Duo", duration = 180_000L)
        LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(filesDir),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository()
        ).fetchFromRemote(song).getOrThrow()

        // A fresh repository has no memory cache, so this reads the JSON written above.
        val cached = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(filesDir),
            lrcLibApiService = mockk<LrcLibApiService>(relaxed = true),
            lyricsDao = mockk<LyricsDao>(relaxed = true),
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(externalLyricsEnabled = false)
        ).getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)

        val lines = cached!!.synced!!
        assertThat(lines.map { it.line }).containsExactly("", "Sung line", "", "Next line").inOrder()
        assertThat(lines.map { it.translation }).containsExactly("(Uh uh)", null, null, null).inOrder()
        assertThat(lines.map { it.background?.text }).containsExactly("(Ooh ooh)", null, "(Aah)", null).inOrder()
    }

    @Test
    fun getLyrics_offlineModeSkipsOnlineProvidersWhileReturningStoredLyrics() = runTest {
        val apiService = mockk<LrcLibApiService>(relaxed = true)
        val lyricsDao = mockk<LyricsDao>(relaxed = true)
        coEvery { lyricsDao.getLyrics(88L) } returns null
        val repository = LyricsRepositoryImpl(
            lyricsStorageRootDir = testStorageRoot(),
            lrcLibApiService = apiService,
            lyricsDao = lyricsDao,
            httpClient = mockk<HttpClient>(relaxed = true),
            userPreferencesRepository = userPreferencesRepository(offlineModeEnabled = true)
        )
        val song = testSong(id = "88", title = "Offline Song", artist = "Artist", duration = 180_000L)

        val result = repository.getLyrics(song, LyricsSourcePreference.API_FIRST)

        assertThat(result).isNull()
        coVerify(exactly = 0) { apiService.searchLyrics(any(), any(), any(), any()) }
    }

    private fun testStorageRoot(filesDir: File = Files.createTempDirectory("multibox-lyrics-test").toFile()): String =
        File(filesDir, "lyrics").absolutePath

    private fun userPreferencesRepository(
        externalLyricsEnabled: Boolean = true,
        providerOrder: List<LyricsProviderId> = listOf(LyricsProviderId.LRCLIB),
        enabledProviders: Set<LyricsProviderId> = setOf(LyricsProviderId.LRCLIB),
        preferWordSynced: Boolean = true,
        offlineModeEnabled: Boolean = false,
        autoTranslateEnabled: Boolean = false,
        targetLanguageCode: String = "en"
    ): UserPreferencesRepository {
        return mockk {
            every { this@mockk.externalLyricsEnabledFlow } returns flowOf(externalLyricsEnabled)
            every { this@mockk.lyricsProviderOrderFlow } returns flowOf(providerOrder)
            every { this@mockk.lyricsEnabledProvidersFlow } returns flowOf(enabledProviders)
            every { this@mockk.lyricsPreferWordSyncedFlow } returns flowOf(preferWordSynced)
            every { this@mockk.offlineModeEnabledFlow } returns flowOf(offlineModeEnabled)
            every { this@mockk.autoTranslateLyricsEnabledFlow } returns flowOf(autoTranslateEnabled)
            every { this@mockk.lyricsTranslationTargetLanguageFlow } returns flowOf(targetLanguageCode)
        }
    }

    private fun testSong(
        id: String,
        title: String,
        artist: String,
        path: String = "",
        duration: Long
    ): Song {
        return Song(
            id = id,
            title = title,
            artist = artist,
            artistId = 5L,
            album = "Album",
            albumId = 8L,
            path = path,
            contentUriString = "",
            albumArtUriString = null,
            duration = duration,
            lyrics = null,
            mimeType = "audio/mpeg",
            bitrate = 320_000,
            sampleRate = 44_100
        )
    }

    private fun lrcResponse(
        name: String,
        artistName: String,
        duration: Double,
        lyricsfile: String? = null,
    ): LrcLibResponse {
        return LrcLibResponse(
            id = name.hashCode(),
            name = name,
            artistName = artistName,
            albumName = "Album",
            duration = duration,
            plainLyrics = null,
            syncedLyrics = "[00:01.00]First line\n[00:05.00]Second line",
            lyricsfile = lyricsfile,
        )
    }
}
