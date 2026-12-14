package com.hitarashi.multibox.data.telegram

import co.touchlab.kermit.Logger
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
import com.hitarashi.multibox.utils.PlatformLock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private sealed interface TelegramCoordinatorEvent {
    data class ChannelPost(
        val channel: TelegramAssignedChannel,
        val message: TelegramIncomingChannelMessage
    ) : TelegramCoordinatorEvent

    data class BotSyncSignal(
        val bot: TelegramBotSummary,
        val messageId: Long
    ) : TelegramCoordinatorEvent

    data class ChannelMutationEvent(
        val mutation: TelegramChannelMutation
    ) : TelegramCoordinatorEvent
}

private data class InFlightSlotSync(
    val deferred: CompletableDeferred<Unit>,
    var pendingFollowUp: Boolean = false
)

data class TelegramUploadUiEvent(
    val id: Long,
    val title: String,
    val body: String,
    val titleKey: String? = null,
    val episodeKey: String? = null,
    val isMovie: Boolean = false,
    val songId: String? = null,
    val albumId: Long? = null,
    val seriesKey: String? = null,
    val chapterKey: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class TelegramChannelNotificationCoordinator(
    private val telegramAuthGateway: TelegramAuthGateway,
    private val telegramBotGateway: TelegramBotGateway,
    private val telegramChannelFeedGateway: TelegramChannelFeedGateway,
    private val bindingStore: TelegramBotBindingStore,
    private val botCoordinator: TelegramBotCoordinator,
    private val syncAdapters: Set<CatalogSyncAdapter>,
    private val backfillCoordinator: TelegramCatalogBackfillCoordinator? = null
) {
    private val log = Logger.withTag("TgNotifCoord")
    private var started = false
    private val isAppInForegroundFlow = MutableStateFlow(false)
    private val counterLock = PlatformLock()
    private var activeSyncCount = 0
    private var nextEventId = 1L

    private val _isForegroundSyncing = MutableStateFlow(false)
    val isForegroundSyncing: StateFlow<Boolean> = _isForegroundSyncing.asStateFlow()

    private val _uploadUiEvents = MutableSharedFlow<TelegramUploadUiEvent>(extraBufferCapacity = 32)
    val uploadUiEvents: SharedFlow<TelegramUploadUiEvent> = _uploadUiEvents.asSharedFlow()

    private val botReconcileMutex = Mutex()
    private val syncStateMutex = Mutex()
    private val inFlightSyncs = mutableMapOf<CatalogSyncSlot, InFlightSlotSync>()

    private val debounceMutex = Mutex()
    private val pendingPosts = mutableMapOf<CatalogSyncSlot, MutableList<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>>()
    private val syncingSlots = mutableSetOf<CatalogSyncSlot>()
    private val debouncedJobs = mutableMapOf<CatalogSyncSlot, Job>()

    fun start(scope: CoroutineScope) {
        if (started) return
        started = true

        scope.launch {
            combine(
                isAppInForegroundFlow,
                bindingStore.observeBotBinding(),
                telegramAuthGateway.authState
            ) { inForeground, binding, authState ->
                Triple(inForeground, binding, authState)
            }
                .distinctUntilChanged()
                .collectLatest { (inForeground, binding, authState) ->
                    if (!inForeground || binding == null || binding.channels.isEmpty() || authState !is TelegramAuthState.Ready) {
                        clearDebounceState()
                        return@collectLatest
                    }

                    try {
                        coroutineScope {
                            val chatIds = (binding.channels.map { it.chatId } + listOfNotNull(binding.bot.chatId))
                                .distinct()
                            runCatching { telegramBotGateway.warmChats(chatIds) }

                            val reconciled = checkAndReconcilePendingBotSignals(binding.bot)
                            if (!reconciled) {
                                syncAssignedCatalogsOnOpen(binding)
                            }

                            observeForegroundEvents(binding).collect { event ->
                                handleForegroundEvent(this, event)
                            }
                        }
                    } finally {
                        clearDebounceState()
                    }
                }
        }
    }

    fun onAppForeground() {
        isAppInForegroundFlow.value = true
    }

    fun onAppBackground() {
        isAppInForegroundFlow.value = false
    }

    private fun observeForegroundEvents(binding: TelegramBotBinding): Flow<TelegramCoordinatorEvent> {
        val byChatId = binding.channels.associateBy { it.chatId }
        val botChatId = binding.bot.chatId

        val incomingMessages = telegramChannelFeedGateway.incomingNewMessages.mapNotNull { msg ->
            val channel = byChatId[msg.chatId] ?: return@mapNotNull null
            TelegramCoordinatorEvent.ChannelPost(channel, msg)
        }

        val channelMutations = telegramChannelFeedGateway.channelMutations.mapNotNull { mutation ->
            if (!byChatId.containsKey(mutation.chatId)) return@mapNotNull null
            TelegramCoordinatorEvent.ChannelMutationEvent(mutation)
        }

        val botSignals = if (botChatId != null) {
            telegramChannelFeedGateway.incomingNewMessages
                .filter { msg ->
                    msg.chatId == botChatId &&
                        msg.previewText.contains(SYNC_NEEDED_SIGNAL, ignoreCase = true)
                }
                .mapNotNull { msg ->
                    TelegramCoordinatorEvent.BotSyncSignal(binding.bot, msg.messageId)
                }
        } else {
            emptyFlow()
        }

        return merge(incomingMessages, channelMutations, botSignals)
    }

    private suspend fun checkAndReconcilePendingBotSignals(bot: TelegramBotSummary): Boolean {
        val botChatId = bot.chatId ?: return false
        val pendingSignalIds = runCatching {
            telegramBotGateway.fetchRecentIncomingTexts(botChatId, limit = 10)
                .filter { (_, text) -> text.contains(SYNC_NEEDED_SIGNAL, ignoreCase = true) }
                .map { (messageId, _) -> messageId }
                .toLongArray()
        }.getOrElse { LongArray(0) }

        if (pendingSignalIds.isEmpty()) return false
        reconcileBotChannels(bot, pendingSignalIds)
        return true
    }

    private suspend fun handleForegroundEvent(
        scope: CoroutineScope,
        event: TelegramCoordinatorEvent
    ) {
        when (event) {
            is TelegramCoordinatorEvent.BotSyncSignal ->
                reconcileBotChannels(event.bot, longArrayOf(event.messageId))

            is TelegramCoordinatorEvent.ChannelPost -> {
                if (!isAppInForegroundFlow.value) return
                enqueueLivePostAndScheduleSync(scope, event.channel, event.message)
            }

            is TelegramCoordinatorEvent.ChannelMutationEvent -> {
                val chatId = event.mutation.chatId
                val channels = runCatching { bindingStore.observeBotBinding().first()?.channels.orEmpty() }
                    .getOrDefault(emptyList())
                val purpose = channels.firstOrNull { it.chatId == chatId }?.purpose ?: return
                val adapter = adapterFor(purpose) ?: return
                runCatching { adapter.applyMutation(event.mutation) }
                    .onFailure { err -> log.d(err) { "Failed applying foreground channel mutation for chatId=$chatId" } }
            }
        }
    }

    private suspend fun enqueueLivePostAndScheduleSync(
        scope: CoroutineScope,
        channel: TelegramAssignedChannel,
        message: TelegramIncomingChannelMessage
    ) {
        val adapter = adapterFor(channel.purpose) ?: return
        val slot = CatalogSyncSlot(adapter.id, adapter.syncScope(channel))
        debounceMutex.withLock {
            pendingPosts.getOrPut(slot) { mutableListOf() }.add(channel to message)
            if (slot in syncingSlots) return@withLock
            debouncedJobs[slot]?.cancel()
            debouncedJobs[slot] = launchDebouncedSlotLoop(scope, adapter, slot)
        }
    }

    private fun launchDebouncedSlotLoop(
        scope: CoroutineScope,
        adapter: CatalogSyncAdapter,
        slot: CatalogSyncSlot
    ): Job = scope.launch {
        try {
            while (true) {
                delay(FOREGROUND_LIVE_DEBOUNCE_MS)
                val drained = debounceMutex.withLock {
                    val items = pendingPosts.remove(slot).orEmpty()
                    if (items.isEmpty()) {
                        syncingSlots.remove(slot)
                        debouncedJobs.remove(slot)
                        return@launch
                    }
                    syncingSlots.add(slot)
                    items
                }
                try {
                    val channels = drained.map { it.first }.distinctBy { it.chatId }
                    val messages = drained.map { it.second }
                    incrementSyncing()
                    val needsIncremental = try {
                        adapter.ingestIncoming(slot.scope, messages)
                    } finally {
                        decrementSyncing()
                    }
                    if (needsIncremental) {
                        syncSlot(adapter, slot, channels)
                    }
                    emitCoalescedLiveEvents(adapter, drained)
                } finally {
                    val done = debounceMutex.withLock {
                        syncingSlots.remove(slot)
                        if (pendingPosts[slot].isNullOrEmpty()) {
                            pendingPosts.remove(slot)
                            debouncedJobs.remove(slot)
                            true
                        } else {
                            false
                        }
                    }
                    if (done) return@launch
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        }
    }

    private suspend fun emitCoalescedLiveEvents(
        adapter: CatalogSyncAdapter,
        posts: List<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>
    ) {
        if (posts.isEmpty() || !isAppInForegroundFlow.value) return
        val resolvedSpecs = LinkedHashMap<String, CatalogUploadSummarySpec>()
        for ((channel, msg) in posts) {
            val spec = adapter.resolveLivePostSpec(channel, msg) ?: continue
            resolvedSpecs.putIfAbsent(spec.dedupeKey, spec)
        }
        if (resolvedSpecs.isEmpty()) return
        val specs = resolvedSpecs.values.toList()
        if (specs.size == 1) {
            val only = specs.first()
            emitUploadEvent(
                TelegramUploadUiEvent(
                    id = 0L,
                    title = only.title,
                    body = only.body,
                    titleKey = only.titleKey,
                    episodeKey = only.episodeKey,
                    isMovie = only.isMovie,
                    songId = only.songId,
                    albumId = only.albumId,
                    seriesKey = only.seriesKey,
                    chapterKey = only.chapterKey
                )
            )
            return
        }
        val preview = specs.take(2).joinToString(", ") { it.title }
        val suffix = if (specs.size > 2) " +${specs.size - 2} more" else ""
        emitUploadEvent(
            TelegramUploadUiEvent(
                id = 0L,
                title = "${specs.size} new uploads",
                body = "$preview$suffix"
            )
        )
    }

    private suspend fun syncAssignedCatalogsOnOpen(binding: TelegramBotBinding) {
        if (!isAppInForegroundFlow.value) return
        backfillCoordinator?.resumePendingIfNeeded()
        val channelsByAdapter = binding.channels.groupBy { channel -> adapterFor(channel.purpose)?.id }
        val beforeSnapshots = mutableMapOf<String, Set<String>?>()

        for (adapter in syncAdapters) {
            if (!isAppInForegroundFlow.value) return
            val channels = channelsByAdapter[adapter.id].orEmpty()
            beforeSnapshots[adapter.id] = adapter.snapshotItemKeys()
            if (channels.isEmpty()) continue

            val slots = channels
                .distinctBy { it.chatId }
                .groupBy { adapter.syncScope(it) }
            for ((scope, scopeChannels) in slots) {
                if (!isAppInForegroundFlow.value) return
                syncSlot(adapter, CatalogSyncSlot(adapter.id, scope), scopeChannels)
            }
        }

        if (!isAppInForegroundFlow.value) return
        for (adapter in syncAdapters) {
            val beforeKeys = beforeSnapshots[adapter.id] ?: continue
            val event = adapter.buildOpenSyncSummary(beforeKeys) ?: continue
            emitUploadEvent(event)
        }
    }

    private suspend fun syncSlot(
        adapter: CatalogSyncAdapter,
        slot: CatalogSyncSlot,
        channels: List<TelegramAssignedChannel>
    ) {
        val deferred = CompletableDeferred<Unit>()
        val existing = syncStateMutex.withLock {
            val current = inFlightSyncs[slot]
            if (current != null) {
                current.pendingFollowUp = true
                current.deferred
            } else {
                inFlightSyncs[slot] = InFlightSlotSync(deferred)
                null
            }
        }
        if (existing != null) {
            existing.await()
            return
        }

        incrementSyncing()
        try {
            var keepRunning: Boolean
            do {
                try {
                    adapter.syncIncremental(channels, slot.scope)
                } catch (err: Exception) {
                    log.w(err) { "Catalog sync failed for slot=$slot" }
                }
                keepRunning = syncStateMutex.withLock {
                    val state = inFlightSyncs[slot]
                    val followUp = state?.pendingFollowUp == true && isAppInForegroundFlow.value
                    state?.pendingFollowUp = false
                    followUp
                }
            } while (keepRunning)
        } finally {
            decrementSyncing()
            syncStateMutex.withLock {
                if (inFlightSyncs[slot]?.deferred === deferred) {
                    inFlightSyncs.remove(slot)
                }
            }
            deferred.complete(Unit)
        }
    }

    internal suspend fun resolveLivePostSpec(
        channel: TelegramAssignedChannel,
        message: TelegramIncomingChannelMessage
    ): CatalogUploadSummarySpec? = adapterFor(channel.purpose)?.resolveLivePostSpec(channel, message)

    private suspend fun reconcileBotChannels(bot: TelegramBotSummary, signalMessageIds: LongArray) {
        botReconcileMutex.withLock {
            val outcome = botCoordinator.connectAndConfigureBot(bot, triggerInitialSync = false).getOrNull()
            if (outcome is BotHandshakeOutcome.Connected && outcome.channels.isNotEmpty()) {
                val chatIds = (outcome.channels.map { it.chatId } + listOfNotNull(outcome.bot.chatId))
                    .distinct()
                runCatching { telegramBotGateway.warmChats(chatIds) }
                syncAssignedCatalogsOnOpen(
                    TelegramBotBinding(
                        bot = outcome.bot,
                        channels = outcome.channels
                    )
                )
            }
            if (signalMessageIds.isNotEmpty()) {
                bot.chatId?.let { botChatId ->
                    runCatching { telegramBotGateway.deleteChatMessages(botChatId, signalMessageIds) }
                }
            }
        }
    }

    private fun adapterFor(purpose: TelegramChannelPurpose): CatalogSyncAdapter? =
        syncAdapters.firstOrNull { it.handles(purpose) }

    private fun incrementSyncing() {
        val count = counterLock.withLock { ++activeSyncCount }
        if (count > 0) {
            _isForegroundSyncing.value = true
        }
    }

    private fun decrementSyncing() {
        val count = counterLock.withLock {
            activeSyncCount = (activeSyncCount - 1).coerceAtLeast(0)
            activeSyncCount
        }
        if (count == 0) {
            _isForegroundSyncing.value = false
        }
    }

    private fun emitUploadEvent(event: TelegramUploadUiEvent) {
        val id = counterLock.withLock { nextEventId++ }
        _uploadUiEvents.tryEmit(event.copy(id = id))
    }

    private suspend fun clearDebounceState() {
        debounceMutex.withLock {
            debouncedJobs.values.forEach { it.cancel() }
            debouncedJobs.clear()
            syncingSlots.clear()
            pendingPosts.clear()
        }
    }

    companion object {
        const val SYNC_NEEDED_SIGNAL = "MULTIBOX_SYNC_NEEDED"
        private const val FOREGROUND_LIVE_DEBOUNCE_MS = 500L
    }
}
