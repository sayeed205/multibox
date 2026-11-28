package com.hitarashi.multibox.data.telegram

import android.content.Context
import android.content.pm.PackageManager
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.applemusic.CatalogSyncReport
import com.hitarashi.multibox.data.applemusic.TelegramBotBinding
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TelegramChannelNotificationCoordinatorTest {

    @Test
    fun `warms chats, reconciles MULTIBOX_SYNC_NEEDED, and auto-syncs incoming music channel posts`() = runTest {
        val context = mockk<Context> {
            every { checkPermission(any(), any(), any()) } returns PackageManager.PERMISSION_DENIED
        }
        val incomingFlow = MutableSharedFlow<TelegramIncomingChannelMessage>(extraBufferCapacity = 4)
        val mutationFlow = MutableSharedFlow<TelegramChannelMutation>(extraBufferCapacity = 4)
        val bot = TelegramBotSummary(100L, 500L, "Multibox Bot", "multibox_bot")
        val musicChannel = TelegramAssignedChannel(-100111L, TelegramChannelPurpose.MUSIC, "Multibox - Music")
        val videoChannel = TelegramAssignedChannel(-100222L, TelegramChannelPurpose.VIDEO, "Multibox - Video")

        val bindingFlow = MutableStateFlow<TelegramBotBinding?>(
            TelegramBotBinding(bot = bot, channels = listOf(musicChannel))
        )

        val telegramGateway = mockk<TelegramMediaCatalogGateway>(relaxUnitFun = true) {
            every { incomingNewMessages } returns incomingFlow
            every { channelMutations } returns mutationFlow
            coEvery { fetchRecentIncomingTexts(500L, 10) } returns emptyList()
            coEvery { deleteChatMessages(any(), any()) } returns true
        }
        val tokenStore = mockk<AppleMusicTokenStore> {
            every { observeBotBinding() } returns bindingFlow
        }
        val repo = mockk<AppleCatalogRepository>(relaxUnitFun = true) {
            coEvery { connectAndConfigureBot(bot) } returns Result.success(
                BotHandshakeOutcome.Connected(
                    bot = bot,
                    channels = listOf(musicChannel, videoChannel),
                    joinedCount = 1,
                    folderUpdated = true,
                    mutedCount = 2
                )
            )
            coEvery { syncTelegramChat(-100111L, "Multibox - Music") } returns Result.success(
                CatalogSyncReport(1, 1, 0, 1, 0)
            )
        }

        val videoRepo = mockk<com.hitarashi.multibox.data.video.VideoCatalogRepository>(relaxUnitFun = true)
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
        val coordinator = TelegramChannelNotificationCoordinator(context, telegramGateway, tokenStore, repo, videoRepo)
        coordinator.start(scope)
        testScheduler.advanceUntilIdle()

        coVerify { repo.refreshMusicLibraryProjection() }
        coVerify { telegramGateway.warmChats(match { it.containsAll(listOf(-100111L, 500L)) }) }

        // Simulate bot broadcasting MULTIBOX_SYNC_NEEDED when admin adds a new channel
        incomingFlow.emit(TelegramIncomingChannelMessage(500L, 88L, "MULTIBOX_SYNC_NEEDED"))
        testScheduler.advanceUntilIdle()

        coVerify { repo.connectAndConfigureBot(bot) }
        coVerify { telegramGateway.deleteChatMessages(500L, match { it.contentEquals(longArrayOf(88L)) }) }

        // Simulate incoming music channel post
        incomingFlow.emit(TelegramIncomingChannelMessage(-100111L, 99L, "Artist – Track"))
        testScheduler.advanceUntilIdle()

        coVerify { repo.syncTelegramChat(-100111L, "Multibox - Music") }

        // Simulate live channel post deletion and verify strict-mirror mutation forwarding
        val deletion = TelegramChannelMutation.Deleted(-100111L, listOf(99L))
        mutationFlow.emit(deletion)
        testScheduler.advanceUntilIdle()

        coVerify { repo.applyChannelMutation(deletion) }
        scope.cancel()
    }
}
