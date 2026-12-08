package com.hitarashi.multibox.data.telegram

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.database.TelegramChannelSyncDao
import com.hitarashi.multibox.data.database.TelegramChannelSyncStateEntity
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import timber.log.Timber

@Singleton
class TelegramCatalogBackfillCoordinator internal constructor(
    private val bindingStore: TelegramBotBindingStore,
    private val syncDao: TelegramChannelSyncDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val videoCatalogRepository: VideoCatalogRepository,
    private val readingsRepository: ReadingsRepository,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val scheduleWorker: (forceRestart: Boolean) -> Unit,
    private val cancelWorker: () -> Unit,
    private val coordinatorScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        bindingStore: TelegramBotBindingStore,
        syncDao: TelegramChannelSyncDao,
        userPreferencesRepository: UserPreferencesRepository,
        videoCatalogRepository: VideoCatalogRepository,
        readingsRepository: ReadingsRepository,
        appleCatalogRepository: AppleCatalogRepository
    ) : this(
        bindingStore = bindingStore,
        syncDao = syncDao,
        userPreferencesRepository = userPreferencesRepository,
        videoCatalogRepository = videoCatalogRepository,
        readingsRepository = readingsRepository,
        appleCatalogRepository = appleCatalogRepository,
        scheduleWorker = { forceRestart ->
            val workManager = WorkManager.getInstance(context)
            val request = OneTimeWorkRequestBuilder<TelegramCatalogBackfillWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            workManager.enqueueUniqueWork(
                TelegramCatalogBackfillWorker.WORK_NAME,
                if (forceRestart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request
            )
        },
        cancelWorker = {
            WorkManager.getInstance(context).cancelUniqueWork(TelegramCatalogBackfillWorker.WORK_NAME)
        }
    )

    private val backfillMutex = Mutex()
    private val pauseRequested = AtomicBoolean(false)
    private var activeRunJob: Job? = null

    private val _progress = MutableStateFlow(TelegramBackfillProgress())
    val progress: StateFlow<TelegramBackfillProgress> = _progress.asStateFlow()

    init {
        coordinatorScope.launch {
            combine(
                bindingStore.observeBotBinding(),
                syncDao.observeAll(),
                userPreferencesRepository.telegramBackfillPausedFlow
            ) { binding, rows, isPaused ->
                Triple(binding, rows, isPaused)
            }.collect { (binding, rows, isPaused) ->
                val channels = orderedChannels(binding?.channels.orEmpty())
                if (channels.isEmpty()) {
                    if (!backfillMutex.isLocked) {
                        _progress.value = TelegramBackfillProgress()
                    }
                    return@collect
                }
                val stateByChat = rows.associateBy { it.chatId }
                val details = channels.map { ch ->
                    val st = stateByChat[ch.chatId]
                    TelegramChannelBackfillItem(
                        chatId = ch.chatId,
                        title = ch.title,
                        purposeLabel = ch.purpose.displayLabel,
                        scannedMessages = st?.scannedMessagesCount ?: 0,
                        completed = st?.backfillCompleted == true
                    )
                }
                val completedCount = details.count { it.completed }
                val scannedTotal = details.sumOf { it.scannedMessages }
                val allCompleted = rows.isNotEmpty() && completedCount == channels.size

                if (!backfillMutex.isLocked) {
                    val nextPhase = when {
                        allCompleted -> TelegramBackfillPhase.CAUGHT_UP
                        isPaused -> TelegramBackfillPhase.PAUSED
                        _progress.value.phase == TelegramBackfillPhase.ERROR -> TelegramBackfillPhase.ERROR
                        rows.isNotEmpty() -> TelegramBackfillPhase.PAUSED
                        else -> TelegramBackfillPhase.IDLE
                    }
                    _progress.value = _progress.value.copy(
                        phase = nextPhase,
                        completedChannels = completedCount,
                        totalChannels = channels.size,
                        scannedMessages = scannedTotal,
                        channelDetails = details
                    )
                } else {
                    _progress.value = _progress.value.copy(
                        completedChannels = completedCount,
                        totalChannels = channels.size,
                        scannedMessages = scannedTotal,
                        channelDetails = details
                    )
                }
            }
        }
    }

    fun startInitialOrResume(forceRestart: Boolean = false) {
        pauseRequested.set(false)
        coordinatorScope.launch {
            userPreferencesRepository.setTelegramBackfillPaused(false)
            if (forceRestart) {
                activeRunJob?.cancel()
                syncDao.clearAll()
            }
            launchBackfillJob()
            runCatching { scheduleWorker(forceRestart) }
                .onFailure { Timber.w(it, "Unable to schedule Telegram backfill worker") }
        }
    }

    fun resume() {
        startInitialOrResume(forceRestart = false)
    }

    fun pause() {
        pauseRequested.set(true)
        activeRunJob?.cancel()
        runCatching { cancelWorker() }
        coordinatorScope.launch {
            userPreferencesRepository.setTelegramBackfillPaused(true)
            val current = _progress.value
            if (current.phase != TelegramBackfillPhase.CAUGHT_UP && current.totalChannels > 0) {
                _progress.value = current.copy(phase = TelegramBackfillPhase.PAUSED)
            }
        }
    }

    suspend fun resumePendingIfNeeded() {
        val paused = userPreferencesRepository.telegramBackfillPausedFlow.first()
        if (paused) return
        val binding = bindingStore.observeBotBinding().first() ?: return
        val channels = orderedChannels(binding.channels)
        if (channels.isEmpty()) return
        val states = syncDao.getAll().associateBy { it.chatId }
        val needsWork = channels.any { states[it.chatId]?.backfillCompleted != true }
        if (needsWork && !backfillMutex.isLocked) {
            startInitialOrResume(forceRestart = false)
        }
    }

    suspend fun resetSyncState() {
        pauseRequested.set(true)
        activeRunJob?.cancel()
        runCatching { cancelWorker() }
        backfillMutex.withLock {
            syncDao.clearAll()
            userPreferencesRepository.setTelegramBackfillPaused(false)
            _progress.value = TelegramBackfillProgress()
        }
    }

    private fun launchBackfillJob() {
        if (activeRunJob?.isActive == true) return
        activeRunJob = coordinatorScope.launch {
            runBackfillWork()
        }
    }

    suspend fun runBackfillWork(): Result<Boolean> = backfillMutex.withLock {
        runCatching {
            if (shouldPauseOrStop()) {
                markPausedIfNotCaughtUp()
                return@runCatching true
            }
            if (userPreferencesRepository.offlineModeEnabledFlow.first()) {
                return@runCatching false
            }

            val binding = bindingStore.observeBotBinding().first()
            val channels = orderedChannels(binding?.channels.orEmpty())
            if (channels.isEmpty()) {
                _progress.value = TelegramBackfillProgress()
                return@runCatching true
            }

            val activeIds = channels.map { it.chatId }
            syncDao.deleteNotInChats(activeIds)
            val existingByChat = syncDao.getAll().associateBy { it.chatId }.toMutableMap()
            val missingRows = channels.mapNotNull { ch ->
                if (ch.chatId in existingByChat) {
                    null
                } else {
                    TelegramChannelSyncStateEntity(
                        chatId = ch.chatId,
                        purpose = ch.purpose.wireValue,
                        channelTitle = ch.title,
                        updatedAt = System.currentTimeMillis()
                    ).also { existingByChat[ch.chatId] = it }
                }
            }
            if (missingRows.isNotEmpty()) {
                syncDao.upsertAll(missingRows)
            }

            var pass1ScannedAny = false
            for (ch in channels) {
                if (shouldPauseOrStop()) {
                    markPausedIfNotCaughtUp()
                    return@runCatching true
                }
                val st = existingByChat[ch.chatId] ?: continue
                if (st.headScanned) continue

                updateScanningProgress(ch, existingByChat, channels)
                val outcome = scanChannelPage(ch, beforeMessageId = null, pageSize = PASS1_PAGE_SIZE)
                    .getOrElse { err ->
                        Timber.w(err, "Pass 1 head scan failed for chat=%d", ch.chatId)
                        _progress.value = _progress.value.copy(
                            phase = TelegramBackfillPhase.ERROR,
                            errorMessage = err.message ?: "Network error"
                        )
                        return@runCatching false
                    }
                val updated = st.copy(
                    headScanned = true,
                    backfillCursorMessageId = outcome.oldestScannedMessageId,
                    latestMessageId = outcome.newestScannedMessageId ?: st.latestMessageId,
                    scannedMessagesCount = st.scannedMessagesCount + outcome.scannedMessages,
                    backfillCompleted = outcome.reachedHistoryEnd,
                    updatedAt = System.currentTimeMillis()
                )
                existingByChat[ch.chatId] = updated
                syncDao.upsert(updated)
                pass1ScannedAny = true
                updateScanningProgress(ch, existingByChat, channels)
                yield()
            }

            if (pass1ScannedAny && !shouldPauseOrStop()) {
                hydratePendingMetadataStep()
            }

            for (ch in channels) {
                while (true) {
                    if (shouldPauseOrStop()) {
                        markPausedIfNotCaughtUp()
                        return@runCatching true
                    }
                    val st = existingByChat[ch.chatId] ?: break
                    if (st.backfillCompleted) break

                    val cursor = st.backfillCursorMessageId
                    updateScanningProgress(ch, existingByChat, channels)
                    val outcome = scanChannelPage(
                        channel = ch,
                        beforeMessageId = cursor,
                        pageSize = PASS2_PAGE_SIZE
                    ).getOrElse { err ->
                        Timber.w(err, "Pass 2 backfill failed for chat=%d cursor=%s", ch.chatId, cursor)
                        _progress.value = _progress.value.copy(
                            phase = TelegramBackfillPhase.ERROR,
                            errorMessage = err.message ?: "Network error"
                        )
                        return@runCatching false
                    }

                    val oldest = outcome.oldestScannedMessageId
                    val stuck = cursor != null && (oldest == null || oldest >= cursor || outcome.scannedMessages == 0)
                    val reachedEnd = outcome.reachedHistoryEnd || stuck || oldest == null
                    val nextCursor = when {
                        reachedEnd -> oldest ?: cursor
                        cursor == null -> oldest
                        else -> minOf(cursor, oldest)
                    }

                    val updated = st.copy(
                        headScanned = true,
                        backfillCursorMessageId = nextCursor,
                        latestMessageId = maxOfNotNull(st.latestMessageId, outcome.newestScannedMessageId),
                        scannedMessagesCount = st.scannedMessagesCount + outcome.scannedMessages,
                        backfillCompleted = reachedEnd,
                        updatedAt = System.currentTimeMillis()
                    )
                    existingByChat[ch.chatId] = updated
                    syncDao.upsert(updated)
                    updateScanningProgress(ch, existingByChat, channels)
                    yield()
                }
            }

            if (shouldPauseOrStop()) {
                markPausedIfNotCaughtUp()
                return@runCatching true
            }

            val videoChatIds = channels.filter { it.purpose.isVideoMediaCatalog }.map { it.chatId }
            if (videoChatIds.isNotEmpty()) {
                videoCatalogRepository.finalizeBackfillCleanup(videoChatIds)
            }
            val readingChatIds = channels.filter { it.purpose == TelegramChannelPurpose.READINGS }.map { it.chatId }
            if (readingChatIds.isNotEmpty()) {
                readingsRepository.finalizeBackfillCleanup(readingChatIds)
            }

            hydratePendingMetadataStep()

            val totalScanned = existingByChat.values.sumOf { it.scannedMessagesCount }
            _progress.value = _progress.value.copy(
                phase = TelegramBackfillPhase.CAUGHT_UP,
                completedChannels = channels.size,
                totalChannels = channels.size,
                scannedMessages = totalScanned,
                currentChannelTitle = null,
                currentChannelPurpose = null,
                errorMessage = null
            )
            true
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }
    }

    private suspend fun scanChannelPage(
        channel: TelegramAssignedChannel,
        beforeMessageId: Long?,
        pageSize: Int
    ): Result<TelegramPageScanOutcome> = when {
        channel.purpose.isMusicCatalog -> appleCatalogRepository.syncMusicChannelPage(
            chatId = channel.chatId,
            chatTitle = channel.title,
            beforeMessageId = beforeMessageId,
            pageSize = pageSize
        )
        channel.purpose == TelegramChannelPurpose.READINGS -> readingsRepository.syncReadingChannelPage(
            chatId = channel.chatId,
            beforeMessageId = beforeMessageId,
            pageSize = pageSize
        )
        else -> videoCatalogRepository.syncVideoChannelPage(
            chatId = channel.chatId,
            beforeMessageId = beforeMessageId,
            pageSize = pageSize
        )
    }

    private suspend fun hydratePendingMetadataStep() {
        _progress.value = _progress.value.copy(
            phase = TelegramBackfillPhase.ENRICHING,
            currentChannelTitle = null,
            currentChannelPurpose = null,
            hydratedCount = 0,
            pendingHydrationTotal = 0
        )
        videoCatalogRepository.hydrateMissingMetadata(concurrency = 5) { done, total ->
            _progress.value = _progress.value.copy(
                phase = TelegramBackfillPhase.ENRICHING,
                hydratedCount = done,
                pendingHydrationTotal = total
            )
        }
        if (shouldPauseOrStop()) return
        readingsRepository.hydrateMissingMetadata(concurrency = 4) { done, total ->
            _progress.value = _progress.value.copy(
                phase = TelegramBackfillPhase.ENRICHING,
                hydratedCount = done,
                pendingHydrationTotal = total
            )
        }
        if (shouldPauseOrStop()) return
        runCatching { appleCatalogRepository.fetchMissingMetadata() }
            .onFailure { Timber.w(it, "Music metadata enrichment step failed") }
    }

    private suspend fun shouldPauseOrStop(): Boolean =
        pauseRequested.get() || userPreferencesRepository.telegramBackfillPausedFlow.first()

    private fun markPausedIfNotCaughtUp() {
        val current = _progress.value
        if (current.phase != TelegramBackfillPhase.CAUGHT_UP && current.totalChannels > 0) {
            _progress.value = current.copy(phase = TelegramBackfillPhase.PAUSED)
        }
    }

    private fun updateScanningProgress(
        current: TelegramAssignedChannel,
        states: Map<Long, TelegramChannelSyncStateEntity>,
        channels: List<TelegramAssignedChannel>
    ) {
        val details = channels.map { ch ->
            val st = states[ch.chatId]
            TelegramChannelBackfillItem(
                chatId = ch.chatId,
                title = ch.title,
                purposeLabel = ch.purpose.displayLabel,
                scannedMessages = st?.scannedMessagesCount ?: 0,
                completed = st?.backfillCompleted == true
            )
        }
        _progress.value = _progress.value.copy(
            phase = TelegramBackfillPhase.SCANNING,
            completedChannels = details.count { it.completed },
            totalChannels = channels.size,
            scannedMessages = details.sumOf { it.scannedMessages },
            currentChannelTitle = current.title,
            currentChannelPurpose = current.purpose.displayLabel,
            errorMessage = null,
            channelDetails = details
        )
    }

    private fun orderedChannels(raw: List<TelegramAssignedChannel>): List<TelegramAssignedChannel> =
        raw.sortedBy { it.purpose.backfillPriority() }.distinctBy { it.chatId }

    private fun TelegramChannelPurpose.backfillPriority(): Int = when (this) {
        TelegramChannelPurpose.MOVIE_VIDEO -> 0
        TelegramChannelPurpose.SHOW_VIDEO -> 1
        TelegramChannelPurpose.ANIME_VIDEO -> 2
        TelegramChannelPurpose.VIDEO -> 3
        TelegramChannelPurpose.READINGS -> 4
        TelegramChannelPurpose.MUSIC -> 5
        TelegramChannelPurpose.MOVIE_AUDIO -> 6
        TelegramChannelPurpose.SHOW_AUDIO -> 7
        TelegramChannelPurpose.ANIME_AUDIO -> 8
        TelegramChannelPurpose.AUDIO -> 9
        TelegramChannelPurpose.MOVIE_SUBTITLE -> 10
        TelegramChannelPurpose.SHOW_SUBTITLE -> 11
        TelegramChannelPurpose.ANIME_SUBTITLE -> 12
        TelegramChannelPurpose.SUBTITLE -> 13
    }

    private fun maxOfNotNull(a: Long?, b: Long?): Long? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    companion object {
        private const val PASS1_PAGE_SIZE = 300
        private const val PASS2_PAGE_SIZE = 500
    }
}
