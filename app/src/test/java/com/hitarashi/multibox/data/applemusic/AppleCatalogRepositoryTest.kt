package com.hitarashi.multibox.data.applemusic

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramAudioScanResult
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.database.AlbumEntity
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.AppleTrackEntity
import com.hitarashi.multibox.data.database.AppleTrackWithVariantsRelation
import com.hitarashi.multibox.data.database.ArtistEntity
import com.hitarashi.multibox.data.database.MusicDao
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

class AppleCatalogRepositoryTest {

    private val gateway = mockk<TelegramMediaCatalogGateway>()
    private val scraper = mockk<AppleMusicCatalogClient>()
    private val dao = mockk<AppleCatalogDao>(relaxUnitFun = true) {
        coEvery { getAllVariants() } returns emptyList()
        coEvery { getVariantsForChat(any()) } returns emptyList()
        coEvery { getVariantsByMessages(any(), any()) } returns emptyList()
        coEvery { getCachedTracksWithVariants() } returns emptyList()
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
            telegramCatalogGateway = gateway,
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

        every { dao.observeCachedTracksWithVariants() } returns flowOf(
            listOf(
                AppleTrackWithVariantsRelation(
                    track = AppleTrackEntity(trackId = "100", title = "Alpha", artistName = "A", albumName = "B"),
                    variants = listOf(cachedVariant)
                )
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
        coEvery { gateway.scanChatAudioHistory(-1001L, 2_000) } returns Result.success(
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

        val chats = listOf(TelegramChatSummary(-99L, "Channel", true))
        coEvery { gateway.listChats(60) } returns Result.success(chats)
        assertThat(repo.listAccessibleChats().getOrThrow()).isEqualTo(chats)

        repo.markVariantLocalPath("10", "alac", "/tmp/10.m4a")
        coVerify { dao.updateVariantLocalPath("10", "alac", "/tmp/10.m4a") }

        val standaloneVariant = AppleMusicAudioVariant("10", "alac", -1L, 1L, 1, "u", "f.m4a")
        val built = repo.buildTrackFromVariant(standaloneVariant)
        assertThat(built.preferredVariant).isEqualTo(standaloneVariant)
        assertThat(built.metadata).isNull()
    }

    @Test
    fun `connectAndConfigureBot persists bot binding and triggers initial music channel sync`() = runTest {
        every { codecSupport.supportsDolbyEac3() } returns false
        val bot = TelegramBotSummary(100L, 100L, "Multibox Bot", "multibox_bot")
        val musicChannel = TelegramAssignedChannel(-100111L, TelegramChannelPurpose.MUSIC, "ALAC Vault")
        val videoChannel = TelegramAssignedChannel(-100222L, TelegramChannelPurpose.VIDEO, "Video Vault")
        val connectedOutcome = BotHandshakeOutcome.Connected(
            bot = bot,
            channels = listOf(videoChannel, musicChannel),
            joinedCount = 2,
            folderUpdated = true,
            mutedCount = 2
        )

        coEvery { gateway.connectBot(bot) } returns Result.success(connectedOutcome)
        coEvery { gateway.scanChatAudioHistory(-100111L, 2_000) } returns Result.success(
            TelegramAudioScanResult(messages = emptyList(), reachedHistoryEnd = true)
        )

        val repo = repository()
        val result = repo.connectAndConfigureBot(bot).getOrThrow()

        assertThat(result).isEqualTo(connectedOutcome)
        coVerify { tokenStore.saveBotBinding(TelegramBotBinding(bot, listOf(videoChannel, musicChannel))) }
        coVerify { gateway.scanChatAudioHistory(-100111L, 2_000) }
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
}
