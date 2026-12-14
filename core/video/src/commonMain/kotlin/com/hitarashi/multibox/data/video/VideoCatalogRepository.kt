package com.hitarashi.multibox.data.video

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.model.media.ExpectedCatalogSequence
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExpectedEpisode
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMerger
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import com.hitarashi.multibox.core.model.media.MediaSegment
import com.hitarashi.multibox.core.model.media.MediaStreamCaptionParser
import com.hitarashi.multibox.core.model.media.MediaStreamKind
import com.hitarashi.multibox.core.model.media.ParsedMediaCaption
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.MediaCatalogMappers
import com.hitarashi.multibox.data.database.MediaEpisodeEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.MediaTitleWithEpisodesRelation
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.database.VideoListEntity
import com.hitarashi.multibox.data.database.VideoListItemEntity
import com.hitarashi.multibox.data.database.lookupTokens
import com.hitarashi.multibox.data.database.toExternalIds
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.telegram.TelegramBotBindingStore
import com.hitarashi.multibox.data.telegram.TelegramPageScanOutcome
import com.hitarashi.multibox.utils.MetadataOnDemandCoordinator
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

data class VideoSyncReport(
    val scannedChannels: Int,
    val scannedMessages: Int,
    val parsedStreams: Int,
    val resolvedTitles: Int,
    val removedStreams: Int = 0
)

data class VideoPostNotificationSummary(
    val title: String,
    val body: String,
    val largeIconUrl: String?,
    val bigPictureUrl: String?,
    val titleKey: String? = null,
    val episodeKey: String? = null,
    val isMovie: Boolean = false
)

data class ResolvedPlaybackBundle(
    val episodeKey: String,
    val videoStream: TelegramMediaStreamEntity,
    val audioStream: TelegramMediaStreamEntity?,
    val subtitleStream: TelegramMediaStreamEntity?
)

data class StreamTrackPresentation(
    val primaryLabel: String,
    val supportingText: String? = null,
    val sizeLabel: String? = null,
    val isSecondary: Boolean = false
)

data class MediaEpisodeGroup(
    val episode: MediaEpisodeEntity,
    val videoStreams: List<TelegramMediaStreamEntity>,
    val audioStreams: List<TelegramMediaStreamEntity>,
    val subtitleStreams: List<TelegramMediaStreamEntity>,
    val progress: MediaWatchProgressEntity?
)

data class VideoListSummary(
    val listKey: String,
    val name: String,
    val mediaTypeScope: String,
    val titleKeys: List<String>,
    val updatedAt: Long
)

data class MediaSeasonSummary(
    val seasonNumber: Int,
    val label: String,
    val customName: String? = null,
    val overview: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val airDate: String? = null,
    val averageEpisodeRating: Float? = null,
    val providerRatings: List<MediaProviderRating> = emptyList(),
    val artworkOptions: List<MediaArtworkOption> = emptyList(),
    val episodes: List<MediaEpisodeGroup>,
    val extras: List<MediaEpisodeGroup>,
    val isMissing: Boolean = false,
    val expectedEpisodeCount: Int = 0,
    val missingEpisodeCount: Int = 0
) {
    val episodeCount: Int get() = episodes.size
    val unwatchedCount: Int get() = episodes.count { it.progress?.isWatched != true }
    val allWatched: Boolean get() = !isMissing && episodes.isNotEmpty() && unwatchedCount == 0
    val badgeCount: Int
        get() = when {
            isMissing -> 0
            episodes.isNotEmpty() -> unwatchedCount
            else -> extras.size
        }
    val primaryEpisode: MediaEpisodeGroup?
        get() = nextUpInSeason() ?: episodes.firstOrNull()

    fun nextUpInSeason(): MediaEpisodeGroup? {
        if (episodes.isEmpty()) return null
        val sorted = episodes.sortedBy { it.episode.episodeNumber }
        val inProgress = sorted
            .filter { p ->
                val prog = p.progress
                prog != null && !prog.isWatched && prog.positionMs > 0L
            }
            .maxByOrNull { it.progress?.lastWatchedAt ?: 0L }
        if (inProgress != null) return inProgress

        val lastWatched = sorted
            .filter { it.progress?.isWatched == true }
            .maxWithOrNull(
                compareBy<MediaEpisodeGroup> { it.progress?.lastWatchedAt ?: 0L }
                    .thenBy { it.episode.episodeNumber }
            ) ?: return sorted.firstOrNull()
        val idx = sorted.indexOfFirst { it.episode.episodeKey == lastWatched.episode.episodeKey }
        return if (idx >= 0 && idx + 1 < sorted.size) sorted[idx + 1] else sorted.firstOrNull()
    }
}

data class MediaTitleWithStreams(
    val title: MediaTitleEntity,
    val genres: List<String>,
    val providerRatings: List<MediaProviderRating> = emptyList(),
    val artworkOptions: List<MediaArtworkOption> = emptyList(),
    val seasonsMetadata: List<MediaSeasonMetadata> = emptyList(),
    val episodes: List<MediaEpisodeGroup>,
    val extras: List<MediaEpisodeGroup> = emptyList(),
    val latestProgress: MediaWatchProgressEntity?,
    val isAvailableInLibrary: Boolean = true
) {
    @OptIn(ExperimentalTime::class)
    fun buildSeasonSummaries(todayIso: String = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()): List<MediaSeasonSummary> {
        if (title.mediaType == VideoMediaType.MOVIE.wireValue) return emptyList()
        val seasonMetaByNumber = seasonsMetadata.associateBy { it.seasonNumber }
        val episodesBySeason = episodes.groupBy { it.episode.seasonNumber }
        val extrasBySeason = extras.groupBy { it.episode.seasonNumber }
        val uploadedKeys = episodesBySeason.keys + extrasBySeason.keys
        val maxUploadedPositiveSeason = episodesBySeason.keys.filter { it >= 1 }.maxOrNull() ?: 0

        val apiPositiveSeasons = seasonsMetadata
            .asSequence()
            .filter { it.seasonNumber >= 1 }
            .filter { meta ->
                val metaAir = meta.airDate
                meta.seasonNumber in uploadedKeys ||
                    meta.seasonNumber < maxUploadedPositiveSeason ||
                    (meta.episodeCount ?: 0) > 0 ||
                    meta.episodes.any { ep ->
                        val epAir = ep.airDate
                        epAir.isNullOrBlank() || epAir <= todayIso
                    } ||
                    (!metaAir.isNullOrBlank() && metaAir <= todayIso)
            }
            .map { it.seasonNumber }
            .toSet()

        val gapPositiveSeasons = if (maxUploadedPositiveSeason >= 2) {
            (1 until maxUploadedPositiveSeason).filter { it !in uploadedKeys }
        } else {
            emptyList()
        }

        val seasonNumbers = (uploadedKeys + apiPositiveSeasons + gapPositiveSeasons)
            .distinct()
            .sortedWith(compareBy { if (it == 0) Int.MAX_VALUE else it })

        return seasonNumbers.map { season ->
            val meta = seasonMetaByNumber[season]
            val seasonEpisodes = episodesBySeason[season].orEmpty().sortedBy { it.episode.episodeNumber }
            val seasonExtras = extrasBySeason[season].orEmpty()
            val isMissingWholeSeason = seasonEpisodes.isEmpty() && seasonExtras.isEmpty()
            val display = buildVideoSeasonEpisodeDisplayList(
                seasonNumber = season,
                uploadedEpisodes = seasonEpisodes,
                seasonMeta = meta,
                todayIso = todayIso
            )
            val expectedCount = if (season > 0) {
                maxOf(
                    display.missingCount + seasonEpisodes.size,
                    meta?.episodeCount ?: 0
                )
            } else {
                seasonEpisodes.size
            }
            val ratedEps = seasonEpisodes.mapNotNull { it.episode.rating?.takeIf { r -> r > 0f } }
            val avgEpRating = if (ratedEps.isNotEmpty()) ratedEps.sum() / ratedEps.size.toFloat() else null
            val effectiveRating = meta?.rating?.takeIf { it > 0f } ?: avgEpRating
            val seasonArtworks = buildList {
                meta?.artworkOptions?.let(::addAll)
                meta?.posterUrl?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "Season", it)) }
                meta?.bannerUrl?.let { add(MediaArtworkOption(MediaArtworkKind.BANNER, "Season", it)) }
            }.distinctBy { "${it.kind.wireValue}|${it.url}" }
            MediaSeasonSummary(
                seasonNumber = season,
                label = if (season == 0) "Specials" else "Season $season",
                customName = meta?.name?.takeIf { !it.equals("Season $season", ignoreCase = true) },
                overview = meta?.overview,
                posterUrl = meta?.posterUrl ?: title.posterUrl ?: title.backdropUrl,
                bannerUrl = meta?.bannerUrl ?: title.bannerUrl ?: title.backdropUrl ?: title.posterUrl,
                airDate = meta?.airDate ?: seasonEpisodes.firstNotNullOfOrNull { it.episode.airDate },
                averageEpisodeRating = effectiveRating,
                providerRatings = meta?.providerRatings.orEmpty(),
                artworkOptions = seasonArtworks,
                episodes = seasonEpisodes,
                extras = seasonExtras,
                isMissing = isMissingWholeSeason,
                expectedEpisodeCount = expectedCount,
                missingEpisodeCount = display.missingCount
            )
        }
    }

    val nextUpEpisode: MediaEpisodeGroup?
        get() {
            val sorted = episodes.sortedWith(
                compareBy({ it.episode.seasonNumber }, { it.episode.episodeNumber })
            )
            if (sorted.isEmpty()) return null
            val inProgress = episodes
                .filter { p ->
                    val prog = p.progress
                    prog != null && !prog.isWatched && prog.positionMs > 0L
                }
                .maxByOrNull { it.progress?.lastWatchedAt ?: 0L }
            if (inProgress != null) return inProgress

            val lastWatched = episodes
                .filter { it.progress?.isWatched == true }
                .maxWithOrNull(
                    compareBy<MediaEpisodeGroup> { it.progress?.lastWatchedAt ?: 0L }
                        .thenBy { it.episode.seasonNumber }
                        .thenBy { it.episode.episodeNumber }
                )
                ?: return sorted.firstOrNull()
            val idx = sorted.indexOfFirst { it.episode.episodeKey == lastWatched.episode.episodeKey }
            return if (idx >= 0 && idx + 1 < sorted.size) sorted[idx + 1] else null
        }
}

sealed interface VideoEpisodeListEntry {
    val stableKey: String
    val episodeNumber: Int

    data class Available(val group: MediaEpisodeGroup) : VideoEpisodeListEntry {
        override val stableKey: String get() = group.episode.episodeKey
        override val episodeNumber: Int get() = group.episode.episodeNumber
    }

    data class Missing(
        val seasonNumber: Int,
        override val episodeNumber: Int,
        val episodeTitle: String? = null,
        val overview: String? = null,
        val stillUrl: String? = null,
        val airDate: String? = null,
        val runtimeMinutes: Int? = null,
        val rating: Float? = null
    ) : VideoEpisodeListEntry {
        override val stableKey: String get() = "missing_s${seasonNumber}_e${episodeNumber}"
    }
}

data class VideoSeasonDisplayResult(
    val allItems: List<VideoEpisodeListEntry>,
    val missingNumbers: List<Int>,
    val missingCount: Int
)

@OptIn(ExperimentalTime::class)
fun buildVideoSeasonEpisodeDisplayList(
    seasonNumber: Int,
    uploadedEpisodes: List<MediaEpisodeGroup>,
    seasonMeta: MediaSeasonMetadata?,
    todayIso: String = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()
): VideoSeasonDisplayResult {
    val sortedUploaded = uploadedEpisodes.sortedBy { it.episode.episodeNumber }
    if (seasonNumber <= 0) {
        return VideoSeasonDisplayResult(
            allItems = sortedUploaded.map { VideoEpisodeListEntry.Available(it) },
            missingNumbers = emptyList(),
            missingCount = 0
        )
    }

    val coveredIntegers = sortedUploaded
        .map { it.episode.episodeNumber }
        .filter { it >= 1 }
        .toHashSet()
    val maxUploadedEp = coveredIntegers.maxOrNull() ?: 0

    val airedApiEpisodesByNum = seasonMeta?.episodes
        .orEmpty()
        .asSequence()
        .filter { ep ->
            val epAir = ep.airDate
            ep.episodeNumber >= 1 && (epAir.isNullOrBlank() || epAir <= todayIso)
        }
        .associateBy { it.episodeNumber }
    val maxApiMetaEp = airedApiEpisodesByNum.keys.maxOrNull() ?: 0
    val apiDeclaredCount = seasonMeta?.episodeCount?.takeIf { it >= 1 } ?: 0
    val apiTargetMax = maxOf(apiDeclaredCount, maxApiMetaEp)

    val missingNumbers = ExpectedCatalogSequence.computeMissingNumbers(
        coveredIntegers = coveredIntegers,
        maxUploadedInt = maxUploadedEp,
        uploadedTotalCount = sortedUploaded.size,
        hasAnyUploaded = sortedUploaded.isNotEmpty(),
        apiTargetMax = apiTargetMax
    )

    val availableEntries = sortedUploaded.map { VideoEpisodeListEntry.Available(it) }
    val missingEntries = missingNumbers.map { epNum ->
        val metaEp = airedApiEpisodesByNum[epNum]
        VideoEpisodeListEntry.Missing(
            seasonNumber = seasonNumber,
            episodeNumber = epNum,
            episodeTitle = metaEp?.episodeTitle,
            overview = metaEp?.overview,
            stillUrl = metaEp?.stillUrl ?: seasonMeta?.bannerUrl ?: seasonMeta?.posterUrl,
            airDate = metaEp?.airDate,
            runtimeMinutes = metaEp?.runtimeMinutes,
            rating = metaEp?.rating
        )
    }

    val ordered = (availableEntries + missingEntries).sortedWith(
        compareBy<VideoEpisodeListEntry> { it.episodeNumber }
            .thenBy { it is VideoEpisodeListEntry.Missing }
    )
    return VideoSeasonDisplayResult(
        allItems = ordered,
        missingNumbers = missingNumbers,
        missingCount = missingNumbers.size
    )
}

@OptIn(ExperimentalAtomicApi::class, ExperimentalTime::class)
class VideoCatalogRepository(
    private val telegramChannelFeedGateway: TelegramChannelFeedGateway,
    private val telegramFileStreamGateway: TelegramFileStreamGateway,
    private val mediaCatalogDao: MediaCatalogDao,
    private val botBindingStore: TelegramBotBindingStore,
    private val metadataClient: MediaMetadataClient,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val scrobbleCoordinator: MediaScrobbleCoordinator,
    private val previewStateStore: VideoPreviewStateStore = VideoPreviewStateStore()
) {
    private val logger = Logger.withTag("VideoCatalog")
    private val syncMutex = Mutex()
    private val metadataCoordinator = MetadataOnDemandCoordinator()

    fun observeCatalogTitles(): Flow<List<MediaTitleWithStreams>> =
        mediaCatalogDao.observeAllTitlesWithDetails().map { relations ->
            relations.map { it.toDomain() }
        }

    fun observeTitle(titleKey: String): Flow<MediaTitleWithStreams?> =
        mediaCatalogDao.observeTitleWithDetails(titleKey).map { it?.toDomain() }

    fun observeTitleOrPreview(titleKey: String): Flow<MediaTitleWithStreams?> =
        previewStateStore.titlePreviews.observeOrPreview(
            key = titleKey,
            localFlow = observeTitle(titleKey),
            hasLocalEntity = { mediaCatalogDao.getTitleByKey(titleKey) != null },
            ensureLoaded = { refreshOnlinePreview(titleKey, force = false) }
        )

    suspend fun searchOnlineTitles(
        query: String,
        type: VideoMediaType? = null
    ): List<MediaSearchHit> = withContext(platformIoDispatcher) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext emptyList()
        metadataClient.searchTitles(clean, type).getOrDefault(emptyList())
    }

    fun cacheOnlinePreviewHit(hit: MediaSearchHit): String =
        previewStateStore.titlePreviews.stageHit(hit)

    suspend fun refreshOnlinePreview(titleKey: String, force: Boolean = true): Result<Unit> =
        withContext(platformIoDispatcher) {
            previewStateStore.titlePreviews.refresh(
                key = titleKey,
                force = force,
                isResolved = { (it.title.metadataFetchedAt) > 0L },
                fetchAndResolve = { hit, existing ->
                    if (hit == null) return@refresh null
                    if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@refresh null
                    val seasonsNeeded = existing?.seasonsMetadata
                        ?.map { it.seasonNumber }
                        ?.filter { it > 0 }
                        ?.toSet()
                        .orEmpty()
                        .ifEmpty { setOf(1) }
                    val meta = metadataClient.resolveMedia(hit.type, hit.ids, seasonsNeeded).getOrNull()
                        ?: return@refresh null
                    previewStateStore.buildPreviewTitleModel(
                        titleKey = titleKey,
                        hit = hit,
                        resolved = meta
                    )
                }
            )
        }

    suspend fun ensureSeasonMetadataLoaded(titleKey: String, seasonNumber: Int): Boolean =
        withContext(platformIoDispatcher) {
            if (titleKey.isBlank() || seasonNumber <= 0) return@withContext false
            if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext false

            val roomEntity = mediaCatalogDao.getTitleByKey(titleKey)
            val previewModel = previewStateStore.titlePreviews.currentModel(titleKey)
            val targetEntity = roomEntity ?: previewModel?.title ?: return@withContext false
            val existingSeasons = roomEntity?.let { MediaCatalogMappers.decodeSeasons(it.seasonsJson) }
                ?: previewModel?.seasonsMetadata.orEmpty()
            if (existingSeasons.firstOrNull { it.seasonNumber == seasonNumber }?.episodes?.isNotEmpty() == true) {
                return@withContext false
            }

            val type = VideoMediaType.fromWire(targetEntity.mediaType) ?: return@withContext false
            if (type == VideoMediaType.MOVIE) return@withContext false
            val ids = targetEntity.toExternalIds()
            val meta = metadataClient.resolveMedia(type, ids, setOf(seasonNumber)).getOrNull()
                ?: return@withContext false
            if (meta.seasons.isEmpty()) return@withContext false

            val mergedSeasons = MediaSeasonMerger.merge(
                layers = listOf(existingSeasons, meta.seasons),
                preferIncomingEpisodes = true
            )

            if (roomEntity != null) {
                mediaCatalogDao.upsertTitlesWithTokens(
                    listOf(roomEntity.copy(seasonsJson = MediaCatalogMappers.encodeSeasons(mergedSeasons)))
                )
            } else if (previewModel != null) {
                previewStateStore.titlePreviews.updateModel(titleKey) { current ->
                    current.copy(
                        title = current.title.copy(seasonsJson = MediaCatalogMappers.encodeSeasons(mergedSeasons)),
                        seasonsMetadata = mergedSeasons
                    )
                }
            }
            true
        }

    suspend fun syncAssignedVideoChannels(maxMessagesPerChannel: Int = 2_000): Result<VideoSyncReport> =
        withContext(platformIoDispatcher) {
            runCatching {
                syncMutex.withLock {
                    val channels = botBindingStore.observeBotBinding().first()?.channels.orEmpty()
                        .filter { it.purpose.isVideoMediaCatalog }
                    if (channels.isEmpty()) {
                        return@withLock VideoSyncReport(0, 0, 0, 0)
                    }

                    var totalMessages = 0
                    val collectedStreams = mutableListOf<Pair<com.hitarashi.multibox.core.model.media.ParsedMediaCaption, TelegramCatalogMediaMessage>>()
                    val existingLocalPaths = HashMap<Pair<Long, Long>, String?>()
                    val removedCount = channels.sumOf { channel ->
                        val scanResult = telegramChannelFeedGateway.scanChatMedia(
                            chatId = channel.chatId,
                            afterMessageId = null,
                            maxMessages = maxMessagesPerChannel
                        )
                            .getOrElse { err ->
                                logger.w(err) { "Skipping video channel scan for chat=${channel.chatId}" }
                                return@sumOf 0
                            }
                        totalMessages += scanResult.messages.size
                        val existingRows = mediaCatalogDao.getStreamsForChat(channel.chatId)
                        existingRows.forEach { row ->
                            existingLocalPaths[row.telegramChatId to row.telegramMessageId] = row.localPath
                        }
                        scanResult.messages.forEach { msg ->
                            val parsed = MediaStreamCaptionParser.parse(msg.caption)
                            if (parsed != null) {
                                collectedStreams += parsed to msg
                            }
                        }
                        if (scanResult.reachedHistoryEnd) {
                            val liveIds = scanResult.messages.mapTo(HashSet()) { it.messageId }
                            val staleIds = existingRows
                                .filter { it.telegramMessageId !in liveIds }
                                .map { it.telegramMessageId }
                            if (staleIds.isNotEmpty()) {
                                mediaCatalogDao.deleteStreamsByMessages(channel.chatId, staleIds)
                            }
                            staleIds.size
                        } else {
                            0
                        }
                    }

                    ingestParsedStreams(collectedStreams, existingLocalPaths)
                    mediaCatalogDao.pruneInvalidAndOrphanRecords(channels.map { it.chatId })
                    val now = Clock.System.now().toEpochMilliseconds()
                    mediaCatalogDao.pruneExpiredPersonProfiles(now - PersonCreditsRepository.PERSON_CACHE_MAX_AGE_MS)
                    if (removedCount > 0) {
                        previewStateStore.markCatalogChanged(now)
                    }

                    val hydrated = hydrateMissingMetadata()
                    VideoSyncReport(
                        scannedChannels = channels.size,
                        scannedMessages = totalMessages,
                        parsedStreams = collectedStreams.size,
                        resolvedTitles = hydrated,
                        removedStreams = removedCount
                    )
                }
            }
        }

    suspend fun syncIncrementalVideoChannels(maxMessagesPerChannel: Int = 2_000): Result<VideoSyncReport> =
        withContext(platformIoDispatcher) {
            runCatching {
                syncMutex.withLock {
                    val channels = botBindingStore.observeBotBinding().first()?.channels.orEmpty()
                        .filter { it.purpose.isVideoMediaCatalog }
                    if (channels.isEmpty()) {
                        return@withLock VideoSyncReport(0, 0, 0, 0)
                    }

                    var totalMessages = 0
                    val collectedStreams = mutableListOf<Pair<com.hitarashi.multibox.core.model.media.ParsedMediaCaption, TelegramCatalogMediaMessage>>()
                    val existingLocalPaths = HashMap<Pair<Long, Long>, String?>()

                    for (channel in channels) {
                        val latestId = mediaCatalogDao.getLatestMessageIdForChat(channel.chatId)?.takeIf { it > 0L }
                        val scanResult = telegramChannelFeedGateway.scanChatMedia(
                            chatId = channel.chatId,
                            afterMessageId = latestId,
                            maxMessages = maxMessagesPerChannel
                        ).getOrElse { err ->
                            logger.w(err) { "Skipping incremental video channel scan for chat=${channel.chatId}" }
                            continue
                        }
                        totalMessages += scanResult.messages.size
                        scanResult.messages.forEach { msg ->
                            val parsed = MediaStreamCaptionParser.parse(msg.caption)
                            if (parsed != null) {
                                collectedStreams += parsed to msg
                            }
                        }
                    }

                    if (collectedStreams.isNotEmpty()) {
                        collectedStreams.groupBy { it.second.chatId }.forEach { (chatId, list) ->
                            val ids = list.map { it.second.messageId }.distinct()
                            ids.chunked(900).forEach { chunk ->
                                mediaCatalogDao.getStreamsByMessages(chatId, chunk).forEach { row ->
                                    existingLocalPaths[row.telegramChatId to row.telegramMessageId] = row.localPath
                                }
                            }
                        }
                        ingestParsedStreams(collectedStreams, existingLocalPaths)
                        mediaCatalogDao.deleteFontStreams()
                        mediaCatalogDao.deleteImageVideoStreams()
                    }
                    val hydrated = hydrateMissingMetadata()
                    VideoSyncReport(
                        scannedChannels = channels.size,
                        scannedMessages = totalMessages,
                        parsedStreams = collectedStreams.size,
                        resolvedTitles = hydrated,
                        removedStreams = 0
                    )
                }
            }
        }

    suspend fun syncVideoChannelPage(
        chatId: Long,
        beforeMessageId: Long? = null,
        afterMessageId: Long? = null,
        pageSize: Int = 400
    ): Result<TelegramPageScanOutcome> = withContext(platformIoDispatcher) {
        runCatching {
            syncMutex.withLock {
                val scanResult = if (beforeMessageId == null) {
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

                val parsedItems = scanResult.messages.mapNotNull { msg ->
                    val parsed = MediaStreamCaptionParser.parse(msg.caption) ?: return@mapNotNull null
                    parsed to msg
                }
                if (parsedItems.isNotEmpty()) {
                    val existingLocalPaths = HashMap<Pair<Long, Long>, String?>(parsedItems.size)
                    val ids = parsedItems.map { it.second.messageId }.distinct()
                    ids.chunked(900).forEach { chunk ->
                        mediaCatalogDao.getStreamsByMessages(chatId, chunk).forEach { row ->
                            existingLocalPaths[row.telegramChatId to row.telegramMessageId] = row.localPath
                        }
                    }
                    ingestParsedStreams(parsedItems, existingLocalPaths)
                    mediaCatalogDao.deleteFontStreams()
                    mediaCatalogDao.deleteImageVideoStreams()
                }
                TelegramPageScanOutcome(
                    scannedMessages = scanResult.messages.size,
                    parsedItems = parsedItems.size,
                    oldestScannedMessageId = scanResult.oldestScannedMessageId,
                    newestScannedMessageId = scanResult.messages.maxOfOrNull { it.messageId },
                    reachedHistoryEnd = scanResult.reachedHistoryEnd
                )
            }
        }
    }

    suspend fun finalizeBackfillCleanup(activeChatIds: List<Long>) = withContext(platformIoDispatcher) {
        syncMutex.withLock {
            mediaCatalogDao.pruneInvalidAndOrphanRecords(activeChatIds)
            val now = Clock.System.now().toEpochMilliseconds()
            mediaCatalogDao.pruneExpiredPersonProfiles(now - PersonCreditsRepository.PERSON_CACHE_MAX_AGE_MS)
        }
    }

    suspend fun clearRemoteIndex() = withContext(platformIoDispatcher) {
        syncMutex.withLock {
            mediaCatalogDao.clearRemoteIndex()
            previewStateStore.titlePreviews.clear()
            previewStateStore.onlinePreviewCreditsFlow.value = emptyMap()
            previewStateStore.markCatalogChanged()
        }
    }

    suspend fun ingestIncomingMediaMessages(
        messages: List<TelegramCatalogMediaMessage>
    ): Result<Int> = withContext(platformIoDispatcher) {
        runCatching {
            val parsedStreams = messages.mapNotNull { msg ->
                val parsed = MediaStreamCaptionParser.parse(msg.caption) ?: return@mapNotNull null
                parsed to msg
            }
            if (parsedStreams.isEmpty()) return@runCatching 0
            syncMutex.withLock {
                val existingLocalPaths = HashMap<Pair<Long, Long>, String?>()
                parsedStreams.groupBy { it.second.chatId }.forEach { (chatId, list) ->
                    list.map { it.second.messageId }.distinct().chunked(900).forEach { chunk ->
                        mediaCatalogDao.getStreamsByMessages(chatId, chunk).forEach { row ->
                            existingLocalPaths[row.telegramChatId to row.telegramMessageId] = row.localPath
                        }
                    }
                }
                ingestParsedStreams(parsedStreams, existingLocalPaths)
                mediaCatalogDao.deleteFontStreams()
                mediaCatalogDao.deleteImageVideoStreams()
                hydrateMissingMetadata()
                parsedStreams.size
            }
        }
    }

    suspend fun applyChannelMutation(mutation: TelegramChannelMutation) = withContext(platformIoDispatcher) {
        syncMutex.withLock {
            when (mutation) {
                is TelegramChannelMutation.Deleted -> {
                    if (mutation.messageIds.isNotEmpty()) {
                        mediaCatalogDao.deleteStreamsByMessagesAndPrune(mutation.chatId, mutation.messageIds)
                        previewStateStore.markCatalogChanged()
                    }
                }
                is TelegramChannelMutation.Edited -> {
                    val media = mutation.mediaMessage
                    val parsed = media?.let { MediaStreamCaptionParser.parse(it.caption) }
                    if (media == null || parsed == null) {
                        mediaCatalogDao.deleteStreamsByMessagesAndPrune(mutation.chatId, listOf(mutation.messageId))
                        previewStateStore.markCatalogChanged()
                    } else {
                        val existing = mediaCatalogDao
                            .getStreamsByMessages(mutation.chatId, listOf(mutation.messageId))
                            .associate { (it.telegramChatId to it.telegramMessageId) to it.localPath }
                        ingestParsedStreams(listOf(parsed to media), existing)
                        hydrateMissingMetadata()
                    }
                }
            }
        }
    }

    suspend fun hydrateMissingMetadata(): Int = hydrateMissingMetadata(concurrency = 5)

    suspend fun hydrateMissingMetadata(
        concurrency: Int = 5,
        limit: Int = Int.MAX_VALUE,
        onProgress: suspend (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(platformIoDispatcher) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext 0
        val corrupted = runCatching { mediaCatalogDao.getAllTitles() }.getOrDefault(emptyList())
            .mapNotNull { row -> repairCorruptedCanonicalEntityOrNull(row) }
        if (corrupted.isNotEmpty()) {
            runCatching {
                mediaCatalogDao.upsertTitlesWithTokens(corrupted)
                corrupted.forEach { mediaCatalogDao.deleteCreditsCacheForTitle(it.titleKey) }
            }
        }
        val pending = mediaCatalogDao.getTitlesPendingMetadata()
        if (pending.isEmpty()) return@withContext 0

        val nowMs = Clock.System.now().toEpochMilliseconds()
        val limitedKeys = pending.asSequence().take(limit).map { it.titleKey }.toList()
        val eligibleKeys = metadataCoordinator.claimEligible(limitedKeys, nowMs)
        if (eligibleKeys.isEmpty()) return@withContext 0

        val eligibleSet = eligibleKeys.toHashSet()
        val targets = pending.filter { it.titleKey in eligibleSet }
        val total = targets.size
        val semaphore = Semaphore(concurrency.coerceIn(1, 8))
        val completed = AtomicInt(0)
        val updatedCount = AtomicInt(0)
        onProgress(0, total)

        try {
            coroutineScope {
                targets.map { entity ->
                    async {
                        semaphore.withPermit {
                            val ok = runCatching { hydrateTitleEntity(entity) }.getOrDefault(false)
                            if (ok) {
                                metadataCoordinator.markSucceeded(entity.titleKey)
                                updatedCount.incrementAndFetch()
                            } else {
                                metadataCoordinator.markFailed(
                                    entity.titleKey,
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
     * Hydrates only visible/about-to-be-visible Watch titles (`metadataFetchedAt == 0L`) on demand,
     * with single-flight deduplication and cooldowns on unresolved lookups.
     */
    suspend fun hydrateTitlesOnDemand(
        titleKeys: Collection<String>,
        concurrency: Int = 3
    ): Int = withContext(platformIoDispatcher) {
        if (titleKeys.isEmpty() || userPreferencesRepository.offlineModeEnabledFlow.first()) {
            return@withContext 0
        }
        val distinctKeys = titleKeys.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()
        if (distinctKeys.isEmpty()) return@withContext 0

        val nowMs = Clock.System.now().toEpochMilliseconds()
        val claimed = metadataCoordinator.claimEligible(distinctKeys, nowMs)
        if (claimed.isEmpty()) return@withContext 0

        val semaphore = Semaphore(concurrency.coerceIn(1, 5))
        val updatedCount = AtomicInt(0)
        try {
            coroutineScope {
                claimed.map { key ->
                    async {
                        semaphore.withPermit {
                            val entity = mediaCatalogDao.getTitleByKey(key)
                            if (entity == null || (entity.metadataFetchedAt > 0L && !entity.posterUrl.isNullOrBlank())) {
                                metadataCoordinator.markSucceeded(key)
                                return@withPermit
                            }
                            val ok = runCatching { hydrateTitleEntity(entity) }.getOrDefault(false)
                            if (ok) {
                                metadataCoordinator.markSucceeded(key)
                                updatedCount.incrementAndFetch()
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
        updatedCount.load()
    }

    suspend fun refreshTitleMetadata(titleKey: String): Boolean = withContext(platformIoDispatcher) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext false
        val raw = mediaCatalogDao.getTitleByKey(titleKey) ?: return@withContext false
        val entity = repairCorruptedCanonicalEntityOrNull(raw) ?: raw
        runCatching { mediaCatalogDao.deleteCreditsCacheForTitle(titleKey) }
        hydrateTitleEntity(entity)
    }

    suspend fun ensureLatestEnrichment(titleKey: String): Boolean = withContext(platformIoDispatcher) {
        if (titleKey.isBlank() || userPreferencesRepository.offlineModeEnabledFlow.first()) {
            return@withContext false
        }
        val raw = mediaCatalogDao.getTitleByKey(titleKey) ?: return@withContext false
        val repaired = repairCorruptedCanonicalEntityOrNull(raw)
        if (repaired != null) {
            runCatching { mediaCatalogDao.deleteCreditsCacheForTitle(titleKey) }
        }
        if (repaired == null && userPreferencesRepository.isTitleEnrichedAtLatest(titleKey)) {
            return@withContext false
        }
        hydrateTitleEntity(repaired ?: raw)
    }

    private fun repairCorruptedCanonicalEntityOrNull(entity: MediaTitleEntity): MediaTitleEntity? {
        if (!entity.titleKey.startsWith("anilist:")) return null
        val canonicalAni = entity.titleKey.removePrefix("anilist:").trim()
        if (canonicalAni.isEmpty() || entity.anilistId.isNullOrBlank() || entity.anilistId == canonicalAni) {
            return null
        }
        return entity.copy(
            originalTitle = null,
            overview = null,
            releaseYear = null,
            endYear = null,
            posterUrl = null,
            backdropUrl = null,
            bannerUrl = null,
            logoUrl = null,
            thumbUrl = null,
            genresJson = "[]",
            rating = null,
            ratingsJson = "[]",
            artworkOptionsJson = "[]",
            seasonsJson = "[]",
            status = null,
            totalEpisodes = null,
            tmdbId = null,
            imdbId = null,
            anilistId = canonicalAni,
            malId = null,
            tvdbId = null,
            kitsuId = null,
            shikimoriId = null,
            bangumiId = null,
            metadataFetchedAt = 0L
        )
    }

    private suspend fun hydrateTitleEntity(rawEntity: MediaTitleEntity): Boolean {
        val entity = repairCorruptedCanonicalEntityOrNull(rawEntity) ?: rawEntity
        val now = System.currentTimeMillis()
        val type = VideoMediaType.fromWire(entity.mediaType) ?: return false
        val ids = entity.toExternalIds()
        val existingEpisodes = mediaCatalogDao.getEpisodesForTitle(entity.titleKey)
        val seasonsNeeded = existingEpisodes
            .map { it.seasonNumber }
            .filter { it >= 0 }
            .ifEmpty { listOf(1) }
            .toSet()

        val meta = metadataClient.resolveMedia(type, ids, seasonsNeeded).getOrNull() ?: return false
        val metaIds = MediaExternalIds(
            tmdb = meta.tmdbId,
            imdb = meta.imdbId,
            anilist = meta.anilistId,
            mal = meta.malId,
            tvdb = meta.tvdbId
        )
        val mergedIds = ids.mergeWith(metaIds)
        val updatedTitle = entity.copy(
            title = meta.title,
            originalTitle = meta.originalTitle ?: entity.originalTitle,
            overview = meta.overview ?: entity.overview,
            releaseYear = meta.releaseYear ?: entity.releaseYear,
            endYear = meta.endYear ?: entity.endYear,
            posterUrl = meta.posterUrl ?: entity.posterUrl,
            backdropUrl = meta.backdropUrl ?: entity.backdropUrl,
            bannerUrl = entity.bannerUrl ?: meta.bannerUrl,
            logoUrl = entity.logoUrl ?: meta.logoUrl,
            thumbUrl = entity.thumbUrl ?: meta.thumbUrl,
            genresJson = MediaCatalogMappers.encodeGenres(meta.genres),
            rating = meta.rating ?: entity.rating,
            ratingsJson = MediaCatalogMappers.encodeProviderRatings(meta.providerRatings),
            artworkOptionsJson = MediaCatalogMappers.encodeArtworkOptions(meta.artworkOptions),
            seasonsJson = MediaCatalogMappers.encodeSeasons(meta.seasons),
            status = meta.status ?: entity.status,
            totalEpisodes = meta.totalEpisodes ?: entity.totalEpisodes,
            tmdbId = mergedIds.tmdb,
            imdbId = mergedIds.imdb,
            anilistId = mergedIds.anilist,
            malId = mergedIds.mal,
            tvdbId = mergedIds.tvdb,
            kitsuId = mergedIds.kitsu,
            shikimoriId = mergedIds.shikimori,
            bangumiId = mergedIds.bangumi,
            metadataFetchedAt = now,
            updatedAt = maxOf(entity.updatedAt, now)
        )
        mediaCatalogDao.upsertTitlesWithTokens(listOf(updatedTitle))
        if (entity.metadataFetchedAt == 0L) {
            previewStateStore.markCatalogChanged(now)
        }

        if (type == VideoMediaType.MOVIE) {
            val movieThumb = meta.backdropUrl ?: meta.posterUrl
            val updatedMovies = existingEpisodes
                .filterNot { it.isExtra }
                .map { epEntity ->
                    val resolvedTitle = if (
                        epEntity.episodeTitle.isNullOrBlank() ||
                        epEntity.episodeTitle == entity.title
                    ) {
                        updatedTitle.title
                    } else {
                        epEntity.episodeTitle
                    }
                    epEntity.copy(
                        episodeTitle = resolvedTitle,
                        overview = meta.overview ?: epEntity.overview,
                        stillUrl = epEntity.stillUrl ?: movieThumb,
                        airDate = epEntity.airDate ?: meta.releaseYear?.toString(),
                        metadataFetchedAt = now
                    )
                }
            if (updatedMovies.isNotEmpty()) {
                mediaCatalogDao.upsertEpisodes(updatedMovies)
            }
        } else if (meta.episodes.isNotEmpty()) {
            val metaByPair = meta.episodes.associateBy { it.seasonNumber to it.episodeNumber }
            val updatedEpisodes = existingEpisodes
                .filterNot { it.isExtra }
                .mapNotNull { epEntity ->
                    val epMeta = metaByPair[epEntity.seasonNumber to epEntity.episodeNumber] ?: return@mapNotNull null
                epEntity.copy(
                    episodeTitle = epMeta.episodeTitle ?: epEntity.episodeTitle,
                    overview = epMeta.overview ?: epEntity.overview,
                    stillUrl = epMeta.stillUrl ?: epEntity.stillUrl,
                    airDate = epMeta.airDate ?: epEntity.airDate,
                    runtimeMinutes = epMeta.runtimeMinutes ?: epEntity.runtimeMinutes,
                    rating = epMeta.rating ?: epEntity.rating,
                    metadataFetchedAt = now
                )
            }
            if (updatedEpisodes.isNotEmpty()) {
                mediaCatalogDao.upsertEpisodes(updatedEpisodes)
            }
        }
        userPreferencesRepository.markTitleEnrichedAtLatest(entity.titleKey)
        return true
    }

    suspend fun toggleTitleFavorite(titleKey: String, favorite: Boolean) = withContext(platformIoDispatcher) {
        mediaCatalogDao.setTitleFavorite(titleKey, favorite)
    }

    suspend fun toggleTitleWatchlist(titleKey: String, watchlist: Boolean) = withContext(platformIoDispatcher) {
        mediaCatalogDao.setTitleWatchlist(titleKey, watchlist)
        val title = mediaCatalogDao.getTitleByKey(titleKey)
        val type = title?.let { VideoMediaType.fromWire(it.mediaType) }
        if (title != null && type != null) {
            val ids = MediaExternalIds(
                tmdb = title.tmdbId,
                imdb = title.imdbId,
                anilist = title.anilistId,
                mal = title.malId,
                tvdb = title.tvdbId
            )
            if (ids.hasAnyId) {
                scrobbleCoordinator.syncWatchlistAcrossConnected(type, ids, watchlist)
            }
        }
    }

    suspend fun toggleEpisodeFavorite(episodeKey: String, favorite: Boolean) = withContext(platformIoDispatcher) {
        mediaCatalogDao.setEpisodeFavorite(episodeKey, favorite)
    }

    suspend fun setSeasonWatched(
        episodesInSeason: List<MediaEpisodeGroup>,
        watched: Boolean
    ) {
        for (episode in episodesInSeason) {
            if ((episode.progress?.isWatched == true) != watched) {
                setEpisodeWatched(episode, watched)
            }
        }
    }

    suspend fun setArtworkSelection(
        titleKey: String,
        kind: MediaArtworkKind,
        url: String?
    ) = withContext(platformIoDispatcher) {
        val entity = mediaCatalogDao.getTitleByKey(titleKey) ?: return@withContext
        val clean = url?.trim()?.takeIf { it.isNotEmpty() }
        mediaCatalogDao.updateTitleArtwork(
            titleKey = titleKey,
            posterUrl = if (kind == MediaArtworkKind.POSTER) clean else entity.posterUrl,
            backdropUrl = if (kind == MediaArtworkKind.BACKDROP) clean else entity.backdropUrl,
            bannerUrl = if (kind == MediaArtworkKind.BANNER) clean else entity.bannerUrl,
            logoUrl = if (kind == MediaArtworkKind.LOGO) clean else entity.logoUrl,
            thumbUrl = if (kind == MediaArtworkKind.THUMB) clean else entity.thumbUrl
        )
    }

    suspend fun setSeasonArtworkSelection(
        titleKey: String,
        seasonNumber: Int,
        kind: MediaArtworkKind,
        url: String?
    ) = withContext(platformIoDispatcher) {
        val entity = mediaCatalogDao.getTitleByKey(titleKey) ?: return@withContext
        val clean = url?.trim()?.takeIf { it.isNotEmpty() }
        val existingSeasons = MediaCatalogMappers.decodeSeasons(entity.seasonsJson).toMutableList()
        val idx = existingSeasons.indexOfFirst { it.seasonNumber == seasonNumber }
        val base = if (idx >= 0) existingSeasons[idx] else MediaSeasonMetadata(seasonNumber = seasonNumber)
        val updatedArtworks = if (clean != null) {
            (listOf(MediaArtworkOption(kind, "Custom", clean)) + base.artworkOptions)
                .distinctBy { "${it.kind.wireValue}|${it.url}" }
        } else {
            base.artworkOptions
        }
        val updatedSeason = base.copy(
            posterUrl = if (kind == MediaArtworkKind.POSTER) clean else base.posterUrl,
            bannerUrl = if (kind == MediaArtworkKind.BANNER || kind == MediaArtworkKind.BACKDROP) clean else base.bannerUrl,
            artworkOptions = updatedArtworks
        )
        if (idx >= 0) existingSeasons[idx] = updatedSeason else existingSeasons.add(updatedSeason)
        mediaCatalogDao.upsertTitlesWithTokens(
            listOf(entity.copy(seasonsJson = MediaCatalogMappers.encodeSeasons(existingSeasons.sortedBy { it.seasonNumber })))
        )
    }

    fun observeVideoLists(): Flow<List<VideoListSummary>> =
        mediaCatalogDao.observeVideoListsWithItems().map { relations ->
            relations.map { rel ->
                VideoListSummary(
                    listKey = rel.list.listKey,
                    name = rel.list.name,
                    mediaTypeScope = rel.list.mediaTypeScope,
                    titleKeys = rel.items.sortedByDescending { it.addedAt }.map { it.titleKey },
                    updatedAt = rel.list.updatedAt
                )
            }
        }

    suspend fun createVideoList(name: String, scope: String = "all"): String = withContext(platformIoDispatcher) {
        val now = Clock.System.now().toEpochMilliseconds()
        val listKey = "vlist_${now}_${name.trim().lowercase().hashCode()}"
        mediaCatalogDao.upsertVideoList(
            VideoListEntity(
                listKey = listKey,
                name = name.trim(),
                mediaTypeScope = scope,
                createdAt = now,
                updatedAt = now
            )
        )
        listKey
    }

    suspend fun addTitleToList(listKey: String, titleKey: String) = withContext(platformIoDispatcher) {
        val now = Clock.System.now().toEpochMilliseconds()
        mediaCatalogDao.addTitleToVideoList(
            VideoListItemEntity(listKey = listKey, titleKey = titleKey, addedAt = now)
        )
    }

    suspend fun removeTitleFromList(listKey: String, titleKey: String) = withContext(platformIoDispatcher) {
        mediaCatalogDao.removeTitleFromVideoList(listKey, titleKey)
    }

    suspend fun deleteVideoList(listKey: String) = withContext(platformIoDispatcher) {
        mediaCatalogDao.clearVideoListItems(listKey)
        mediaCatalogDao.deleteVideoList(listKey)
    }

    suspend fun saveWatchProgress(
        episodeKey: String,
        titleKey: String,
        seasonNumber: Int,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
        preferredVideoQuality: String? = null,
        preferredAudioLang: String? = null,
        preferredSubLang: String? = null
    ) = withContext(platformIoDispatcher) {
        val existing = mediaCatalogDao.getProgressForEpisode(episodeKey)
        val watched = (existing?.isWatched == true) ||
            (durationMs > 0L && positionMs.toFloat() / durationMs.toFloat() >= WATCHED_THRESHOLD_RATIO)
        mediaCatalogDao.upsertWatchProgress(
            MediaWatchProgressEntity(
                episodeKey = episodeKey,
                titleKey = titleKey,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                isWatched = watched,
                lastWatchedAt = Clock.System.now().toEpochMilliseconds(),
                preferredVideoQuality = preferredVideoQuality ?: existing?.preferredVideoQuality,
                preferredAudioLang = preferredAudioLang ?: existing?.preferredAudioLang,
                preferredSubLang = preferredSubLang ?: existing?.preferredSubLang
            )
        )
        val isExtra = mediaCatalogDao.getEpisodeByKey(episodeKey)?.isExtra == true
        if (watched && !isExtra && scrobbleCoordinator != null) {
            val title = mediaCatalogDao.getTitleByKey(titleKey)
            val mediaType = title?.let { VideoMediaType.fromWire(it.mediaType) }
            if (title != null && mediaType != null) {
                scrobbleCoordinator.enqueueScrobble(
                    MediaScrobbleEvent(
                        type = mediaType,
                        ids = MediaExternalIds(
                            tmdb = title.tmdbId,
                            imdb = title.imdbId,
                            anilist = title.anilistId,
                            mal = title.malId,
                            tvdb = title.tvdbId
                        ),
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber,
                        progressPercent = if (durationMs > 0L) {
                            (positionMs.toFloat() / durationMs.toFloat() * 100f).coerceIn(0f, 100f)
                        } else {
                            100f
                        },
                        watchedAtEpochSec = Clock.System.now().toEpochMilliseconds() / 1000L,
                        isCompleted = true
                    )
                )
            }
        }
    }

    suspend fun setEpisodeWatched(
        episodeGroup: MediaEpisodeGroup,
        watched: Boolean
    ) = withContext(platformIoDispatcher) {
        val ep = episodeGroup.episode
        val existing = mediaCatalogDao.getProgressForEpisode(ep.episodeKey)
        val durationMs = existing?.durationMs?.takeIf { it > 0L }
            ?: ((episodeGroup.videoStreams.firstOrNull()?.durationSec ?: 0) * 1_000L)
        if (!watched) {
            mediaCatalogDao.upsertWatchProgress(
                MediaWatchProgressEntity(
                    episodeKey = ep.episodeKey,
                    titleKey = ep.titleKey,
                    seasonNumber = ep.seasonNumber,
                    episodeNumber = ep.episodeNumber,
                    positionMs = 0L,
                    durationMs = durationMs,
                    isWatched = false,
                    lastWatchedAt = existing?.lastWatchedAt ?: 0L,
                    preferredVideoQuality = existing?.preferredVideoQuality,
                    preferredAudioLang = existing?.preferredAudioLang,
                    preferredSubLang = existing?.preferredSubLang
                )
            )
            return@withContext
        }

        val targetPos = durationMs.takeIf { it > 0L } ?: 1L
        saveWatchProgress(
            episodeKey = ep.episodeKey,
            titleKey = ep.titleKey,
            seasonNumber = ep.seasonNumber,
            episodeNumber = ep.episodeNumber,
            positionMs = targetPos,
            durationMs = durationMs.coerceAtLeast(targetPos)
        )
    }

    suspend fun resolvePlaybackBundle(
        episodeGroup: MediaEpisodeGroup,
        title: MediaTitleWithStreams
    ): ResolvedPlaybackBundle? = VideoStreamPresenter.resolvePlaybackBundleSync(episodeGroup, title)

    private suspend fun ingestParsedStreams(
        parsedItems: List<Pair<com.hitarashi.multibox.core.model.media.ParsedMediaCaption, TelegramCatalogMediaMessage>>,
        existingLocalPaths: Map<Pair<Long, Long>, String?>
    ) {
        if (parsedItems.isEmpty()) return
        val incomingTokens = parsedItems
            .flatMap { (parsed, _) -> parsed.ids.lookupTokens(parsed.type) }
            .distinct()
        val existingTitles = if (incomingTokens.isEmpty()) {
            emptyList()
        } else {
            incomingTokens.chunked(900)
                .flatMap { chunk -> mediaCatalogDao.findTitlesByTokens(chunk) }
                .distinctBy { it.titleKey }
        }
        val existingByKey = existingTitles.associateBy { it.titleKey }
        val tokenToTitle = HashMap<String, MediaTitleEntity>()
        val titleMap = LinkedHashMap<String, MediaTitleEntity>()
        existingTitles.forEach { entity ->
            titleMap[entity.titleKey] = entity
            entity.lookupTokens().forEach { token -> tokenToTitle[token] = entity }
        }

        val resolvedKeysForPreload = parsedItems.map { (parsed, _) ->
            val matchedEntity = parsed.ids.lookupTokens(parsed.type).firstNotNullOfOrNull { tokenToTitle[it] }
            matchedEntity?.titleKey ?: parsed.ids.canonicalTitleKey(parsed.type)
        }.distinct()
        val existingEpisodesMap = if (resolvedKeysForPreload.isEmpty()) {
            emptyMap()
        } else {
            resolvedKeysForPreload.chunked(900)
                .flatMap { chunk -> mediaCatalogDao.getEpisodesForTitles(chunk) }
                .associateBy { it.episodeKey }
        }

        val now = System.currentTimeMillis()
        val episodesToUpsert = LinkedHashMap<String, MediaEpisodeEntity>()
        val streamsToUpsert = ArrayList<TelegramMediaStreamEntity>(parsedItems.size)

        for ((parsed, msg) in parsedItems) {
            val tokens = parsed.ids.lookupTokens(parsed.type)
            val matchedEntity = tokens.firstNotNullOfOrNull { tokenToTitle[it] }
            val resolvedKey = matchedEntity?.titleKey ?: parsed.ids.canonicalTitleKey(parsed.type)

            val currentEntity = titleMap[resolvedKey] ?: matchedEntity
            val mergedIds = currentEntity?.toExternalIds()?.mergeWith(parsed.ids) ?: parsed.ids

            val fallbackTitle = deriveFallbackTitle(msg.fileName, resolvedKey)
            val titleEntity = (currentEntity ?: MediaTitleEntity(
                titleKey = resolvedKey,
                mediaType = parsed.type.wireValue,
                title = fallbackTitle,
                updatedAt = now
            )).copy(
                tmdbId = mergedIds.tmdb,
                imdbId = mergedIds.imdb,
                anilistId = mergedIds.anilist,
                malId = mergedIds.mal,
                tvdbId = mergedIds.tvdb,
                kitsuId = mergedIds.kitsu,
                shikimoriId = mergedIds.shikimori,
                bangumiId = mergedIds.bangumi,
                updatedAt = maxOf(currentEntity?.updatedAt ?: 0L, msg.dateEpochSec * 1_000L)
            )
            titleMap[resolvedKey] = titleEntity
            titleEntity.lookupTokens().forEach { token -> tokenToTitle[token] = titleEntity }

            val episodeKey = parsed.episodeKey(resolvedKey)
            val prevEpisode = episodesToUpsert[episodeKey] ?: existingEpisodesMap[episodeKey]
            val parsedExtra = parsed.extra
            val existingStill = prevEpisode?.stillUrl?.takeIf {
                !it.startsWith("/") || FileSystem.SYSTEM.exists(it.toPath())
            }
            val extraStillUrl = existingStill ?: resolveExtraStillUrl(parsed, msg)
            episodesToUpsert[episodeKey] =
                when {
                    prevEpisode != null && parsedExtra != null -> prevEpisode.copy(
                        seasonNumber = parsed.effectiveSeason,
                        episodeNumber = 0,
                        episodeTitle = parsedExtra.name,
                        stillUrl = extraStillUrl ?: prevEpisode.stillUrl,
                        isExtra = true,
                        extraCategory = parsedExtra.category.wireValue
                    )
                    prevEpisode != null -> prevEpisode
                    parsedExtra != null -> MediaEpisodeEntity(
                        episodeKey = episodeKey,
                        titleKey = resolvedKey,
                        seasonNumber = parsed.effectiveSeason,
                        episodeNumber = 0,
                        episodeTitle = parsedExtra.name,
                        stillUrl = extraStillUrl,
                        isExtra = true,
                        extraCategory = parsedExtra.category.wireValue
                    )
                    else -> MediaEpisodeEntity(
                        episodeKey = episodeKey,
                        titleKey = resolvedKey,
                        seasonNumber = parsed.effectiveSeason,
                        episodeNumber = parsed.effectiveEpisode,
                        episodeTitle = when {
                            parsed.type == VideoMediaType.MOVIE && !parsed.edition.isNullOrBlank() ->
                                parsed.edition
                            parsed.type == VideoMediaType.MOVIE -> titleEntity.title
                            else -> "Episode ${parsed.effectiveEpisode}"
                        }
                    )
                }

            streamsToUpsert += TelegramMediaStreamEntity(
                episodeKey = episodeKey,
                titleKey = resolvedKey,
                mediaType = parsed.type.wireValue,
                seasonNumber = parsed.effectiveSeason,
                episodeNumber = parsed.effectiveEpisode,
                kind = parsed.kind.wireValue,
                lang = parsed.lang,
                fontTitle = parsed.group ?: parsed.title,
                telegramChatId = msg.chatId,
                telegramMessageId = msg.messageId,
                fileId = msg.fileId,
                uniqueFileId = msg.uniqueFileId,
                fileName = msg.fileName,
                mimeType = msg.mimeType,
                fileSizeBytes = msg.fileSizeBytes,
                durationSec = msg.durationSec,
                width = msg.width,
                height = msg.height,
                qualityLabel = VideoStreamPresenter.deriveQualityLabel(parsed, msg.height, msg.fileName),
                segmentsJson = if (parsed.kind == MediaStreamKind.VIDEO) {
                    MediaSegment.encodeList(parsed.segments)
                } else {
                    ""
                },
                localPath = existingLocalPaths[msg.chatId to msg.messageId],
                dateEpochSec = msg.dateEpochSec
            )
        }

        mediaCatalogDao.upsertTitlesWithTokens(titleMap.values.toList())
        mediaCatalogDao.upsertEpisodes(episodesToUpsert.values.toList())
        mediaCatalogDao.upsertStreams(streamsToUpsert)
        val libraryChanged = titleMap.any { (key, updated) ->
            val prev = existingByKey[key]
            prev == null || prev.toExternalIds() != updated.toExternalIds()
        }
        if (libraryChanged) {
            previewStateStore.markCatalogChanged(now)
        }
    }

    private fun MediaTitleWithEpisodesRelation.toDomain(): MediaTitleWithStreams {
        val progressByEp = progress.associateBy { it.episodeKey }
        val streamsByEp = streams.groupBy { it.episodeKey }
        val epGroups = episodes
            .filter { ep -> streamsByEp[ep.episodeKey].orEmpty().isNotEmpty() }
            .map { ep ->
                val epStreams = streamsByEp[ep.episodeKey].orEmpty()
                val rawAudio = epStreams.filter { it.kind == MediaStreamKind.AUDIO.wireValue }
                val maxNonCommentarySizeByLang = rawAudio
                    .groupBy { it.lang.orEmpty().trim().lowercase() }
                    .mapValues { (_, list) ->
                        list.filterNot { VideoStreamPresenter.isCommentaryStream(it) }
                            .maxOfOrNull { it.fileSizeBytes }
                            ?: list.maxOfOrNull { it.fileSizeBytes }
                            ?: 0L
                    }
                val rawSubs = epStreams.filter { it.kind == MediaStreamKind.SUBTITLE.wireValue }
                val maxSubGroupPriorityByLang = rawSubs
                    .groupBy { it.lang.orEmpty().trim().lowercase() }
                    .mapValues { (_, list) ->
                        list.any { !VideoStreamPresenter.isCommentaryStream(it) }
                    }
                MediaEpisodeGroup(
                    episode = ep,
                    videoStreams = epStreams.filter { it.kind == MediaStreamKind.VIDEO.wireValue },
                    audioStreams = rawAudio.sortedWith(
                        compareBy<TelegramMediaStreamEntity> { VideoStreamPresenter.isCommentaryStream(it) }
                            .thenByDescending {
                                maxNonCommentarySizeByLang[it.lang.orEmpty().trim().lowercase()] ?: 0L
                            }
                            .thenBy { it.lang.orEmpty().trim().lowercase() }
                            .thenByDescending { it.fileSizeBytes }
                            .thenBy { it.telegramMessageId }
                    ),
                    subtitleStreams = rawSubs.sortedWith(
                        compareBy<TelegramMediaStreamEntity> { VideoStreamPresenter.isCommentaryStream(it) }
                            .thenByDescending {
                                it.lang.equals("en", ignoreCase = true) || it.lang.equals("eng", ignoreCase = true)
                            }
                            .thenByDescending {
                                maxSubGroupPriorityByLang[it.lang.orEmpty().trim().lowercase()] ?: false
                            }
                            .thenBy { it.lang.orEmpty().trim().lowercase() }
                            .thenBy { VideoStreamPresenter.isHearingImpairedLabel(it.qualityLabel) }
                            .thenBy { it.telegramMessageId }
                    ),
                    progress = progressByEp[ep.episodeKey]
                )
            }
        val (extraGroups, regularGroups) = epGroups.partition { it.episode.isExtra }
        val sortedExtras = extraGroups.sortedWith(
            compareBy<MediaEpisodeGroup> { it.episode.seasonNumber }
                .thenBy { it.episode.extraCategory.orEmpty() }
                .thenBy { it.episode.episodeTitle.orEmpty() }
        )
        val regularKeys = regularGroups.mapTo(HashSet()) { it.episode.episodeKey }
        return MediaTitleWithStreams(
            title = title,
            genres = MediaCatalogMappers.decodeGenres(title.genresJson),
            providerRatings = MediaCatalogMappers.decodeProviderRatings(title.ratingsJson),
            artworkOptions = MediaCatalogMappers.decodeArtworkOptions(title.artworkOptionsJson),
            seasonsMetadata = MediaCatalogMappers.decodeSeasons(title.seasonsJson),
            episodes = regularGroups,
            extras = sortedExtras,
            latestProgress = progress.filter { it.episodeKey in regularKeys }.maxByOrNull { it.lastWatchedAt }
        )
    }

    suspend fun resolveNotificationSummary(
        chatId: Long,
        messageId: Long,
        rawCaption: String?,
        fileName: String?
    ): VideoPostNotificationSummary? = withContext(platformIoDispatcher) {
        val stream = mediaCatalogDao.getStreamsByMessages(chatId, listOf(messageId)).firstOrNull()
        val parsed = MediaStreamCaptionParser.parse(rawCaption)
        if (stream == null && parsed == null) return@withContext null

        val titleEntity = when {
            stream?.titleKey != null -> mediaCatalogDao.getTitleByKey(stream.titleKey)
            parsed != null -> {
                val tokens = parsed.ids.lookupTokens(parsed.type)
                if (tokens.isEmpty()) null else mediaCatalogDao.findTitleByAnyToken(tokens)
            }
            else -> null
        }
        val resolvedTitleKey = stream?.titleKey ?: titleEntity?.titleKey
        val resolvedEpisodeKey = stream?.episodeKey ?: resolvedTitleKey?.let { parsed?.episodeKey(it) }
        val isMovie = (parsed?.type == VideoMediaType.MOVIE) ||
            (stream?.mediaType == VideoMediaType.MOVIE.wireValue)
        val season = stream?.seasonNumber ?: parsed?.effectiveSeason
        val episode = stream?.episodeNumber ?: parsed?.effectiveEpisode
        val episodeEntity = resolvedEpisodeKey?.let { mediaCatalogDao.getEpisodeByKey(it) }
        val isExtra = parsed?.isExtra == true || episodeEntity?.isExtra == true
        val extraCategoryLabel = parsed?.extra?.category?.displayLabel
            ?: MediaExtraCategory.fromWire(episodeEntity?.extraCategory)?.displayLabel
        val extraName = parsed?.extra?.name ?: episodeEntity?.episodeTitle
        val episodeTag = when {
            isExtra -> listOfNotNull(
                if (!isMovie && season != null && season > 0) "S${season.toString().padStart(2, '0')}" else null,
                extraCategoryLabel ?: "Extra",
                extraName
            ).joinToString(" · ")
            isMovie -> parsed?.edition ?: episodeEntity?.episodeTitle?.takeIf {
                it.isNotBlank() && !it.equals(titleEntity?.title, ignoreCase = true)
            }
            !isMovie && season != null && episode != null && (season > 0 || episode > 0) ->
                "S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
            else -> null
        }
        val mediaName = titleEntity?.title?.takeIf { it.isNotBlank() }
            ?: cleanNotificationTitle(fileName, titleEntity?.titleKey)
        val notificationTitle = listOfNotNull(mediaName, episodeTag).joinToString(" · ")
            .ifBlank { episodeTag ?: "New media added" }

        val streamDetails = parsed?.let {
            VideoStreamPresenter.deriveNotificationTrackSummary(it, stream?.height ?: 0, fileName.orEmpty())
        } ?: stream?.qualityLabel?.takeIf { it.isNotBlank() }
            ?: "New ${stream?.kind ?: "track"}"

        val segmentSummary = parsed?.segments
            ?.takeIf { parsed.kind == MediaStreamKind.VIDEO && it.isNotEmpty() }
            ?.joinToString(", ") { it.type.displayLabel }
        val body = listOfNotNull(streamDetails, segmentSummary).joinToString(" · ")

        VideoPostNotificationSummary(
            title = notificationTitle,
            body = body,
            largeIconUrl = titleEntity?.posterUrl ?: titleEntity?.thumbUrl ?: titleEntity?.backdropUrl,
            bigPictureUrl = titleEntity?.backdropUrl ?: titleEntity?.thumbUrl ?: titleEntity?.posterUrl,
            titleKey = resolvedTitleKey,
            episodeKey = resolvedEpisodeKey,
            isMovie = isMovie
        )
    }

    private fun cleanNotificationTitle(rawFileName: String?, titleKey: String?): String =
        cleanDisplayTitleFromFileName(rawFileName, titleKey)

    private fun cleanDisplayTitleFromFileName(rawFileName: String?, fallback: String?): String {
        val cleaned = rawFileName.orEmpty()
            .substringBeforeLast('.')
            .replace(Regex("""^\[[^\]]+]\s*"""), "")
            .replace(
                Regex(
                    """(?:[._\s-]+|\s*\()(?:S\d{1,2}E\d{1,3}|S\d{1,2}\b|(?:19|20)\d{2}\)?|2160p|1080p|720p).*$""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(
                Regex(
                    """\s*\[(?:Featurette|Deleted Scene|Interview|Behind The Scenes|Trailer|Short|Gag Reel|Extra)\].*$""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace('_', ' ')
            .replace('.', ' ')
            .trim(' ', '-', '_')
        return cleaned.ifBlank { fallback.orEmpty() }
    }

    private suspend fun resolveExtraStillUrl(
        parsed: ParsedMediaCaption,
        msg: TelegramCatalogMediaMessage
    ): String? {
        if (!parsed.isExtra || parsed.kind != MediaStreamKind.VIDEO) return null
        val thumbId = msg.thumbnailFileId?.takeIf { it > 0 } ?: return null
        // Old uploads attached portrait series posters (`cover.jpg`); only accept landscape scene frames.
        if (msg.thumbnailWidth <= 0 || msg.thumbnailWidth < msg.thumbnailHeight) return null
        return telegramFileStreamGateway.downloadMessageThumbnail(msg.chatId, msg.messageId, thumbId)
    }

    private fun deriveFallbackTitle(fileName: String, titleKey: String): String =
        cleanDisplayTitleFromFileName(fileName, titleKey)

    companion object {
        private const val WATCHED_THRESHOLD_RATIO = 0.90f
    }
}
