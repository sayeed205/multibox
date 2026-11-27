package com.hitarashi.multibox.presentation.viewmodel

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.CatalogSyncReport
import com.hitarashi.multibox.data.applemusic.PlatformAudioCodecSupport
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val tracksFlow = MutableStateFlow<List<AppleMusicTrackWithVariants>>(emptyList())
    private val cachedCountFlow = MutableStateFlow(0)
    private val variantCountFlow = MutableStateFlow(0)

    private val telegramAuthGateway = mockk<TelegramAuthGateway> {
        every { authState } returns this@TelegramCatalogViewModelTest.authState
    }
    private val catalogRepository = mockk<AppleCatalogRepository> {
        every { observeCatalogTracks() } returns tracksFlow
        every { observeCachedTrackCount() } returns cachedCountFlow
        every { observeVariantCount() } returns variantCountFlow
    }
    private val codecSupport = mockk<PlatformAudioCodecSupport> {
        every { supportsDolbyEac3() } returns true
    }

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
    fun `restores selected chat, loads chats, syncs, retries missing metadata, and filters codecs`() = runTest {
        coEvery { catalogRepository.getSelectedChat() } returns (-1001L to "Saved Music")
        val chat = TelegramChatSummary(-1002L, "New Music", isChannel = true)
        coEvery { catalogRepository.listAccessibleChats(60) } returns Result.success(listOf(chat))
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

        val vm = TelegramCatalogViewModel(telegramAuthGateway, catalogRepository, codecSupport)

        vm.uiState.test {
            val initial = awaitItem()
            assertThat(initial.isTelegramConnected).isTrue()
            assertThat(initial.dolbyEac3Supported).isTrue()
            assertThat(initial.selectedChatId).isEqualTo(-1001L)
            assertThat(initial.selectedChatTitle).isEqualTo("Saved Music")
            assertThat(initial.filteredTracks).hasSize(3)

            vm.loadAccessibleChats()
            assertThat(awaitItem().accessibleChats).containsExactly(chat)

            vm.selectAndSyncChat(chat)
            val synced = awaitItem()
            assertThat(synced.selectedChatId).isEqualTo(-1002L)
            assertThat(synced.lastSyncReport).isEqualTo(syncReport)
            assertThat(synced.isSyncingCatalog).isFalse()

            vm.retryMissingMetadata()
            val retried = awaitItem()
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

            authState.value = TelegramAuthState.WaitingForPhoneNumber
            assertThat(awaitItem().isTelegramConnected).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `resync and failures surface and clear errorMessage`() = runTest {
        coEvery { catalogRepository.getSelectedChat() } returns null
        coEvery { catalogRepository.listAccessibleChats(60) } returns Result.failure(IllegalStateException("offline"))
        coEvery { catalogRepository.syncTelegramChat(any(), any()) } returns Result.failure(IllegalStateException("sync failed"))
        coEvery { catalogRepository.fetchMissingMetadata() } throws RuntimeException("rate limited")

        val vm = TelegramCatalogViewModel(telegramAuthGateway, catalogRepository, codecSupport)

        vm.uiState.test {
            awaitItem()

            // No-op resync when selectedChatId is null
            vm.resyncSelectedChat()
            expectNoEvents()

            vm.loadAccessibleChats()
            assertThat(awaitItem().errorMessage).isEqualTo("offline")

            vm.dismissError()
            assertThat(awaitItem().errorMessage).isNull()

            vm.selectAndSyncChat(TelegramChatSummary(-5L, "Broken", true))
            assertThat(awaitItem().errorMessage).isEqualTo("sync failed")

            vm.resyncSelectedChat()
            expectNoEvents() // still "sync failed" error text or re-emitted with same state

            vm.dismissError()
            assertThat(awaitItem().errorMessage).isNull()

            vm.retryMissingMetadata()
            assertThat(awaitItem().errorMessage).isEqualTo("rate limited")
            cancelAndIgnoreRemainingEvents()
        }
    }
}
