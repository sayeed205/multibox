package com.hitarashi.multibox.data.readings

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramMediaScanResult
import com.hitarashi.multibox.data.database.ReadingChapterEntity
import com.hitarashi.multibox.data.database.ReadingDao
import com.hitarashi.multibox.data.database.ReadingSeriesEntity
import com.hitarashi.multibox.data.telegram.TelegramBotBinding
import com.hitarashi.multibox.data.telegram.TelegramBotBindingStore
import com.hitarashi.multibox.data.video.MediaScrobbleCoordinator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class ReadingsRepositoryTitlePriorityTest {

    @Test
    fun `prioritizes API series and chapter titles while keeping caption title optional`() = runTest {
        val context = mockk<Context>(relaxed = true)
        val dao = mockk<ReadingDao>(relaxed = true)
        val bindingStore = mockk<TelegramBotBindingStore>(relaxed = true)
        val gateway = mockk<TelegramChannelFeedGateway>(relaxed = true)
        val metadataClient = mockk<ReadingMetadataClient>()
        val scrobbler = mockk<MediaScrobbleCoordinator>(relaxed = true)

        val bot = TelegramBotSummary(1L, 1L, "Multibox", "multibox_bot")
        val readingsChannel = TelegramAssignedChannel(-100777L, TelegramChannelPurpose.READINGS, "Multibox - Readings")
        every { bindingStore.observeBotBinding() } returns flowOf(TelegramBotBinding(bot, listOf(readingsChannel)))

        coEvery { dao.getAllSeries() } returns emptyList()
        coEvery { dao.getChaptersForChat(-100777L) } returns emptyList()
        val seriesSlot = slot<List<ReadingSeriesEntity>>()
        val chaptersSlot = slot<List<ReadingChapterEntity>>()
        coEvery { dao.upsertSeries(capture(seriesSlot)) } returns Unit
        coEvery { dao.upsertChapters(capture(chaptersSlot)) } returns Unit

        coEvery { gateway.scanChatMedia(-100777L, afterMessageId = null, maxMessages = 2_000) } returns Result.success(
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
            botBindingStore = bindingStore,
            telegramChannelFeedGateway = gateway,
            telegramFileStreamGateway = mockk(relaxed = true),
            readingMetadataClient = metadataClient,
            scrobbleCoordinator = scrobbler
        )

        val report = repo.syncAssignedReadingChannels().getOrThrow()
        assertThat(report.syncedSeries).isEqualTo(1)
        assertThat(report.syncedChapters).isEqualTo(3)

        assertThat(seriesSlot.captured.single().title).isEqualTo("Bleach")
        val byCh = chaptersSlot.captured.associateBy { it.chapterNumber }
        assertThat(byCh[1f]?.title).isEqualTo("API Death & Strawberry")
        assertThat(byCh[2f]?.title).isEqualTo("API Starter")
        assertThat(byCh[3f]?.title).isEqualTo("Caption Fallback Ch 3")
        assertThat(seriesSlot.captured.single().chapterTitlesJson).contains("API Death & Strawberry")
        assertThat(seriesSlot.captured.single().metadataFetchedAt).isGreaterThan(0L)
    }

    @Test
    fun `applies cached chapterTitlesJson to newly arrived chapters and refreshes when uncached`() = runTest {
        val context = mockk<Context>(relaxed = true)
        val dao = mockk<ReadingDao>(relaxed = true)
        val bindingStore = mockk<TelegramBotBindingStore>(relaxed = true)
        val gateway = mockk<TelegramChannelFeedGateway>(relaxed = true)
        val metadataClient = mockk<ReadingMetadataClient>()
        val scrobbler = mockk<MediaScrobbleCoordinator>(relaxed = true)

        val bot = TelegramBotSummary(1L, 1L, "Multibox", "multibox_bot")
        val readingsChannel = TelegramAssignedChannel(-100777L, TelegramChannelPurpose.READINGS, "Multibox - Readings")
        every { bindingStore.observeBotBinding() } returns flowOf(TelegramBotBinding(bot, listOf(readingsChannel)))

        val now = System.currentTimeMillis()
        val cachedSeries = ReadingSeriesEntity(
            seriesKey = "reading:anilist:87216",
            readingType = "manga",
            anilistId = "87216",
            mdId = "md-dm",
            title = "Demon Slayer: Kimetsu no Yaiba",
            coverUrl = "https://img/cover.jpg",
            providerRatingsJson = """[{"provider":"anilist","scoreText":"8.5","normalizedTenScale":8.5}]""",
            chapterTitlesJson = """{"1":"Cruelty","2":"The Stranger","5":"Tomioka Giyuu's Crow"}""",
            metadataFetchedAt = now - 5_000L,
            updatedAt = now - 5_000L
        )
        coEvery { dao.getAllSeries() } returns listOf(cachedSeries)
        coEvery { dao.getChaptersForChat(-100777L) } returns listOf(
            ReadingChapterEntity(
                chapterKey = "reading:anilist:87216|c1",
                seriesKey = "reading:anilist:87216",
                telegramChatId = -100777L,
                telegramMessageId = 100L,
                telegramFileId = 100,
                fileName = "Demon Slayer - v01c001.cbz",
                readingType = "manga",
                volumeNumber = 1f,
                chapterNumber = 1f,
                title = "Cruelty"
            ),
            ReadingChapterEntity(
                chapterKey = "reading:anilist:87216|c2",
                seriesKey = "reading:anilist:87216",
                telegramChatId = -100777L,
                telegramMessageId = 101L,
                telegramFileId = 101,
                fileName = "Demon Slayer - v01c002.cbz",
                readingType = "manga",
                volumeNumber = 1f,
                chapterNumber = 2f,
                title = "The Stranger"
            )
        )

        val seriesSlot = slot<List<ReadingSeriesEntity>>()
        val chaptersSlot = slot<List<ReadingChapterEntity>>()
        coEvery { dao.upsertSeries(capture(seriesSlot)) } returns Unit
        coEvery { dao.upsertChapters(capture(chaptersSlot)) } returns Unit

        // New chapter 5 arrives within cache TTL and its title is already in chapterTitlesJson: zero API calls!
        coEvery { gateway.scanChatMedia(-100777L, afterMessageId = null, maxMessages = 2_000) } returns Result.success(
            TelegramMediaScanResult(
                reachedHistoryEnd = true,
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 100L,
                        fileId = 100,
                        uniqueFileId = "u100",
                        fileName = "Demon Slayer - v01c001.cbz",
                        mimeType = "application/vnd.comicbook+zip",
                        fileSizeBytes = 1000L,
                        durationSec = 0,
                        dateEpochSec = 1000L,
                        caption = """{"type":"manga","ids":{"anilist":87216,"md":"md-dm"},"vol":1,"ch":1}"""
                    ),
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 101L,
                        fileId = 101,
                        uniqueFileId = "u101",
                        fileName = "Demon Slayer - v01c002.cbz",
                        mimeType = "application/vnd.comicbook+zip",
                        fileSizeBytes = 1000L,
                        durationSec = 0,
                        dateEpochSec = 1001L,
                        caption = """{"type":"manga","ids":{"anilist":87216,"md":"md-dm"},"vol":1,"ch":2}"""
                    ),
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 102L,
                        fileId = 102,
                        uniqueFileId = "u102",
                        fileName = "Demon Slayer - v01c005.cbz",
                        mimeType = "application/vnd.comicbook+zip",
                        fileSizeBytes = 1000L,
                        durationSec = 0,
                        dateEpochSec = 1002L,
                        caption = """{"type":"manga","ids":{"anilist":87216,"md":"md-dm"},"vol":1,"ch":5}"""
                    )
                )
            )
        )

        val repo = ReadingsRepository(
            context = context,
            readingDao = dao,
            botBindingStore = bindingStore,
            telegramChannelFeedGateway = gateway,
            telegramFileStreamGateway = mockk(relaxed = true),
            readingMetadataClient = metadataClient,
            scrobbleCoordinator = scrobbler
        )

        repo.syncAssignedReadingChannels().getOrThrow()
        coVerify(exactly = 0) { metadataClient.resolveReading(any(), any(), any()) }
        assertThat(chaptersSlot.captured.associateBy { it.chapterNumber }[5f]?.title)
            .isEqualTo("Tomioka Giyuu's Crow")

        // Now new chapter 6 arrives that is NOT yet in cached chapterTitlesJson (and cooldown elapsed): re-resolves!
        coEvery { dao.getAllSeries() } returns listOf(cachedSeries.copy(metadataFetchedAt = now - 60_000L, updatedAt = now - 1_000L))
        coEvery { gateway.scanChatMedia(-100777L, afterMessageId = null, maxMessages = 2_000) } returns Result.success(
            TelegramMediaScanResult(
                reachedHistoryEnd = true,
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 100L,
                        fileId = 100,
                        uniqueFileId = "u100",
                        fileName = "Demon Slayer - v01c001.cbz",
                        mimeType = "application/vnd.comicbook+zip",
                        fileSizeBytes = 1000L,
                        durationSec = 0,
                        dateEpochSec = 1000L,
                        caption = """{"type":"manga","ids":{"anilist":87216,"md":"md-dm"},"vol":1,"ch":1}"""
                    ),
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 101L,
                        fileId = 101,
                        uniqueFileId = "u101",
                        fileName = "Demon Slayer - v01c002.cbz",
                        mimeType = "application/vnd.comicbook+zip",
                        fileSizeBytes = 1000L,
                        durationSec = 0,
                        dateEpochSec = 1001L,
                        caption = """{"type":"manga","ids":{"anilist":87216,"md":"md-dm"},"vol":1,"ch":2}"""
                    ),
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 103L,
                        fileId = 103,
                        uniqueFileId = "u103",
                        fileName = "Demon Slayer - v01c006.cbz",
                        mimeType = "application/vnd.comicbook+zip",
                        fileSizeBytes = 1000L,
                        durationSec = 0,
                        dateEpochSec = 1003L,
                        caption = """{"type":"manga","ids":{"anilist":87216,"md":"md-dm"},"vol":1,"ch":6}"""
                    )
                )
            )
        )
        coEvery {
            metadataClient.resolveReading(ReadingMediaType.MANGA, any(), any())
        } returns Result.success(
            ResolvedReadingMetadata(
                title = "Demon Slayer: Kimetsu no Yaiba",
                ids = MediaExternalIds(anilist = "87216", md = "md-dm"),
                chapterTitles = mapOf("6" to "Swordsman Accompanying a Demon")
            )
        )

        repo.syncAssignedReadingChannels().getOrThrow()
        coVerify(exactly = 1) { metadataClient.resolveReading(ReadingMediaType.MANGA, any(), any()) }
        assertThat(chaptersSlot.captured.associateBy { it.chapterNumber }[6f]?.title)
            .isEqualTo("Swordsman Accompanying a Demon")
        assertThat(seriesSlot.captured.single().chapterTitlesJson).contains("Swordsman Accompanying a Demon")
    }

    @Test
    fun `incremental reading sync scans only newer messages and applies mutations without full refetch`() = runTest {
        val context = mockk<Context>(relaxed = true)
        val dao = mockk<ReadingDao>(relaxed = true)
        val bindingStore = mockk<TelegramBotBindingStore>(relaxed = true)
        val gateway = mockk<TelegramChannelFeedGateway>(relaxed = true)
        val metadataClient = mockk<ReadingMetadataClient>()
        val scrobbler = mockk<MediaScrobbleCoordinator>(relaxed = true)

        val bot = TelegramBotSummary(1L, 1L, "Multibox", "multibox_bot")
        val readingsChannel = TelegramAssignedChannel(-100777L, TelegramChannelPurpose.READINGS, "Multibox - Readings")
        every { bindingStore.observeBotBinding() } returns flowOf(TelegramBotBinding(bot, listOf(readingsChannel)))

        val now = System.currentTimeMillis()
        val cachedSeries = ReadingSeriesEntity(
            seriesKey = "reading:anilist:87216",
            readingType = "manga",
            anilistId = "87216",
            title = "Demon Slayer: Kimetsu no Yaiba",
            coverUrl = "https://img/cover.jpg",
            providerRatingsJson = """[{"provider":"anilist","scoreText":"8.5","normalizedTenScale":8.5}]""",
            chapterTitlesJson = """{"7":"Spirits of the Deceased"}""",
            metadataFetchedAt = now - 5_000L,
            updatedAt = now - 5_000L
        )
        coEvery { dao.getLatestMessageIdForChat(-100777L) } returns 101L
        coEvery { dao.getSeriesByKeys(listOf("reading:anilist:87216")) } returns listOf(cachedSeries)
        coEvery { dao.getChaptersForSeries(listOf("reading:anilist:87216")) } returns emptyList()
        val chaptersSlot = slot<List<ReadingChapterEntity>>()
        coEvery { dao.upsertChapters(capture(chaptersSlot)) } returns Unit

        coEvery { gateway.scanChatMedia(-100777L, afterMessageId = 101L, maxMessages = 2_000) } returns Result.success(
            TelegramMediaScanResult(
                reachedHistoryEnd = true,
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -100777L,
                        messageId = 105L,
                        fileId = 105,
                        uniqueFileId = "u105",
                        fileName = "Demon Slayer - v01c007.cbz",
                        mimeType = "application/x-cbz",
                        fileSizeBytes = 1000L,
                        durationSec = 0,
                        dateEpochSec = 1005L,
                        caption = """{"type":"manga","ids":{"anilist":87216},"vol":1,"ch":7}"""
                    )
                )
            )
        )

        val repo = ReadingsRepository(
            context = context,
            readingDao = dao,
            botBindingStore = bindingStore,
            telegramChannelFeedGateway = gateway,
            telegramFileStreamGateway = mockk(relaxed = true),
            readingMetadataClient = metadataClient,
            scrobbleCoordinator = scrobbler
        )

        val report = repo.syncIncrementalReadingChannels().getOrThrow()
        assertThat(report.syncedChapters).isEqualTo(1)
        assertThat(chaptersSlot.captured.single().title).isEqualTo("Spirits of the Deceased")
        coVerify(exactly = 1) { gateway.scanChatMedia(-100777L, afterMessageId = 101L, maxMessages = 2_000) }
        coVerify(exactly = 0) { gateway.scanChatMedia(-100777L, afterMessageId = null, maxMessages = 2_000) }
        coVerify(exactly = 0) { metadataClient.resolveReading(any(), any(), any()) }

        // Deletion mutation updates DB directly without any Telegram scan.
        val existingRow = ReadingChapterEntity(
            chapterKey = "reading:anilist:87216|c7",
            seriesKey = "reading:anilist:87216",
            telegramChatId = -100777L,
            telegramMessageId = 105L,
            telegramFileId = 105,
            fileName = "Demon Slayer - v01c007.cbz",
            readingType = "manga",
            chapterNumber = 7f,
            title = "Spirits of the Deceased"
        )
        coEvery { dao.getChaptersByMessages(-100777L, listOf(105L)) } returns listOf(existingRow)
        val deletedOk = repo.applyChannelMutation(
            TelegramChannelMutation.Deleted(chatId = -100777L, messageIds = listOf(105L))
        )
        assertThat(deletedOk).isTrue()
        coVerify(exactly = 1) { dao.deleteChaptersByMessagesAndPrune(-100777L, listOf(105L)) }
        coVerify(exactly = 0) { gateway.scanChatMedia(any(), afterMessageId = null, maxMessages = any()) }
    }

    @Test
    fun `buildReadingChapterDisplayList flags start middle trailing gaps while respecting packed ranges and specials guard`() {
        fun sampleChapter(
            key: String,
            num: Float? = null,
            rangeStart: Float? = null,
            rangeEnd: Float? = null,
            extraName: String? = null
        ) = ReadingChapterItem(
            entity = ReadingChapterEntity(
                chapterKey = key,
                seriesKey = "reading:anilist:1",
                telegramChatId = 1L,
                telegramMessageId = key.hashCode().toLong(),
                telegramFileId = key.hashCode(),
                fileName = "$key.cbz",
                readingType = "manga",
                chapterNumber = num,
                chapterRangeStart = rangeStart,
                chapterRangeEnd = rangeEnd,
                extraName = extraName
            ),
            progress = null,
            sortChapter = rangeStart ?: num ?: 0f,
            isDownloaded = false
        )

        fun sampleSeries(
            chapters: List<ReadingChapterItem>,
            chaptersCount: Int? = null,
            totalChaptersCount: Int = chapters.size,
            chapterTitles: Map<String, String> = emptyMap()
        ) = ReadingSeriesUiModel(
            entity = ReadingSeriesEntity(
                seriesKey = "reading:anilist:1",
                readingType = "manga",
                title = "Sample Manga",
                chaptersCount = chaptersCount
            ),
            type = ReadingMediaType.MANGA,
            ids = MediaExternalIds(anilist = "1"),
            authors = emptyList(),
            artists = emptyList(),
            publishers = emptyList(),
            genres = emptyList(),
            tags = emptyList(),
            providerRatings = emptyList(),
            artworkOptions = emptyList(),
            effectiveDirection = ReadingDirection.RTL,
            chapters = chapters,
            downloadedCount = 0,
            readChaptersCount = 0,
            totalChaptersCount = totalChaptersCount,
            latestProgress = null,
            chapterTitles = chapterTitles
        )

        // Start gap (missing 1), middle gap (missing 3), packed range 5-7, trailing API gap (missing 8..9)
        val gappedSeries = sampleSeries(
            chapters = listOf(
                sampleChapter("c2", num = 2f),
                sampleChapter("c4", num = 4f),
                sampleChapter("c5-7", rangeStart = 5f, rangeEnd = 7f)
            ),
            chaptersCount = 9,
            totalChaptersCount = 5,
            chapterTitles = mapOf("3" to "The Missing Third", "8" to "Finale Part 1")
        )
        val gappedResult = buildReadingChapterDisplayList(gappedSeries)
        assertThat(gappedResult.missingNumbers).containsExactly(1, 3, 8, 9).inOrder()
        assertThat(gappedResult.missingCount).isEqualTo(4)
        assertThat(
            gappedResult.allItems.map {
                when (it) {
                    is ReadingChapterListEntry.Available -> "A:${it.item.entity.chapterKey}"
                    is ReadingChapterListEntry.Missing -> "M:${it.chapterNumber}:${it.title.orEmpty()}"
                }
            }
        ).containsExactly(
            "M:1:",
            "A:c2",
            "M:3:The Missing Third",
            "A:c4",
            "A:c5-7",
            "M:8:Finale Part 1",
            "M:9:"
        ).inOrder()

        // Bleach-like special chapters guard: uploaded chapters exceed API target (1,2 + 2 specials = 4 >= API 3)
        // Must NOT flag C3 as trailing missing chapter.
        val bleachLikeSeries = sampleSeries(
            chapters = listOf(
                sampleChapter("c1", num = 1f),
                sampleChapter("c2", num = 2f),
                sampleChapter("sp1", num = 1.5f),
                sampleChapter("sp2", extraName = "Omake")
            ),
            chaptersCount = 3,
            totalChaptersCount = 4
        )
        val bleachResult = buildReadingChapterDisplayList(bleachLikeSeries)
        assertThat(bleachResult.missingNumbers).isEmpty()
        assertThat(bleachResult.missingCount).isEqualTo(0)
    }

    @Test
    fun `cacheOnlinePreviewHit and observeSeriesOrPreview expose full non-library metadata without chapters`() = runTest {
        val context = mockk<Context>(relaxed = true)
        val dao = mockk<ReadingDao>(relaxed = true)
        val bindingStore = mockk<TelegramBotBindingStore>(relaxed = true)
        val gateway = mockk<TelegramChannelFeedGateway>(relaxed = true)
        val metadataClient = mockk<ReadingMetadataClient>()
        val scrobbler = mockk<MediaScrobbleCoordinator>(relaxed = true)

        val targetKey = "reading:anilist:999"
        every { dao.observeSeriesWithDetails(targetKey) } returns flowOf(null)
        coEvery { dao.getSeries(targetKey) } returns null
        coEvery { metadataClient.resolveReading(ReadingMediaType.MANGA, any(), any()) } returns Result.success(
            ResolvedReadingMetadata(
                ids = MediaExternalIds(anilist = "999", mal = "888"),
                title = "Vagabond",
                overview = "A fictionalized retelling of the life of Miyamoto Musashi.",
                releaseYear = 1998,
                authors = listOf("Takehiko Inoue"),
                genres = listOf("Action", "Drama"),
                tags = listOf("Samurai", "Historical"),
                chaptersCount = 327,
                rating = 9.2f,
                providerRatings = listOf(MediaProviderRating("AniList", "9.2", 9.2f))
            )
        )

        val repo = ReadingsRepository(
            context = context,
            readingDao = dao,
            botBindingStore = bindingStore,
            telegramChannelFeedGateway = gateway,
            telegramFileStreamGateway = mockk(relaxed = true),
            readingMetadataClient = metadataClient,
            scrobbleCoordinator = scrobbler
        )
        val hit = ReadingSearchHit(
            type = ReadingMediaType.MANGA,
            title = "Vagabond",
            releaseYear = 1998,
            coverUrl = "https://example.com/vagabond.jpg",
            overview = "Short overview",
            authors = listOf("Takehiko Inoue"),
            chaptersCount = 327,
            volumesCount = 37,
            rating = 9.2f,
            ids = MediaExternalIds(anilist = "999")
        )
        val cachedKey = repo.cacheOnlinePreviewHit(hit)
        assertThat(cachedKey).isEqualTo(targetKey)

        val detail = repo.observeSeriesOrPreview(targetKey).first { it != null && it.genres.isNotEmpty() }
        assertThat(detail).isNotNull()
        assertThat(detail!!.isAvailableInLibrary).isFalse()
        assertThat(detail.entity.title).isEqualTo("Vagabond")
        assertThat(detail.authors).containsExactly("Takehiko Inoue")
        assertThat(detail.genres).containsExactly("Action", "Drama").inOrder()
        assertThat(detail.tags).containsExactly("Samurai", "Historical").inOrder()
        assertThat(detail.chapters).isEmpty()
    }
}
