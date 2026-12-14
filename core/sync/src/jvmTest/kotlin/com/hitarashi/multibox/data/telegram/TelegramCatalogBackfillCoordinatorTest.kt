package com.hitarashi.multibox.data.telegram

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotGateway
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.database.TelegramChannelSyncDao
import com.hitarashi.multibox.data.database.TelegramChannelSyncStateEntity
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class TelegramCatalogBackfillCoordinatorTest {

    @Test
    fun `runs Pass 1 newest batch before Pass 2 cursor backfill and respects pause then resumes from cursor`() = runTest {
        val bot = TelegramBotSummary(1L, 1L, "Multibox", "multibox_bot")
        val showCh = TelegramAssignedChannel(-1001L, TelegramChannelPurpose.SHOW_VIDEO, "Shows")
        val readCh = TelegramAssignedChannel(-1002L, TelegramChannelPurpose.READINGS, "Readings")

        val bindingFlow = MutableStateFlow<TelegramBotBinding?>(
            TelegramBotBinding(bot = bot, channels = listOf(readCh, showCh))
        )
        val bindingStore = mockk<TelegramBotBindingStore> {
            every { observeBotBinding() } returns bindingFlow
        }

        val stateMap = LinkedHashMap<Long, TelegramChannelSyncStateEntity>()
        val stateFlow = MutableStateFlow<List<TelegramChannelSyncStateEntity>>(emptyList())
        val syncDao = mockk<TelegramChannelSyncDao>(relaxed = true)
        every { syncDao.observeAll() } returns stateFlow
        coEvery { syncDao.getAll() } answers { stateMap.values.toList() }
        coEvery { syncDao.upsert(any()) } answers {
            val item = firstArg<TelegramChannelSyncStateEntity>()
            stateMap[item.chatId] = item
            stateFlow.value = stateMap.values.toList()
        }
        coEvery { syncDao.upsertAll(any()) } answers {
            firstArg<List<TelegramChannelSyncStateEntity>>().forEach { stateMap[it.chatId] = it }
            stateFlow.value = stateMap.values.toList()
        }
        coEvery { syncDao.clearAll() } answers {
            stateMap.clear()
            stateFlow.value = emptyList()
        }

        val pausedFlow = MutableStateFlow(false)
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { telegramBackfillPausedFlow } returns pausedFlow
            every { offlineModeEnabledFlow } returns flowOf(false)
        }
        coEvery { prefs.setTelegramBackfillPaused(any()) } answers {
            pausedFlow.value = firstArg()
        }

        val callOrder = mutableListOf<String>()
        val videoRepo = mockk<VideoCatalogRepository>(relaxed = true)
        coEvery { videoRepo.syncVideoChannelPage(-1001L, beforeMessageId = null, pageSize = 300) } answers {
            callOrder += "video:head"
            Result.success(
                TelegramPageScanOutcome(
                    scannedMessages = 300,
                    parsedItems = 300,
                    oldestScannedMessageId = 700L,
                    newestScannedMessageId = 1_000L,
                    reachedHistoryEnd = false
                )
            )
        }
        coEvery { videoRepo.syncVideoChannelPage(-1001L, beforeMessageId = 700L, pageSize = 500) } answers {
            callOrder += "video:page@700"
            Result.success(
                TelegramPageScanOutcome(
                    scannedMessages = 200,
                    parsedItems = 200,
                    oldestScannedMessageId = 500L,
                    newestScannedMessageId = 699L,
                    reachedHistoryEnd = true
                )
            )
        }

        val readingsRepo = mockk<ReadingsRepository>(relaxed = true)
        coEvery { readingsRepo.syncReadingChannelPage(-1002L, beforeMessageId = null, pageSize = 300) } answers {
            callOrder += "readings:head"
            Result.success(
                TelegramPageScanOutcome(
                    scannedMessages = 300,
                    parsedItems = 300,
                    oldestScannedMessageId = 1_800L,
                    newestScannedMessageId = 2_100L,
                    reachedHistoryEnd = false
                )
            )
        }
        coEvery { readingsRepo.syncReadingChannelPage(-1002L, beforeMessageId = 1_800L, pageSize = 500) } answers {
            callOrder += "readings:page@1800"
            // Simulate user pausing right after receiving first Pass 2 readings page.
            pausedFlow.value = true
            Result.success(
                TelegramPageScanOutcome(
                    scannedMessages = 500,
                    parsedItems = 500,
                    oldestScannedMessageId = 1_300L,
                    newestScannedMessageId = 1_799L,
                    reachedHistoryEnd = false
                )
            )
        }
        coEvery { readingsRepo.syncReadingChannelPage(-1002L, beforeMessageId = 1_300L, pageSize = 500) } answers {
            callOrder += "readings:page@1300"
            Result.success(
                TelegramPageScanOutcome(
                    scannedMessages = 500,
                    parsedItems = 500,
                    oldestScannedMessageId = 1L,
                    newestScannedMessageId = 1_299L,
                    reachedHistoryEnd = true
                )
            )
        }

        val coordinator = TelegramCatalogBackfillCoordinator(
            bindingStore = bindingStore,
            syncDao = syncDao,
            userPreferencesRepository = prefs,
            videoCatalogRepository = videoRepo,
            readingsRepository = readingsRepo,
            appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true),
            scheduleWorker = {},
            cancelWorker = {},
            coordinatorScope = backgroundScope
        )

        // First run completes Pass 1 for all channels, Pass 2 for Shows, and first Pass 2 page for Readings before pause triggers.
        coordinator.runBackfillWork().getOrThrow()

        assertThat(callOrder).containsExactly(
            "video:head",
            "readings:head",
            "video:page@700",
            "readings:page@1800"
        ).inOrder()
        assertThat(coordinator.progress.value.phase).isEqualTo(TelegramBackfillPhase.PAUSED)
        assertThat(stateMap[-1002L]?.backfillCursorMessageId).isEqualTo(1_300L)
        assertThat(stateMap[-1002L]?.backfillCompleted).isFalse()

        // Resuming picks up directly at cursor 1300 without rescanning already-indexed pages.
        pausedFlow.value = false
        coordinator.runBackfillWork().getOrThrow()

        assertThat(callOrder.last()).isEqualTo("readings:page@1300")
        assertThat(coordinator.progress.value.phase).isEqualTo(TelegramBackfillPhase.CAUGHT_UP)
        assertThat(stateMap[-1001L]?.backfillCompleted).isTrue()
        assertThat(stateMap[-1002L]?.backfillCompleted).isTrue()
        assertThat(stateMap[-1002L]?.scannedMessagesCount).isEqualTo(1_300)
    }

    @Test
    fun `connectAndConfigureBot delegates initial sync to backfillCoordinator asynchronously without blocking`() = runTest {
        val bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot")
        val showCh = TelegramAssignedChannel(-1001L, TelegramChannelPurpose.SHOW_VIDEO, "Shows")
        val botGateway = mockk<TelegramBotGateway> {
            coEvery { connectBot(bot) } returns Result.success(
                BotHandshakeOutcome.Connected(bot, listOf(showCh), 1, true, 1)
            )
        }
        val bindingStore = mockk<TelegramBotBindingStore>(relaxed = true) {
            coEvery { observeBotBinding() } returns flowOf(null)
        }
        val backfillCoordinator = mockk<TelegramCatalogBackfillCoordinator>(relaxed = true)
        val adapter = mockk<CatalogSyncAdapter>(relaxed = true)

        val botCoordinator = TelegramBotCoordinator(
            telegramBotGateway = botGateway,
            bindingStore = bindingStore,
            syncAdapters = setOf(adapter),
            backfillCoordinator = backfillCoordinator
        )

        val outcome = botCoordinator.connectAndConfigureBot(bot, triggerInitialSync = true).getOrThrow()
        assertThat(outcome).isInstanceOf(BotHandshakeOutcome.Connected::class.java)
        verify(exactly = 1) { backfillCoordinator.startInitialOrResume(forceRestart = false) }
        coVerify(exactly = 0) { adapter.syncInitialOrEmpty(any()) }
    }

    @Test
    fun `prioritizes active experience channels, skips Pass 2 inline Apple fetch, and bounds Pass 1 hydration`() = runTest {
        val bot = TelegramBotSummary(1L, 1L, "Multibox", "multibox_bot")
        val showCh = TelegramAssignedChannel(-1001L, TelegramChannelPurpose.SHOW_VIDEO, "Shows")
        val musicCh = TelegramAssignedChannel(-1003L, TelegramChannelPurpose.MUSIC, "Music")
        val bindingStore = mockk<TelegramBotBindingStore> {
            every { observeBotBinding() } returns flowOf(TelegramBotBinding(bot = bot, channels = listOf(showCh, musicCh)))
        }
        val stateMap = LinkedHashMap<Long, TelegramChannelSyncStateEntity>()
        val syncDao = mockk<TelegramChannelSyncDao>(relaxed = true) {
            every { observeAll() } returns flowOf(emptyList())
            coEvery { getAll() } answers { stateMap.values.toList() }
            coEvery { upsert(any()) } answers {
                val item = firstArg<TelegramChannelSyncStateEntity>()
                stateMap[item.chatId] = item
            }
            coEvery { upsertAll(any()) } answers {
                firstArg<List<TelegramChannelSyncStateEntity>>().forEach { stateMap[it.chatId] = it }
            }
        }
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { telegramBackfillPausedFlow } returns flowOf(false)
            every { offlineModeEnabledFlow } returns flowOf(false)
            every { activeExperienceFlow } returns flowOf(AppExperience.MUSIC)
        }
        val callOrder = mutableListOf<String>()
        val videoRepo = mockk<VideoCatalogRepository>(relaxed = true) {
            coEvery { syncVideoChannelPage(-1001L, beforeMessageId = null, pageSize = 300) } answers {
                callOrder += "video:head"
                Result.success(TelegramPageScanOutcome(10, 10, oldestScannedMessageId = 1L, newestScannedMessageId = 10L, reachedHistoryEnd = true))
            }
        }
        val readingsRepo = mockk<ReadingsRepository>(relaxed = true)
        val appleRepo = mockk<AppleCatalogRepository>(relaxed = true) {
            coEvery { syncMusicChannelPage(-1003L, "Music", beforeMessageId = null, pageSize = 300, enrichInline = true) } answers {
                callOrder += "music:head"
                Result.success(TelegramPageScanOutcome(300, 300, oldestScannedMessageId = 500L, newestScannedMessageId = 800L, reachedHistoryEnd = false))
            }
            coEvery { syncMusicChannelPage(-1003L, "Music", beforeMessageId = 500L, pageSize = 500, enrichInline = false) } answers {
                callOrder += "music:page2"
                Result.success(TelegramPageScanOutcome(100, 100, oldestScannedMessageId = 1L, newestScannedMessageId = 499L, reachedHistoryEnd = true))
            }
        }

        val coordinator = TelegramCatalogBackfillCoordinator(
            bindingStore = bindingStore,
            syncDao = syncDao,
            userPreferencesRepository = prefs,
            videoCatalogRepository = videoRepo,
            readingsRepository = readingsRepo,
            appleCatalogRepository = appleRepo,
            scheduleWorker = {},
            cancelWorker = {},
            coordinatorScope = backgroundScope
        )

        coordinator.runBackfillWork().getOrThrow()

        assertThat(callOrder).containsExactly("music:head", "video:head", "music:page2").inOrder()
        coVerify(exactly = 1) {
            appleRepo.syncMusicChannelPage(-1003L, "Music", beforeMessageId = 500L, pageSize = 500, enrichInline = false)
        }
        coVerify(atLeast = 1) { videoRepo.hydrateMissingMetadata(concurrency = any(), limit = 80, onProgress = any()) }
        coVerify(atLeast = 1) { readingsRepo.hydrateMissingMetadata(concurrency = any(), limit = 80, onProgress = any()) }
    }
}
