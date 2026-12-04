package com.hitarashi.multibox.data.readings

import android.content.Context
import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.clients.ReadingScrobbleEvent
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ParsedReadingCaption
import com.hitarashi.multibox.core.model.media.ReadingCaptionParser
import com.hitarashi.multibox.core.model.media.ReadingColorMode
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.media.canonicalReadingKey
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.applemusic.TelegramBotBinding
import com.hitarashi.multibox.data.database.ReadingChapterEntity
import com.hitarashi.multibox.data.database.ReadingDao
import com.hitarashi.multibox.data.database.ReadingProgressEntity
import com.hitarashi.multibox.data.database.ReadingSeriesEntity
import com.hitarashi.multibox.data.database.ReadingSeriesWithChapters
import com.hitarashi.multibox.data.video.MediaScrobbleCoordinator
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class ReadingSyncReport(
    val syncedSeries: Int,
    val syncedChapters: Int,
    val removedChapters: Int
)

@Immutable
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
    val latestProgress: ReadingProgressEntity?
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

@Immutable
data class ReadingChapterItem(
    val entity: ReadingChapterEntity,
    val progress: ReadingProgressEntity?,
    val sortChapter: Float,
    val isDownloaded: Boolean = !entity.localPath.isNullOrBlank() && File(entity.localPath!!).exists()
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

@Singleton
class ReadingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val readingDao: ReadingDao,
    private val tokenStore: AppleMusicTokenStore,
    private val telegramGateway: TelegramMediaCatalogGateway,
    private val readingMetadataClient: ReadingMetadataClient,
    private val scrobbleCoordinator: MediaScrobbleCoordinator,
    private val json: Json
) {
    private val syncMutex = Mutex()
    private val _pendingSearchTag = MutableStateFlow<String?>(null)
    val pendingSearchTag: StateFlow<String?> = _pendingSearchTag.asStateFlow()

    fun requestSearchTag(tag: String) {
        val clean = tag.trim()
        if (clean.isNotEmpty()) {
            _pendingSearchTag.value = clean
        }
    }

    fun consumePendingSearchTag() {
        _pendingSearchTag.value = null
    }

    fun observeCatalogSeries(): Flow<List<ReadingSeriesUiModel>> =
        readingDao.observeAllSeriesWithDetails().map { list ->
            list.map { it.toUiModel() }
        }.flowOn(Dispatchers.IO)

    fun observeSeries(seriesKey: String): Flow<ReadingSeriesUiModel?> =
        readingDao.observeSeriesWithDetails(seriesKey).map { it?.toUiModel() }.flowOn(Dispatchers.IO)

    /**
     * Re-runs the bot handshake for the currently connected Multibox bot, updating assigned
     * channels (e.g., newly registered `readings` channel), muting, and refreshing the Telegram
     * "Multibox" chat folder.
     */
    suspend fun resyncBotAndFolder(): Result<BotHandshakeOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val binding = tokenStore.observeBotBinding().first()
                ?: error("No Multibox bot connected yet. Connect a bot in Accounts first.")
            val outcome = telegramGateway.connectBot(binding.bot).getOrThrow()
            if (outcome is BotHandshakeOutcome.Connected && outcome.channels.isNotEmpty()) {
                tokenStore.saveBotBinding(TelegramBotBinding(bot = outcome.bot, channels = outcome.channels))
                Timber.i(
                    "Re-synced bot @%s: %d channels, folderUpdated=%s, warning=%s",
                    outcome.bot.username ?: outcome.bot.title,
                    outcome.channels.size,
                    outcome.folderUpdated,
                    outcome.folderWarning
                )
            }
            outcome
        }
    }

    /** Refreshes remote metadata (AniList, MangaDex, MangaUpdates, Jikan, etc.) for one series. */
    suspend fun refreshSeriesMetadata(seriesKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = readingDao.getSeries(seriesKey) ?: return@runCatching
            val type = ReadingMediaType.fromWire(existing.readingType) ?: ReadingMediaType.MANGA
            val resolved = readingMetadataClient.resolveReading(
                type = type,
                ids = existing.toExternalIds(),
                titleHint = existing.title
            ).getOrNull() ?: return@runCatching
            val merged = mergeIds(existing.toExternalIds(), resolved.ids)
            val ratings = resolved.providerRatings.takeIf { it.isNotEmpty() }
            val artworks = resolved.artworkOptions.takeIf { it.isNotEmpty() }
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
                authorsCsv = dedupePersonNames(resolved.authors).takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing.authorsCsv,
                artistsCsv = dedupePersonNames(resolved.artists).takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing.artistsCsv,
                publishersCsv = resolved.publishers.takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing.publishersCsv,
                genresCsv = resolved.genres.takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing.genresCsv,
                tagsCsv = resolved.tags.takeIf { it.isNotEmpty() }?.joinToString("|") ?: existing.tagsCsv,
                status = resolved.status ?: existing.status,
                chaptersCount = resolved.chaptersCount ?: existing.chaptersCount,
                volumesCount = resolved.volumesCount ?: existing.volumesCount,
                rating = resolved.rating ?: existing.rating,
                providerRatingsJson = ratings?.let { json.encodeToString(it) } ?: existing.providerRatingsJson,
                artworkOptionsJson = artworks?.let { json.encodeToString(it) } ?: existing.artworkOptionsJson,
                recommendedDirection = (resolved.recommendedDirection ?: ReadingDirection.fromWire(existing.recommendedDirection) ?: type.defaultDirection).wireValue,
                updatedAt = System.currentTimeMillis()
            )
            readingDao.upsertSingleSeries(updated)
            if (resolved.chapterTitles.isNotEmpty()) {
                val existingChapters = readingDao.observeSeriesWithDetails(seriesKey).first()?.chapters.orEmpty()
                val updatedChapters = existingChapters.mapNotNull { ch ->
                    val chKey = normalizeChapterKey(ch.chapterNumber) ?: return@mapNotNull null
                    val apiTitle = resolved.chapterTitles[chKey] ?: return@mapNotNull null
                    if (apiTitle == ch.title) null else ch.copy(title = apiTitle)
                }
                if (updatedChapters.isNotEmpty()) {
                    readingDao.upsertChapters(updatedChapters)
                }
            }
        }
    }

    suspend fun syncAssignedReadingChannels(maxMessagesPerChannel: Int = 2_000): Result<ReadingSyncReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                syncMutex.withLock {
                    var binding = tokenStore.observeBotBinding().first()
                    var channels = binding?.channels.orEmpty()
                        .filter { it.purpose == TelegramChannelPurpose.READINGS }
                    if (channels.isEmpty() && binding != null) {
                        val refreshed = runCatching { telegramGateway.connectBot(binding.bot).getOrNull() }.getOrNull()
                        if (refreshed is BotHandshakeOutcome.Connected) {
                            binding = TelegramBotBinding(bot = refreshed.bot, channels = refreshed.channels)
                            tokenStore.saveBotBinding(binding)
                            channels = refreshed.channels.filter { it.purpose == TelegramChannelPurpose.READINGS }
                        }
                    }
                    if (channels.isEmpty()) {
                        val discovered = telegramGateway.listChats(100).getOrDefault(emptyList())
                            .filter { it.title.contains("readings", ignoreCase = true) }
                            .map { chat ->
                                TelegramAssignedChannel(
                                    chatId = chat.chatId,
                                    purpose = TelegramChannelPurpose.READINGS,
                                    title = chat.title
                                )
                            }
                        if (discovered.isNotEmpty()) {
                            channels = discovered
                        }
                    }
                    if (channels.isEmpty()) {
                        return@withLock ReadingSyncReport(0, 0, 0)
                    }

                    val existingSeriesMap = readingDao.getAllSeries().associateBy { it.seriesKey }
                    val existingLocalPaths = HashMap<Pair<Long, Long>, String?>()
                    val existingPageCounts = HashMap<Pair<Long, Long>, Int?>()
                    val existingChapterTitles = HashMap<Pair<Long, Long>, String?>()
                    val parsedItems = mutableListOf<Pair<ParsedReadingCaption, TelegramCatalogMediaMessage>>()

                    val removedCount = channels.sumOf { channel ->
                        val scan = telegramGateway.scanChatMediaHistory(channel.chatId, maxMessagesPerChannel)
                            .getOrElse { err ->
                                Timber.w(err, "Skipping readings channel scan for chat=%d", channel.chatId)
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
                                    existing = existingSeriesMap[seriesKey]
                                )
                            }
                        }.awaitAll()
                    }
                    val seriesEntities = builtResults.map { it.entity }
                    val chapterTitlesBySeries = builtResults.associate { it.entity.seriesKey to it.chapterTitles }

                    val chapterEntities = grouped.flatMap { (seriesKey, items) ->
                        val now = System.currentTimeMillis()
                        val seenKeys = HashSet<String>()
                        val apiTitles = chapterTitlesBySeries[seriesKey].orEmpty()
                        items.mapNotNull { (parsed, msg) ->
                            var chapterKey = parsed.chapterKey(seriesKey)
                            if (!seenKeys.add(chapterKey)) {
                                chapterKey = "$chapterKey#${msg.messageId}"
                            }
                            val msgPair = msg.chatId to msg.messageId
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
                    readingDao.deleteChaptersNotInChats(channels.map { it.chatId })
                    readingDao.deleteOrphanSeries()

                    ReadingSyncReport(
                        syncedSeries = seriesEntities.size,
                        syncedChapters = chapterEntities.size,
                        removedChapters = removedCount
                    )
                }
            }
        }

    suspend fun ensureChapterReady(chapterKey: String): Result<ExtractedChapterPages> =
        withContext(Dispatchers.IO) {
            runCatching {
                val chapter = readingDao.getChapter(chapterKey)
                    ?: error("Chapter not found: $chapterKey")
                var path = chapter.localPath?.takeIf { File(it).exists() }
                if (path == null) {
                    path = telegramGateway.ensureLocalFile(
                        fileId = chapter.telegramFileId,
                        chatId = chapter.telegramChatId,
                        messageId = chapter.telegramMessageId
                    ).getOrThrow()
                }
                val extracted = CbzArchiveHelper.extractChapterPages(context, path, chapterKey).getOrThrow()
                readingDao.updateChapterLocalPath(chapterKey, path, extracted.pageFiles.size)
                backfillSeriesFromInfoXmlIfMissing(chapter.seriesKey, extracted.infoXml)
                CbzArchiveHelper.pruneCache(context)
                extracted
            }
        }

    suspend fun downloadChapterOffline(chapterKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val chapter = readingDao.getChapter(chapterKey)
                ?: error("Chapter not found: $chapterKey")
            chapter.localPath?.takeIf { File(it).exists() }?.let { return@runCatching it }
            val path = telegramGateway.ensureLocalFile(
                fileId = chapter.telegramFileId,
                chatId = chapter.telegramChatId,
                messageId = chapter.telegramMessageId
            ).getOrThrow()
            val pageCount = CbzArchiveHelper.inspectPageCountAndInfo(path)?.first
            readingDao.updateChapterLocalPath(chapterKey, path, pageCount)
            path
        }
    }

    suspend fun removeOfflineDownload(chapterKey: String) = withContext(Dispatchers.IO) {
        val chapter = readingDao.getChapter(chapterKey) ?: return@withContext
        chapter.localPath?.let { p -> runCatching { File(p).delete() } }
        readingDao.updateChapterLocalPath(chapterKey, null, chapter.pageCount)
    }

    suspend fun removeSeriesDownloads(seriesKey: String): Int = withContext(Dispatchers.IO) {
        val series = readingDao.observeSeriesWithDetails(seriesKey).first() ?: return@withContext 0
        var removed = 0
        series.chapters.forEach { ch ->
            val path = ch.localPath
            if (!path.isNullOrBlank()) {
                runCatching { File(path).delete() }
                readingDao.updateChapterLocalPath(ch.chapterKey, null, ch.pageCount)
                removed++
            }
        }
        removed
    }

    suspend fun updateSeriesArtwork(seriesKey: String, kind: MediaArtworkKind, url: String?) =
        withContext(Dispatchers.IO) {
            val existing = readingDao.getSeries(seriesKey) ?: return@withContext
            val cleanUrl = url?.trim()?.takeIf { it.isNotBlank() }
            val updated = when (kind) {
                MediaArtworkKind.POSTER, MediaArtworkKind.THUMB, MediaArtworkKind.LOGO ->
                    existing.copy(coverUrl = cleanUrl, updatedAt = System.currentTimeMillis())
                MediaArtworkKind.BANNER, MediaArtworkKind.BACKDROP ->
                    existing.copy(bannerUrl = cleanUrl, updatedAt = System.currentTimeMillis())
            }
            readingDao.upsertSingleSeries(updated)
        }

    suspend fun updateReadingProgress(
        seriesKey: String,
        chapterKey: String,
        currentPage: Int,
        totalPages: Int
    ) = withContext(Dispatchers.IO) {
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
                lastReadAt = System.currentTimeMillis()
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
        withContext(Dispatchers.IO) {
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
                    lastReadAt = System.currentTimeMillis()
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

    suspend fun toggleLibrary(seriesKey: String) = withContext(Dispatchers.IO) {
        val series = readingDao.getSeries(seriesKey) ?: return@withContext
        val next = !series.isInLibrary
        readingDao.setSeriesInLibrary(seriesKey, next)
        val type = ReadingMediaType.fromWire(series.readingType) ?: ReadingMediaType.MANGA
        scrobbleCoordinator.syncReadingPlanAcrossConnected(type, series.toExternalIds(), planned = next)
    }

    suspend fun toggleFavorite(seriesKey: String) = withContext(Dispatchers.IO) {
        val series = readingDao.getSeries(seriesKey) ?: return@withContext
        readingDao.setSeriesFavorite(seriesKey, !series.isFavorite)
    }

    suspend fun setUserRating(seriesKey: String, ratingOutOfTen: Int?) = withContext(Dispatchers.IO) {
        val series = readingDao.getSeries(seriesKey) ?: return@withContext
        readingDao.setSeriesUserRating(seriesKey, ratingOutOfTen)
        val type = ReadingMediaType.fromWire(series.readingType) ?: ReadingMediaType.MANGA
        scrobbleCoordinator.pushReadingRatingAcrossConnected(type, series.toExternalIds(), ratingOutOfTen)
    }

    suspend fun setDirectionOverride(seriesKey: String, direction: ReadingDirection) =
        withContext(Dispatchers.IO) {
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
        forceMetadataRefresh: Boolean = false
    ): BuiltSeriesResult {
        val firstParsed = items.first().first
        var mergedIds = firstParsed.ids
        items.drop(1).forEach { (p, _) -> mergedIds = mergeIds(mergedIds, p.ids) }
        val inferredName = inferTitleFromFileName(items.first().second.fileName)
        val fallbackTitle = inferredName.ifBlank { firstParsed.title ?: items.first().second.fileName }
        val now = System.currentTimeMillis()
        val hasRecentMetadata = !forceMetadataRefresh &&
            existing != null &&
            !existing.coverUrl.isNullOrBlank() &&
            existing.providerRatingsJson.isNotBlank() &&
            (now - existing.updatedAt) < 6 * 3_600_000L
        val resolved: ResolvedReadingMetadata? = if (hasRecentMetadata) {
            null
        } else {
            runCatching {
                readingMetadataClient.resolveReading(firstParsed.type, mergedIds, fallbackTitle).getOrNull()
            }.getOrNull()
        }

        val finalIds = mergeIds(mergedIds, resolved?.ids)
        val existingRatings = decodeRatings(existing?.providerRatingsJson)
        val ratings = resolved?.providerRatings?.takeIf { it.isNotEmpty() } ?: existingRatings
        val artworks = resolved?.artworkOptions?.takeIf { it.isNotEmpty() }
            ?: decodeArtworks(existing?.artworkOptionsJson)

        val resolvedAuthors = resolved?.authors?.let(::dedupePersonNames).orEmpty()
        val resolvedArtists = resolved?.artists?.let(::dedupePersonNames).orEmpty()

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
            providerRatingsJson = if (ratings.isNotEmpty()) json.encodeToString(ratings) else existing?.providerRatingsJson.orEmpty(),
            artworkOptionsJson = if (artworks.isNotEmpty()) json.encodeToString(artworks) else existing?.artworkOptionsJson.orEmpty(),
            recommendedDirection = (resolved?.recommendedDirection ?: firstParsed.direction).wireValue,
            userDirectionOverride = existing?.userDirectionOverride,
            isInLibrary = existing?.isInLibrary ?: false,
            isFavorite = existing?.isFavorite ?: false,
            userRating = existing?.userRating,
            updatedAt = now
        )
        return BuiltSeriesResult(
            entity = entity,
            chapterTitles = resolved?.chapterTitles.orEmpty()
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

    private fun mergeIds(base: MediaExternalIds, extra: MediaExternalIds?): MediaExternalIds {
        if (extra == null) return base
        return base.copy(
            anilist = base.anilist ?: extra.anilist,
            mal = base.mal ?: extra.mal,
            kitsu = base.kitsu ?: extra.kitsu,
            mu = base.mu ?: extra.mu,
            md = base.md ?: extra.md,
            cv = base.cv ?: extra.cv,
            metron = base.metron ?: extra.metron,
            nu = base.nu ?: extra.nu,
            shikimori = base.shikimori ?: extra.shikimori,
            bangumi = base.bangumi ?: extra.bangumi,
            isbn = base.isbn ?: extra.isbn,
            ol = base.ol ?: extra.ol
        )
    }

    private fun ReadingSeriesEntity.toExternalIds(): MediaExternalIds = MediaExternalIds(
        anilist = anilistId,
        mal = malId,
        kitsu = kitsuId,
        mu = muId,
        md = mdId,
        cv = cvId,
        metron = metronId,
        nu = nuId,
        shikimori = shikimoriId,
        bangumi = bangumiId,
        isbn = isbn,
        ol = olId
    )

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
            authors = dedupePersonNames(series.authorsCsv.split('|').filter { it.isNotBlank() }),
            artists = dedupePersonNames(series.artistsCsv.split('|').filter { it.isNotBlank() }),
            publishers = series.publishersCsv.split('|').filter { it.isNotBlank() },
            genres = series.genresCsv.split('|').filter { it.isNotBlank() },
            tags = series.tagsCsv.split('|').filter { it.isNotBlank() },
            providerRatings = decodeRatings(series.providerRatingsJson),
            artworkOptions = decodeArtworks(series.artworkOptionsJson),
            effectiveDirection = direction,
            chapters = sortedChapters,
            downloadedCount = sortedChapters.count { it.isDownloaded },
            readChaptersCount = sortedChapters.count { it.progress?.isRead == true },
            totalChaptersCount = sortedChapters.size,
            latestProgress = progress.maxByOrNull { it.lastReadAt }
        )
    }

    private fun dedupePersonNames(names: List<String>): List<String> {
        if (names.isEmpty()) return emptyList()
        val chosenByKey = LinkedHashMap<String, String>()
        for (raw in names) {
            val cleaned = raw.replace(Regex("\\s+"), " ").trim()
            if (cleaned.isBlank()) continue
            val tokens = cleaned
                .lowercase(Locale.ROOT)
                .replace(",", " ")
                .replace(".", " ")
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .sorted()
            if (tokens.isEmpty()) continue
            val key = tokens.joinToString(" ")
            val current = chosenByKey[key]
            if (current == null || creatorPreferenceScore(cleaned) > creatorPreferenceScore(current)) {
                chosenByKey[key] = cleaned
            }
        }
        return chosenByKey.values.toList()
    }

    private fun creatorPreferenceScore(name: String): Int {
        val hasLower = name.any { it.isLowerCase() }
        val hasUpper = name.any { it.isUpperCase() }
        val mixedCase = if (hasLower && hasUpper) 2 else 0
        val noComma = if (!name.contains(',')) 1 else 0
        return mixedCase + noComma
    }

    private fun decodeRatings(raw: String?): List<MediaProviderRating> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<MediaProviderRating>>(raw) }.getOrDefault(emptyList())

    private fun decodeArtworks(raw: String?): List<MediaArtworkOption> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<MediaArtworkOption>>(raw) }.getOrDefault(emptyList())
}
