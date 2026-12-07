package com.hitarashi.multibox.data.telegram

import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotGateway
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TelegramBotCoordinator @Inject constructor(
    private val telegramBotGateway: TelegramBotGateway,
    private val bindingStore: TelegramBotBindingStore,
    private val syncAdapters: Set<@JvmSuppressWildcards CatalogSyncAdapter>,
    private val backfillCoordinator: TelegramCatalogBackfillCoordinator? = null
) {
    private val botSyncMutex = Mutex()

    fun observeBotBinding(): Flow<TelegramBotBinding?> = bindingStore.observeBotBinding()

    suspend fun listAccessibleChats(limit: Int = 60): Result<List<TelegramChatSummary>> =
        telegramBotGateway.listChats(limit)

    suspend fun listKnownBots(limit: Int = 500): Result<List<TelegramBotSummary>> =
        telegramBotGateway.listKnownBots(limit)

    suspend fun searchBotByUsername(username: String): Result<TelegramBotSummary> =
        telegramBotGateway.searchBotByUsername(username)

    suspend fun connectAndConfigureBot(
        bot: TelegramBotSummary,
        triggerInitialSync: Boolean = true
    ): Result<BotHandshakeOutcome> = botSyncMutex.withLock {
        val previousBotId = bindingStore.observeBotBinding().first()?.bot?.botUserId
        val outcomeResult = telegramBotGateway.connectBot(bot)
        val outcome = outcomeResult.getOrNull()
        if (outcome is BotHandshakeOutcome.Connected) {
            if (previousBotId != null && previousBotId != outcome.bot.botUserId) {
                backfillCoordinator?.resetSyncState()
                clearRemoteIndexAcrossAdapters()
            }
            bindingStore.saveBotBinding(
                TelegramBotBinding(
                    bot = outcome.bot,
                    channels = outcome.channels
                )
            )
            if (triggerInitialSync) {
                if (backfillCoordinator != null) {
                    backfillCoordinator.startInitialOrResume(
                        forceRestart = previousBotId != null && previousBotId != outcome.bot.botUserId
                    )
                } else {
                    val grouped = outcome.channels.groupByPurposeAdapter()
                    syncAdapters.forEach { adapter ->
                        val channelsForAdapter = grouped[adapter.id].orEmpty()
                        runCatching { adapter.syncInitialOrEmpty(channelsForAdapter) }
                            .onFailure { Timber.w(it, "Initial sync failed for adapter=%s", adapter.id) }
                    }
                }
            }
        }
        outcomeResult
    }

    suspend fun resyncActiveBot(): Result<BotHandshakeOutcome> {
        val binding = bindingStore.observeBotBinding().first()
            ?: return Result.failure(IllegalStateException("No Multibox bot connected yet. Connect a bot in Accounts first."))
        return connectAndConfigureBot(bot = binding.bot, triggerInitialSync = false).also { result ->
            val outcome = result.getOrNull()
            if (outcome is BotHandshakeOutcome.Connected) {
                Timber.i(
                    "Re-synced bot @%s: %d channels, folderUpdated=%s, warning=%s",
                    outcome.bot.username ?: outcome.bot.title,
                    outcome.channels.size,
                    outcome.folderUpdated,
                    outcome.folderWarning
                )
            }
        }
    }

    suspend fun resolveAssignedChannels(
        purpose: TelegramChannelPurpose,
        titleFallbackKeyword: String? = null
    ): List<TelegramAssignedChannel> {
        var binding = bindingStore.observeBotBinding().first()
        var channels = binding?.channels.orEmpty().filter { it.purpose == purpose }
        if (channels.isEmpty() && binding != null) {
            val outcome = connectAndConfigureBot(bot = binding.bot, triggerInitialSync = false).getOrNull()
            if (outcome is BotHandshakeOutcome.Connected) {
                channels = outcome.channels.filter { it.purpose == purpose }
            }
        }
        if (channels.isEmpty() && !titleFallbackKeyword.isNullOrBlank()) {
            channels = telegramBotGateway.listChats(100).getOrDefault(emptyList())
                .filter { it.title.contains(titleFallbackKeyword, ignoreCase = true) }
                .map { chat ->
                    TelegramAssignedChannel(
                        chatId = chat.chatId,
                        purpose = purpose,
                        title = chat.title
                    )
                }
        }
        return channels
    }

    suspend fun disconnectBot() {
        botSyncMutex.withLock {
            backfillCoordinator?.resetSyncState()
            bindingStore.clearBotBinding()
            clearRemoteIndexAcrossAdapters()
        }
    }

    private suspend fun clearRemoteIndexAcrossAdapters() {
        syncAdapters.forEach { adapter ->
            runCatching { adapter.clearRemoteIndex() }
                .onFailure { Timber.w(it, "Failed clearing remote index for adapter=%s", adapter.id) }
        }
    }

    private fun List<TelegramAssignedChannel>.groupByPurposeAdapter(): Map<String, List<TelegramAssignedChannel>> {
        val byAdapter = mutableMapOf<String, MutableList<TelegramAssignedChannel>>()
        for (channel in this) {
            val adapter = syncAdapters.firstOrNull { it.handles(channel.purpose) } ?: continue
            byAdapter.getOrPut(adapter.id) { mutableListOf() }.add(channel)
        }
        return byAdapter
    }
}
