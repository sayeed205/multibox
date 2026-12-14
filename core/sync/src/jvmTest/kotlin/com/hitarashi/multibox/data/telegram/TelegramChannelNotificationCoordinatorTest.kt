package com.hitarashi.multibox.data.telegram

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramBotGateway
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.CatalogSyncReport
import com.hitarashi.multibox.data.applemusic.MusicPostNotificationSummary
import com.hitarashi.multibox.data.database.MediaEpisodeEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.ReadingChapterEntity
import com.hitarashi.multibox.data.database.ReadingSeriesEntity
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.readings.ReadingChapterItem
import com.hitarashi.multibox.data.readings.ReadingSeriesUiModel
import com.hitarashi.multibox.data.readings.ReadingSyncReport
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoPostNotificationSummary
import com.hitarashi.multibox.data.video.VideoSyncReport
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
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

    private fun buildCoordinator(
        authGateway: TelegramAuthGateway,
        botGateway: TelegramBotGateway,
        feedGateway: TelegramChannelFeedGateway,
        bindingStore: TelegramBotBindingStore,
        appleCatalogRepository: AppleCatalogRepository,
        videoCatalogRepository: VideoCatalogRepository,
        readingsRepository: ReadingsRepository? = null
    ): Pair<TelegramBotCoordinator, TelegramChannelNotificationCoordinator> {
        val adapters = buildSet {
            add(MusicCatalogSyncAdapter(appleCatalogRepository))
            add(VideoCatalogSyncAdapter(videoCatalogRepository))
            if (readingsRepository != null) {
                add(ReadingsCatalogSyncAdapter(readingsRepository))
            }
        }
        val botCoordinator = TelegramBotCoordinator(botGateway, bindingStore, adapters)
        val coordinator = TelegramChannelNotificationCoordinator(
            telegramAuthGateway = authGateway,
            telegramBotGateway = botGateway,
            telegramChannelFeedGateway = feedGateway,
            bindingStore = bindingStore,
            botCoordinator = botCoordinator,
            syncAdapters = adapters
        )
        return botCoordinator to coordinator
    }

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
        val botGateway = mockk<TelegramBotGateway>(relaxed = true) {
            coEvery { fetchRecentIncomingTexts(100L, 10) } returns listOf(
                555L to TelegramChannelNotificationCoordinator.SYNC_NEEDED_SIGNAL
            )
            coEvery { deleteChatMessages(100L, any()) } returns true
            coEvery { connectBot(bot) } returns Result.success(
                BotHandshakeOutcome.Connected(
                    bot = bot,
                    channels = listOf(musicChannel, updatedChannel),
                    joinedCount = 1,
                    folderUpdated = true,
                    mutedCount = 1
                )
            )
        }
        val feedGateway = mockk<TelegramChannelFeedGateway>(relaxed = true) {
            every { incomingNewMessages } returns incomingFlow
            every { channelMutations } returns mutationsFlow
        }
        val bindingStore = mockk<TelegramBotBindingStore>(relaxed = true) {
            every { observeBotBinding() } returns bindingFlow
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            every { observeCatalogTracks() } returns flowOf(emptyList())
            coEvery { syncIncrementalTelegramChat(musicChannel.chatId, musicChannel.title) } returns Result.success(
                CatalogSyncReport(scannedMessages = 1, parsedVariants = 1, cachedHits = 1, fetchedFromApple = 0, unresolvedTrackIds = 0)
            )
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            every { observeCatalogTitles() } returns flowOf(emptyList())
            coEvery { syncIncrementalVideoChannels() } returns Result.success(
                VideoSyncReport(1, 1, 1, 1)
            )
        }

        val (_, coordinator) = buildCoordinator(
            authGateway, botGateway, feedGateway, bindingStore, appleCatalogRepository, videoCatalogRepository
        )

        val events = mutableListOf<TelegramUploadUiEvent>()
        val eventCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.uploadUiEvents.collect { events += it }
        }
        val coordinatorScope = CoroutineScope(
            backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
        )
        coordinator.start(coordinatorScope)

        authStateFlow.value = TelegramAuthState.Ready
        advanceUntilIdle()

        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = musicChannel.chatId,
                messageId = 900L,
                previewText = "Ignored background message"
            )
        )
        advanceTimeBy(1_500L)
        advanceUntilIdle()

        coVerify(exactly = 0) { botGateway.warmChats(any()) }
        coVerify(exactly = 0) { botGateway.connectBot(any()) }
        coVerify(exactly = 0) { appleCatalogRepository.syncIncrementalTelegramChat(any(), any(), any()) }
        coVerify(exactly = 0) { appleCatalogRepository.syncTelegramChat(any(), any(), any()) }
        coVerify(exactly = 0) { videoCatalogRepository.syncIncrementalVideoChannels(any()) }
        coVerify(exactly = 0) { videoCatalogRepository.syncAssignedVideoChannels(any()) }
        assertThat(events).isEmpty()

        coordinator.onAppForeground()
        advanceUntilIdle()

        coVerify(atLeast = 1) { botGateway.warmChats(listOf(musicChannel.chatId, 100L)) }
        coVerify(exactly = 1) { botGateway.connectBot(bot) }
        coVerify(exactly = 1) { botGateway.deleteChatMessages(100L, match { it.contentEquals(longArrayOf(555L)) }) }
        coVerify(atLeast = 1) { appleCatalogRepository.syncIncrementalTelegramChat(musicChannel.chatId, musicChannel.title) }
        coVerify(atLeast = 1) { videoCatalogRepository.syncIncrementalVideoChannels() }
        coVerify(exactly = 0) { appleCatalogRepository.syncTelegramChat(any(), any(), any()) }
        coVerify(exactly = 0) { videoCatalogRepository.syncAssignedVideoChannels(any()) }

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

        coVerify(exactly = 1) { appleCatalogRepository.syncIncrementalTelegramChat(musicChannel.chatId, musicChannel.title) }

        eventCollector.cancel()
    }

    @Test
    fun `auto syncs on app foreground open and emits UI event when new uploads are found`() = runTest {
        val bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot")
        val showChannel = TelegramAssignedChannel(-10077L, TelegramChannelPurpose.SHOW_VIDEO, "Shows")
        val binding = TelegramBotBinding(bot, listOf(showChannel))
        val titlesFlow = MutableStateFlow<List<MediaTitleWithStreams>>(emptyList())

        val authGateway = mockk<TelegramAuthGateway> {
            every { authState } returns MutableStateFlow(TelegramAuthState.Ready)
        }
        val botGateway = mockk<TelegramBotGateway>(relaxed = true)
        val feedGateway = mockk<TelegramChannelFeedGateway>(relaxed = true) {
            every { incomingNewMessages } returns MutableSharedFlow()
            every { channelMutations } returns MutableSharedFlow()
        }
        val bindingStore = mockk<TelegramBotBindingStore> {
            every { observeBotBinding() } returns flowOf(binding)
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            every { observeCatalogTracks() } returns flowOf(emptyList())
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            every { observeCatalogTitles() } returns titlesFlow
            coEvery { syncIncrementalVideoChannels() } answers {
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

        val (_, coordinator) = buildCoordinator(
            authGateway, botGateway, feedGateway, bindingStore, appleCatalogRepository, videoCatalogRepository
        )

        val events = mutableListOf<TelegramUploadUiEvent>()
        val eventCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.uploadUiEvents.collect { events += it }
        }
        val coordinatorScope = CoroutineScope(
            backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
        )
        coordinator.start(coordinatorScope)

        coordinator.onAppForeground()
        advanceUntilIdle()

        coVerify(exactly = 1) { videoCatalogRepository.syncIncrementalVideoChannels() }
        assertThat(events).hasSize(1)
        assertThat(events.first().title).isEqualTo("Agent Carter")
        assertThat(events.first().body).isEqualTo("S1 E1 · Now is Not the End")
        assertThat(events.first().titleKey).isEqualTo("tmdb:550")
        assertThat(events.first().episodeKey).isEqualTo("tmdb:550|s1e1")

        coordinator.onAppBackground()
        advanceUntilIdle()
        coordinator.onAppForeground()
        advanceUntilIdle()

        coVerify(exactly = 2) { videoCatalogRepository.syncIncrementalVideoChannels() }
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
        val botGateway = mockk<TelegramBotGateway>(relaxed = true)
        val feedGateway = mockk<TelegramChannelFeedGateway>(relaxed = true) {
            every { incomingNewMessages } returns incomingFlow
            every { channelMutations } returns MutableSharedFlow()
        }
        val bindingStore = mockk<TelegramBotBindingStore> {
            every { observeBotBinding() } returns flowOf(binding)
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            every { observeCatalogTracks() } returns flowOf(emptyList())
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            every { observeCatalogTitles() } returns flowOf(emptyList())
            coEvery { syncIncrementalVideoChannels() } returns Result.success(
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

        val (_, coordinator) = buildCoordinator(
            authGateway, botGateway, feedGateway, bindingStore, appleCatalogRepository, videoCatalogRepository
        )

        val events = mutableListOf<TelegramUploadUiEvent>()
        val eventCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.uploadUiEvents.collect { events += it }
        }
        val coordinatorScope = CoroutineScope(
            backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
        )
        coordinator.start(coordinatorScope)
        coordinator.onAppForeground()
        advanceUntilIdle()

        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = -10077L,
                messageId = 501L,
                previewText = "Arcane S01E01 1080p",
                rawCaption = """{"type":"show","ids":{"tmdb":94605},"s":1,"e":1,"kind":"video"}"""
            )
        )
        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = -10078L,
                messageId = 502L,
                previewText = "Arcane S01E01 English EAC3",
                rawCaption = """{"type":"show","ids":{"tmdb":94605},"s":1,"e":1,"kind":"audio"}"""
            )
        )

        advanceTimeBy(600L)
        advanceUntilIdle()

        coVerify(exactly = 2) { videoCatalogRepository.syncIncrementalVideoChannels() }
        coVerify(exactly = 0) { videoCatalogRepository.syncAssignedVideoChannels(any()) }
        assertThat(events).hasSize(1)
        assertThat(events.first().title).isEqualTo("Arcane — S1E1")
        assertThat(events.first().titleKey).isEqualTo("tmdb:94605")

        eventCollector.cancel()
    }

    @Test
    fun `resolveLivePostSpec resolves title, track metadata, and deep links cleanly`() = runTest {
        val authGateway = mockk<TelegramAuthGateway> {
            every { authState } returns MutableStateFlow(TelegramAuthState.Ready)
        }
        val botGateway = mockk<TelegramBotGateway>(relaxed = true)
        val feedGateway = mockk<TelegramChannelFeedGateway>(relaxed = true)
        val bindingStore = mockk<TelegramBotBindingStore> {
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

        val (_, coordinator) = buildCoordinator(
            authGateway, botGateway, feedGateway, bindingStore, appleCatalogRepository, videoCatalogRepository
        )

        val audioSpec = coordinator.resolveLivePostSpec(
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

        val musicSpec = coordinator.resolveLivePostSpec(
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

    @Test
    fun `readings live upload arriving mid-sync triggers follow-up sync and includes chapter title`() = runTest {
        val bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot")
        val readingsChannel = TelegramAssignedChannel(-10088L, TelegramChannelPurpose.READINGS, "Readings")
        val binding = TelegramBotBinding(bot, listOf(readingsChannel))
        val incomingFlow = MutableSharedFlow<TelegramIncomingChannelMessage>(extraBufferCapacity = 8)
        val seriesFlow = MutableStateFlow<ReadingSeriesUiModel?>(null)
        val catalogFlow = MutableStateFlow<List<ReadingSeriesUiModel>>(emptyList())

        val authGateway = mockk<TelegramAuthGateway> {
            every { authState } returns MutableStateFlow(TelegramAuthState.Ready)
        }
        val botGateway = mockk<TelegramBotGateway>(relaxed = true)
        val feedGateway = mockk<TelegramChannelFeedGateway>(relaxed = true) {
            every { incomingNewMessages } returns incomingFlow
            every { channelMutations } returns MutableSharedFlow()
        }
        val bindingStore = mockk<TelegramBotBindingStore> {
            every { observeBotBinding() } returns flowOf(binding)
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            every { observeCatalogTracks() } returns flowOf(emptyList())
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            every { observeCatalogTitles() } returns flowOf(emptyList())
        }
        val midSyncGate = CompletableDeferred<Unit>()
        var syncCalls = 0
        val readingsRepository = mockk<ReadingsRepository>(relaxed = true) {
            every { observeCatalogSeries() } returns catalogFlow
            every { observeSeries("reading:anilist:87216") } returns seriesFlow
            coEvery { syncIncrementalReadingChannels(any(), any()) } coAnswers {
                syncCalls++
                if (syncCalls == 2) {
                    midSyncGate.await()
                    val ch5 = ReadingChapterItem(
                        entity = ReadingChapterEntity(
                            chapterKey = "reading:anilist:87216|c5",
                            seriesKey = "reading:anilist:87216",
                            telegramChatId = -10088L,
                            telegramMessageId = 901L,
                            telegramFileId = 901,
                            fileName = "Demon Slayer - v01c005.cbz",
                            readingType = "manga",
                            volumeNumber = 1f,
                            chapterNumber = 5f,
                            title = "Tomioka Giyuu's Crow"
                        ),
                        progress = null,
                        sortChapter = 5f
                    )
                    seriesFlow.value = ReadingSeriesUiModel(
                        entity = ReadingSeriesEntity(
                            seriesKey = "reading:anilist:87216",
                            readingType = "manga",
                            anilistId = "87216",
                            title = "Demon Slayer: Kimetsu no Yaiba"
                        ),
                        type = ReadingMediaType.MANGA,
                        ids = MediaExternalIds(anilist = "87216"),
                        authors = emptyList(),
                        artists = emptyList(),
                        publishers = emptyList(),
                        genres = emptyList(),
                        tags = emptyList(),
                        providerRatings = emptyList(),
                        artworkOptions = emptyList(),
                        effectiveDirection = ReadingDirection.RTL,
                        chapters = listOf(ch5),
                        downloadedCount = 0,
                        readChaptersCount = 0,
                        totalChaptersCount = 1,
                        latestProgress = null
                    )
                } else if (syncCalls == 3) {
                    val ch6 = ReadingChapterItem(
                        entity = ReadingChapterEntity(
                            chapterKey = "reading:anilist:87216|c6",
                            seriesKey = "reading:anilist:87216",
                            telegramChatId = -10088L,
                            telegramMessageId = 902L,
                            telegramFileId = 902,
                            fileName = "Demon Slayer - v01c006.cbz",
                            readingType = "manga",
                            volumeNumber = 1f,
                            chapterNumber = 6f,
                            title = "Swordsman Accompanying a Demon"
                        ),
                        progress = null,
                        sortChapter = 6f
                    )
                    seriesFlow.value = seriesFlow.value?.copy(chapters = seriesFlow.value!!.chapters + ch6)
                }
                Result.success(ReadingSyncReport(1, syncCalls, 0))
            }
        }

        val (_, coordinator) = buildCoordinator(
            authGateway, botGateway, feedGateway, bindingStore, appleCatalogRepository, videoCatalogRepository, readingsRepository
        )

        val events = mutableListOf<TelegramUploadUiEvent>()
        val eventCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.uploadUiEvents.collect { events += it }
        }
        val coordinatorScope = CoroutineScope(
            backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
        )
        coordinator.start(coordinatorScope)
        coordinator.onAppForeground()
        advanceUntilIdle()
        assertThat(syncCalls).isEqualTo(1)

        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = -10088L,
                messageId = 901L,
                previewText = "Demon Slayer - v01c005.cbz",
                rawCaption = """{"type":"manga","ids":{"anilist":87216},"vol":1,"ch":5}""",
                fileName = "Demon Slayer - v01c005.cbz"
            )
        )
        advanceTimeBy(600L)
        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = -10088L,
                messageId = 902L,
                previewText = "Demon Slayer - v01c006.cbz",
                rawCaption = """{"type":"manga","ids":{"anilist":87216},"vol":1,"ch":6}""",
                fileName = "Demon Slayer - v01c006.cbz"
            )
        )
        midSyncGate.complete(Unit)
        advanceTimeBy(600L)
        advanceUntilIdle()

        assertThat(syncCalls).isEqualTo(3)
        assertThat(events).hasSize(2)
        assertThat(events[0].title).isEqualTo("Demon Slayer: Kimetsu no Yaiba")
        assertThat(events[0].body).isEqualTo("V1C5 · Tomioka Giyuu's Crow ready")
        assertThat(events[1].title).isEqualTo("Demon Slayer: Kimetsu no Yaiba")
        assertThat(events[1].body).isEqualTo("V1C6 · Swordsman Accompanying a Demon ready")

        eventCollector.cancel()
    }

    @Test
    fun `live reading payload and mutation apply directly without refetching Telegram history`() = runTest {
        val bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot")
        val readingsChannel = TelegramAssignedChannel(-10088L, TelegramChannelPurpose.READINGS, "Readings")
        val binding = TelegramBotBinding(bot, listOf(readingsChannel))
        val incomingFlow = MutableSharedFlow<TelegramIncomingChannelMessage>(extraBufferCapacity = 8)
        val mutationsFlow = MutableSharedFlow<TelegramChannelMutation>(extraBufferCapacity = 8)

        val authGateway = mockk<TelegramAuthGateway> {
            every { authState } returns MutableStateFlow(TelegramAuthState.Ready)
        }
        val botGateway = mockk<TelegramBotGateway>(relaxed = true)
        val feedGateway = mockk<TelegramChannelFeedGateway>(relaxed = true) {
            every { incomingNewMessages } returns incomingFlow
            every { channelMutations } returns mutationsFlow
        }
        val bindingStore = mockk<TelegramBotBindingStore> {
            every { observeBotBinding() } returns flowOf(binding)
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            every { observeCatalogTracks() } returns flowOf(emptyList())
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            every { observeCatalogTitles() } returns flowOf(emptyList())
        }
        val readingsRepository = mockk<ReadingsRepository>(relaxed = true) {
            every { observeCatalogSeries() } returns flowOf(emptyList())
            coEvery { syncIncrementalReadingChannels(any(), any()) } returns Result.success(ReadingSyncReport(0, 0, 0))
            coEvery { ingestIncomingReadingMessages(any()) } returns Result.success(ReadingSyncReport(1, 1, 0))
            coEvery { applyChannelMutation(any()) } returns true
        }

        val (_, coordinator) = buildCoordinator(
            authGateway, botGateway, feedGateway, bindingStore, appleCatalogRepository, videoCatalogRepository, readingsRepository
        )
        val coordinatorScope = CoroutineScope(
            backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
        )
        coordinator.start(coordinatorScope)
        coordinator.onAppForeground()
        advanceUntilIdle()

        val liveMedia = com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage(
            chatId = -10088L,
            messageId = 950L,
            fileId = 950,
            uniqueFileId = "u950",
            fileName = "Demon Slayer - v01c007.cbz",
            mimeType = "application/x-cbz",
            fileSizeBytes = 12_000_000L,
            durationSec = 0,
            caption = """{"type":"manga","ids":{"anilist":87216},"vol":1,"ch":7}""",
            dateEpochSec = 1_700_000_950L
        )
        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = -10088L,
                messageId = 950L,
                previewText = "Demon Slayer - v01c007.cbz",
                rawCaption = liveMedia.caption,
                fileName = liveMedia.fileName,
                mediaMessage = liveMedia
            )
        )
        advanceTimeBy(600L)
        advanceUntilIdle()

        coVerify(exactly = 1) { readingsRepository.ingestIncomingReadingMessages(listOf(liveMedia)) }
        coVerify(exactly = 1) { readingsRepository.syncIncrementalReadingChannels(any(), any()) }

        val deletion = TelegramChannelMutation.Deleted(chatId = -10088L, messageIds = listOf(950L))
        mutationsFlow.emit(deletion)
        advanceUntilIdle()
        coVerify(exactly = 1) { readingsRepository.applyChannelMutation(deletion) }
    }

    @Test
    fun `ignores non-music zip archives posted in Music channel without scanning or emitting upload events`() = runTest {
        val bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot")
        val musicChannel = TelegramAssignedChannel(-10055L, TelegramChannelPurpose.MUSIC, "Multibox - Music")
        val binding = TelegramBotBinding(bot, listOf(musicChannel))
        val incomingFlow = MutableSharedFlow<TelegramIncomingChannelMessage>(extraBufferCapacity = 8)

        val authGateway = mockk<TelegramAuthGateway> {
            every { authState } returns MutableStateFlow(TelegramAuthState.Ready)
        }
        val botGateway = mockk<TelegramBotGateway>(relaxed = true)
        val feedGateway = mockk<TelegramChannelFeedGateway>(relaxed = true) {
            every { incomingNewMessages } returns incomingFlow
            every { channelMutations } returns MutableSharedFlow()
        }
        val bindingStore = mockk<TelegramBotBindingStore> {
            every { observeBotBinding() } returns flowOf(binding)
        }
        val appleCatalogRepository = mockk<AppleCatalogRepository>(relaxed = true) {
            every { observeCatalogTracks() } returns flowOf(emptyList())
            coEvery { syncIncrementalTelegramChat(musicChannel.chatId, musicChannel.title) } returns Result.success(
                CatalogSyncReport(0, 0, 0, 0, 0)
            )
        }
        val videoCatalogRepository = mockk<VideoCatalogRepository>(relaxed = true) {
            every { observeCatalogTitles() } returns flowOf(emptyList())
        }

        val (_, coordinator) = buildCoordinator(
            authGateway, botGateway, feedGateway, bindingStore, appleCatalogRepository, videoCatalogRepository
        )
        val events = mutableListOf<TelegramUploadUiEvent>()
        val eventCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.uploadUiEvents.collect { events += it }
        }
        val coordinatorScope = CoroutineScope(
            backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
        )
        coordinator.start(coordinatorScope)
        coordinator.onAppForeground()
        advanceUntilIdle()

        incomingFlow.emit(
            TelegramIncomingChannelMessage(
                chatId = musicChannel.chatId,
                messageId = 999L,
                previewText = "Album_ALAC.zip",
                rawCaption = """{"album_id":"1783390776","codec":"alac"}""",
                fileName = "Album_ALAC.zip",
                audioMessage = null
            )
        )
        advanceTimeBy(1_500L)
        advanceUntilIdle()

        // Only the initial foreground-open sync ran; the .zip upload triggered zero extra scans or events.
        coVerify(exactly = 1) { appleCatalogRepository.syncIncrementalTelegramChat(musicChannel.chatId, musicChannel.title) }
        assertThat(events).isEmpty()
        eventCollector.cancel()
    }
}
