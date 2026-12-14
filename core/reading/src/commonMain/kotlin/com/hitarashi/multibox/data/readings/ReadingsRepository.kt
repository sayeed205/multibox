package com.hitarashi.multibox.data.readings

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.clients.ReadingScrobbleEvent
import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.model.media.CatalogPreviewStore
import com.hitarashi.multibox.core.model.media.ExpectedCatalogSequence
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ParsedReadingCaption
import com.hitarashi.multibox.core.model.media.PersonNameNormalizer
import com.hitarashi.multibox.core.model.media.ReadingCaptionParser
import com.hitarashi.multibox.core.model.media.ReadingColorMode
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.media.canonicalReadingKey
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.data.database.MediaCatalogMappers
import com.hitarashi.multibox.data.database.ReadingChapterEntity
import com.hitarashi.multibox.data.database.ReadingDao
import com.hitarashi.multibox.data.database.ReadingProgressEntity
import com.hitarashi.multibox.data.database.ReadingSeriesEntity
import com.hitarashi.multibox.data.database.ReadingSeriesWithChapters
import com.hitarashi.multibox.data.database.toExternalIds
import com.hitarashi.multibox.data.telegram.TelegramBotBindingStore
import com.hitarashi.multibox.data.telegram.TelegramPageScanOutcome
import com.hitarashi.multibox.data.video.MediaScrobbleCoordinator
import com.hitarashi.multibox.utils.MetadataOnDemandCoordinator
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.time.Clock

data class ReadingSyncReport(
    val syncedSeries: Int,
    val syncedChapters: Int,
    val removedChapters: Int
)

data class ReadingSeriesUiModel(
    val entity: ReadingSeriesEntity,
    val type: ReadingMediaType,
    val ids: MediaExternalIds,
    val authors: List<String>,
    val artists: List<String>,
    val publishers: List<String>,
    val genres: List<String>,
    val tags: List<String>,
    val providerRatings: List<MediaProviderRating>,
    val artworkOptions: List<MediaArtworkOption>,
    val effectiveDirection: ReadingDirection,
    val chapters: List<ReadingChapterItem>,
    val downloadedCount: Int,
    val readChaptersCount: Int,
    val totalChaptersCount: Int,
    val latestProgress: ReadingProgressEntity?,
    val chapterTitles: Map<String, String> = emptyMap(),
    val isAvailableInLibrary: Boolean = true
) {
    val continueChapter: ReadingChapterItem?
        get() {
            val active = latestProgress?.let { lp ->
                chapters.firstOrNull { it.entity.chapterKey == lp.chapterKey && !lp.isRead }
            }
            if (active != null) return active
            val firstUnread = chapters.firstOrNull { ch -> !(ch.progress?.isRead ?: false) }
            return firstUnread ?: chapters.firstOrNull()
        }
}

sealed interface ReadingChapterListEntry {
    val stableKey: String
    val sortOrder: Float

    data class Available(val item: ReadingChapterItem) : ReadingChapterListEntry {
        override val stableKey: String get() = item.entity.chapterKey
        override val sortOrder: Float get() = item.sortChapter
    }

    data class Missing(
        val chapterNumber: Int,
        val title: String?
    ) : ReadingChapterListEntry {
        override val stableKey: String get() = "missing_$chapterNumber"
        override val sortOrder: Float get() = chapterNumber.toFloat()
        val compactCodeLabel: String get() = "C$chapterNumber"
        val compactRowTitle: String
            get() = title?.trim()?.takeIf { it.isNotBlank() }?.let { "$compactCodeLabel · $it" } ?: compactCodeLabel
    }
}

data class ReadingChapterDisplayResult(
    val allItems: List<ReadingChapterListEntry>,
    val missingNumbers: List<Int>,
    val missingCount: Int
)

fun buildReadingChapterDisplayList(series: ReadingSeriesUiModel): ReadingChapterDisplayResult {
    val coveredIntegers = HashSet<Int>()
    var maxUploadedInt = 0

    for (ch in series.chapters) {
        val e = ch.entity
        if (e.extraName != null) continue
        val start = e.chapterRangeStart
        val end = e.chapterRangeEnd
        if (start != null && end != null) {
            val lo = ceil(start.toDouble()).toInt().coerceAtLeast(1)
            val hi = floor(end.toDouble()).toInt()
            if (hi >= lo) {
                for (n in lo..hi) coveredIntegers += n
                if (hi > maxUploadedInt) maxUploadedInt = hi
            }
        } else {
            val chNum = e.chapterNumber
            if (chNum != null && chNum >= 1f && chNum == floor(chNum)) {
                val n = chNum.toInt()
                coveredIntegers += n
                if (n > maxUploadedInt) maxUploadedInt = n
            }
        }
    }

    val maxApiTitleInt = series.chapterTitles.keys.mapNotNull { raw ->
        raw.trim().toIntOrNull()?.takeIf { it >= 1 }
    }.maxOrNull() ?: 0
    val apiCount = series.entity.chaptersCount?.takeIf { it >= 1 } ?: 0
    val apiTargetMax = maxOf(apiCount, maxApiTitleInt)

    val missingNumbers = ExpectedCatalogSequence.computeMissingNumbers(
        coveredIntegers = coveredIntegers,
        maxUploadedInt = maxUploadedInt,
        uploadedTotalCount = series.totalChaptersCount,
        hasAnyUploaded = series.chapters.isNotEmpty(),
        apiTargetMax = apiTargetMax
    )

    val missingEntries = missingNumbers.map { num ->
        ReadingChapterListEntry.Missing(
            chapterNumber = num,
            title = series.chapterTitles[num.toString()]
        )
    }

    val unreadUploaded = series.chapters
        .filter { it.progress?.isRead != true }
        .map { ReadingChapterListEntry.Available(it) }
    val readUploaded = series.chapters
        .filter { it.progress?.isRead == true }
        .map { ReadingChapterListEntry.Available(it) }

    val activeOrdered = (unreadUploaded + missingEntries).sortedWith(
        compareBy<ReadingChapterListEntry> { it.sortOrder }.thenBy { it is ReadingChapterListEntry.Missing }
    )

    return ReadingChapterDisplayResult(
        allItems = activeOrdered + readUploaded,
        missingNumbers = missingNumbers,
        missingCount = missingNumbers.size
    )
}

data class ReadingChapterItem(
    val entity: ReadingChapterEntity,
    val progress: ReadingProgressEntity?,
    val sortChapter: Float,
    val isDownloaded: Boolean = !entity.localPath.isNullOrBlank() && FileSystem.SYSTEM.exists(entity.localPath!!.toPath())
) {
    val compactCodeLabel: String = run {
        val start = entity.chapterRangeStart
        val end = entity.chapterRangeEnd
        val vol = entity.volumeNumber
        val ch = entity.chapterNumber
        when {
            entity.extraName != null -> entity.extraName!!
            start != null && end != null -> buildString {
                vol?.let { append("V${formatFloat(it)}") }
                append("C${formatFloat(start)}-${formatFloat(end)}")
            }
            ch != null -> buildString {
                vol?.let { append("V${formatFloat(it)}") }
                append("C${formatFloat(ch)}")
            }
            vol != null -> "V${formatFloat(vol)}"
            else -> entity.fileName.substringBeforeLast('.')
        }
    }

    val compactRowTitle: String = run {
        val chTitle = entity.title?.trim()?.takeIf { it.isNotBlank() && !it.equals(compactCodeLabel, ignoreCase = true) }
        if (chTitle != null) "$compactCodeLabel · $chTitle" else compactCodeLabel
    }

    val displayNumberLabel: String
        get() = compactCodeLabel

    private fun formatFloat(v: Float): String {
        val i = v.toInt()
        return if (v == i.toFloat()) i.toString() else v.toString()
    }
}

class ReadingsRepository(
    private val readingDao: ReadingDao,
    private val botBindingStore: TelegramBotBindingStore,
    private val telegramChannelFeedGateway: TelegramChannelFeedGateway,
    private val telegramFileStreamGateway: TelegramFileStreamGateway,
    private val readingMetadataClient: ReadingMetadataClient,
    private val scrobbleCoordinator: MediaScrobbleCoordinator,
    private val pagesCacheRootDir: String = CbzArchiveHelper.defaultPagesCacheRootDir()
) {
    private val log = Logger.withTag("ReadingsRepository")
    private val syncMutex = Mutex()
    private val metadataCoordinator = MetadataOnDemandCoordinator()
    private val previewStore = CatalogPreviewStore<ReadingSearchHit, ReadingSeriesUiModel>(
        keyOfHit = { hit -> hit.ids.canonicalReadingKey(hit.type) },
        buildModel = { seriesKey, hit, existing ->
            val (fallbackType, fallbackIds) = parseSeriesKeyFallback(seriesKey)
            val type = hit?.type ?: existing?.type ?: fallbackType
            val ids = hit?.ids ?: existing?.ids ?: fallbackIds
            val titleHint = hit?.title ?: existing?.entity?.title ?: "Loading…"
            buildPreviewUiModel(
                seriesKey = seriesKey,
                type = type,
                ids = ids,
                fallbackTitle = titleHint,
                initialOverview = hit?.overview ?: existing?.entity?.overview,
                initialYear = hit?.releaseYear ?: existing?.entity?.releaseYear,
                initialCoverUrl = hit?.coverUrl ?: existing?.entity?.coverUrl,
                initialChaptersCount = hit?.chaptersCount ?: existing?.entity?.chaptersCount,
                initialRating = hit?.rating ?: existing?.entity?.rating,
                initialAuthors = hit?.authors ?: existing?.authors.orEmpty(),
                resolved = null
            )
        }
    )

    fun cacheOnlinePreviewHit(hit: ReadingSearchHit): String =
        previewStore.stageHit(hit)

    fun observeCatalogSeries(): Flow<List<ReadingSeriesUiModel>> =
        readingDao.observeAllSeriesWithDetails().map { list ->
            list.map { it.toUiModel() }
        }.flowOn(platformIoDispatcher)

    fun observeSeries(seriesKey: String): Flow<ReadingSeriesUiModel?> =
        readingDao.observeSeriesWithDetails(seriesKey).map { it?.toUiModel() }.flowOn(platformIoDispatcher)

    fun observeSeriesOrPreview(seriesKey: String): Flow<ReadingSeriesUiModel?> =
        previewStore.observeOrPreview(
            key = seriesKey,
            localFlow = readingDao.observeSeriesWithDetails(seriesKey).map { it?.toUiModel() },
            hasLocalEntity = { readingDao.getSeries(seriesKey) != null },
            ensureLoaded = { refreshOnlinePreview(seriesKey, force = false) }
        ).flowOn(platformIoDispatcher)

    suspend fun refreshOnlinePreview(seriesKey: String, force: Boolean = true): Result<Unit> =
        withContext(platformIoDispatcher) {
            if (readingDao.getSeries(seriesKey) != null) return@withContext Result.success(Unit)
            val (fallbackType, fallbackIds) = parseSeriesKeyFallback(seriesKey)
            previewStore.refresh(
                key = seriesKey,
                force = force,
                isResolved = { it.chapterTitles.isNotEmpty() },
                canResolveWithoutHit = { fallbackIds != MediaExternalIds() },
                fetchAndResolve = { cachedHit, existingPreview ->
                    val type = cachedHit?.type ?: existingPreview?.type ?: fallbackType
                    val ids = cachedHit?.ids ?: existingPreview?.ids ?: fallbackIds
                    val titleHint = cachedHit?.title ?: existingPreview?.entity?.title
                    val resolved = readingMetadataClient.resolveReading(type, ids, titleHint).getOrNull()
                        ?: return@refresh null
                    buildPreviewUiModel(
                        seriesKey = seriesKey,
                        type = type,
                        ids = ids.mergeWith(resolved.ids),
                        fallbackTitle = titleHint ?: resolved.title,
                        initialOverview = cachedHit?.overview ?: existingPreview?.entity?.overview,
                        initialYear = cachedHit?.releaseYear ?: existingPreview?.entity?.releaseYear,
                        initialCoverUrl = cachedHit?.coverUrl ?: existingPreview?.entity?.coverUrl,
                        initialChaptersCount = cachedHit?.chaptersCount ?: existingPreview?.entity?.chaptersCount,
                        initialRating = cachedHit?.rating ?: existingPreview?.entity?.rating,
                        initialAuthors = cachedHit?.authors ?: existingPreview?.authors.orEmpty(),
                        resolved = resolved
                    )
                }
            )
        }

    suspend fun clearRemoteIndex() = withContext(platformIoDispatcher) {
        syncMutex.withLock {
            readingDao.clearRemoteIndex()
            previewStore.clear()
        }
    }

    suspend fun refreshSeriesMetadata(seriesKey: String): Result<Unit> =
        refreshSeriesMetadataWithOutcome(seriesKey).map { }

    private suspend fun refreshSeriesMetadataWithOutcome(seriesKey: String): Result<Boolean> =
        withContext(platformIoDispatcher) {
            runCatching {
                val existing = readingDao.getSeries(seriesKey) ?: return@runCatching false
                val type = ReadingMediaType.fromWire(existing.readingType) ?: ReadingMediaType.MANGA
                val resolved = readingMetadataClient.resolveReading(
                    type = type,
                    ids = existing.toExternalIds(),
                    titleHint = existing.title
                ).getOrNull() ?: return@runCatching false
                val merged = existing.toExternalIds().mergeWith(resolved.ids)
            val ratings = resolved.providerRatings.takeIf { it.isNotEmpty() }
            val artworks = resolved.artworkOptions.takeIf { it.isNotEmpty() }
            val mergedChapterTitles = mergeChapterTitles(
                cached = MediaCatalogMappers.decodeChapterTitles(existing.chapterTitlesJson),
                fresh = resolved.chapterTitles
            )
            val updated = existing.copy(
                anilistId = merged.anilist,
                malId = merged.mal,
                kitsuId = merged.kitsu,
                muId = merged.mu,
                mdId = merged.md,
                cvId = merged.cv,
                metronId = merged.metron,
                nuId = merged.nu,
                shikimoriId = merged.shikimori,
                bangumiId = merged.bangumi,
                isbn = merged.isbn,
                olId = merged.ol,
                title = resolved.title.ifBlank { existing.title },
                originalTitle = resolved.originalTitle ?: existing.originalTitle,
                overview = resolved.overview ?: existing.overview,
                releaseYear = resolved.releaseYear ?: existing.releaseYear,
                endYear = resolved.endYear ?: existing.endYear,
                coverUrl = resolved.coverUrl ?: existing.coverUrl,
                bannerUrl = resolved.bannerUrl ?: existing.bannerUrl,
                authorsCsv = MediaCatalogMappers.encodeDelimitedCsv(PersonNameNormalizer.dedupe(resolved.authors)).ifEmpty { existing.authorsCsv },
                artistsCsv = MediaCatalogMappers.encodeDelimitedCsv(PersonNameNormalizer.dedupe(resolved.artists)).ifEmpty { existing.artistsCsv },
                publishersCsv = MediaCatalogMappers.encodeDelimitedCsv(resolved.publishers).ifEmpty { existing.publishersCsv },
                genresCsv = MediaCatalogMappers.encodeDelimitedCsv(resolved.genres).ifEmpty { existing.genresCsv },
                tagsCsv = MediaCatalogMappers.encodeDelimitedCsv(resolved.tags).ifEmpty { existing.tagsCsv },
                status = resolved.status ?: existing.status,
                chaptersCount = resolved.chaptersCount ?: existing.chaptersCount,
                volumesCount = resolved.volumesCount ?: existing.volumesCount,
                rating = resolved.rating ?: existing.rating,
                providerRatingsJson = ratings?.let(MediaCatalogMappers::encodeProviderRatings) ?: existing.providerRatingsJson,
                artworkOptionsJson = artworks?.let(MediaCatalogMappers::encodeArtworkOptions) ?: existing.artworkOptionsJson,
                chapterTitlesJson = if (mergedChapterTitles.isNotEmpty()) MediaCatalogMappers.encodeChapterTitles(mergedChapterTitles) else existing.chapterTitlesJson,
                recommendedDirection = (resolved.recommendedDirection ?: ReadingDirection.fromWire(existing.recommendedDirection) ?: type.defaultDirection).wireValue,
                metadataFetchedAt = Clock.System.now().toEpochMilliseconds(),
                updatedAt = Clock.System.now().toEpochMilliseconds()
            )
            readingDao.upsertSingleSeries(updated)
            if (mergedChapterTitles.isNotEmpty()) {
                val existingChapters = readingDao.observeSeriesWithDetails(seriesKey).first()?.chapters.orEmpty()
                val updatedChapters = existingChapters.mapNotNull { ch ->
                    val chKey = normalizeChapterKey(ch.chapterNumber) ?: return@mapNotNull null
                    val apiTitle = mergedChapterTitles[chKey] ?: return@mapNotNull null
                    if (apiTitle == ch.title) null else ch.copy(title = apiTitle)
                }
                if (updatedChapters.isNotEmpty()) {
                    readingDao.upsertChapters(updatedChapters)
                }
            }
            true
        }
    }

    private suspend fun resolveAssignedReadingChannels(
        channelsOverride: List<TelegramAssignedChannel>? = null
    ): List<TelegramAssignedChannel> {
        if (channelsOverride != null) {
            return channelsOverride.filter { it.purpose == TelegramChannelPurpose.READINGS }
        }
        return botBindingStore.observeBotBinding().first()?.channels.orEmpty()
            .filter { it.purpose == TelegramChannelPurpose.READINGS }
    }

    suspend fun syncAssignedReadingChannels(
        channelsOverride: List<TelegramAssignedChannel>? = null,
        maxMessagesPerChannel: Int = 2_000
    ): Result<ReadingSyncReport> =
        withContext(platformIoDispatcher) {
            runCatching {
                syncMutex.withLock {
                    val channels = resolveAssignedReadingChannels(channelsOverride)
                    if (channels.isEmpty()) {
                        return@withLock ReadingSyncReport(0, 0, 0)
                    }

                    val existingSeriesMap = readingDao.getAllSeries().associateBy { it.seriesKey }
                    val existingLocalPaths = HashMap<Pair<Long, Long>, String?>()
                    val existingPageCounts = HashMap<Pair<Long, Long>, Int?>()
                    val existingChapterTitles = HashMap<Pair<Long, Long>, String?>()
                    val parsedItems = mutableListOf<Pair<ParsedReadingCaption, TelegramCatalogMediaMessage>>()

                    val removedCount = channels.sumOf { channel ->
                        val scan = telegramChannelFeedGateway.scanChatMedia(
                            chatId = channel.chatId,
                            afterMessageId = null,
                            maxMessages = maxMessagesPerChannel
                        )
                            .getOrElse { err ->
                                log.w(err) { "Skipping readings channel scan for chat=${channel.chatId}" }
                                return@sumOf 0
                            }
                        val existingRows = readingDao.getChaptersForChat(channel.chatId)
                        existingRows.forEach { row ->
                            val key = row.telegramChatId to row.telegramMessageId
                            existingLocalPaths[key] = row.localPath
                            existingPageCounts[key] = row.pageCount
                            existingChapterTitles[key] = row.title
                        }
                        scan.messages.forEach { msg ->
                            val parsed = ReadingCaptionParser.parse(msg.caption)
                            if (parsed != null) {
                                parsedItems += parsed to msg
                            }
                        }
                        if (scan.reachedHistoryEnd) {
                            val liveIds = scan.messages.mapTo(HashSet()) { it.messageId }
                            val staleIds = existingRows.filter { it.telegramMessageId !in liveIds }
                                .map { it.telegramMessageId }
                            if (staleIds.isNotEmpty()) {
                                readingDao.deleteChaptersByMessages(channel.chatId, staleIds)
                            }
                            staleIds.size
                        } else {
                            0
                        }
                    }

                    val report = ingestParsedItemsLocked(
                        parsedItems = parsedItems,
                        existingSeriesMap = existingSeriesMap,
                        existingLocalPaths = existingLocalPaths,
                        existingPageCounts = existingPageCounts,
                        existingChapterTitles = existingChapterTitles
                    )
                    readingDao.reconcileFullSync(channels.map { it.chatId })
                    report.copy(removedChapters = removedCount)
                }
            }
        }

    suspend fun syncIncrementalReadingChannels(
        channelsOverride: List<TelegramAssignedChannel>? = null,
        maxMessagesPerChannel: Int = 2_000
    ): Result<ReadingSyncReport> =
        withContext(platformIoDispatcher) {
            runCatching {
                syncMutex.withLock {
                    val channels = resolveAssignedReadingChannels(channelsOverride)
                    if (channels.isEmpty()) {
                        return@withLock ReadingSyncReport(0, 0, 0)
                    }

                    val parsedItems = mutableListOf<Pair<ParsedReadingCaption, TelegramCatalogMediaMessage>>()
                    for (channel in channels) {
                        val latestId = readingDao.getLatestMessageIdForChat(channel.chatId)?.takeIf { it > 0L }
                        val scan = telegramChannelFeedGateway.scanChatMedia(
                            chatId = channel.chatId,
                            afterMessageId = latestId,
                            maxMessages = maxMessagesPerChannel
                        ).getOrElse { err ->
                            log.w(err) { "Skipping incremental readings scan for chat=${channel.chatId}" }
                            continue
                        }
                        scan.messages.forEach { msg ->
                            val parsed = ReadingCaptionParser.parse(msg.caption)
                            if (parsed != null) {
                                parsedItems += parsed to msg
                            }
                        }
                    }
                    if (parsedItems.isEmpty()) {
                        return@withLock ReadingSyncReport(0, 0, 0)
                    }
                    ingestDeltaParsedItemsLocked(parsedItems)
                }
            }
        }

    suspend fun syncReadingChannelPage(
        chatId: Long,
        beforeMessageId: Long? = null,
        afterMessageId: Long? = null,
        pageSize: Int = 400
    ): Result<TelegramPageScanOutcome> = withContext(platformIoDispatcher) {
        runCatching {
            syncMutex.withLock {
                val scan = if (beforeMessageId == null) {
                    telegramChannelFeedGateway.scanChatMedia(
                        chatId = chatId,
                        afterMessageId = afterMessageId,
                        maxMessages = pageSize
                    )
                } else {
                    telegramChannelFeedGateway.scanChatMediaPage(
                        chatId = chatId,
                        beforeMessageId = beforeMessageId,
                        afterMessageId = afterMessageId,
                        maxMessages = pageSize
                    )
                }.getOrThrow()

                val parsedItems = scan.messages.mapNotNull { msg ->
                    val parsed = ReadingCaptionParser.parse(msg.caption) ?: return@mapNotNull null
                    parsed to msg
                }
                if (parsedItems.isNotEmpty()) {
                    ingestDeltaParsedItemsLocked(
                        parsedItems = parsedItems,
                        hydrateMetadata = false
                    )
                }
                TelegramPageScanOutcome(
                    scannedMessages = scan.messages.size,
                    parsedItems = parsedItems.size,
                    oldestScannedMessageId = scan.oldestScannedMessageId,
                    newestScannedMessageId = scan.messages.maxOfOrNull { it.messageId },
                    reachedHistoryEnd = scan.reachedHistoryEnd
                )
            }
        }
    }

    @OptIn(ExperimentalAtomicApi::class)
    suspend fun hydrateMissingMetadata(
        concurrency: Int = 4,
        limit: Int = Int.MAX_VALUE,
        onProgress: suspend (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(platformIoDispatcher) {
        val pending = readingDao.getSeriesPendingMetadata()
        if (pending.isEmpty()) return@withContext 0

        val nowMs = Clock.System.now().toEpochMilliseconds()
        val limitedKeys = pending.asSequence().take(limit).map { it.seriesKey }.toList()
        val eligibleKeys = metadataCoordinator.claimEligible(limitedKeys, nowMs)
        if (eligibleKeys.isEmpty()) return@withContext 0

        val eligibleSet = eligibleKeys.toHashSet()
        val targets = pending.filter { it.seriesKey in eligibleSet }
        val total = targets.size
        val semaphore = Semaphore(concurrency.coerceIn(1, 6))
        val completed = AtomicInt(0)
        val updatedCount = AtomicInt(0)
        onProgress(0, total)

        try {
            coroutineScope {
                targets.map { series ->
                    async {
                        semaphore.withPermit {
                            val ok = refreshSeriesMetadataWithOutcome(series.seriesKey).getOrDefault(false)
                            if (ok) {
                                metadataCoordinator.markSucceeded(series.seriesKey)
                                updatedCount.incrementAndFetch()
                            } else {
                                metadataCoordinator.markFailed(
                                    series.seriesKey,
                                    Clock.System.now().toEpochMilliseconds()
                                )
                            }
                            val done = completed.incrementAndFetch()
                            onProgress(done, total)
                        }
                    }
                }.awaitAll()
            }
        } finally {
            metadataCoordinator.releaseUnprocessed(eligibleKeys)
        }
        updatedCount.load()
    }

    /**
     * Hydrates only visible/about-to-be-visible Reading series missing metadata or cover art
     * on demand, with single-flight deduplication and backoff cooldowns for misses.
     */
    suspend fun hydrateSeriesOnDemand(
        seriesKeys: Collection<String>,
        concurrency: Int = 3
    ): Int = withContext(platformIoDispatcher) {
        if (seriesKeys.isEmpty()) return@withContext 0
        val distinctKeys = seriesKeys.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()
        if (distinctKeys.isEmpty()) return@withContext 0

        val nowMs = Clock.System.now().toEpochMilliseconds()
        val claimed = metadataCoordinator.claimEligible(distinctKeys, nowMs)
        if (claimed.isEmpty()) return@withContext 0

        val semaphore = Semaphore(concurrency.coerceIn(1, 5))
        var updatedCount = 0
        val countMutex = Mutex()
        try {
            coroutineScope {
                claimed.map { key ->
                    async {
                        semaphore.withPermit {
                            val existing = readingDao.getSeries(key)
                            if (existing == null || (existing.metadataFetchedAt > 0L && !existing.coverUrl.isNullOrBlank())) {
                                metadataCoordinator.markSucceeded(key)
                                return@withPermit
                            }
                            val ok = refreshSeriesMetadataWithOutcome(key).getOrDefault(false)
                            if (ok) {
                                metadataCoordinator.markSucceeded(key)
                                countMutex.withLock { updatedCount++ }
                            } else {
                                metadataCoordinator.markFailed(key, Clock.System.now().toEpochMilliseconds())
                            }
                        }
                    }
                }.awaitAll()
            }
        } finally {
            metadataCoordinator.releaseUnprocessed(claimed)
        }
        updatedCount
    }

    suspend fun finalizeBackfillCleanup(activeChatIds: List<Long>) = withContext(platformIoDispatcher) {
        syncMutex.withLock {
            readingDao.reconcileFullSync(activeChatIds)
        }
    }

    suspend fun ingestIncomingReadingMessages(
        messages: List<TelegramCatalogMediaMessage>
    ): Result<ReadingSyncReport> = withContext(platformIoDispatcher) {
        runCatching {
            val parsedItems = messages.mapNotNull { msg ->
                val parsed = ReadingCaptionParser.parse(msg.caption) ?: return@mapNotNull null
                parsed to msg
            }
            if (parsedItems.isEmpty()) return@runCatching ReadingSyncReport(0, 0, 0)
            syncMutex.withLock {
                ingestDeltaParsedItemsLocked(parsedItems)
            }
        }
    }

    suspend fun applyChannelMutation(mutation: TelegramChannelMutation): Boolean =
        withContext(platformIoDispatcher) {
            syncMutex.withLock {
                when (mutation) {
                    is TelegramChannelMutation.Deleted -> {
                        val ids = mutation.messageIds.distinct()
                        if (ids.isEmpty()) return@withLock false
                        val existing = ids.chunked(900).flatMap { chunk ->
                            readingDao.getChaptersByMessages(mutation.chatId, chunk)
                        }
                        if (existing.isEmpty()) return@withLock false
                        readingDao.deleteChaptersByMessagesAndPrune(mutation.chatId, ids)
                        true
                    }

                    is TelegramChannelMutation.Edited -> {
                        val existing = readingDao.getChaptersByMessages(
                            mutation.chatId,
                            listOf(mutation.messageId)
                        )
                        val media = mutation.mediaMessage
                        val parsed = media?.let { ReadingCaptionParser.parse(it.caption) }
                        if (media == null || parsed == null) {
                            if (existing.isEmpty()) return@withLock false
                            readingDao.deleteChaptersByMessagesAndPrune(mutation.chatId, listOf(mutation.messageId))
                            return@withLock true
                        }
                        val nextSeriesKey = parsed.ids.canonicalReadingKey(parsed.type)
                        val nextChapterKey = parsed.chapterKey(nextSeriesKey)
                        if (existing.any { it.chapterKey != nextChapterKey }) {
                            readingDao.deleteChaptersByMessages(mutation.chatId, listOf(mutation.messageId))
                        }
                        val preserved = existing.firstOrNull { it.chapterKey == nextChapterKey }
                            ?: existing.firstOrNull()
                        val msgPair = media.chatId to media.messageId
                        val localPaths = if (preserved?.localPath != null) mapOf(msgPair to preserved.localPath) else emptyMap()
                        val pageCounts = if (preserved?.pageCount != null) mapOf(msgPair to preserved.pageCount) else emptyMap()
                        val titles = if (preserved?.title != null) mapOf(msgPair to preserved.title) else emptyMap()
                        ingestDeltaParsedItemsLocked(
                            parsedItems = listOf(parsed to media),
                            extraLocalPaths = localPaths,
                            extraPageCounts = pageCounts,
                            extraChapterTitles = titles
                        )
                        if (existing.isNotEmpty() && existing.any { it.seriesKey != nextSeriesKey }) {
                            readingDao.deleteOrphanSeries()
                        }
                        true
                    }
                }
            }
        }

    private suspend fun ingestDeltaParsedItemsLocked(
        parsedItems: List<Pair<ParsedReadingCaption, TelegramCatalogMediaMessage>>,
        extraLocalPaths: Map<Pair<Long, Long>, String?> = emptyMap(),
        extraPageCounts: Map<Pair<Long, Long>, Int?> = emptyMap(),
        extraChapterTitles: Map<Pair<Long, Long>, String?> = emptyMap(),
        hydrateMetadata: Boolean = true
    ): ReadingSyncReport {
        val seriesKeys = parsedItems.map { (p, _) -> p.ids.canonicalReadingKey(p.type) }.distinct()
        val existingSeriesMap = seriesKeys.chunked(500)
            .flatMap { chunk -> readingDao.getSeriesByKeys(chunk) }
            .associateBy { it.seriesKey }
        val existingSeriesChapters = seriesKeys.chunked(500)
            .flatMap { chunk -> readingDao.getChaptersForSeries(chunk) }
        val localPaths = HashMap<Pair<Long, Long>, String?>(existingSeriesChapters.size + extraLocalPaths.size)
        val pageCounts = HashMap<Pair<Long, Long>, Int?>(existingSeriesChapters.size + extraPageCounts.size)
        val chapterTitles = HashMap<Pair<Long, Long>, String?>(existingSeriesChapters.size + extraChapterTitles.size)
        val existingKeysBySeries = HashMap<String, MutableMap<String, Pair<Long, Long>>>()
        existingSeriesChapters.forEach { row ->
            val key = row.telegramChatId to row.telegramMessageId
            localPaths[key] = row.localPath
            pageCounts[key] = row.pageCount
            chapterTitles[key] = row.title
            existingKeysBySeries.getOrPut(row.seriesKey) { HashMap() }[row.chapterKey] = key
        }
        extraLocalPaths.forEach { (k, v) -> if (v != null) localPaths[k] = v }
        extraPageCounts.forEach { (k, v) -> if (v != null) pageCounts[k] = v }
        extraChapterTitles.forEach { (k, v) -> if (v != null) chapterTitles[k] = v }

        return ingestParsedItemsLocked(
            parsedItems = parsedItems,
            existingSeriesMap = existingSeriesMap,
            existingLocalPaths = localPaths,
            existingPageCounts = pageCounts,
            existingChapterTitles = chapterTitles,
            existingKeysBySeries = existingKeysBySeries,
            hydrateMetadata = hydrateMetadata
        )
    }

    private suspend fun ingestParsedItemsLocked(
        parsedItems: List<Pair<ParsedReadingCaption, TelegramCatalogMediaMessage>>,
        existingSeriesMap: Map<String, ReadingSeriesEntity>,
        existingLocalPaths: Map<Pair<Long, Long>, String?>,
        existingPageCounts: Map<Pair<Long, Long>, Int?>,
        existingChapterTitles: Map<Pair<Long, Long>, String?>,
        existingKeysBySeries: Map<String, Map<String, Pair<Long, Long>>> = emptyMap(),
        hydrateMetadata: Boolean = true
    ): ReadingSyncReport {
        val grouped = linkedMapOf<String, MutableList<Pair<ParsedReadingCaption, TelegramCatalogMediaMessage>>>()
        for (pair in parsedItems) {
            val seriesKey = pair.first.ids.canonicalReadingKey(pair.first.type)
            grouped.getOrPut(seriesKey) { mutableListOf() }.add(pair)
        }

        val builtResults = coroutineScope {
            grouped.entries.map { (seriesKey, items) ->
                async {
                    buildSeriesEntity(
                        seriesKey = seriesKey,
                        items = items,
                        existing = existingSeriesMap[seriesKey],
                        existingChapterTitles = existingChapterTitles,
                        resolveMetadata = hydrateMetadata
                    )
                }
            }.awaitAll()
        }
        val seriesEntities = builtResults.map { it.entity }
        val chapterTitlesBySeries = builtResults.associate { it.entity.seriesKey to it.chapterTitles }

        val chapterEntities = grouped.flatMap { (seriesKey, items) ->
            val now = Clock.System.now().toEpochMilliseconds()
            val seenKeys = HashSet<String>()
            val existingSeriesKeys = existingKeysBySeries[seriesKey].orEmpty()
            val apiTitles = chapterTitlesBySeries[seriesKey].orEmpty()
            items.mapNotNull { (parsed, msg) ->
                val msgPair = msg.chatId to msg.messageId
                var chapterKey = parsed.chapterKey(seriesKey)
                val ownerInDb = existingSeriesKeys[chapterKey]
                if (!seenKeys.add(chapterKey) || (ownerInDb != null && ownerInDb != msgPair)) {
                    chapterKey = "$chapterKey#${msg.messageId}"
                    seenKeys.add(chapterKey)
                }
                val apiTitle = parsed.chapter?.let(::normalizeChapterKey)?.let { apiTitles[it] }
                ReadingChapterEntity(
                    chapterKey = chapterKey,
                    seriesKey = seriesKey,
                    telegramChatId = msg.chatId,
                    telegramMessageId = msg.messageId,
                    telegramFileId = msg.fileId,
                    telegramUniqueFileId = msg.uniqueFileId,
                    fileName = msg.fileName,
                    mimeType = msg.mimeType,
                    fileSizeBytes = msg.fileSizeBytes,
                    readingType = parsed.type.wireValue,
                    volumeNumber = parsed.volume,
                    chapterNumber = parsed.chapter,
                    chapterRangeStart = parsed.chapterRangeStart,
                    chapterRangeEnd = parsed.chapterRangeEnd,
                    title = apiTitle ?: parsed.title ?: existingChapterTitles[msgPair],
                    colorMode = parsed.colorMode?.wireValue,
                    lang = parsed.lang,
                    releaseGroup = parsed.group,
                    edition = parsed.edition,
                    direction = parsed.direction.wireValue,
                    pageLayout = parsed.pageLayout.wireValue,
                    pageCount = parsed.pages ?: existingPageCounts[msgPair],
                    extraCategory = parsed.extraCategory,
                    extraName = parsed.extraName,
                    extraId = parsed.extraId,
                    localPath = existingLocalPaths[msgPair],
                    dateEpochSec = msg.dateEpochSec,
                    updatedAt = now
                )
            }
        }

        if (seriesEntities.isNotEmpty()) readingDao.upsertSeries(seriesEntities)
        if (chapterEntities.isNotEmpty()) readingDao.upsertChapters(chapterEntities)

        return ReadingSyncReport(
            syncedSeries = seriesEntities.size,
            syncedChapters = chapterEntities.size,
            removedChapters = 0
        )
    }

    suspend fun ensureChapterReady(chapterKey: String): Result<ExtractedChapterPages> =
        withContext(platformIoDispatcher) {
            runCatching {
                val fs = FileSystem.SYSTEM
                val chapter = readingDao.getChapter(chapterKey)
                    ?: error("Chapter not found: $chapterKey")
                var path = chapter.localPath?.takeIf { fs.exists(it.toPath()) }
                if (path == null) {
                    path = telegramFileStreamGateway.ensureLocalFile(
                        fileId = chapter.telegramFileId,
                        chatId = chapter.telegramChatId,
                        messageId = chapter.telegramMessageId
                    ).getOrThrow()
                }
                val extracted = CbzArchiveHelper.extractChapterPages(
                    pagesCacheRootDir = pagesCacheRootDir,
                    archivePath = path,
                    chapterKey = chapterKey
                ).getOrThrow()
                readingDao.updateChapterLocalPath(chapterKey, path, extracted.pagePaths.size)
                backfillSeriesFromInfoXmlIfMissing(chapter.seriesKey, extracted.infoXml)
                CbzArchiveHelper.pruneCache(pagesCacheRootDir = pagesCacheRootDir)
                extracted
            }
        }

    suspend fun downloadChapterOffline(chapterKey: String): Result<String> = withContext(platformIoDispatcher) {
        runCatching {
            val fs = FileSystem.SYSTEM
            val chapter = readingDao.getChapter(chapterKey)
                ?: error("Chapter not found: $chapterKey")
            chapter.localPath?.takeIf { fs.exists(it.toPath()) }?.let { return@runCatching it }
            val path = telegramFileStreamGateway.ensureLocalFile(
                fileId = chapter.telegramFileId,
                chatId = chapter.telegramChatId,
                messageId = chapter.telegramMessageId
            ).getOrThrow()
            val pageCount = CbzArchiveHelper.inspectPageCountAndInfo(path)?.first
            readingDao.updateChapterLocalPath(chapterKey, path, pageCount)
            path
        }
    }

    suspend fun removeOfflineDownload(chapterKey: String) = withContext(platformIoDispatcher) {
        val chapter = readingDao.getChapter(chapterKey) ?: return@withContext
        chapter.localPath?.let { p -> runCatching { FileSystem.SYSTEM.delete(p.toPath()) } }
        readingDao.updateChapterLocalPath(chapterKey, null, chapter.pageCount)
    }

    suspend fun removeSeriesDownloads(seriesKey: String): Int = withContext(platformIoDispatcher) {
        val series = readingDao.observeSeriesWithDetails(seriesKey).first() ?: return@withContext 0
        var removed = 0
        series.chapters.forEach { ch ->
            val path = ch.localPath
            if (!path.isNullOrBlank()) {
                runCatching { FileSystem.SYSTEM.delete(path.toPath()) }
                readingDao.updateChapterLocalPath(ch.chapterKey, null, ch.pageCount)
                removed++
            }
        }
        removed
    }

    suspend fun updateSeriesArtwork(seriesKey: String, kind: MediaArtworkKind, url: String?) =
        withContext(platformIoDispatcher) {
            val existing = readingDao.getSeries(seriesKey) ?: return@withContext
            val cleanUrl = url?.trim()?.takeIf { it.isNotBlank() }
            val now = Clock.System.now().toEpochMilliseconds()
            val updated = when (kind) {
                MediaArtworkKind.POSTER, MediaArtworkKind.THUMB, MediaArtworkKind.LOGO ->
                    existing.copy(coverUrl = cleanUrl, updatedAt = now)
                MediaArtworkKind.BANNER, MediaArtworkKind.BACKDROP ->
                    existing.copy(bannerUrl = cleanUrl, updatedAt = now)
            }
            readingDao.upsertSingleSeries(updated)
        }

    suspend fun updateReadingProgress(
        seriesKey: String,
        chapterKey: String,
        currentPage: Int,
        totalPages: Int
    ) = withContext(platformIoDispatcher) {
        val chapter = readingDao.getChapter(chapterKey) ?: return@withContext
        val series = readingDao.getSeries(seriesKey) ?: return@withContext
        val safeTotal = totalPages.coerceAtLeast(1)
        val safePage = currentPage.coerceIn(0, safeTotal - 1)
        val pct = ((safePage + 1).toFloat() / safeTotal.toFloat()) * 100f
        val prev = readingDao.getProgressForChapter(chapterKey)
        val nowCompleted = (prev?.isRead == true) || pct >= 80f || safePage >= safeTotal - 1
        val effectiveCh = chapter.chapterRangeEnd ?: chapter.chapterNumber ?: 1f

        readingDao.upsertProgress(
            ReadingProgressEntity(
                chapterKey = chapterKey,
                seriesKey = seriesKey,
                chapterNumber = effectiveCh,
                currentPage = safePage,
                totalPages = safeTotal,
                isRead = nowCompleted,
                lastReadAt = Clock.System.now().toEpochMilliseconds()
            )
        )

        if (nowCompleted && prev?.isRead != true) {
            val type = ReadingMediaType.fromWire(series.readingType) ?: ReadingMediaType.MANGA
            scrobbleCoordinator.scrobbleReading(
                ReadingScrobbleEvent(
                    type = type,
                    ids = series.toExternalIds(),
                    chapterNumber = effectiveCh,
                    volumeNumber = chapter.volumeNumber?.toInt(),
                    progressPercent = pct,
                    isCompleted = true,
                    totalChapters = series.chaptersCount
                )
            )
        }
    }

    suspend fun markChapterReadState(seriesKey: String, chapterKey: String, read: Boolean) =
        withContext(platformIoDispatcher) {
            val ch = readingDao.getChapter(chapterKey) ?: return@withContext
            val series = readingDao.getSeries(seriesKey) ?: return@withContext
            val existing = readingDao.getProgressForChapter(chapterKey)
            val total = (ch.pageCount ?: existing?.totalPages ?: 1).coerceAtLeast(1)
            val effectiveCh = ch.chapterRangeEnd ?: ch.chapterNumber ?: 1f
            readingDao.upsertProgress(
                ReadingProgressEntity(
                    chapterKey = chapterKey,
                    seriesKey = seriesKey,
                    chapterNumber = effectiveCh,
                    currentPage = if (read) total - 1 else 0,
                    totalPages = total,
                    isRead = read,
                    lastReadAt = Clock.System.now().toEpochMilliseconds()
                )
            )
            if (read) {
                val type = ReadingMediaType.fromWire(series.readingType) ?: ReadingMediaType.MANGA
                scrobbleCoordinator.scrobbleReading(
                    ReadingScrobbleEvent(
                        type = type,
                        ids = series.toExternalIds(),
                        chapterNumber = effectiveCh,
                        volumeNumber = ch.volumeNumber?.toInt(),
                        progressPercent = 100f,
                        isCompleted = true,
                        totalChapters = series.chaptersCount
                    )
                )
            }
        }

    suspend fun toggleLibrary(seriesKey: String) = withContext(platformIoDispatcher) {
        val series = readingDao.getSeries(seriesKey) ?: return@withContext
        val next = !series.isInLibrary
        readingDao.setSeriesInLibrary(seriesKey, next)
        val type = ReadingMediaType.fromWire(series.readingType) ?: ReadingMediaType.MANGA
        scrobbleCoordinator.syncReadingPlanAcrossConnected(type, series.toExternalIds(), planned = next)
    }

    suspend fun toggleFavorite(seriesKey: String) = withContext(platformIoDispatcher) {
        val series = readingDao.getSeries(seriesKey) ?: return@withContext
        readingDao.setSeriesFavorite(seriesKey, !series.isFavorite)
    }

    suspend fun setUserRating(seriesKey: String, ratingOutOfTen: Int?) = withContext(platformIoDispatcher) {
        val series = readingDao.getSeries(seriesKey) ?: return@withContext
        readingDao.setSeriesUserRating(seriesKey, ratingOutOfTen)
        val type = ReadingMediaType.fromWire(series.readingType) ?: ReadingMediaType.MANGA
        scrobbleCoordinator.pushReadingRatingAcrossConnected(type, series.toExternalIds(), ratingOutOfTen)
    }

    suspend fun setDirectionOverride(seriesKey: String, direction: ReadingDirection) =
        withContext(platformIoDispatcher) {
            readingDao.setSeriesDirectionOverride(seriesKey, direction.wireValue)
        }

    private data class BuiltSeriesResult(
        val entity: ReadingSeriesEntity,
        val chapterTitles: Map<String, String>
    )

    private suspend fun buildSeriesEntity(
        seriesKey: String,
        items: List<Pair<ParsedReadingCaption, TelegramCatalogMediaMessage>>,
        existing: ReadingSeriesEntity?,
        existingChapterTitles: Map<Pair<Long, Long>, String?> = emptyMap(),
        forceMetadataRefresh: Boolean = false,
        resolveMetadata: Boolean = true
    ): BuiltSeriesResult {
        val firstParsed = items.first().first
        var mergedIds = firstParsed.ids.mergeWith(existing?.toExternalIds())
        items.drop(1).forEach { (p, _) -> mergedIds = mergedIds.mergeWith(p.ids) }
        val inferredName = inferTitleFromFileName(items.first().second.fileName)
        val fallbackTitle = inferredName.ifBlank { firstParsed.title ?: items.first().second.fileName }
        val now = Clock.System.now().toEpochMilliseconds()
        val cachedChapterTitles = existing?.chapterTitlesJson?.let(MediaCatalogMappers::decodeChapterTitles).orEmpty()
        val hasUntitledChapter = items.any { (parsed, msg) ->
            val chKey = parsed.chapter?.let(::normalizeChapterKey) ?: return@any false
            parsed.title.isNullOrBlank() &&
                existingChapterTitles[msg.chatId to msg.messageId].isNullOrBlank() &&
                cachedChapterTitles[chKey].isNullOrBlank()
        }
        val lastMetaFetchAt = existing?.metadataFetchedAt ?: 0L
        val hasCoreMetadata = existing != null &&
            !existing.coverUrl.isNullOrBlank() &&
            existing.providerRatingsJson.isNotBlank() &&
            lastMetaFetchAt > 0L
        val cacheExpired = (now - lastMetaFetchAt) >= 6 * 3_600_000L
        val shouldRetryForNewChapters = hasUntitledChapter && (now - lastMetaFetchAt) >= 30_000L
        val shouldResolveMetadata = forceMetadataRefresh ||
            !hasCoreMetadata ||
            cacheExpired ||
            shouldRetryForNewChapters

        val resolved: ResolvedReadingMetadata? = if (!resolveMetadata || !shouldResolveMetadata) {
            null
        } else {
            runCatching {
                readingMetadataClient.resolveReading(firstParsed.type, mergedIds, fallbackTitle).getOrNull()
            }.getOrNull()
        }

        val mergedChapterTitles = mergeChapterTitles(
            cached = cachedChapterTitles,
            fresh = resolved?.chapterTitles.orEmpty()
        )
        val nextMetadataFetchedAt = if (resolved != null) now else lastMetaFetchAt

        val finalIds = mergedIds.mergeWith(resolved?.ids)
        val existingRatings = existing?.providerRatingsJson?.let(MediaCatalogMappers::decodeProviderRatings).orEmpty()
        val ratings = resolved?.providerRatings?.takeIf { it.isNotEmpty() } ?: existingRatings
        val artworks = resolved?.artworkOptions?.takeIf { it.isNotEmpty() }
            ?: existing?.artworkOptionsJson?.let(MediaCatalogMappers::decodeArtworkOptions).orEmpty()

        val resolvedAuthors = resolved?.authors?.let(PersonNameNormalizer::dedupe).orEmpty()
        val resolvedArtists = resolved?.artists?.let(PersonNameNormalizer::dedupe).orEmpty()

        val entity = ReadingSeriesEntity(
            seriesKey = seriesKey,
            readingType = firstParsed.type.wireValue,
            anilistId = finalIds.anilist ?: existing?.anilistId,
            malId = finalIds.mal ?: existing?.malId,
            kitsuId = finalIds.kitsu ?: existing?.kitsuId,
            muId = finalIds.mu ?: existing?.muId,
            mdId = finalIds.md ?: existing?.mdId,
            cvId = finalIds.cv ?: existing?.cvId,
            metronId = finalIds.metron ?: existing?.metronId,
            nuId = finalIds.nu ?: existing?.nuId,
            shikimoriId = finalIds.shikimori ?: existing?.shikimoriId,
            bangumiId = finalIds.bangumi ?: existing?.bangumiId,
            isbn = finalIds.isbn ?: existing?.isbn,
            olId = finalIds.ol ?: existing?.olId,
            title = resolved?.title?.takeIf { it.isNotBlank() } ?: existing?.title ?: fallbackTitle,
            originalTitle = resolved?.originalTitle ?: existing?.originalTitle,
            overview = resolved?.overview ?: existing?.overview,
            releaseYear = resolved?.releaseYear ?: existing?.releaseYear,
            endYear = resolved?.endYear ?: existing?.endYear,
            coverUrl = existing?.coverUrl?.takeIf { it.isNotBlank() } ?: resolved?.coverUrl,
            bannerUrl = existing?.bannerUrl?.takeIf { it.isNotBlank() } ?: resolved?.bannerUrl,
            authorsCsv = resolvedAuthors.takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing?.authorsCsv.orEmpty(),
            artistsCsv = resolvedArtists.takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing?.artistsCsv.orEmpty(),
            publishersCsv = resolved?.publishers?.takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing?.publishersCsv.orEmpty(),
            genresCsv = resolved?.genres?.takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing?.genresCsv.orEmpty(),
            tagsCsv = resolved?.tags?.takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing?.tagsCsv.orEmpty(),
            status = resolved?.status ?: existing?.status,
            chaptersCount = resolved?.chaptersCount ?: existing?.chaptersCount,
            volumesCount = resolved?.volumesCount ?: existing?.volumesCount,
            rating = resolved?.rating ?: existing?.rating,
            providerRatingsJson = if (ratings.isNotEmpty()) MediaCatalogMappers.encodeProviderRatings(ratings) else existing?.providerRatingsJson.orEmpty(),
            artworkOptionsJson = if (artworks.isNotEmpty()) MediaCatalogMappers.encodeArtworkOptions(artworks) else existing?.artworkOptionsJson.orEmpty(),
            chapterTitlesJson = if (mergedChapterTitles.isNotEmpty()) {
                MediaCatalogMappers.encodeChapterTitles(mergedChapterTitles)
            } else {
                existing?.chapterTitlesJson.orEmpty().ifBlank { "{}" }
            },
            recommendedDirection = (resolved?.recommendedDirection ?: firstParsed.direction).wireValue,
            userDirectionOverride = existing?.userDirectionOverride,
            isInLibrary = existing?.isInLibrary ?: false,
            isFavorite = existing?.isFavorite ?: false,
            userRating = existing?.userRating,
            metadataFetchedAt = nextMetadataFetchedAt,
            updatedAt = now
        )
        return BuiltSeriesResult(
            entity = entity,
            chapterTitles = mergedChapterTitles
        )
    }

    private fun normalizeChapterKey(chapter: Float?): String? {
        val v = chapter?.takeIf { it.isFinite() } ?: return null
        val i = v.toInt()
        return if (v == i.toFloat()) i.toString() else v.toString()
    }

    private suspend fun backfillSeriesFromInfoXmlIfMissing(
        seriesKey: String,
        infoXml: ParsedReadingXmlInfo?
    ) {
        if (infoXml == null) return
        val series = readingDao.getSeries(seriesKey) ?: return
        var changed = false
        var updated = series
        if (series.overview.isNullOrBlank() && !infoXml.summary.isNullOrBlank()) {
            updated = updated.copy(overview = infoXml.summary)
            changed = true
        }
        if (series.authorsCsv.isBlank() && !infoXml.writer.isNullOrBlank()) {
            updated = updated.copy(authorsCsv = infoXml.writer)
            changed = true
        }
        if (series.genresCsv.isBlank() && !infoXml.genre.isNullOrBlank()) {
            updated = updated.copy(genresCsv = infoXml.genre.split(',').joinToString("|") { it.trim() })
            changed = true
        }
        if (changed) readingDao.upsertSingleSeries(updated)
    }

    private fun inferTitleFromFileName(fileName: String): String =
        fileName.substringBeforeLast('.')
            .replace(Regex("(?i)[-_\\s]+(ch|chapter|vol|volume|v|c)\\s*\\d.*$"), "")
            .replace('_', ' ')
            .trim()
            .ifBlank { fileName }

    private fun ReadingSeriesWithChapters.toUiModel(): ReadingSeriesUiModel {
        val progressByChapter = progress.associateBy { it.chapterKey }
        val sortedChapters = chapters.map { ch ->
            val sortNum = ch.chapterNumber ?: ch.chapterRangeStart ?: ch.volumeNumber ?: abs(ch.dateEpochSec.toFloat())
            ReadingChapterItem(
                entity = ch,
                progress = progressByChapter[ch.chapterKey],
                sortChapter = sortNum
            )
        }.sortedWith(compareBy<ReadingChapterItem> { it.sortChapter }.thenBy { it.entity.fileName })

        val type = ReadingMediaType.fromWire(series.readingType) ?: ReadingMediaType.MANGA
        val direction = ReadingDirection.fromWire(series.userDirectionOverride)
            ?: ReadingDirection.fromWire(series.recommendedDirection)
            ?: type.defaultDirection

        return ReadingSeriesUiModel(
            entity = series,
            type = type,
            ids = series.toExternalIds(),
            authors = PersonNameNormalizer.dedupe(MediaCatalogMappers.decodeDelimitedCsv(series.authorsCsv)),
            artists = PersonNameNormalizer.dedupe(MediaCatalogMappers.decodeDelimitedCsv(series.artistsCsv)),
            publishers = MediaCatalogMappers.decodeDelimitedCsv(series.publishersCsv),
            genres = MediaCatalogMappers.decodeDelimitedCsv(series.genresCsv),
            tags = MediaCatalogMappers.decodeDelimitedCsv(series.tagsCsv),
            providerRatings = MediaCatalogMappers.decodeProviderRatings(series.providerRatingsJson),
            artworkOptions = MediaCatalogMappers.decodeArtworkOptions(series.artworkOptionsJson),
            effectiveDirection = direction,
            chapters = sortedChapters,
            downloadedCount = sortedChapters.count { it.isDownloaded },
            readChaptersCount = sortedChapters.count { it.progress?.isRead == true },
            totalChaptersCount = sortedChapters.size,
            latestProgress = progress.maxByOrNull { it.lastReadAt },
            chapterTitles = MediaCatalogMappers.decodeChapterTitles(series.chapterTitlesJson),
            isAvailableInLibrary = true
        )
    }

    private fun buildPreviewUiModel(
        seriesKey: String,
        type: ReadingMediaType,
        ids: MediaExternalIds,
        fallbackTitle: String,
        initialOverview: String?,
        initialYear: Int?,
        initialCoverUrl: String?,
        initialChaptersCount: Int?,
        initialRating: Float?,
        initialAuthors: List<String>,
        resolved: ResolvedReadingMetadata?
    ): ReadingSeriesUiModel {
        val finalIds = ids.mergeWith(resolved?.ids)
        val authors = PersonNameNormalizer.dedupe(resolved?.authors?.takeIf { it.isNotEmpty() } ?: initialAuthors)
        val artists = PersonNameNormalizer.dedupe(resolved?.artists.orEmpty())
        val publishers = resolved?.publishers.orEmpty()
        val genres = resolved?.genres.orEmpty()
        val tags = resolved?.tags.orEmpty()
        val direction = resolved?.recommendedDirection ?: type.defaultDirection
        val title = resolved?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val chapterTitles = resolved?.chapterTitles.orEmpty()
        val entity = ReadingSeriesEntity(
            seriesKey = seriesKey,
            readingType = type.wireValue,
            anilistId = finalIds.anilist,
            malId = finalIds.mal,
            kitsuId = finalIds.kitsu,
            muId = finalIds.mu,
            mdId = finalIds.md,
            cvId = finalIds.cv,
            metronId = finalIds.metron,
            nuId = finalIds.nu,
            shikimoriId = finalIds.shikimori,
            bangumiId = finalIds.bangumi,
            isbn = finalIds.isbn,
            olId = finalIds.ol,
            title = title,
            originalTitle = resolved?.originalTitle,
            overview = resolved?.overview ?: initialOverview,
            releaseYear = resolved?.releaseYear ?: initialYear,
            endYear = resolved?.endYear,
            coverUrl = resolved?.coverUrl ?: initialCoverUrl,
            bannerUrl = resolved?.bannerUrl,
            authorsCsv = authors.joinToString("|"),
            artistsCsv = artists.joinToString("|"),
            publishersCsv = publishers.joinToString("|"),
            genresCsv = genres.joinToString("|"),
            tagsCsv = tags.joinToString("|"),
            status = resolved?.status,
            chaptersCount = resolved?.chaptersCount ?: initialChaptersCount,
            volumesCount = resolved?.volumesCount,
            rating = resolved?.rating ?: initialRating,
            recommendedDirection = direction.wireValue
        )
        return ReadingSeriesUiModel(
            entity = entity,
            type = type,
            ids = finalIds,
            authors = authors,
            artists = artists,
            publishers = publishers,
            genres = genres,
            tags = tags,
            providerRatings = resolved?.providerRatings.orEmpty(),
            artworkOptions = resolved?.artworkOptions.orEmpty(),
            effectiveDirection = direction,
            chapters = emptyList(),
            downloadedCount = 0,
            readChaptersCount = 0,
            totalChaptersCount = 0,
            latestProgress = null,
            chapterTitles = chapterTitles,
            isAvailableInLibrary = false
        )
    }

    private fun parseSeriesKeyFallback(seriesKey: String): Pair<ReadingMediaType, MediaExternalIds> {
        val parts = seriesKey.split(':', limit = 3)
        if (parts.size == 3 && parts[0] == "reading") {
            val idVal = parts[2].trim().takeIf { it.isNotEmpty() }
            return when (parts[1]) {
                "anilist" -> ReadingMediaType.MANGA to MediaExternalIds(anilist = idVal)
                "mal" -> ReadingMediaType.MANGA to MediaExternalIds(mal = idVal)
                "md" -> ReadingMediaType.MANGA to MediaExternalIds(md = idVal)
                "mu" -> ReadingMediaType.MANGA to MediaExternalIds(mu = idVal)
                "kitsu" -> ReadingMediaType.MANGA to MediaExternalIds(kitsu = idVal)
                "shikimori" -> ReadingMediaType.MANGA to MediaExternalIds(shikimori = idVal)
                "bangumi" -> ReadingMediaType.MANGA to MediaExternalIds(bangumi = idVal)
                "cv" -> ReadingMediaType.COMIC to MediaExternalIds(cv = idVal)
                "metron" -> ReadingMediaType.COMIC to MediaExternalIds(metron = idVal)
                "nu" -> ReadingMediaType.LIGHT_NOVEL to MediaExternalIds(nu = idVal)
                "isbn" -> ReadingMediaType.NOVEL to MediaExternalIds(isbn = idVal)
                "ol" -> ReadingMediaType.NOVEL to MediaExternalIds(ol = idVal)
                else -> ReadingMediaType.MANGA to MediaExternalIds()
            }
        }
        return ReadingMediaType.MANGA to MediaExternalIds()
    }

    private fun mergeChapterTitles(
        cached: Map<String, String>,
        fresh: Map<String, String>
    ): Map<String, String> {
        if (cached.isEmpty() && fresh.isEmpty()) return emptyMap()
        val merged = LinkedHashMap<String, String>(cached.size + fresh.size)
        cached.forEach { (k, v) ->
            val clean = v.trim()
            if (clean.isNotEmpty()) merged[k] = clean
        }
        fresh.forEach { (k, v) ->
            val clean = v.trim()
            if (clean.isNotEmpty()) merged[k] = clean
        }
        return merged
    }
}
