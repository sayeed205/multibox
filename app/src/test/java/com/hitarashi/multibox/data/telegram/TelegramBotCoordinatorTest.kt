package com.hitarashi.multibox.data.telegram

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotGateway
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class TelegramBotCoordinatorTest {

    @TempDir
    lateinit var tempDir: File

    private fun newBindingStore(name: String): TelegramBotBindingStore = TelegramBotBindingStore(
        PreferenceDataStoreFactory.create(produceFile = { File(tempDir, "$name.preferences_pb") })
    )

    private class RecordingAdapter(
        override val id: String,
        private val purposePredicate: (TelegramChannelPurpose) -> Boolean
    ) : CatalogSyncAdapter {
        var initialSyncChannels: List<TelegramAssignedChannel>? = null
        var clearedCount = 0

        override fun handles(purpose: TelegramChannelPurpose): Boolean = purposePredicate(purpose)

        override fun syncScope(channel: TelegramAssignedChannel): CatalogSyncScope = CatalogSyncScope.Singleton

        override suspend fun syncInitialOrEmpty(channels: List<TelegramAssignedChannel>) {
            initialSyncChannels = channels
        }

        override suspend fun syncIncremental(channels: List<TelegramAssignedChannel>, scope: CatalogSyncScope) = Unit

        override suspend fun ingestIncoming(
            scope: CatalogSyncScope,
            messages: List<TelegramIncomingChannelMessage>
        ): Boolean = false

        override suspend fun applyMutation(mutation: TelegramChannelMutation) = Unit

        override suspend fun snapshotItemKeys(): Set<String>? = null

        override suspend fun buildOpenSyncSummary(beforeKeys: Set<String>): TelegramUploadUiEvent? = null

        override suspend fun resolveLivePostSpec(
            channel: TelegramAssignedChannel,
            message: TelegramIncomingChannelMessage
        ): CatalogUploadSummarySpec? = null

        override suspend fun clearRemoteIndex() {
            clearedCount++
        }
    }

    @Test
    fun `connects bot persists binding syncs all spaces and clears remote index on switch and disconnect`() = runTest {
        val store = newBindingStore("coordinator")
        val gateway = mockk<TelegramBotGateway>()
        val musicAdapter = RecordingAdapter("music") { it.isMusicCatalog }
        val videoAdapter = RecordingAdapter("video") { it.isVideoMediaCatalog }
        val readingsAdapter = RecordingAdapter("readings") { it == TelegramChannelPurpose.READINGS }
        val coordinator = TelegramBotCoordinator(gateway, store, setOf(musicAdapter, videoAdapter, readingsAdapter))

        val botA = TelegramBotSummary(100L, 100L, "Bot A", "bot_a")
        val botB = TelegramBotSummary(200L, 200L, "Bot B", "bot_b")
        val musicCh = TelegramAssignedChannel(-1001L, TelegramChannelPurpose.MUSIC, "Music")
        val showCh = TelegramAssignedChannel(-1002L, TelegramChannelPurpose.SHOW_VIDEO, "Shows")
        val readingsCh = TelegramAssignedChannel(-1003L, TelegramChannelPurpose.READINGS, "Readings")

        coEvery { gateway.connectBot(botA) } returns Result.success(
            BotHandshakeOutcome.Connected(botA, listOf(musicCh, showCh, readingsCh), 3, true, 3)
        )
        coEvery { gateway.connectBot(botB) } returns Result.success(
            BotHandshakeOutcome.Connected(botB, listOf(showCh), 1, true, 1)
        )

        coordinator.connectAndConfigureBot(botA).getOrThrow()

        assertThat(store.observeBotBinding().first()?.bot).isEqualTo(botA)
        assertThat(musicAdapter.initialSyncChannels).containsExactly(musicCh)
        assertThat(videoAdapter.initialSyncChannels).containsExactly(showCh)
        assertThat(readingsAdapter.initialSyncChannels).containsExactly(readingsCh)
        assertThat(musicAdapter.clearedCount).isEqualTo(0)

        // Switching to a different bot clears previous bot's remote index across all adapters.
        coordinator.connectAndConfigureBot(botB).getOrThrow()
        assertThat(store.observeBotBinding().first()?.bot).isEqualTo(botB)
        assertThat(musicAdapter.clearedCount).isEqualTo(1)
        assertThat(videoAdapter.clearedCount).isEqualTo(1)
        assertThat(readingsAdapter.clearedCount).isEqualTo(1)

        // Disconnecting clears binding and remote-only catalog index across all adapters.
        coordinator.disconnectBot()
        assertThat(store.observeBotBinding().first()).isNull()
        assertThat(musicAdapter.clearedCount).isEqualTo(2)
        assertThat(videoAdapter.clearedCount).isEqualTo(2)
        assertThat(readingsAdapter.clearedCount).isEqualTo(2)
        coVerify(exactly = 1) { gateway.connectBot(botA) }
        coVerify(exactly = 1) { gateway.connectBot(botB) }
    }
}
