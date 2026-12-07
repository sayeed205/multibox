package com.hitarashi.multibox.data.telegram

import com.hitarashi.multibox.core.model.media.ReadingCaptionParser
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.core.model.media.canonicalReadingKey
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
import com.hitarashi.multibox.data.applemusic.TelegramBotBinding
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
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
import timber.log.Timber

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

internal data class RichChannelUploadSpec(
    val header: String,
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

/**
 * In-app UI notification emitted when new Telegram uploads are synced while the app is open.
 */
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

/**
 * Coordinates foreground-only Telegram catalog auto-sync and in-app upload announcements.
 *
 * - Runs no background listener or foreground service when the app is closed or backgrounded.
 * - Posts no Android system notifications on new uploads.
 * - Auto-syncs assigned channels whenever the app enters the foreground with TDLib ready.
 * - Listens live for incoming posts/edits/deletions while in the foreground, syncs Room so
 *   screens update immediately, and emits [uploadUiEvents] for in-app UI feedback.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class TelegramChannelNotificationCoordinator @Inject constructor(
    private val telegramAuthGateway: TelegramAuthGateway,
    private val telegramGateway: TelegramMediaCatalogGateway,
    private val tokenStore: AppleMusicTokenStore,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val videoCatalogRepository: VideoCatalogRepository,
    private val readingsRepository: ReadingsRepository?
) {
    internal constructor(
        telegramAuthGateway: TelegramAuthGateway,
        telegramGateway: TelegramMediaCatalogGateway,
        tokenStore: AppleMusicTokenStore,
        appleCatalogRepository: AppleCatalogRepository,
        videoCatalogRepository: VideoCatalogRepository
    ) : this(
        telegramAuthGateway = telegramAuthGateway,
        telegramGateway = telegramGateway,
        tokenStore = tokenStore,
        appleCatalogRepository = appleCatalogRepository,
        videoCatalogRepository = videoCatalogRepository,
        readingsRepository = null
    )
    private var started = false
    private val isAppInForegroundFlow = MutableStateFlow(false)
    private val activeSyncCount = AtomicInteger(0)
    private val nextEventId = AtomicLong(1L)

    private val _isForegroundSyncing = MutableStateFlow(false)
    val isForegroundSyncing: StateFlow<Boolean> = _isForegroundSyncing.asStateFlow()

    private val _uploadUiEvents = MutableSharedFlow<TelegramUploadUiEvent>(extraBufferCapacity = 32)
    val uploadUiEvents: SharedFlow<TelegramUploadUiEvent> = _uploadUiEvents.asSharedFlow()

    private val botSyncMutex = Mutex()
    private val videoSyncStateMutex = Mutex()
    private var inFlightVideoSync: CompletableDeferred<Unit>? = null
    private val readingsSyncStateMutex = Mutex()
    private var inFlightReadingsSync: CompletableDeferred<Unit>? = null
    private var pendingReadingsFollowUp = false
    private val musicSyncStateMutex = Mutex()
    private val inFlightMusicSyncs = mutableMapOf<Long, CompletableDeferred<Unit>>()
    private val debounceMutex = Mutex()
    private var debouncedVideoSyncJob: Job? = null
    private var debouncedReadingsSyncJob: Job? = null
    private val debouncedMusicSyncJobs = mutableMapOf<Long, Job>()
    private val pendingVideoPosts = mutableListOf<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>()
    private val pendingReadingsPosts = mutableListOf<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>()
    private val pendingMusicPosts = mutableMapOf<Long, MutableList<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>>()
    private var isVideoDebounceSyncing = false
    private var isReadingsDebounceSyncing = false
    private val syncingMusicChats = mutableSetOf<Long>()

    /**
     * Marks the app as foregrounded, enabling live Telegram upload listening and triggering an
     * auto-sync pass for any assigned channels.
     */
    fun onAppForeground() {
        isAppInForegroundFlow.value = true
    }

    /**
     * Marks the app as backgrounded, immediately stopping live Telegram listeners and cancelling
     * pending debounced foreground sync work.
     */
    fun onAppBackground() {
        isAppInForegroundFlow.value = false
        cancelPendingDebounceJobsSync()
    }

    /**
     * Starts observing foreground state, bot bindings, and TDLib readiness inside [scope].
     */
    fun start(scope: CoroutineScope) {
        if (started) return
        started = true

        scope.launch {
            combine(
                tokenStore.observeBotBinding(),
                isAppInForegroundFlow,
                telegramAuthGateway.authState
            ) { binding, inForeground, authState ->
                Triple(binding, inForeground, authState)
            }
                .distinctUntilChanged()
                .collectLatest { (binding, inForeground, authState) ->
                    if (!inForeground || binding == null || binding.channels.isEmpty() || authState !is TelegramAuthState.Ready) {
                        cancelPendingDebounceJobs()
                        return@collectLatest
                    }

                    coroutineScope {
                        val chatIds = (binding.channels.map { it.chatId } + listOfNotNull(binding.bot.chatId))
                            .distinct()
                        runCatching { telegramGateway.warmChats(chatIds) }

                        val reconciled = checkAndReconcilePendingBotSignals(binding.bot)
                        if (!reconciled) {
                            syncAssignedCatalogsOnOpen(binding)
                        }

                        observeForegroundEvents(binding).collect { event ->
                            handleForegroundEvent(this, event)
                        }
                    }
                }
        }
    }

    private fun observeForegroundEvents(binding: TelegramBotBinding): Flow<TelegramCoordinatorEvent> {
        val byChatId = binding.channels.associateBy { it.chatId }
        val botChatId = binding.bot.chatId

        val incomingMessages = telegramGateway.incomingNewMessages.mapNotNull { msg ->
            val channel = byChatId[msg.chatId] ?: return@mapNotNull null
            TelegramCoordinatorEvent.ChannelPost(channel, msg)
        }

        val channelMutations = telegramGateway.channelMutations.mapNotNull { mutation ->
            if (!byChatId.containsKey(mutation.chatId)) return@mapNotNull null
            TelegramCoordinatorEvent.ChannelMutationEvent(mutation)
        }

        val botSignals = if (botChatId != null) {
            telegramGateway.incomingNewMessages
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
            telegramGateway.fetchRecentIncomingTexts(botChatId, limit = 10)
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
            is TelegramCoordinatorEvent.BotSyncSignal -> {
                reconcileBotChannels(event.bot, longArrayOf(event.messageId))
            }

            is TelegramCoordinatorEvent.ChannelPost -> {
                if (!isAppInForegroundFlow.value) return
                enqueueLivePostAndScheduleSync(scope, event.channel, event.message)
            }

            is TelegramCoordinatorEvent.ChannelMutationEvent -> {
                val chatId = event.mutation.chatId
                val channels = runCatching { tokenStore.observeBotBinding().first()?.channels.orEmpty() }
                    .getOrDefault(emptyList())
                val purpose = channels.firstOrNull { it.chatId == chatId }?.purpose
                runCatching {
                    when {
                        purpose?.isMusicCatalog == true ->
                            appleCatalogRepository.applyChannelMutation(event.mutation)
                        purpose == TelegramChannelPurpose.READINGS ->
                            readingsRepository?.applyChannelMutation(event.mutation)
                        purpose != null ->
                            videoCatalogRepository.applyChannelMutation(event.mutation)
                    }
                }.onFailure { err ->
                    Timber.d(err, "Failed applying foreground channel mutation for chatId=$chatId")
                }
            }
        }
    }

    private suspend fun enqueueLivePostAndScheduleSync(
        scope: CoroutineScope,
        channel: TelegramAssignedChannel,
        message: TelegramIncomingChannelMessage
    ) {
        debounceMutex.withLock {
            when {
                channel.purpose.isMusicCatalog -> {
                    val chatId = channel.chatId
                    pendingMusicPosts.getOrPut(chatId) { mutableListOf() }.add(channel to message)
                    if (chatId in syncingMusicChats) return@withLock
                    debouncedMusicSyncJobs[chatId]?.cancel()
                    debouncedMusicSyncJobs[chatId] = launchDebouncedSyncLoop(
                        scope = scope,
                        drainPending = { pendingMusicPosts.remove(chatId).orEmpty() },
                        hasPending = { !pendingMusicPosts[chatId].isNullOrEmpty() },
                        setSyncing = { syncing ->
                            if (syncing) syncingMusicChats += chatId else syncingMusicChats.remove(chatId)
                        },
                        clearJob = {
                            pendingMusicPosts.remove(chatId)
                            debouncedMusicSyncJobs.remove(chatId)
                        },
                        runSync = { drained -> ingestOrSyncMusic(chatId, channel.title, drained) }
                    )
                }

                channel.purpose == TelegramChannelPurpose.READINGS -> {
                    pendingReadingsPosts.add(channel to message)
                    if (isReadingsDebounceSyncing) return@withLock
                    debouncedReadingsSyncJob?.cancel()
                    debouncedReadingsSyncJob = launchDebouncedSyncLoop(
                        scope = scope,
                        drainPending = {
                            val copy = pendingReadingsPosts.toList()
                            pendingReadingsPosts.clear()
                            copy
                        },
                        hasPending = { pendingReadingsPosts.isNotEmpty() },
                        setSyncing = { isReadingsDebounceSyncing = it },
                        clearJob = { debouncedReadingsSyncJob = null },
                        runSync = { drained -> ingestOrSyncReadings(drained) }
                    )
                }

                else -> {
                    pendingVideoPosts.add(channel to message)
                    if (isVideoDebounceSyncing) return@withLock
                    debouncedVideoSyncJob?.cancel()
                    debouncedVideoSyncJob = launchDebouncedSyncLoop(
                        scope = scope,
                        drainPending = {
                            val copy = pendingVideoPosts.toList()
                            pendingVideoPosts.clear()
                            copy
                        },
                        hasPending = { pendingVideoPosts.isNotEmpty() },
                        setSyncing = { isVideoDebounceSyncing = it },
                        clearJob = { debouncedVideoSyncJob = null },
                        runSync = { drained -> ingestOrSyncVideo(drained) }
                    )
                }
            }
        }
    }

    private fun launchDebouncedSyncLoop(
        scope: CoroutineScope,
        drainPending: () -> List<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>,
        hasPending: () -> Boolean,
        setSyncing: (Boolean) -> Unit,
        clearJob: () -> Unit,
        runSync: suspend (List<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>) -> Unit
    ): Job = scope.launch {
        try {
            while (true) {
                delay(FOREGROUND_LIVE_DEBOUNCE_MS)
                val drained = debounceMutex.withLock {
                    val items = drainPending()
                    if (items.isEmpty()) {
                        setSyncing(false)
                        clearJob()
                        return@launch
                    }
                    setSyncing(true)
                    items
                }
                try {
                    runSync(drained)
                    emitCoalescedLiveEvents(drained)
                } finally {
                    val done = debounceMutex.withLock {
                        setSyncing(false)
                        if (!hasPending()) {
                            clearJob()
                            true
                        } else {
                            false
                        }
                    }
                    if (done) return@launch
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            debounceMutex.withLock { setSyncing(false) }
            throw cancelled
        }
    }

    private suspend fun emitCoalescedLiveEvents(
        posts: List<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>
    ) {
        if (posts.isEmpty() || !isAppInForegroundFlow.value) return

        val resolvedSpecs = LinkedHashMap<String, RichChannelUploadSpec>()
        for ((channel, msg) in posts) {
            val spec = buildRichUploadSpec(channel, msg) ?: continue
            val dedupeKey = spec.seriesKey
                ?: spec.titleKey
                ?: spec.songId
                ?: "${channel.chatId}:${msg.messageId}"
            resolvedSpecs.putIfAbsent(dedupeKey, spec)
        }

        if (resolvedSpecs.isEmpty()) return
        val specs = resolvedSpecs.values.toList()
        if (specs.size == 1) {
            val only = specs.first()
            emitUploadEvent(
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
            return
        }

        val preview = specs.take(2).joinToString(", ") { it.title }
        val suffix = if (specs.size > 2) " +${specs.size - 2} more" else ""
        emitUploadEvent(
            title = "${specs.size} new uploads",
            body = "$preview$suffix"
        )
    }

    private suspend fun syncAssignedCatalogsOnOpen(binding: TelegramBotBinding) {
        if (!isAppInForegroundFlow.value) return

        val beforeVideoKeys = snapshotVideoEpisodeKeys()
        val beforeMusicTrackIds = snapshotMusicTrackIds()
        val beforeReadingChapterKeys = snapshotReadingChapterKeys()

        val hasVideoChannels = binding.channels.any { it.purpose.isVideoMediaCatalog }
        if (hasVideoChannels) {
            syncVideoCatalog()
        }
        val hasReadingsChannels = binding.channels.any { it.purpose == TelegramChannelPurpose.READINGS }
        if (hasReadingsChannels) {
            syncReadingsCatalog()
        }
        binding.channels
            .filter { it.purpose.isMusicCatalog }
            .distinctBy { it.chatId }
            .forEach { channel ->
                if (!isAppInForegroundFlow.value) return
                syncMusicChat(channel.chatId, channel.title)
            }

        if (!isAppInForegroundFlow.value) return

        val afterVideoTitles = runCatching {
            videoCatalogRepository.observeCatalogTitles().first()
        }.getOrNull()
        val afterMusicTracks = runCatching {
            appleCatalogRepository.observeCatalogTracks().first()
        }.getOrNull()
        val afterReadings = readingsRepository?.let { repo ->
            runCatching { repo.observeCatalogSeries().first() }.getOrNull()
        }

        if (beforeVideoKeys != null && afterVideoTitles != null) {
            emitVideoOpenSyncSummary(beforeVideoKeys, afterVideoTitles)
        }
        if (beforeReadingChapterKeys != null && afterReadings != null) {
            emitReadingsOpenSyncSummary(beforeReadingChapterKeys, afterReadings)
        }
        if (beforeMusicTrackIds != null && afterMusicTracks != null) {
            val newTracks = afterMusicTracks.filter {
                it.appleTrackId !in beforeMusicTrackIds && it.variants.isNotEmpty()
            }
            if (newTracks.size == 1) {
                val track = newTracks.first()
                val title = track.metadata?.title
                    ?: track.preferredVariant?.fileName
                    ?: "New track"
                val artist = track.metadata?.artistName?.takeIf { it.isNotBlank() }
                emitUploadEvent(
                    title = title,
                    body = artist?.let { "New music · $it" } ?: "New music synced",
                    songId = track.appleTrackId,
                    albumId = null
                )
            } else if (newTracks.size > 1) {
                emitUploadEvent(
                    title = "${newTracks.size} new tracks",
                    body = "New music synced"
                )
            }
        }
    }

    private suspend fun snapshotVideoEpisodeKeys(): Set<String>? {
        val titles = runCatching { videoCatalogRepository.observeCatalogTitles().first() }.getOrNull()
            ?: return null
        return titles.flatMapTo(HashSet()) { media ->
            media.episodes
                .filter { ep ->
                    ep.videoStreams.isNotEmpty() || ep.audioStreams.isNotEmpty() || ep.subtitleStreams.isNotEmpty()
                }
                .map { it.episode.episodeKey }
        }
    }

    private suspend fun snapshotMusicTrackIds(): Set<String>? {
        val tracks = runCatching { appleCatalogRepository.observeCatalogTracks().first() }.getOrNull()
            ?: return null
        return tracks
            .filter { it.variants.isNotEmpty() }
            .mapTo(HashSet()) { it.appleTrackId }
    }

    private fun emitVideoOpenSyncSummary(
        beforeEpisodeKeys: Set<String>,
        afterTitles: List<MediaTitleWithStreams>
    ) {
        val newlyAdded = afterTitles.flatMap { media ->
            media.episodes
                .filter { ep ->
                    ep.episode.episodeKey !in beforeEpisodeKeys &&
                        (ep.videoStreams.isNotEmpty() || ep.audioStreams.isNotEmpty() || ep.subtitleStreams.isNotEmpty())
                }
                .map { ep -> media.title to ep.episode }
        }
        if (newlyAdded.isEmpty()) return

        val distinctTitles = newlyAdded.map { it.first.titleKey }.distinct()
        if (newlyAdded.size == 1) {
            val (titleEntity, episodeEntity) = newlyAdded.first()
            val isMovie = titleEntity.mediaType == VideoMediaType.MOVIE.wireValue
            val detail = if (isMovie) {
                "New movie ready"
            } else {
                "S${episodeEntity.seasonNumber} E${episodeEntity.episodeNumber}" +
                    (episodeEntity.episodeTitle?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty())
            }
            emitUploadEvent(
                title = titleEntity.title,
                body = detail,
                titleKey = titleEntity.titleKey,
                episodeKey = episodeEntity.episodeKey,
                isMovie = isMovie
            )
            return
        }

        if (distinctTitles.size == 1) {
            val titleEntity = newlyAdded.first().first
            val isMovie = titleEntity.mediaType == VideoMediaType.MOVIE.wireValue
            emitUploadEvent(
                title = titleEntity.title,
                body = "${newlyAdded.size} new ${if (isMovie) "items" else "episodes"} ready",
                titleKey = titleEntity.titleKey,
                isMovie = isMovie
            )
            return
        }

        emitUploadEvent(
            title = "${distinctTitles.size} new titles",
            body = "${newlyAdded.size} new uploads synced"
        )
    }

    private suspend fun snapshotReadingChapterKeys(): Set<String>? {
        val repo = readingsRepository ?: return null
        val series = runCatching { repo.observeCatalogSeries().first() }.getOrNull()
            ?: return null
        return series.flatMapTo(HashSet()) { item ->
            item.chapters.map { it.entity.chapterKey }
        }
    }

    private fun emitReadingsOpenSyncSummary(
        beforeChapterKeys: Set<String>,
        afterSeries: List<com.hitarashi.multibox.data.readings.ReadingSeriesUiModel>
    ) {
        val newlyAdded = afterSeries.flatMap { series ->
            series.chapters
                .filter { ch -> ch.entity.chapterKey !in beforeChapterKeys }
                .map { ch -> series to ch }
        }
        if (newlyAdded.isEmpty()) return

        val distinctSeries = newlyAdded.map { it.first.entity.seriesKey }.distinct()
        if (newlyAdded.size == 1) {
            val (series, ch) = newlyAdded.first()
            emitUploadEvent(
                title = series.entity.title,
                body = "${ch.compactRowTitle} ready",
                seriesKey = series.entity.seriesKey,
                chapterKey = ch.entity.chapterKey
            )
            return
        }

        if (distinctSeries.size == 1) {
            val series = newlyAdded.first().first
            emitUploadEvent(
                title = series.entity.title,
                body = "${newlyAdded.size} new chapters ready",
                seriesKey = series.entity.seriesKey
            )
            return
        }

        emitUploadEvent(
            title = "${distinctSeries.size} new titles",
            body = "${newlyAdded.size} new chapters ready"
        )
    }

    private suspend fun ingestOrSyncReadings(
        drained: List<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>
    ) {
        val repo = readingsRepository ?: return
        val direct = drained.mapNotNull { it.second.mediaMessage }
        if (direct.isNotEmpty()) {
            incrementSyncing()
            try {
                repo.ingestIncomingReadingMessages(direct)
            } catch (err: Exception) {
                Timber.w(err, "Direct incoming reading ingest failed")
            } finally {
                decrementSyncing()
            }
        }
        if (direct.size < drained.size) {
            syncReadingsCatalog()
        }
    }

    private suspend fun ingestOrSyncVideo(
        drained: List<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>
    ) {
        val direct = drained.mapNotNull { it.second.mediaMessage }
        if (direct.isNotEmpty()) {
            incrementSyncing()
            try {
                videoCatalogRepository.ingestIncomingMediaMessages(direct)
            } catch (err: Exception) {
                Timber.d(err, "Direct incoming video ingest failed")
            } finally {
                decrementSyncing()
            }
        }
        if (direct.size < drained.size) {
            syncVideoCatalog()
        }
    }

    private suspend fun ingestOrSyncMusic(
        chatId: Long,
        channelTitle: String,
        drained: List<Pair<TelegramAssignedChannel, TelegramIncomingChannelMessage>>
    ) {
        val direct = drained.mapNotNull { it.second.audioMessage }
        if (direct.isNotEmpty()) {
            incrementSyncing()
            try {
                appleCatalogRepository.ingestIncomingAudioMessages(chatId, channelTitle, direct)
            } catch (err: Exception) {
                Timber.d(err, "Direct incoming audio ingest failed for chatId=$chatId")
            } finally {
                decrementSyncing()
            }
        }
        if (direct.size < drained.size) {
            syncMusicChat(chatId, channelTitle)
        }
    }

    private suspend fun syncReadingsCatalog() {
        val repo = readingsRepository ?: return
        val existing = readingsSyncStateMutex.withLock {
            val current = inFlightReadingsSync
            if (current != null) {
                pendingReadingsFollowUp = true
                current
            } else {
                null
            }
        }
        if (existing != null) {
            existing.await()
            return
        }

        val deferred = CompletableDeferred<Unit>()
        val owner = readingsSyncStateMutex.withLock {
            val current = inFlightReadingsSync
            if (current != null) {
                pendingReadingsFollowUp = true
                current to false
            } else {
                pendingReadingsFollowUp = false
                inFlightReadingsSync = deferred
                deferred to true
            }
        }
        if (!owner.second) {
            owner.first.await()
            return
        }

        incrementSyncing()
        try {
            var keepRunning: Boolean
            do {
                try {
                    repo.syncIncrementalReadingChannels()
                } catch (err: Exception) {
                    Timber.w(err, "Readings catalog sync failed")
                }
                keepRunning = readingsSyncStateMutex.withLock {
                    if (pendingReadingsFollowUp && isAppInForegroundFlow.value) {
                        pendingReadingsFollowUp = false
                        true
                    } else {
                        pendingReadingsFollowUp = false
                        false
                    }
                }
            } while (keepRunning)
        } finally {
            decrementSyncing()
            readingsSyncStateMutex.withLock {
                if (inFlightReadingsSync === deferred) {
                    inFlightReadingsSync = null
                }
            }
            deferred.complete(Unit)
        }
    }

    private suspend fun syncVideoCatalog() {
        val existing = videoSyncStateMutex.withLock { inFlightVideoSync }
        if (existing != null) {
            existing.await()
            return
        }

        val deferred = CompletableDeferred<Unit>()
        val owner = videoSyncStateMutex.withLock {
            val current = inFlightVideoSync
            if (current != null) {
                current to false
            } else {
                inFlightVideoSync = deferred
                deferred to true
            }
        }
        if (!owner.second) {
            owner.first.await()
            return
        }

        incrementSyncing()
        try {
            videoCatalogRepository.syncIncrementalVideoChannels()
        } catch (err: Exception) {
            Timber.d(err, "Foreground video catalog sync failed")
        } finally {
            decrementSyncing()
            videoSyncStateMutex.withLock {
                if (inFlightVideoSync === deferred) {
                    inFlightVideoSync = null
                }
            }
            deferred.complete(Unit)
        }
    }

    private suspend fun syncMusicChat(chatId: Long, channelTitle: String) {
        val existing = musicSyncStateMutex.withLock { inFlightMusicSyncs[chatId] }
        if (existing != null) {
            existing.await()
            return
        }

        val deferred = CompletableDeferred<Unit>()
        val owner = musicSyncStateMutex.withLock {
            val current = inFlightMusicSyncs[chatId]
            if (current != null) {
                current to false
            } else {
                inFlightMusicSyncs[chatId] = deferred
                deferred to true
            }
        }
        if (!owner.second) {
            owner.first.await()
            return
        }

        incrementSyncing()
        try {
            appleCatalogRepository.syncIncrementalTelegramChat(chatId, channelTitle)
        } catch (err: Exception) {
            Timber.d(err, "Foreground music catalog sync failed for chatId=$chatId")
        } finally {
            decrementSyncing()
            musicSyncStateMutex.withLock {
                if (inFlightMusicSyncs[chatId] === deferred) {
                    inFlightMusicSyncs.remove(chatId)
                }
            }
            deferred.complete(Unit)
        }
    }

    internal suspend fun buildRichUploadSpec(
        channel: TelegramAssignedChannel,
        msg: TelegramIncomingChannelMessage
    ): RichChannelUploadSpec? {
        if (channel.purpose.isMusicCatalog) {
            val summary = runCatching {
                appleCatalogRepository.resolveNotificationSummary(
                    chatId = channel.chatId,
                    messageId = msg.messageId,
                    rawCaption = msg.rawCaption,
                    fallbackPreview = msg.previewText
                )
            }.getOrNull() ?: return null
            if (summary.songId == null && msg.fileName.isNullOrBlank() && msg.rawCaption.isNullOrBlank()) {
                return null
            }
            return RichChannelUploadSpec(
                header = "${channel.purpose.notificationPrefix} ${channel.title}",
                title = summary.title,
                body = summary.body,
                songId = summary.songId,
                albumId = summary.albumId
            )
        }

        if (channel.purpose == TelegramChannelPurpose.READINGS) {
            val parsed = ReadingCaptionParser.parse(msg.rawCaption)
            if (parsed != null) {
                val seriesKey = parsed.ids.canonicalReadingKey(parsed.type)
                val chapterKey = parsed.chapterKey(seriesKey)
                val seriesModel = readingsRepository?.let { repo ->
                    runCatching { repo.observeSeries(seriesKey).first() }.getOrNull()
                }
                val title = seriesModel?.entity?.title
                    ?: parsed.title
                    ?: msg.fileName?.substringBeforeLast('.')
                    ?: "New Chapter"
                val codeLabel = buildString {
                    parsed.volume?.let { v ->
                        val vi = v.toInt()
                        append("V${if (v == vi.toFloat()) vi else v}")
                    }
                    parsed.chapter?.let { c ->
                        val ci = c.toInt()
                        append("C${if (c == ci.toFloat()) ci else c}")
                    }
                }.ifBlank { parsed.extraName ?: "New chapter" }
                val syncedChapter = seriesModel?.chapters?.firstOrNull {
                    it.entity.telegramChatId == channel.chatId && it.entity.telegramMessageId == msg.messageId
                } ?: seriesModel?.chapters?.firstOrNull { it.entity.chapterKey == chapterKey }
                val chapterLabel = syncedChapter?.compactRowTitle
                    ?: parsed.title?.takeIf { it.isNotBlank() }?.let { "$codeLabel · $it" }
                    ?: codeLabel
                return RichChannelUploadSpec(
                    header = "${channel.purpose.notificationPrefix} ${channel.title}",
                    title = title,
                    body = "$chapterLabel ready",
                    seriesKey = seriesKey,
                    chapterKey = chapterKey
                )
            }
        }

        val summary = runCatching {
            videoCatalogRepository.resolveNotificationSummary(
                chatId = channel.chatId,
                messageId = msg.messageId,
                rawCaption = msg.rawCaption,
                fileName = msg.fileName
            )
        }.getOrNull()
        if (summary != null) {
            return RichChannelUploadSpec(
                header = "${channel.purpose.notificationPrefix} ${channel.title}",
                title = summary.title,
                body = summary.body,
                titleKey = summary.titleKey,
                episodeKey = summary.episodeKey,
                isMovie = summary.isMovie
            )
        }

        val preview = msg.fileName?.trim()?.takeIf { it.isNotEmpty() }
            ?: msg.previewText.trim().takeIf { it.isNotEmpty() }
            ?: return null
        return RichChannelUploadSpec(
            header = "${channel.purpose.notificationPrefix} ${channel.title}",
            title = preview,
            body = "Ready in ${channel.title}"
        )
    }

    private suspend fun reconcileBotChannels(bot: TelegramBotSummary, signalMessageIds: LongArray) {
        botSyncMutex.withLock {
            val outcome = appleCatalogRepository.connectAndConfigureBot(bot).getOrNull()
            if (outcome is BotHandshakeOutcome.Connected && outcome.channels.isNotEmpty()) {
                val chatIds = (outcome.channels.map { it.chatId } + listOfNotNull(outcome.bot.chatId))
                    .distinct()
                runCatching { telegramGateway.warmChats(chatIds) }
                syncAssignedCatalogsOnOpen(
                    TelegramBotBinding(
                        bot = outcome.bot,
                        channels = outcome.channels
                    )
                )
            }
            if (signalMessageIds.isNotEmpty()) {
                bot.chatId?.let { botChatId ->
                    runCatching { telegramGateway.deleteChatMessages(botChatId, signalMessageIds) }
                }
            }
        }
    }

    private fun incrementSyncing() {
        val count = activeSyncCount.incrementAndGet()
        if (count > 0) {
            _isForegroundSyncing.value = true
        }
    }

    private fun decrementSyncing() {
        val count = activeSyncCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        if (count == 0) {
            _isForegroundSyncing.value = false
        }
    }

    private fun emitUploadEvent(
        title: String,
        body: String,
        titleKey: String? = null,
        episodeKey: String? = null,
        isMovie: Boolean = false,
        songId: String? = null,
        albumId: Long? = null,
        seriesKey: String? = null,
        chapterKey: String? = null
    ) {
        _uploadUiEvents.tryEmit(
            TelegramUploadUiEvent(
                id = nextEventId.getAndIncrement(),
                title = title,
                body = body,
                titleKey = titleKey,
                episodeKey = episodeKey,
                isMovie = isMovie,
                songId = songId,
                albumId = albumId,
                seriesKey = seriesKey,
                chapterKey = chapterKey
            )
        )
    }

    private suspend fun cancelPendingDebounceJobs() {
        debounceMutex.withLock {
            cancelPendingDebounceJobsLocked()
        }
    }

    private fun cancelPendingDebounceJobsSync() {
        if (debounceMutex.tryLock()) {
            try {
                cancelPendingDebounceJobsLocked()
            } finally {
                debounceMutex.unlock()
            }
        }
    }

    private fun cancelPendingDebounceJobsLocked() {
        debouncedVideoSyncJob?.cancel()
        debouncedVideoSyncJob = null
        isVideoDebounceSyncing = false
        debouncedReadingsSyncJob?.cancel()
        debouncedReadingsSyncJob = null
        isReadingsDebounceSyncing = false
        debouncedMusicSyncJobs.values.forEach { it.cancel() }
        debouncedMusicSyncJobs.clear()
        syncingMusicChats.clear()
        pendingVideoPosts.clear()
        pendingReadingsPosts.clear()
        pendingMusicPosts.clear()
    }

    companion object {
        const val SYNC_NEEDED_SIGNAL = "MULTIBOX_SYNC_NEEDED"
        private const val FOREGROUND_LIVE_DEBOUNCE_MS = 500L
    }
}
