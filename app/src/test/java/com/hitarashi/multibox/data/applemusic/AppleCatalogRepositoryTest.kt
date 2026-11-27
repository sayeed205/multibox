package com.hitarashi.multibox.data.applemusic

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.AppleTrackEntity
import com.hitarashi.multibox.data.database.AppleTrackWithVariantsRelation
import com.hitarashi.multibox.data.database.TelegramTrackVariantEntity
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
    private val scraper = mockk<AppleMusicScraperService>()
    private val dao = mockk<AppleCatalogDao>(relaxUnitFun = true)
    private val tokenStore = mockk<AppleMusicTokenStore>(relaxUnitFun = true)
    private val codecSupport = mockk<PlatformAudioCodecSupport>()

    private fun repository(): AppleCatalogRepository =
        AppleCatalogRepository(gateway, scraper, dao, tokenStore, codecSupport)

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
        coEvery { gateway.scanChatAudioMessages(-1001L, 300) } returns Result.success(msgs)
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
}
