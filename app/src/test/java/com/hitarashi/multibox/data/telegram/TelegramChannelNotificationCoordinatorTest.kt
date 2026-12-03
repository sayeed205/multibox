package com.hitarashi.multibox.data.telegram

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
import com.hitarashi.multibox.data.database.MediaEpisodeEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoPostNotificationSummary
import com.hitarashi.multibox.data.video.VideoSyncReport
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TelegramChannelNotificationCoordinatorTest {

    @Test
    fun `does not listen or sync in background and starts syncing only when in foreground`() = runTest {
        val bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot")
        val musicChannel = TelegramAssignedChannel(-10055L, TelegramChannelPurpose.MUSIC, "Vault Music")
        val initialBinding = TelegramBotBinding(bot, listOf(musicChannel))
        val updatedChannel = TelegramAssignedChannel(-10099L, TelegramChannelPurpose.VIDEO, "Vault Video")
        val authStateFlow = MutableStateFlow<TelegramAuthState>(TelegramAuthState.WaitingForPhoneNumber)
        val incomingFlow = MutableSharedFlow<TelegramIncomingChannelMessage>(extraBufferCapacity = 8)
        val mutationsFlow = MutableSharedFlow<TelegramChannelMutation>(extraBufferCapacity = 8)
        val bindingFlow = MutableStateFlow<TelegramBotBinding?>(initialBinding)

        val authGateway = mockk<TelegramAuthGateway> {
            every { authState } returns authStateFlow
        }
        val telegramGateway = mockk<TelegramMediaCatalogGateway>(relaxed = true) {
            every { incomingNewMessages } returns incomingFlow
            every { channelMutations } returns mutationsFlow
            coEvery { fetchRecentIncomingTexts(100L, 10) } returns listOf(
                555L to TelegramChannelNotificationCoordinator.SYNC_NEEDED_SIGNAL
            )
            coEvery { deleteChatMessages(100L, any()) } returns true
        }
        val tokenStore = mockk<AppleMusicTokenStore> {
            every { observeBotBinding() } returns bindingFlow
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            every { observeCatalogTracks() } returns flowOf(emptyList())
            coEvery { connectAndConfigureBot(bot) } returns Result.success(
                BotHandshakeOutcome.Connected(
                    bot = bot,
                    channels = listOf(musicChannel, updatedChannel),
                    joinedCount = 1,
                    folderUpdated = true,
                    mutedCount = 1
                )
            )
            coEvery { syncTelegramChat(musicChannel.chatId, musicChannel.title) } returns Result.success(
                CatalogSyncReport(scannedMessages = 1, parsedVariants = 1, cachedHits = 1, fetchedFromApple = 0, unresolvedTrackIds = 0)
            )
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            every { observeCatalogTitles() } returns flowOf(emptyList())
            coEvery { syncAssignedVideoChannels() } returns Result.success(
                VideoSyncReport(1, 1, 1, 1)
            )
        }

        val coordinator = TelegramChannelNotificationCoordinator(
            telegramAuthGateway = authGateway,
            telegramGateway = telegramGateway,
            tokenStore = tokenStore,
            appleCatalogRepository = appleCatalogRepository,
            videoCatalogRepository = videoCatalogRepository
        )

        val events = mutableListOf<TelegramUploadUiEvent>()
        val eventCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.uploadUiEvents.collect { events += it }
        }
        val coordinatorScope = kotlinx.coroutines.CoroutineScope(
            backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
        )
        coordinator.start(coordinatorScope)

        authStateFlow.value = TelegramAuthState.Ready
        testScheduler.advanceUntilIdle()

        // App is still in background: incoming messages must NOT trigger background listener or syncs.
        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = musicChannel.chatId,
                messageId = 900L,
                previewText = "Ignored background message"
            )
        )
        advanceTimeBy(1_500L)
        advanceUntilIdle()

        coVerify(exactly = 0) { telegramGateway.warmChats(any()) }
        coVerify(exactly = 0) { appleCatalogRepository.connectAndConfigureBot(any()) }
        coVerify(exactly = 0) { appleCatalogRepository.syncTelegramChat(any(), any(), any()) }
        coVerify(exactly = 0) { videoCatalogRepository.syncAssignedVideoChannels(any()) }
        assertThat(events).isEmpty()

        // Bringing the app to foreground warms chats, reconciles bot signals, and auto-syncs.
        coordinator.onAppForeground()
        advanceUntilIdle()

        coVerify(atLeast = 1) { telegramGateway.warmChats(listOf(musicChannel.chatId, 100L)) }
        coVerify(exactly = 1) { appleCatalogRepository.connectAndConfigureBot(bot) }
        coVerify(exactly = 1) { telegramGateway.deleteChatMessages(100L, match { it.contentEquals(longArrayOf(555L)) }) }
        coVerify(atLeast = 1) { appleCatalogRepository.syncTelegramChat(musicChannel.chatId, musicChannel.title) }
        coVerify(atLeast = 1) { videoCatalogRepository.syncAssignedVideoChannels() }

        // Backgrounding the app stops live message listening again.
        coordinator.onAppBackground()
        advanceUntilIdle()

        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = musicChannel.chatId,
                messageId = 901L,
                previewText = "Ignored after background"
            )
        )
        advanceTimeBy(1_500L)
        advanceUntilIdle()

        coVerify(exactly = 1) { appleCatalogRepository.syncTelegramChat(musicChannel.chatId, musicChannel.title) }

        eventCollector.cancel()
    }

    @Test
    fun `auto syncs on app foreground open and emits UI event when new uploads are found`() = runTest {
        val bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot")
        val showChannel = TelegramAssignedChannel(-10077L, TelegramChannelPurpose.SHOW_VIDEO, "Shows")
        val binding = TelegramBotBinding(bot, listOf(showChannel))
        val authStateFlow = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Ready)
        val titlesFlow = MutableStateFlow<List<MediaTitleWithStreams>>(emptyList())

        val authGateway = mockk<TelegramAuthGateway> {
            every { authState } returns authStateFlow
        }
        val telegramGateway = mockk<TelegramMediaCatalogGateway>(relaxed = true) {
            every { incomingNewMessages } returns MutableSharedFlow()
            every { channelMutations } returns MutableSharedFlow()
        }
        val tokenStore = mockk<AppleMusicTokenStore> {
            every { observeBotBinding() } returns flowOf(binding)
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            every { observeCatalogTracks() } returns flowOf(emptyList())
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            every { observeCatalogTitles() } returns titlesFlow
            coEvery { syncAssignedVideoChannels() } answers {
                titlesFlow.value = listOf(
                    MediaTitleWithStreams(
                        title = MediaTitleEntity("tmdb:550", "show", "Agent Carter"),
                        genres = emptyList(),
                        episodes = listOf(
                            MediaEpisodeGroup(
                                episode = MediaEpisodeEntity("tmdb:550|s1e1", "tmdb:550", 1, 1, "Now is Not the End"),
                                videoStreams = listOf(mockk<TelegramMediaStreamEntity>()),
                                audioStreams = emptyList(),
                                subtitleStreams = emptyList(),
                                progress = null
                            )
                        ),
                        latestProgress = null
                    )
                )
                Result.success(VideoSyncReport(1, 1, 1, 1))
            }
        }

        val coordinator = TelegramChannelNotificationCoordinator(
            telegramAuthGateway = authGateway,
            telegramGateway = telegramGateway,
            tokenStore = tokenStore,
            appleCatalogRepository = appleCatalogRepository,
            videoCatalogRepository = videoCatalogRepository
        )

        val events = mutableListOf<TelegramUploadUiEvent>()
        val eventCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.uploadUiEvents.collect { events += it }
        }
        val coordinatorScope = kotlinx.coroutines.CoroutineScope(
            backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
        )
        coordinator.start(coordinatorScope)

        coordinator.onAppForeground()
        testScheduler.advanceUntilIdle()

        coVerify(exactly = 1) { videoCatalogRepository.syncAssignedVideoChannels() }
        assertThat(events).hasSize(1)
        assertThat(events.first().title).isEqualTo("Agent Carter")
        assertThat(events.first().body).isEqualTo("S1 E1 · Now is Not the End")
        assertThat(events.first().titleKey).isEqualTo("tmdb:550")
        assertThat(events.first().episodeKey).isEqualTo("tmdb:550|s1e1")

        // Returning to foreground when nothing new was uploaded syncs silently without extra UI noise.
        coordinator.onAppBackground()
        advanceUntilIdle()
        coordinator.onAppForeground()
        advanceUntilIdle()

        coVerify(exactly = 2) { videoCatalogRepository.syncAssignedVideoChannels() }
        assertThat(events).hasSize(1)

        eventCollector.cancel()
    }

    @Test
    fun `listens live in foreground, debounces burst uploads, syncs catalog, and emits UI event`() = runTest {
        val bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot")
        val showChannel = TelegramAssignedChannel(-10077L, TelegramChannelPurpose.SHOW_VIDEO, "Shows")
        val audioChannel = TelegramAssignedChannel(-10078L, TelegramChannelPurpose.SHOW_AUDIO, "Show Audio")
        val binding = TelegramBotBinding(bot, listOf(showChannel, audioChannel))
        val incomingFlow = MutableSharedFlow<TelegramIncomingChannelMessage>(extraBufferCapacity = 8)

        val authGateway = mockk<TelegramAuthGateway> {
            every { authState } returns MutableStateFlow(TelegramAuthState.Ready)
        }
        val telegramGateway = mockk<TelegramMediaCatalogGateway>(relaxed = true) {
            every { incomingNewMessages } returns incomingFlow
            every { channelMutations } returns MutableSharedFlow()
        }
        val tokenStore = mockk<AppleMusicTokenStore> {
            every { observeBotBinding() } returns flowOf(binding)
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            every { observeCatalogTracks() } returns flowOf(emptyList())
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            every { observeCatalogTitles() } returns flowOf(emptyList())
            coEvery { syncAssignedVideoChannels() } returns Result.success(
                VideoSyncReport(2, 2, 2, 1)
            )
            coEvery {
                resolveNotificationSummary(-10077L, 501L, any(), any())
            } returns VideoPostNotificationSummary(
                title = "Arcane — S1E1",
                body = "Welcome to the Playground",
                largeIconUrl = null,
                bigPictureUrl = null,
                titleKey = "tmdb:94605",
                episodeKey = "tmdb:94605|s1e1"
            )
            coEvery {
                resolveNotificationSummary(-10078L, 502L, any(), any())
            } returns VideoPostNotificationSummary(
                title = "Arcane — S1E1",
                body = "EAC3 5.1 English",
                largeIconUrl = null,
                bigPictureUrl = null,
                titleKey = "tmdb:94605",
                episodeKey = "tmdb:94605|s1e1"
            )
        }

        val coordinator = TelegramChannelNotificationCoordinator(
            telegramAuthGateway = authGateway,
            telegramGateway = telegramGateway,
            tokenStore = tokenStore,
            appleCatalogRepository = appleCatalogRepository,
            videoCatalogRepository = videoCatalogRepository
        )

        val events = mutableListOf<TelegramUploadUiEvent>()
        val eventCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.uploadUiEvents.collect { events += it }
        }
        val coordinatorScope = kotlinx.coroutines.CoroutineScope(
            backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
        )
        coordinator.start(coordinatorScope)

        coordinator.onAppForeground()
        testScheduler.advanceUntilIdle()
        coVerify(exactly = 1) { videoCatalogRepository.syncAssignedVideoChannels() }
        assertThat(events).isEmpty()

        // Burst of 2 related uploads arrives while inside the app.
        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = -10077L,
                messageId = 501L,
                previewText = "Arcane_S01E01.mkv",
                fileName = "Arcane_S01E01.mkv"
            )
        )
        advanceTimeBy(200L)
        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = -10078L,
                messageId = 502L,
                previewText = "Arcane_S01E01_eng.eac3",
                fileName = "Arcane_S01E01_eng.eac3"
            )
        )

        advanceTimeBy(600L)
        advanceUntilIdle()

        coVerify(exactly = 2) { videoCatalogRepository.syncAssignedVideoChannels() }
        assertThat(events).hasSize(1)
        assertThat(events.first().title).isEqualTo("Arcane — S1E1")
        assertThat(events.first().titleKey).isEqualTo("tmdb:94605")

        eventCollector.cancel()
    }

    @Test
    fun `buildRichUploadSpec resolves title, track metadata, and deep links cleanly`() = runTest {
        val authGateway = mockk<TelegramAuthGateway> {
            every { authState } returns MutableStateFlow(TelegramAuthState.Ready)
        }
        val telegramGateway = mockk<TelegramMediaCatalogGateway>(relaxed = true)
        val tokenStore = mockk<AppleMusicTokenStore> {
            every { observeBotBinding() } returns flowOf(null)
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            coEvery {
                resolveNotificationSummary(-10055L, 701L, """{"track_id":"183749"}""", "01.m4a")
            } returns MusicPostNotificationSummary(
                title = "Midnight City",
                body = "M83 • Hurry Up, We're Dreaming • ALAC 24-bit",
                artworkUrl = null,
                songId = "183749",
                albumId = 445566L
            )
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            coEvery {
                resolveNotificationSummary(-10077L, 702L, """{"tmdb":1429,"s":1,"e":1,"kind":"audio","lang":"en"}""", "track.eac3")
            } returns VideoPostNotificationSummary(
                title = "Attack on Titan — S1E1",
                body = "To You, in 2000 Years • EAC3 5.1 English",
                largeIconUrl = null,
                bigPictureUrl = null,
                titleKey = "tmdb:1429",
                episodeKey = "tmdb:1429|s1e1",
                isMovie = false
            )
        }

        val coordinator = TelegramChannelNotificationCoordinator(
            telegramAuthGateway = authGateway,
            telegramGateway = telegramGateway,
            tokenStore = tokenStore,
            appleCatalogRepository = appleCatalogRepository,
            videoCatalogRepository = videoCatalogRepository
        )

        val audioSpec = coordinator.buildRichUploadSpec(
            TelegramAssignedChannel(-10077L, TelegramChannelPurpose.ANIME_AUDIO, "Anime Audio"),
            TelegramIncomingChannelMessage(
                chatId = -10077L,
                messageId = 702L,
                previewText = "track.eac3",
                rawCaption = """{"tmdb":1429,"s":1,"e":1,"kind":"audio","lang":"en"}""",
                fileName = "track.eac3"
            )
        )
        assertThat(audioSpec?.title).isEqualTo("Attack on Titan — S1E1")
        assertThat(audioSpec?.body).contains("EAC3 5.1 English")
        assertThat(audioSpec?.titleKey).isEqualTo("tmdb:1429")
        assertThat(audioSpec?.episodeKey).isEqualTo("tmdb:1429|s1e1")

        val musicSpec = coordinator.buildRichUploadSpec(
            TelegramAssignedChannel(-10055L, TelegramChannelPurpose.MUSIC, "Music Vault"),
            TelegramIncomingChannelMessage(
                chatId = -10055L,
                messageId = 701L,
                previewText = "01.m4a",
                rawCaption = """{"track_id":"183749"}""",
                fileName = "01.m4a"
            )
        )
        assertThat(musicSpec?.title).isEqualTo("Midnight City")
        assertThat(musicSpec?.body).contains("ALAC 24-bit")
        assertThat(musicSpec?.albumId).isEqualTo(445566L)
    }
}
