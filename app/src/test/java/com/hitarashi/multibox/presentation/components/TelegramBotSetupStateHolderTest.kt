package com.hitarashi.multibox.presentation.components

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.data.telegram.TelegramBotBinding
import com.hitarashi.multibox.data.telegram.TelegramBotCoordinator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TelegramBotSetupStateHolderTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val bindingFlow = MutableStateFlow<TelegramBotBinding?>(null)
    private val botCoordinator = mockk<TelegramBotCoordinator>(relaxUnitFun = true) {
        every { observeBotBinding() } returns bindingFlow
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `searches bot, handles unauthorized retry, connects, switches, and disconnects`() = runTest(testDispatcher) {
        val bot = TelegramBotSummary(100L, 100L, "Multibox Bot", "multibox_bot")
        val channels = listOf(TelegramAssignedChannel(-100111L, TelegramChannelPurpose.MUSIC, "Music"))

        coEvery { botCoordinator.listKnownBots(any()) } returns Result.success(listOf(bot))
        coEvery { botCoordinator.searchBotByUsername("multibox_bot") } returns Result.success(bot)
        coEvery { botCoordinator.connectAndConfigureBot(bot) } returnsMany listOf(
            Result.success(BotHandshakeOutcome.Unauthorized(bot, "Access denied", 42L, "alice")),
            Result.success(BotHandshakeOutcome.Connected(bot, channels, joinedCount = 1, folderUpdated = true, mutedCount = 1))
        )

        val holder = TelegramBotSetupStateHolder(botCoordinator, backgroundScope)

        holder.loadKnownBots()
        advanceUntilIdle()
        assertThat(holder.state.value.knownBots).containsExactly(bot)

        holder.onSearchQueryChanged("multibox_bot")
        assertThat(holder.state.value.searchQuery).isEqualTo("multibox_bot")

        holder.searchAndConnectBot()
        advanceUntilIdle()
        assertThat(holder.state.value.unauthorizedFeedback?.userId).isEqualTo(42L)
        assertThat(holder.state.value.isConnecting).isFalse()

        holder.retryLastBot()
        bindingFlow.value = TelegramBotBinding(bot, channels)
        advanceUntilIdle()

        assertThat(holder.state.value.isConfigured).isTrue()
        assertThat(holder.state.value.isSwitchingBot).isFalse()
        assertThat(holder.state.value.unauthorizedFeedback).isNull()

        holder.startSwitchBot()
        advanceUntilIdle()
        assertThat(holder.state.value.isSwitchingBot).isTrue()

        holder.cancelSwitchBot()
        assertThat(holder.state.value.isSwitchingBot).isFalse()

        holder.disconnectBot()
        bindingFlow.value = null
        advanceUntilIdle()
        assertThat(holder.state.value.isConfigured).isFalse()
        coVerify { botCoordinator.disconnectBot() }
    }
}
