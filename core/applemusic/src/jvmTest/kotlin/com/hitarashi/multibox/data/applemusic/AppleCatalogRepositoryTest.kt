package com.hitarashi.multibox.data.applemusic

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicCatalogSearchResults
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import com.hitarashi.multibox.core.model.telegram.TelegramAudioScanResult
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.data.database.AlbumEntity
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.ApplePlaylistEntity
import com.hitarashi.multibox.data.database.ApplePlaylistTrackEntity
import com.hitarashi.multibox.data.database.AppleTrackEntity
import com.hitarashi.multibox.data.database.AppleTrackWithVariantsRelation
import com.hitarashi.multibox.data.database.ArtistEntity
import com.hitarashi.multibox.data.database.LocalPlaylistDao
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.database.PlaylistEntity
import com.hitarashi.multibox.data.database.SongArtistCrossRef
import com.hitarashi.multibox.data.database.SongEntity
import com.hitarashi.multibox.data.database.SourceType
import com.hitarashi.multibox.data.database.TelegramTrackVariantEntity
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.time.Clock

class AppleCatalogRepositoryTest {

    private val feedGateway = mockk<TelegramChannelFeedGateway>()
    private val scraper = mockk<AppleMusicCatalogClient>()
    private val dao = mockk<AppleCatalogDao>(relaxUnitFun = true) {
        coEvery { getAllVariants() } returns emptyList()
        coEvery { getVariantsForChat(any()) } returns emptyList()
        coEvery { getVariantsByMessages(any(), any()) } returns emptyList()
        coEvery { getVariantsForTrackIds(any()) } returns emptyList()
        coEvery { getExistingVariantTrackIds(any()) } returns emptyList()
        coEvery { getTrackIdsByMessageIds(any(), any()) } returns emptyList()
        coEvery { getRecentVariantTrackIds(any()) } returns emptyList()
        coEvery { getTracksByIds(any()) } returns emptyList()
        coEvery { getCachedTrackIds(any()) } returns emptyList()
        coEvery { getCachedTracksWithVariants() } returns emptyList()
        coEvery { getAllAppleArtists() } returns emptyList()
        coEvery { getAppleArtistsByIds(any()) } returns emptyList()
        coEvery { getAllAppleAlbums() } returns emptyList()
        coEvery { getAppleAlbumsByIds(any()) } returns emptyList()
    }
    private val musicDao = mockk<MusicDao>(relaxUnitFun = true) {
        coEvery { getSongIdsBySourceType(SourceType.TELEGRAM) } returns emptyList()
        coEvery { getSongsByIdsForSync(any()) } returns emptyList()
    }
    private val tokenStore = mockk<AppleMusicTokenStore>(relaxUnitFun = true) {
        coEvery { getSelectedMusicChat() } returns (-1001L to "Music")
    }
    private val codecSupport = mockk<PlatformAudioCodecSupport>()
    private val userPreferencesRepository = mockk<UserPreferencesRepository>(relaxUnitFun = true) {
        every { telegramPreferredCodecFlow } returns flowOf(TelegramPreferredCodec.AUTO)
    }

    private fun repository(
        deleteOfflineFile: (String?) -> Boolean = { true },
        localFileExists: (String) -> Boolean = { true }
    ): AppleCatalogRepository =
        AppleCatalogRepository(
            telegramChannelFeedGateway = feedGateway,
            appleMusicScraper = scraper,
            appleCatalogDao = dao,
            musicDao = musicDao,
            tokenStore = tokenStore,
            codecSupport = codecSupport,
            userPreferencesRepository = userPreferencesRepository,
            deleteOfflineFile = deleteOfflineFile,
            localFileExists = localFileExists
        )

    @Test
    fun `observeCatalogTracks combines enriched relations and unresolved variants sorted cleanly`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val cachedVariant = TelegramTrackVariantEntity(
            appleTrackId = "100",
            codec = "alac",
            telegramChatId = -1L,
            telegramMessageId = 1L,
            fileId = 10,
            uniqueFileId = "u10",
            fileName = "cached.m4a"
        )
        val pendingVariantAac = TelegramTrackVariantEntity(
            appleTrackId = "200",
            codec = "aac",
            telegramChatId = -1L,
            telegramMessageId = 2L,
            fileId = 20,
            uniqueFileId = "u20",
            fileName = "pending_aac.m4a"
        )
        val pendingVariantAlac = pendingVariantAac.copy(codec = "alac", telegramMessageId = 3L, fileId = 21, uniqueFileId = "u21")

        every { dao.observeAllCachedTracks() } returns flowOf(
            listOf(
                AppleTrackEntity(trackId = "100", title = "Alpha", artistName = "A", albumName = "B")
            )
        )
        every { dao.observeAllVariants() } returns flowOf(listOf(cachedVariant, pendingVariantAac, pendingVariantAlac))
        every { dao.observeCachedTrackCount() } returns flowOf(1)
        every { dao.observeVariantCount() } returns flowOf(3)

        val repo = repository()
        val tracks = repo.observeCatalogTracks().first()

        assertThat(tracks).hasSize(2)
        assertThat(tracks[0].appleTrackId).isEqualTo("100")
        assertThat(tracks[0].metadata?.title).isEqualTo("Alpha")
        assertThat(tracks[1].appleTrackId).isEqualTo("200")
        assertThat(tracks[1].metadata).isNull()
        assertThat(tracks[1].preferredVariant?.codec).isEqualTo("alac")
        assertThat(repo.observeCachedTrackCount().first()).isEqualTo(1)
        assertThat(repo.observeVariantCount().first()).isEqualTo(3)
    }

    @Test
    fun `syncTelegramChat parses captions, uses Room cache hits, and scrapes only missing IDs`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns true
        val msgs = listOf(
            TelegramCatalogAudioMessage(
                chatId = -1001L, messageId = 1L, fileId = 1, uniqueFileId = "u1",
                fileName = "1.m4a", mimeType = "audio/mp4", fileSizeBytes = 100L, durationSec = 10,
                caption = """{"codec":"alac","track_id":"100"}""", dateEpochSec = 5L
            ),
            TelegramCatalogAudioMessage(
                chatId = -1001L, messageId = 2L, fileId = 2, uniqueFileId = "u2",
                fileName = "2.m4a", mimeType = "audio/mp4", fileSizeBytes = 100L, durationSec = 10,
                caption = """{"codec":"ec-3","track_id":"200"}""", dateEpochSec = 6L
            ),
            TelegramCatalogAudioMessage(
                chatId = -1001L, messageId = 3L, fileId = 3, uniqueFileId = "u3",
                fileName = "3.m4a", mimeType = "audio/mp4", fileSizeBytes = 100L, durationSec = 10,
                caption = """{"codec":"aac","track_id":"300"}""", dateEpochSec = 7L
            ),
            TelegramCatalogAudioMessage(
                chatId = -1001L, messageId = 4L, fileId = 4, uniqueFileId = "u4",
                fileName = "noise.m4a", mimeType = "audio/mp4", fileSizeBytes = 100L, durationSec = 10,
                caption = "no json metadata", dateEpochSec = 8L
            )
        )
        coEvery { feedGateway.scanChatAudio(-1001L, afterMessageId = null, maxMessages = 2_000) } returns Result.success(
            TelegramAudioScanResult(messages = msgs, reachedHistoryEnd = true)
        )
        coEvery { dao.getCachedTrackIds(listOf("100", "200", "300")) } returns listOf("100")
        coEvery { scraper.fetchSongsByIds(listOf("200", "300")) } returns mapOf(
            "200" to AppleMusicTrackMetadata(trackId = "200", title = "Two", artistName = "A", albumName = "B")
        )

        val repo = repository()
        val report = repo.syncTelegramChat(-1001L, "Music").getOrThrow()

        assertThat(report).isEqualTo(
            CatalogSyncReport(
                scannedMessages = 4,
                parsedVariants = 3,
                cachedHits = 1,
                fetchedFromApple = 1,
                unresolvedTrackIds = 1
            )
        )
        coVerify { tokenStore.saveSelectedMusicChat(-1001L, "Music") }
        coVerify { dao.upsertVariants(match { it.size == 3 }) }
        coVerify { dao.upsertTracks(match { it.size == 1 && it[0].trackId == "200" }) }
    }

    @Test
    fun `fetchMissingMetadata handles empty IDs, full cache hits, delegates chats, and builds standalone variant`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns true
        val repo = repository()

        coEvery { dao.getAllVariantTrackIds() } returns emptyList()
        assertThat(repo.fetchMissingMetadata(null)).isEqualTo(Triple(0, 0, 0))

        coEvery { dao.getAllVariantTrackIds() } returns listOf("10", "20")
        coEvery { dao.getCachedTrackIds(listOf("10", "20")) } returns listOf("10", "20")
        assertThat(repo.fetchMissingMetadata(null)).isEqualTo(Triple(0, 0, 2))
        coVerify(exactly = 0) { scraper.fetchSongsByIds(any()) }

        coEvery { tokenStore.getSelectedMusicChat() } returns (-99L to "Channel")
        assertThat(repo.getSelectedChat()).isEqualTo(-99L to "Channel")

        repo.markVariantLocalPath("10", "alac", "/tmp/10.m4a")
        coVerify { dao.updateVariantLocalPath("10", "alac", "/tmp/10.m4a") }

        val standaloneVariant = AppleMusicAudioVariant("10", "alac", -1L, 1L, 1, "u", "f.m4a")
        val built = repo.buildTrackFromVariant(standaloneVariant)
        assertThat(built.preferredVariant).isEqualTo(standaloneVariant)
        assertThat(built.metadata).isNull()
    }

    @Test
    fun `refreshMusicLibraryProjection projects synced Telegram tracks into MusicDao with tg stream URI`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val variantAlac = TelegramTrackVariantEntity(
            appleTrackId = "900",
            codec = "alac",
            telegramChatId = -100111L,
            telegramMessageId = 77L,
            fileId = 555,
            uniqueFileId = "u555",
            fileName = "song.m4a",
            mimeType = "audio/mp4",
            fileSizeBytes = 10_000_000L,
            durationSec = 200,
            addedAt = 1_700_000_000_000L
        )
        val appleEntity = AppleTrackEntity(
            trackId = "900",
            title = "Starboy",
            artistName = "The Weeknd",
            albumName = "Starboy",
            genresJson = """["Pop"]""",
            releaseDate = "2016-11-25",
            trackNumber = 1,
            discNumber = 1,
            durationMs = 230_000L,
            artworkUrlTemplate = "https://is1.mzstatic.com/{w}x{h}.{f}",
            albumCatalogId = "1440871397",
            artistCatalogIdsJson = """["479756766"]"""
        )
        coEvery { dao.getAllVariants() } returns listOf(variantAlac)
        coEvery { dao.getCachedTracksWithVariants() } returns listOf(
            AppleTrackWithVariantsRelation(track = appleEntity, variants = listOf(variantAlac))
        )

        var capturedSongs = emptyList<SongEntity>()
        var capturedAlbums = emptyList<AlbumEntity>()
        var capturedArtists = emptyList<ArtistEntity>()
        var capturedCrossRefs = emptyList<SongArtistCrossRef>()
        coEvery {
            musicDao.incrementalSyncMusicData(any(), any(), any(), any(), any())
        } answers {
            capturedSongs = firstArg()
            capturedAlbums = secondArg()
            capturedArtists = thirdArg()
            capturedCrossRefs = arg(3)
        }

        repository().refreshMusicLibraryProjection()

        assertThat(capturedSongs).hasSize(1)
        val song = capturedSongs.single()
        assertThat(song.id).isLessThan(-10_000_000L)
        assertThat(song.title).isEqualTo("Starboy")
        assertThat(song.artistName).isEqualTo("The Weeknd")
        assertThat(song.albumName).isEqualTo("Starboy")
        assertThat(song.albumArtUriString).isEqualTo("https://is1.mzstatic.com/1200x1200.jpg")
        assertThat(song.contentUriString).isEqualTo("tg://chat/-100111/msg/77?file=555")
        assertThat(song.bitrate).isEqualTo(400_000)
        assertThat(song.sourceType).isEqualTo(SourceType.TELEGRAM)
        assertThat(capturedAlbums).hasSize(1)
        assertThat(capturedArtists).hasSize(1)
        assertThat(capturedCrossRefs).hasSize(1)
    }

    @Test
    fun `applyChannelMutation Deleted removes DB variants, offline downloaded files, orphan metadata, and refreshes library`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val deletedPath = "/storage/emulated/0/Download/Multibox/Music/Ed Sheeran/Divide/Shape [ALAC].m4a"
        val staleVariant = TelegramTrackVariantEntity(
            appleTrackId = "999",
            codec = "alac",
            telegramChatId = -100111L,
            telegramMessageId = 42L,
            fileId = 700,
            uniqueFileId = "u700",
            fileName = "shape.m4a",
            localPath = deletedPath
        )
        coEvery { dao.getVariantsByMessages(-100111L, listOf(42L)) } returns listOf(staleVariant)
        val deletedPaths = mutableListOf<String?>()

        val updated = repository(deleteOfflineFile = { path ->
            deletedPaths += path
            true
        }).applyChannelMutation(
            TelegramChannelMutation.Deleted(chatId = -100111L, messageIds = listOf(42L))
        )

        assertThat(updated).isTrue()
        assertThat(deletedPaths).containsExactly(deletedPath)
        coVerify { dao.deleteVariantsByMessages(-100111L, listOf(42L)) }
        coVerify { dao.deleteOrphanAppleTracks() }
        coVerify { musicDao.getSongIdsBySourceType(SourceType.TELEGRAM) }
    }

    @Test
    fun `applyChannelMutation Edited updates track mapping and prunes old identity when caption changes`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val oldPath = "/storage/emulated/0/Download/Multibox/Music/Old.m4a"
        val oldVariant = TelegramTrackVariantEntity(
            appleTrackId = "100",
            codec = "aac",
            telegramChatId = -100111L,
            telegramMessageId = 55L,
            fileId = 710,
            uniqueFileId = "u710",
            fileName = "song.m4a",
            localPath = oldPath
        )
        coEvery { dao.getVariantsByMessages(-100111L, listOf(55L)) } returns listOf(oldVariant)
        coEvery { dao.getAllVariantTrackIds() } returns listOf("200")
        coEvery { dao.getCachedTrackIds(listOf("200")) } returns listOf("200")
        val deletedPaths = mutableListOf<String?>()

        val editedAudio = TelegramCatalogAudioMessage(
            chatId = -100111L,
            messageId = 55L,
            fileId = 710,
            uniqueFileId = "u710",
            fileName = "song.m4a",
            mimeType = "audio/mp4",
            fileSizeBytes = 5_000_000L,
            durationSec = 180,
            caption = """{"track_id":"200","codec":"alac"}""",
            dateEpochSec = 1_700_000_000L
        )

        val updated = repository(deleteOfflineFile = { path ->
            deletedPaths += path
            true
        }).applyChannelMutation(
            TelegramChannelMutation.Edited(chatId = -100111L, messageId = 55L, audioMessage = editedAudio)
        )

        assertThat(updated).isTrue()
        assertThat(deletedPaths).containsExactly(oldPath)
        coVerify { dao.deleteVariant("100", "aac") }
        coVerify { dao.upsertVariants(match { it.single().appleTrackId == "200" && it.single().codec == "alac" }) }
        coVerify { dao.deleteOrphanAppleTracks() }
    }

    @Test
    fun `fetchMissingMetadata persists earlier successful batches when a later batch fails and syncIncremental retries`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val allIds = (1..150).map { it.toString() }
        coEvery { dao.getAllVariantTrackIds() } returns allIds
        coEvery { dao.getCachedTrackIds(allIds) } returns emptyList()
        coEvery { dao.getLatestMessageIdForChat(-1001L) } returns 500L
        coEvery {
            feedGateway.scanChatAudio(-1001L, afterMessageId = 500L, maxMessages = 2_000)
        } returns Result.success(TelegramAudioScanResult(messages = emptyList(), reachedHistoryEnd = true))
        coEvery { tokenStore.getMetadataRetryState() } returns null

        coEvery { scraper.fetchSongsByIds(match { it.size == 50 && it.first() == "1" }) } returns
            allIds.take(50).associateWith { id ->
                AppleMusicTrackMetadata(trackId = id, title = "Track $id", artistName = "Artist", albumName = "Album")
            }
        coEvery { scraper.fetchSongsByIds(match { it.size == 50 && it.first() == "51" }) } returns
            allIds.drop(50).take(50).associateWith { id ->
                AppleMusicTrackMetadata(trackId = id, title = "Track $id", artistName = "Artist", albumName = "Album")
            }
        coEvery { scraper.fetchSongsByIds(match { it.size == 50 && it.first() == "101" }) } throws
            java.io.IOException("simulated transient failure")

        val report = repository().syncIncrementalTelegramChat(-1001L, "Music").getOrThrow()

        assertThat(report.fetchedFromApple).isEqualTo(100)
        assertThat(report.unresolvedTrackIds).isEqualTo(50)
        coVerify(exactly = 2) { dao.upsertTracks(match { it.size == 50 }) }
        coVerify(exactly = 1) { tokenStore.saveMetadataRetryState(any(), 50, any()) }
    }

    @Test
    fun `fetchMissingMetadata recovers delisted track IDs via filename search fallback`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val delistedVariant = TelegramTrackVariantEntity(
            appleTrackId = "1189171833",
            codec = "aac",
            telegramChatId = -1001L,
            telegramMessageId = 2277L,
            fileId = 77,
            uniqueFileId = "u77",
            fileName = "14_Aaromale_From_Vinnathaandi_Varuvaayaa_A_R_Rahman_&_Alphons_Joseph.m4a",
            mimeType = "audio/mp4",
            durationSec = 282
        )
        coEvery { dao.getAllVariantTrackIds() } returns listOf("1189171833")
        coEvery { dao.getCachedTrackIds(listOf("1189171833")) } returns emptyList()
        coEvery { dao.getAllVariants() } returns listOf(delistedVariant)
        coEvery { scraper.fetchSongsByIds(listOf("1189171833")) } returns emptyMap()
        coEvery {
            scraper.searchSongMetadata(
                query = "Aaromale",
                hintTokens = match { "aaromale" in it && "rahman" in it },
                targetDurationSec = 282
            )
        } returns AppleMusicTrackMetadata(
            trackId = "929578232",
            title = """Aaromale (From "Vinnathaandi Varuvaayaa")""",
            artistName = "A.R. Rahman & Alphons Joseph",
            albumName = "Big FM Rahman Ungaludan",
            storefront = "in"
        )

        val (fetched, unresolved, _) = repository().fetchMissingMetadata()

        assertThat(fetched).isEqualTo(1)
        assertThat(unresolved).isEqualTo(0)
        coVerify(exactly = 1) {
            dao.upsertTracks(
                match {
                    it.single().trackId == "1189171833" &&
                        it.single().artistName == "A.R. Rahman & Alphons Joseph"
                }
            )
        }
    }

    @Test
    fun `refreshMusicLibraryProjection separates canonical individual artists with portraits and multi-artist crossrefs`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val arRahman = com.hitarashi.multibox.data.database.AppleArtistEntity(
            artistId = "3249567",
            projectionArtistId = AppleCatalogRepository.stableNegativeId("tg_artist", "3249567"),
            name = "A.R. Rahman",
            artworkUrlTemplate = "https://is1-ssl.mzstatic.com/image/thumb/{w}x{h}bb.{f}"
        )
        val sidSriram = com.hitarashi.multibox.data.database.AppleArtistEntity(
            artistId = "901234",
            projectionArtistId = AppleCatalogRepository.stableNegativeId("tg_artist", "901234"),
            name = "Sid Sriram",
            artworkUrlTemplate = "https://is1-ssl.mzstatic.com/image/thumb/sid/{w}x{h}bb.{f}"
        )
        val variant = TelegramTrackVariantEntity(
            appleTrackId = "1001",
            codec = "alac",
            telegramChatId = -1001L,
            telegramMessageId = 10L,
            fileId = 1,
            uniqueFileId = "u1",
            fileName = "ennodu.m4a",
            durationSec = 300
        )
        val track = AppleTrackEntity(
            trackId = "1001",
            title = "Ennodu Nee Irundhaal",
            artistName = "A.R. Rahman & Sid Sriram",
            albumName = "I",
            albumCatalogId = "8888",
            artistCatalogIdsJson = """["3249567","901234"]"""
        )

        coEvery { dao.getAllVariants() } returns listOf(variant)
        coEvery { dao.getCachedTracksWithVariants() } returns listOf(
            AppleTrackWithVariantsRelation(track = track, variants = listOf(variant))
        )
        coEvery { dao.getAllAppleArtists() } returns listOf(arRahman, sidSriram)

        repository().refreshMusicLibraryProjection()

        coVerify(exactly = 1) {
            musicDao.incrementalSyncMusicData(
                songs = match { it.single().artistName == "A.R. Rahman & Sid Sriram" },
                albums = any(),
                artists = match { list ->
                    list.map { it.name } == listOf("A.R. Rahman", "Sid Sriram") &&
                        list[0].imageUrl == "https://is1-ssl.mzstatic.com/image/thumb/800x800bb.jpg" &&
                        list[1].imageUrl == "https://is1-ssl.mzstatic.com/image/thumb/sid/800x800bb.jpg"
                },
                crossRefs = match { refs -> refs.size == 2 && refs[0].isPrimary && !refs[1].isPrimary },
                deletedSongIds = emptyList()
            )
        }
    }

    @Test
    fun `importApplePlaylist persists pending tracks and reconciles automatically when uploaded to Telegram`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val localPlaylistDao = mockk<LocalPlaylistDao>(relaxUnitFun = true)
        coEvery { localPlaylistDao.getPlaylistById("apple_pl:pl.mix1") } returns null andThen PlaylistEntity(
            id = "apple_pl:pl.mix1",
            name = "Evening Classics",
            createdAt = 1L,
            lastModified = 1L,
            source = AppleCatalogRepository.APPLE_PLAYLIST_SOURCE
        )

        val ownedTrack1 = AppleTrackEntity(
            trackId = "tg-100",
            title = "Clair de Lune",
            artistName = "Claude Debussy",
            albumName = "Debussy Favorites",
            isrc = "FR-ISRC-01"
        )
        val ownedVariant1 = TelegramTrackVariantEntity(
            appleTrackId = "tg-100",
            codec = "alac",
            telegramChatId = -1L,
            telegramMessageId = 1L,
            fileId = 10,
            uniqueFileId = "u10",
            fileName = "clair.m4a",
            durationSec = 280
        )
        coEvery { dao.getAllVariants() } returns listOf(ownedVariant1)
        coEvery { dao.getCachedTracksWithVariants() } returns listOf(
            AppleTrackWithVariantsRelation(track = ownedTrack1, variants = listOf(ownedVariant1))
        )

        val repo = AppleCatalogRepository(
            telegramChannelFeedGateway = feedGateway,
            appleMusicScraper = scraper,
            appleCatalogDao = dao,
            musicDao = musicDao,
            tokenStore = tokenStore,
            codecSupport = codecSupport,
            userPreferencesRepository = userPreferencesRepository,
            deleteOfflineFile = { true },
            localFileExists = { true },
            localPlaylistDao = localPlaylistDao
        )

        val detail = AppleMusicPlaylistDetail(
            playlist = AppleMusicPlaylistSummary(
                playlistId = "pl.mix1",
                name = "Evening Classics",
                curatorName = "Apple Music"
            ),
            tracks = listOf(
                AppleMusicTrackMetadata(
                    trackId = "apple-t1",
                    title = "Clair de Lune (Remastered)",
                    artistName = "Debussy",
                    albumName = "Suites",
                    isrc = "FR-ISRC-01"
                ),
                AppleMusicTrackMetadata(
                    trackId = "apple-t2",
                    title = "Gymnopédie No. 1",
                    artistName = "Erik Satie",
                    albumName = "Piano Works"
                )
            )
        )

        val importResult = repo.importApplePlaylist(detail)
        val expectedSong1Id = AppleCatalogRepository.stableNegativeId("tg_song", "tg-100")

        assertThat(importResult.localPlaylistId).isEqualTo("apple_pl:pl.mix1")
        assertThat(importResult.totalCount).isEqualTo(2)
        assertThat(importResult.matchedCount).isEqualTo(1)
        coVerify { dao.replaceApplePlaylistWithTracks(match { it.applePlaylistId == "pl.mix1" }, match { it.size == 2 }) }
        coVerify { localPlaylistDao.replacePlaylistSongs("apple_pl:pl.mix1", listOf(expectedSong1Id.toString())) }

        // Simulate apple-t2 later being uploaded to Telegram & projected
        val savedPlaylistEntity = ApplePlaylistEntity(
            applePlaylistId = "pl.mix1",
            localPlaylistId = "apple_pl:pl.mix1",
            name = "Evening Classics"
        )
        val savedTracks = listOf(
            ApplePlaylistTrackEntity("pl.mix1", 0, "apple-t1", "Clair de Lune (Remastered)", "Debussy", "Suites", isrc = "FR-ISRC-01"),
            ApplePlaylistTrackEntity("pl.mix1", 1, "apple-t2", "Gymnopédie No. 1", "Erik Satie", "Piano Works")
        )
        val ownedTrack2 = AppleTrackEntity(
            trackId = "apple-t2",
            title = "Gymnopédie No. 1",
            artistName = "Erik Satie",
            albumName = "Piano Works"
        )
        val ownedVariant2 = ownedVariant1.copy(appleTrackId = "apple-t2", telegramMessageId = 2L, fileId = 11, uniqueFileId = "u11")

        coEvery { dao.getAllVariants() } returns listOf(ownedVariant1, ownedVariant2)
        coEvery { dao.getCachedTracksWithVariants() } returns listOf(
            AppleTrackWithVariantsRelation(track = ownedTrack1, variants = listOf(ownedVariant1)),
            AppleTrackWithVariantsRelation(track = ownedTrack2, variants = listOf(ownedVariant2))
        )
        coEvery { dao.getAllApplePlaylists() } returns listOf(savedPlaylistEntity)
        coEvery { dao.getApplePlaylistTracks("pl.mix1") } returns savedTracks

        repo.refreshMusicLibraryProjection()

        val expectedSong2Id = AppleCatalogRepository.stableNegativeId("tg_song", "apple-t2")
        coVerify {
            localPlaylistDao.replacePlaylistSongs(
                "apple_pl:pl.mix1",
                listOf(expectedSong1Id.toString(), expectedSong2Id.toString())
            )
        }
    }

    @Test
    fun `backfillRichArtistsAndAlbumsIfNeeded deduplicates shared albums and persists cooldown`() = runTest {
        val sharedAlbumTracks = (1..3).map { idx ->
            AppleTrackEntity(
                trackId = "t$idx",
                title = "Track $idx",
                artistName = "Artist",
                albumName = "Album",
                albumCatalogId = "alb-1",
                artistCatalogIdsJson = """["art-1","art-missing"]"""
            )
        }
        val relations = sharedAlbumTracks.map { track ->
            AppleTrackWithVariantsRelation(
                track = track,
                variants = listOf(
                    TelegramTrackVariantEntity(
                        appleTrackId = track.trackId,
                        codec = "alac",
                        telegramChatId = -1001L,
                        telegramMessageId = track.trackId.removePrefix("t").toLong(),
                        fileId = 1,
                        uniqueFileId = track.trackId,
                        fileName = "${track.trackId}.m4a"
                    )
                )
            )
        }

        coEvery { dao.getCachedTracksWithVariants() } returns relations
        coEvery { dao.getAllAppleArtists() } returns emptyList()
        coEvery { dao.getAllAppleAlbums() } returns emptyList()
        coEvery { tokenStore.getBackfillRetryState() } returns null
        coEvery { scraper.fetchSongsByIds(listOf("t1")) } returns mapOf(
            "t1" to AppleMusicTrackMetadata(
                trackId = "t1",
                title = "Track 1",
                artistName = "Artist",
                albumName = "Album",
                albumCatalogId = "alb-1",
                artistCatalogIds = listOf("art-1", "art-missing"),
                artists = listOf(AppleMusicArtistSummary(artistId = "art-1", name = "Artist")),
                albumSummary = AppleMusicAlbumSummary(
                    albumId = "alb-1",
                    title = "Album",
                    artistName = "Artist"
                )
            )
        )

        repository().backfillRichArtistsAndAlbumsIfNeeded()

        coVerify(exactly = 1) { scraper.fetchSongsByIds(listOf("t1")) }
        coVerify(exactly = 1) { tokenStore.saveBackfillRetryState(any(), 1, 1L) }

        // Next cold start with a fresh repository instance hits the persisted 7-day cooldown.
        coEvery { tokenStore.getBackfillRetryState() } returns Triple(
            Clock.System.now().toEpochMilliseconds(),
            1,
            1L
        )
        repository().backfillRichArtistsAndAlbumsIfNeeded()
        coVerify(exactly = 1) { scraper.fetchSongsByIds(any()) }
    }

    @Test
    fun `projectTracksToLibrary queries only touched track IDs without scanning entire catalog`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val variant = TelegramTrackVariantEntity(
            appleTrackId = "900",
            codec = "alac",
            telegramChatId = -100111L,
            telegramMessageId = 77L,
            fileId = 555,
            uniqueFileId = "u555",
            fileName = "song.m4a",
            mimeType = "audio/mp4",
            fileSizeBytes = 10_000_000L,
            durationSec = 200,
            addedAt = 1_700_000_000L
        )
        val appleEntity = AppleTrackEntity(
            trackId = "900",
            title = "Starboy",
            artistName = "The Weeknd",
            albumName = "Starboy",
            genresJson = """["Pop"]""",
            releaseDate = "2016-11-25",
            trackNumber = 1,
            discNumber = 1,
            durationMs = 230_000L,
            artworkUrlTemplate = "https://is1.mzstatic.com/{w}x{h}.{f}",
            albumCatalogId = "1440871397",
            artistCatalogIdsJson = """["479756766"]"""
        )
        coEvery { dao.getVariantsForTrackIds(listOf("900")) } returns listOf(variant)
        coEvery { dao.getTracksByIds(listOf("900")) } returns listOf(appleEntity)

        repository().projectTracksToLibrary(listOf("900"))

        coVerify(exactly = 0) { dao.getAllVariants() }
        coVerify(exactly = 0) { dao.getCachedTracksWithVariants() }
        coVerify(exactly = 1) {
            musicDao.incrementalSyncMusicData(
                match { it.size == 1 && it.first().title == "Starboy" },
                any(),
                any(),
                any(),
                emptyList()
            )
        }
    }

    @Test
    fun `matchAndEnrichOwnedFromSearch persists owned unenriched tracks and ignores unowned hits`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val ownedVariant = TelegramTrackVariantEntity(
            appleTrackId = "owned-1",
            codec = "alac",
            telegramChatId = -100111L,
            telegramMessageId = 10L,
            fileId = 101,
            uniqueFileId = "u101",
            fileName = "owned.m4a",
            addedAt = 1_700_000_000L
        )
        val ownedMeta = AppleMusicTrackMetadata(
            trackId = "owned-1",
            title = "After Hours",
            artistName = "The Weeknd",
            albumName = "After Hours"
        )
        val unownedMeta = AppleMusicTrackMetadata(
            trackId = "unowned-2",
            title = "Someone Else",
            artistName = "Other Artist",
            albumName = "Other Album"
        )
        coEvery { dao.getExistingVariantTrackIds(any()) } returns listOf("owned-1")
        coEvery { dao.getCachedTrackIds(listOf("owned-1")) } returns emptyList()
        coEvery { dao.getVariantsForTrackIds(listOf("owned-1")) } returns listOf(ownedVariant)
        coEvery { dao.getTracksByIds(listOf("owned-1")) } returns listOf(
            AppleTrackEntity(
                trackId = "owned-1",
                title = "After Hours",
                artistName = "The Weeknd",
                albumName = "After Hours"
            )
        )

        val enriched = repository().matchAndEnrichOwnedFromSearch(
            AppleMusicCatalogSearchResults(songs = listOf(ownedMeta, unownedMeta))
        )

        assertThat(enriched).isEqualTo(1)
        coVerify(exactly = 1) { dao.upsertTracks(match { it.map { t -> t.trackId } == listOf("owned-1") }) }
        coVerify(exactly = 1) {
            musicDao.incrementalSyncMusicData(
                match { it.size == 1 && it.first().title == "After Hours" },
                any(),
                any(),
                any(),
                any()
            )
        }
    }

    @Test
    fun `enrichTrackIdsOnDemand skips cached IDs and cools down unresolved IDs`() = runTest {
        coEvery { dao.getExistingVariantTrackIds(any()) } returns listOf("cached-1", "miss-1")
        coEvery { dao.getCachedTrackIds(any()) } returns listOf("cached-1")
        coEvery { scraper.fetchSongsByIds(listOf("miss-1")) } returns emptyMap()

        val repo = repository()
        assertThat(repo.enrichTrackIdsOnDemand(listOf("cached-1", "miss-1"))).isEqualTo(0)
        // Immediate second viewport scroll for the same unresolved ID must hit backoff cooldown.
        assertThat(repo.enrichTrackIdsOnDemand(listOf("miss-1"))).isEqualTo(0)

        coVerify(exactly = 1) { scraper.fetchSongsByIds(listOf("miss-1")) }
    }

    @Test
    fun `syncMusicChannelPage with enrichInline false indexes variants without calling Apple API`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        coEvery {
            feedGateway.scanChatAudio(
                chatId = -1001L,
                afterMessageId = null,
                maxMessages = 400
            )
        } returns Result.success(
            TelegramAudioScanResult(
                messages = listOf(
                    TelegramCatalogAudioMessage(
                        chatId = -1001L,
                        messageId = 55L,
                        fileId = 55,
                        uniqueFileId = "u55",
                        fileName = "01 - Track.m4a",
                        mimeType = "audio/mp4",
                        fileSizeBytes = 10_000_000L,
                        durationSec = 180,
                        caption = """{"codec":"alac","track_id":"444"}""",
                        dateEpochSec = 1_700_000_000L
                    )
                ),
                reachedHistoryEnd = true,
                oldestScannedMessageId = 55L
            )
        )

        val outcome = repository().syncMusicChannelPage(
            chatId = -1001L,
            chatTitle = "Music",
            enrichInline = false
        ).getOrThrow()

        assertThat(outcome.parsedItems).isEqualTo(1)
        coVerify(exactly = 0) { scraper.fetchSongsByIds(any()) }
        coVerify(exactly = 1) { dao.upsertVariants(match { it.single().appleTrackId == "444" }) }
    }

    @Test
    fun `ensureSongArtistsHydrated resolves unlinked collaborator via Apple Music catalog`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val arRahman = AppleMusicArtistSummary(artistId = "3249567", name = "A.R. Rahman")
        val arAmeen = AppleMusicArtistSummary(artistId = "777777", name = "A.R. Ameen")
        val initialTrack = AppleTrackEntity(
            trackId = "2002",
            title = "Maula Wa Sallim",
            artistName = "A.R. Rahman & A.R. Ameen",
            albumName = "OK Kanmani",
            artistCatalogIdsJson = """["3249567"]"""
        )
        val arRahmanEntity = com.hitarashi.multibox.data.database.AppleArtistEntity(
            artistId = "3249567",
            projectionArtistId = AppleCatalogRepository.stableNegativeId("tg_artist", "3249567"),
            name = "A.R. Rahman"
        )
        val arAmeenEntity = com.hitarashi.multibox.data.database.AppleArtistEntity(
            artistId = "777777",
            projectionArtistId = AppleCatalogRepository.stableNegativeId("tg_artist", "777777"),
            name = "A.R. Ameen"
        )
        val songId = AppleCatalogRepository.stableNegativeId("tg_song", "2002")
        val variant = TelegramTrackVariantEntity(
            appleTrackId = "2002",
            codec = "alac",
            telegramChatId = -1001L,
            telegramMessageId = 22L,
            fileId = 2,
            uniqueFileId = "u2",
            fileName = "maula.m4a",
            durationSec = 240
        )

        coEvery { dao.findTrackByTelegramMessage(-1001L, 22L) } returns initialTrack
        coEvery { dao.getAppleArtistsByIds(listOf("3249567")) } returns listOf(arRahmanEntity)
        coEvery { dao.getAppleArtistsByIds(listOf("3249567", "777777")) } returns listOf(arRahmanEntity, arAmeenEntity)
        coEvery { musicDao.getSongByIdOnce(songId) } returns null
        coEvery { musicDao.getArtistsForSongList(songId) } returns emptyList()
        coEvery { scraper.fetchSongsByIds(listOf("2002")) } returns mapOf(
            "2002" to AppleMusicTrackMetadata(
                trackId = "2002",
                title = "Maula Wa Sallim",
                artistName = "A.R. Rahman & A.R. Ameen",
                albumName = "OK Kanmani",
                artistCatalogIds = listOf("3249567"),
                artists = listOf(arRahman)
            )
        )
        coEvery { dao.findAppleArtistByExactName("A.R. Ameen") } returns null
        coEvery { scraper.searchCatalog("A.R. Ameen", limit = 5) } returns AppleMusicCatalogSearchResults(
            artists = listOf(arAmeen)
        )
        coEvery { dao.getVariantsForTrackIds(listOf("2002")) } returns listOf(variant)
        coEvery { dao.getTracksByIds(listOf("2002")) } returns listOf(
            initialTrack.copy(artistCatalogIdsJson = """["3249567","777777"]""")
        )

        repository().ensureSongArtistsHydrated(songId = songId, chatId = -1001L, messageId = 22L)

        coVerify(exactly = 1) {
            dao.upsertTracks(match { it.single().artistCatalogIdsJson == """["3249567","777777"]""" })
        }
        coVerify(atLeast = 1) {
            musicDao.incrementalSyncMusicData(
                match { songs -> songs.single().artistsJson?.contains("A.R. Ameen") == true },
                any(),
                match { artists -> artists.size == 2 },
                match { refs -> refs.size == 2 },
                any()
            )
        }
    }

    @Test
    fun `ensureSongArtistsHydrated preserves single band names containing ampersand`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val songId = AppleCatalogRepository.stableNegativeId("tg_song", "3003")
        val track = AppleTrackEntity(
            trackId = "3003",
            title = "The Sound of Silence",
            artistName = "Simon & Garfunkel",
            albumName = "Sounds of Silence",
            artistCatalogIdsJson = """["497111"]"""
        )
        val bandArtistEntity = com.hitarashi.multibox.data.database.AppleArtistEntity(
            artistId = "497111",
            projectionArtistId = AppleCatalogRepository.stableNegativeId("tg_artist", "497111"),
            name = "Simon & Garfunkel"
        )
        val projArtistId = AppleCatalogRepository.stableNegativeId("tg_artist", "497111")

        coEvery { dao.findTrackByTelegramMessage(-1001L, 33L) } returns track
        coEvery { dao.getAppleArtistsByIds(listOf("497111")) } returns listOf(bandArtistEntity)
        coEvery { musicDao.getSongByIdOnce(songId) } returns SongEntity(
            id = songId,
            title = "The Sound of Silence",
            artistName = "Simon & Garfunkel",
            artistId = projArtistId,
            artistsJson = """[{"id":$projArtistId,"name":"Simon & Garfunkel","isPrimary":true}]""",
            albumName = "Sounds of Silence",
            albumId = -1L,
            contentUriString = "tg://chat/-1001/msg/33?file=1",
            albumArtUriString = null,
            duration = 180_000L,
            genre = null,
            filePath = "",
            parentDirectoryPath = ""
        )
        coEvery { musicDao.getArtistsForSongList(songId) } returns listOf(
            ArtistEntity(id = projArtistId, name = "Simon & Garfunkel", trackCount = 1)
        )

        repository().ensureSongArtistsHydrated(songId = songId, chatId = -1001L, messageId = 33L)

        coVerify(exactly = 0) { scraper.fetchSongsByIds(any()) }
        coVerify(exactly = 0) { scraper.searchCatalog(any(), any()) }
    }
}
