package com.hitarashi.multibox.data.readings

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import com.hitarashi.multibox.core.model.telegram.TelegramMediaScanResult
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.applemusic.TelegramBotBinding
import com.hitarashi.multibox.data.database.ReadingChapterEntity
import com.hitarashi.multibox.data.database.ReadingDao
import com.hitarashi.multibox.data.database.ReadingSeriesEntity
import com.hitarashi.multibox.data.video.MediaScrobbleCoordinator
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class ReadingsRepositoryTitlePriorityTest {

    @Test
    fun `prioritizes API series and chapter titles while keeping caption title optional`() = runTest {
        val context = mockk<Context>(relaxed = true)
        val dao = mockk<ReadingDao>(relaxed = true)
        val tokenStore = mockk<AppleMusicTokenStore>(relaxed = true)
        val gateway = mockk<TelegramMediaCatalogGateway>(relaxed = true)
        val metadataClient = mockk<ReadingMetadataClient>()
        val scrobbler = mockk<MediaScrobbleCoordinator>(relaxed = true)
        val json = Json { ignoreUnknownKeys = true; isLenient = true }

        val bot = TelegramBotSummary(1L, 1L, "Multibox", "multibox_bot")
        val readingsChannel = TelegramAssignedChannel(-100777L, TelegramChannelPurpose.READINGS, "Multibox - Readings")
        every { tokenStore.observeBotBinding() } returns flowOf(TelegramBotBinding(bot, listOf(readingsChannel)))

        coEvery { dao.getAllSeries() } returns emptyList()
        coEvery { dao.getChaptersForChat(-100777L) } returns emptyList()
        val seriesSlot = slot<List<ReadingSeriesEntity>>()
        val chaptersSlot = slot<List<ReadingChapterEntity>>()
        coEvery { dao.upsertSeries(capture(seriesSlot)) } returns Unit
        coEvery { dao.upsertChapters(capture(chaptersSlot)) } returns Unit

        coEvery { gateway.scanChatMediaHistory(-100777L, 2_000) } returns Result.success(
            TelegramMediaScanResult(
                reachedHistoryEnd = true,
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 10L,
                        fileId = 10,
                        uniqueFileId = "uf10",
                        fileName = "Bleach - v01c001.cbz",
                        mimeType = "application/vnd.comicbook+zip",
                        fileSizeBytes = 10_000L,
                        durationSec = 0,
                        dateEpochSec = 1000L,
                        caption = """{"type":"manga","ids":{"anilist":30012,"md":"md-bleach"},"vol":1,"ch":1,"dir":"rtl"}"""
                    ),
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 11L,
                        fileId = 11,
                        uniqueFileId = "uf11",
                        fileName = "Bleach - v01c002.cbz",
                        mimeType = "application/vnd.comicbook+zip",
                        fileSizeBytes = 10_000L,
                        durationSec = 0,
                        dateEpochSec = 1001L,
                        caption = """{"type":"manga","ids":{"anilist":30012,"md":"md-bleach"},"vol":1,"ch":2,"title":"Caption Ch 2","dir":"rtl"}"""
                    ),
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 12L,
                        fileId = 12,
                        uniqueFileId = "uf12",
                        fileName = "Bleach - v01c003.cbz",
                        mimeType = "application/vnd.comicbook+zip",
                        fileSizeBytes = 10_000L,
                        durationSec = 0,
                        dateEpochSec = 1002L,
                        caption = """{"type":"manga","ids":{"anilist":30012,"md":"md-bleach"},"vol":1,"ch":3,"title":"Caption Fallback Ch 3","dir":"rtl"}"""
                    )
                )
            )
        )

        coEvery {
            metadataClient.resolveReading(ReadingMediaType.MANGA, any(), any())
        } returns Result.success(
            ResolvedReadingMetadata(
                title = "Bleach",
                recommendedDirection = ReadingDirection.RTL,
                ids = MediaExternalIds(anilist = "30012", md = "md-bleach"),
                providerRatings = listOf(MediaProviderRating("anilist", "8.0", 8.0f)),
                chapterTitles = mapOf(
                    "1" to "API Death & Strawberry",
                    "2" to "API Starter"
                )
            )
        )

        val repo = ReadingsRepository(
            context = context,
            readingDao = dao,
            tokenStore = tokenStore,
            telegramGateway = gateway,
            readingMetadataClient = metadataClient,
            scrobbleCoordinator = scrobbler,
            json = json
        )

        val report = repo.syncAssignedReadingChannels().getOrThrow()
        assertThat(report.syncedSeries).isEqualTo(1)
        assertThat(report.syncedChapters).isEqualTo(3)

        assertThat(seriesSlot.captured.single().title).isEqualTo("Bleach")
        val byCh = chaptersSlot.captured.associateBy { it.chapterNumber }
        assertThat(byCh[1f]?.title).isEqualTo("API Death & Strawberry")
        assertThat(byCh[2f]?.title).isEqualTo("API Starter")
        assertThat(byCh[3f]?.title).isEqualTo("Caption Fallback Ch 3")
    }
}
