package com.hitarashi.multibox.data.telegram

import android.content.Context
import android.content.pm.PackageManager
import coil.ImageLoader
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.applemusic.CatalogSyncReport
import com.hitarashi.multibox.data.applemusic.MusicPostNotificationSummary
import com.hitarashi.multibox.data.applemusic.TelegramBotBinding
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.video.VideoPostNotificationSummary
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TelegramChannelNotificationCoordinatorTest {

    @Test
    fun `warms chats once TDLib is ready, reconciles MULTIBOX_SYNC_NEEDED, and auto-syncs incoming music channel posts`() = runTest {
        val context = mockk<Context>(relaxed = true) {
            every { checkPermission(any(), any(), any()) } returns PackageManager.PERMISSION_DENIED
        }
        val authStateFlow = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Initializing)
        val authGateway = mockk<TelegramAuthGateway>(relaxUnitFun = true) {
            every { authState } returns authStateFlow
        }
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { telegramBackgroundMonitorEnabledFlow } returns flowOf(false)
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
        val imageLoader = mockk<ImageLoader>(relaxed = true)
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
        val coordinator = TelegramChannelNotificationCoordinator(
            context,
            authGateway,
            telegramGateway,
            tokenStore,
            repo,
            videoRepo,
            prefs,
            imageLoader
        )
        coordinator.start(scope)
        testScheduler.advanceUntilIdle()

        coVerify { authGateway.ensureInitialized() }
        coVerify(exactly = 0) { telegramGateway.warmChats(any()) }

        authStateFlow.value = TelegramAuthState.Ready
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

    @Test
    fun `buildRichNotificationSpec surfaces resolved title, track metadata, and artwork instead of raw filename`() = runTest {
        val context = mockk<Context>(relaxed = true)
        val telegramGateway = mockk<TelegramMediaCatalogGateway>(relaxed = true)
        val tokenStore = mockk<AppleMusicTokenStore>(relaxed = true)
        val appleRepo = mockk<AppleCatalogRepository>(relaxed = true) {
            coEvery {
                resolveNotificationSummary(-100111L, 10L, any(), "Fallback")
            } returns MusicPostNotificationSummary(
                title = "Guren no Yumiya",
                body = "Linked Horizon · Attack on Titan · ALAC",
                artworkUrl = "https://example.com/music.jpg",
                songId = "-12345",
                albumId = -67890L
            )
        }
        val videoRepo = mockk<com.hitarashi.multibox.data.video.VideoCatalogRepository>(relaxed = true) {
            coEvery {
                resolveNotificationSummary(-100222L, 20L, any(), any())
            } returns VideoPostNotificationSummary(
                title = "Attack on Titan · S03E12",
                body = "Japanese · Opus 2.0 · ZeroBuild",
                largeIconUrl = "https://example.com/poster.jpg",
                bigPictureUrl = "https://example.com/backdrop.jpg",
                titleKey = "anilist:16498",
                episodeKey = "anilist:16498|s3e12"
            )
        }
        val authGateway = mockk<TelegramAuthGateway>(relaxUnitFun = true) {
            every { authState } returns MutableStateFlow(TelegramAuthState.Ready)
        }
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { telegramBackgroundMonitorEnabledFlow } returns flowOf(false)
        }
        val coordinator = TelegramChannelNotificationCoordinator(
            context,
            authGateway,
            telegramGateway,
            tokenStore,
            appleRepo,
            videoRepo,
            prefs,
            mockk(relaxed = true)
        )

        val audioSpec = coordinator.buildRichNotificationSpec(
            TelegramAssignedChannel(-100222L, TelegramChannelPurpose.ANIME_AUDIO, "Multibox - Anime Audio"),
            TelegramIncomingChannelMessage(
                chatId = -100222L,
                messageId = 20L,
                previewText = "Attack_on_Titan_S03E12_ZeroBuild_jpn.opus",
                rawCaption = """{"type":"anime","ids":{"anilist":16498},"s":3,"e":12,"kind":"audio","lang":"jpn","codec":"opus","ch":"2.0","group":"ZeroBuild"}""",
                fileName = "Attack_on_Titan_S03E12_ZeroBuild_jpn.opus"
            )
        )
        assertThat(audioSpec.title).isEqualTo("Attack on Titan · S03E12")
        assertThat(audioSpec.subText).isEqualTo("New Anime Audio")
        assertThat(audioSpec.body).isEqualTo("Japanese · Opus 2.0 · ZeroBuild")
        assertThat(audioSpec.largeIconUrl).isEqualTo("https://example.com/poster.jpg")
        assertThat(audioSpec.bigPictureUrl).isEqualTo("https://example.com/backdrop.jpg")
        assertThat(audioSpec.titleKey).isEqualTo("anilist:16498")
        assertThat(audioSpec.episodeKey).isEqualTo("anilist:16498|s3e12")

        val musicSpec = coordinator.buildRichNotificationSpec(
            TelegramAssignedChannel(-100111L, TelegramChannelPurpose.MUSIC, "Multibox - Music"),
            TelegramIncomingChannelMessage(-100111L, 10L, "Fallback")
        )
        assertThat(musicSpec.title).isEqualTo("Guren no Yumiya")
        assertThat(musicSpec.subText).isEqualTo("Music")
        assertThat(musicSpec.body).isEqualTo("Linked Horizon · Attack on Titan · ALAC")
        assertThat(musicSpec.largeIconUrl).isEqualTo("https://example.com/music.jpg")
        assertThat(musicSpec.songId).isEqualTo("-12345")
        assertThat(musicSpec.albumId).isEqualTo(-67890L)
    }

    @Test
    fun `suppresses upload notification while app is in foreground and debounces burst syncs while resolving locally in background`() = runTest {
        val context = mockk<Context>(relaxed = true) {
            every { checkPermission(any(), any(), any()) } returns PackageManager.PERMISSION_DENIED
        }
        val incomingFlow = MutableSharedFlow<TelegramIncomingChannelMessage>(extraBufferCapacity = 4)
        val mutationFlow = MutableSharedFlow<TelegramChannelMutation>(extraBufferCapacity = 4)
        val bot = TelegramBotSummary(100L, 500L, "Multibox Bot", "multibox_bot")
        val animeAudio = TelegramAssignedChannel(-100222L, TelegramChannelPurpose.ANIME_AUDIO, "Multibox - Anime Audio")

        val telegramGateway = mockk<TelegramMediaCatalogGateway>(relaxUnitFun = true) {
            every { incomingNewMessages } returns incomingFlow
            every { channelMutations } returns mutationFlow
            coEvery { fetchRecentIncomingTexts(500L, 10) } returns emptyList()
        }
        val tokenStore = mockk<AppleMusicTokenStore> {
            every { observeBotBinding() } returns MutableStateFlow(
                TelegramBotBinding(bot = bot, channels = listOf(animeAudio))
            )
        }
        val appleRepo = mockk<AppleCatalogRepository>(relaxUnitFun = true)
        val videoRepo = mockk<com.hitarashi.multibox.data.video.VideoCatalogRepository>(relaxUnitFun = true) {
            coEvery {
                resolveNotificationSummary(-100222L, 78L, any(), any())
            } returns VideoPostNotificationSummary(
                title = "Attack on Titan · S03E12",
                body = "Japanese · Opus 2.0",
                largeIconUrl = null,
                bigPictureUrl = null,
                titleKey = "anilist:16498",
                episodeKey = "anilist:16498|s3e12"
            )
            coEvery {
                resolveNotificationSummary(-100222L, 79L, any(), any())
            } returns VideoPostNotificationSummary(
                title = "Attack on Titan · S03E13",
                body = "Japanese · Opus 2.0",
                largeIconUrl = null,
                bigPictureUrl = null,
                titleKey = "anilist:16498",
                episodeKey = "anilist:16498|s3e13"
            )
        }
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
        val authGateway = mockk<TelegramAuthGateway>(relaxUnitFun = true) {
            every { authState } returns MutableStateFlow(TelegramAuthState.Ready)
        }
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { telegramBackgroundMonitorEnabledFlow } returns flowOf(false)
        }
        val coordinator = TelegramChannelNotificationCoordinator(
            context,
            authGateway,
            telegramGateway,
            tokenStore,
            appleRepo,
            videoRepo,
            prefs,
            mockk(relaxed = true)
        )
        coordinator.start(scope)
        coordinator.onAppForeground()
        testScheduler.advanceUntilIdle()

        incomingFlow.emit(TelegramIncomingChannelMessage(-100222L, 77L, "ep1.opus"))
        testScheduler.advanceUntilIdle()

        coVerify(exactly = 1) { videoRepo.syncAssignedVideoChannels() }
        coVerify(exactly = 0) { videoRepo.resolveNotificationSummary(any(), any(), any(), any()) }

        // A burst of uploads for a known title resolves locally without blocking on upfront syncs
        // and coalesces into a single debounced background catalog sync.
        coordinator.onAppBackground()
        incomingFlow.emit(TelegramIncomingChannelMessage(-100222L, 78L, "ep2.opus"))
        incomingFlow.emit(TelegramIncomingChannelMessage(-100222L, 79L, "ep3.opus"))
        testScheduler.advanceUntilIdle()

        coVerify(exactly = 2) { videoRepo.syncAssignedVideoChannels() }
        coVerify(exactly = 1) { videoRepo.resolveNotificationSummary(-100222L, 78L, any(), any()) }
        coVerify(exactly = 1) { videoRepo.resolveNotificationSummary(-100222L, 79L, any(), any()) }
        scope.cancel()
    }
}
