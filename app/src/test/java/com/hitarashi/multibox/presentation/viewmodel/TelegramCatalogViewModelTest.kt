package com.hitarashi.multibox.presentation.viewmodel

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.CatalogSyncReport
import com.hitarashi.multibox.data.applemusic.PlatformAudioCodecSupport
import com.hitarashi.multibox.data.applemusic.TelegramBotBinding
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.applemusic.TelegramVariantKey
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TelegramCatalogViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Ready)
    private val bindingFlow = MutableStateFlow<TelegramBotBinding?>(null)
    private val tracksFlow = MutableStateFlow<List<AppleMusicTrackWithVariants>>(emptyList())
    private val cachedCountFlow = MutableStateFlow(0)
    private val variantCountFlow = MutableStateFlow(0)

    private val telegramAuthGateway = mockk<TelegramAuthGateway> {
        every { authState } returns this@TelegramCatalogViewModelTest.authState
    }
    private val catalogRepository = mockk<AppleCatalogRepository>(relaxUnitFun = true) {
        every { observeBotBinding() } returns bindingFlow
        every { observeCatalogTracks() } returns tracksFlow
        every { observeCachedTrackCount() } returns cachedCountFlow
        every { observeVariantCount() } returns variantCountFlow
    }
    private val codecSupport = mockk<PlatformAudioCodecSupport> {
        every { supportsDolbyEac3() } returns true
    }
    private val downloadStatesFlow = MutableStateFlow<Map<TelegramVariantKey, TelegramDownloadState>>(emptyMap())
    private val downloadManager = mockk<TelegramDownloadManager>(relaxUnitFun = true) {
        every { downloadStates } returns downloadStatesFlow
    }
    private val userPreferencesRepository = mockk<UserPreferencesRepository>(relaxUnitFun = true) {
        every { telegramPreferredCodecFlow } returns flowOf(TelegramPreferredCodec.AUTO)
        every { telegramLiveProfileMusicEnabledFlow } returns flowOf(false)
    }
    private val notificationCoordinator = mockk<com.hitarashi.multibox.data.telegram.TelegramChannelNotificationCoordinator> {
        every { isForegroundSyncing } returns MutableStateFlow(false)
    }

    private fun createViewModel(): TelegramCatalogViewModel = TelegramCatalogViewModel(
        telegramAuthGateway = telegramAuthGateway,
        catalogRepository = catalogRepository,
        codecSupport = codecSupport,
        downloadManager = downloadManager,
        userPreferencesRepository = userPreferencesRepository,
        telegramChannelNotificationCoordinator = notificationCoordinator
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun track(id: String, codec: String, hasMeta: Boolean): AppleMusicTrackWithVariants {
        val variant = AppleMusicAudioVariant(id, codec, -1L, 1L, 1, "u_$id", "$id.m4a")
        return AppleMusicTrackWithVariants(
            appleTrackId = id,
            metadata = if (hasMeta) AppleMusicTrackMetadata(id, "Title $id", "Artist", "Album") else null,
            variants = listOf(variant),
            preferredVariant = variant
        )
    }

    @Test
    fun `binds to bot assigned music channels, syncs, retries missing metadata, and filters codecs`() = runTest {
        val bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot")
        bindingFlow.value = TelegramBotBinding(
            bot = bot,
            channels = listOf(
                TelegramAssignedChannel(-1002L, TelegramChannelPurpose.MUSIC, "New Music"),
                TelegramAssignedChannel(-1003L, TelegramChannelPurpose.VIDEO, "Video Vault")
            )
        )
        coEvery { catalogRepository.getSelectedChat() } returns (-1001L to "Saved Music")
        val syncReport = CatalogSyncReport(10, 8, 2, 5, 1)
        coEvery { catalogRepository.syncTelegramChat(-1002L, "New Music") } returns Result.success(syncReport)
        coEvery { catalogRepository.fetchMissingMetadata() } returns Triple(1, 0, 7)

        tracksFlow.value = listOf(
            track("1", "ec-3", true),
            track("2", "alac", true),
            track("3", "aac", false)
        )
        cachedCountFlow.value = 2
        variantCountFlow.value = 3

        val vm = createViewModel()

        vm.uiState.test {
            val initial = awaitItem()
            assertThat(initial.isTelegramConnected).isTrue()
            assertThat(initial.botHandle).isEqualTo("@multibox_bot")
            assertThat(initial.assignedMusicChannels).hasSize(1)
            assertThat(initial.selectedChatId).isEqualTo(-1002L)
            assertThat(initial.selectedChatTitle).isEqualTo("New Music")
            assertThat(initial.filteredTracks).hasSize(3)

            vm.selectAndSyncAssignedChannel(TelegramChatSummary(-1002L, "New Music", isChannel = true))
            val synced = expectMostRecentItem()
            assertThat(synced.selectedChatId).isEqualTo(-1002L)
            assertThat(synced.lastSyncReport).isEqualTo(syncReport)
            assertThat(synced.isSyncingCatalog).isFalse()

            vm.retryMissingMetadata()
            val retried = expectMostRecentItem()
            assertThat(retried.lastSyncReport?.fetchedFromApple).isEqualTo(1)
            assertThat(retried.lastSyncReport?.cachedHits).isEqualTo(7)

            vm.setCodecFilter(CatalogCodecFilter.ATMOS)
            assertThat(awaitItem().filteredTracks.map { it.appleTrackId }).containsExactly("1")

            vm.setCodecFilter(CatalogCodecFilter.ALAC)
            assertThat(awaitItem().filteredTracks.map { it.appleTrackId }).containsExactly("2")

            vm.setCodecFilter(CatalogCodecFilter.AAC)
            assertThat(awaitItem().filteredTracks.map { it.appleTrackId }).containsExactly("3")

            vm.setCodecFilter(CatalogCodecFilter.UNRESOLVED)
            assertThat(awaitItem().filteredTracks.map { it.appleTrackId }).containsExactly("3")

            vm.setCodecFilter(CatalogCodecFilter.ALL)
            awaitItem()
            vm.setSearchQuery("Title 2")
            assertThat(awaitItem().filteredTracks.map { it.appleTrackId }).containsExactly("2")

            vm.setSearchQuery("")
            awaitItem()
            vm.setPreferredCodec(TelegramPreferredCodec.ALAC)
            io.mockk.coVerify { catalogRepository.setPreferredCodecAndRefresh(TelegramPreferredCodec.ALAC) }

            vm.downloadTrack("2", "alac")
            coVerify { downloadManager.enqueueDownload("2", "alac") }

            authState.value = TelegramAuthState.WaitingForPhoneNumber
            assertThat(awaitItem().isTelegramConnected).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `resync and failures surface and clear errorMessage`() = runTest {
        coEvery { catalogRepository.getSelectedChat() } returns null
        coEvery { catalogRepository.syncTelegramChat(any(), any()) } returns Result.failure(IllegalStateException("sync failed"))
        coEvery { catalogRepository.fetchMissingMetadata() } throws RuntimeException("rate limited")

        val vm = createViewModel()

        vm.uiState.test {
            awaitItem()

            vm.resyncSelectedChat()
            expectNoEvents()

            vm.selectAndSyncAssignedChannel(TelegramChatSummary(-5L, "Broken", true))
            assertThat(expectMostRecentItem().errorMessage).isEqualTo("sync failed")

            vm.dismissError()
            assertThat(awaitItem().errorMessage).isNull()

            vm.retryMissingMetadata()
            assertThat(expectMostRecentItem().errorMessage).isEqualTo("rate limited")
            cancelAndIgnoreRemainingEvents()
        }
    }
}
