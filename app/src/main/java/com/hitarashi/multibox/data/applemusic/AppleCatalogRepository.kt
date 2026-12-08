package com.hitarashi.multibox.data.applemusic

import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.AudioCodecVariantSelector
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import com.hitarashi.multibox.core.model.applemusic.TrackCaptionParser
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.data.database.AlbumEntity
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.ArtistEntity
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.database.SongArtistCrossRef
import com.hitarashi.multibox.data.database.SongEntity
import com.hitarashi.multibox.data.database.SourceType
import com.hitarashi.multibox.data.database.TelegramTrackVariantEntity
import com.hitarashi.multibox.data.database.toDomainModel
import com.hitarashi.multibox.data.database.toEntity
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.telegram.TelegramPageScanOutcome
import com.hitarashi.multibox.utils.MultiboxDirectories
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class CatalogSyncReport(
    val scannedMessages: Int,
    val parsedVariants: Int,
    val cachedHits: Int,
    val fetchedFromApple: Int,
    val unresolvedTrackIds: Int,
    val removedVariants: Int = 0
)

data class MusicPostNotificationSummary(
    val title: String,
    val body: String,
    val artworkUrl: String?,
    val songId: String? = null,
    val albumId: Long? = null
)

@Singleton
class AppleCatalogRepository internal constructor(
    private val telegramChannelFeedGateway: TelegramChannelFeedGateway,
    private val appleMusicScraper: AppleMusicCatalogClient,
    private val appleCatalogDao: AppleCatalogDao,
    private val musicDao: MusicDao,
    private val tokenStore: AppleMusicTokenStore,
    private val codecSupport: PlatformAudioCodecSupport,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val deleteOfflineFile: (String?) -> Boolean,
    private val localFileExists: (String) -> Boolean
) {
    @Inject
    constructor(
        telegramChannelFeedGateway: TelegramChannelFeedGateway,
        appleMusicScraper: AppleMusicCatalogClient,
        appleCatalogDao: AppleCatalogDao,
        musicDao: MusicDao,
        tokenStore: AppleMusicTokenStore,
        codecSupport: PlatformAudioCodecSupport,
        userPreferencesRepository: UserPreferencesRepository
    ) : this(
        telegramChannelFeedGateway = telegramChannelFeedGateway,
        appleMusicScraper = appleMusicScraper,
        appleCatalogDao = appleCatalogDao,
        musicDao = musicDao,
        tokenStore = tokenStore,
        codecSupport = codecSupport,
        userPreferencesRepository = userPreferencesRepository,
        deleteOfflineFile = MultiboxDirectories::deleteManagedAudioFile,
        localFileExists = { path -> File(path).exists() }
    )

    private val syncMutex = Mutex()

    suspend fun setPreferredCodecAndRefresh(codec: TelegramPreferredCodec) {
        userPreferencesRepository.setTelegramPreferredCodec(codec)
        refreshMusicLibraryProjection()
    }

    fun observeCatalogTracks(): Flow<List<AppleMusicTrackWithVariants>> {
        val dolbySupported = codecSupport.supportsDolbyEac3()
        return combine(
            appleCatalogDao.observeCachedTracksWithVariants(),
            appleCatalogDao.observeAllVariants(),
            userPreferencesRepository.telegramPreferredCodecFlow
        ) { enrichedRelations, allVariants, preferredCodec ->
            val enrichedMap = enrichedRelations.associateBy { it.track.trackId }
            val variantsByTrack = allVariants.groupBy { it.appleTrackId }
            variantsByTrack.keys.map { trackId ->
                val relation = enrichedMap[trackId]
                if (relation != null) {
                    relation.toDomainModel(dolbySupported, preferredCodec)
                } else {
                    val domainVariants = variantsByTrack[trackId].orEmpty()
                        .map { it.toDomainModel() }
                        .sortedByDescending { AudioCodecVariantSelector.preferenceScore(it.codec) }
                    AppleMusicTrackWithVariants(
                        appleTrackId = trackId,
                        metadata = null,
                        variants = domainVariants,
                        preferredVariant = AudioCodecVariantSelector.selectDefault(
                            domainVariants,
                            dolbySupported,
                            preferredCodec
                        )
                    )
                }
            }.sortedWith(
                compareBy<AppleMusicTrackWithVariants> { it.metadata == null }
                    .thenBy { it.metadata?.title?.lowercase() ?: it.appleTrackId }
            )
        }
    }

    fun observeCachedTrackCount(): Flow<Int> = appleCatalogDao.observeCachedTrackCount()

    fun observeVariantCount(): Flow<Int> = appleCatalogDao.observeVariantCount()

    suspend fun getSelectedChat(): Pair<Long, String>? = tokenStore.getSelectedMusicChat()

    suspend fun clearRemoteIndex() = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            appleCatalogDao.clearRemoteIndex()
            tokenStore.clearSelectedMusicChat()
            refreshMusicLibraryProjection()
        }
    }

    suspend fun resolveNotificationSummary(
        chatId: Long,
        messageId: Long,
        rawCaption: String?,
        fallbackPreview: String
    ): MusicPostNotificationSummary = withContext(Dispatchers.IO) {
        val track = appleCatalogDao.findTrackByTelegramMessage(chatId, messageId)?.toDomainModel()
        val parsed = TrackCaptionParser.parse(rawCaption)
        val codecLabel = parsed?.codec?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(Locale.ROOT)
        if (track != null) {
            val detail = listOfNotNull(
                track.artistName.takeIf { it.isNotBlank() },
                track.albumName.takeIf { it.isNotBlank() },
                codecLabel
            ).joinToString(" · ").ifBlank { fallbackPreview }
            val songId = stableNegativeId("tg_song", track.trackId).toString()
            val albumKey = track.albumCatalogId?.takeIf { it.isNotBlank() }
                ?: "${track.artistName.lowercase(Locale.ROOT)}|${track.albumName.lowercase(Locale.ROOT)}"
            val albumId = stableNegativeId("tg_album", albumKey)
            MusicPostNotificationSummary(
                title = track.title,
                body = detail,
                artworkUrl = track.artworkUrl(720),
                songId = songId,
                albumId = albumId
            )
        } else {
            val title = fallbackPreview.ifBlank { "New music track" }
            val body = listOfNotNull(codecLabel, fallbackPreview.takeIf { it != title && it.isNotBlank() })
                .joinToString(" · ")
                .ifBlank { "Added to Music" }
            MusicPostNotificationSummary(title = title, body = body, artworkUrl = null)
        }
    }

    suspend fun syncIncrementalTelegramChat(
        chatId: Long,
        chatTitle: String,
        maxMessages: Int = 2_000
    ): Result<CatalogSyncReport> = withContext(Dispatchers.IO) {
        val latestId = appleCatalogDao.getLatestMessageIdForChat(chatId)
        if (latestId == null || latestId <= 0L) {
            return@withContext syncTelegramChat(chatId, chatTitle, maxMessages)
        }
        syncMutex.withLock {
            runCatching {
                tokenStore.saveSelectedMusicChat(chatId, chatTitle)
                val scanResult = telegramChannelFeedGateway.scanChatAudio(
                    chatId = chatId,
                    afterMessageId = latestId,
                    maxMessages = maxMessages
                ).getOrThrow()
                if (scanResult.messages.isEmpty()) {
                    val (fetched, unresolved, cached) = retryMissingMetadataIfNeeded()
                    return@runCatching CatalogSyncReport(
                        scannedMessages = 0,
                        parsedVariants = 0,
                        cachedHits = cached,
                        fetchedFromApple = fetched,
                        unresolvedTrackIds = unresolved
                    )
                }
                val report = ingestDeltaAudioMessagesLocked(chatId, scanResult.messages)
                val (extraFetched, _, _) = retryMissingMetadataIfNeeded()
                if (extraFetched > 0) {
                    report.copy(fetchedFromApple = report.fetchedFromApple + extraFetched)
                } else {
                    report
                }
            }
        }
    }

    suspend fun syncMusicChannelPage(
        chatId: Long,
        chatTitle: String,
        beforeMessageId: Long? = null,
        afterMessageId: Long? = null,
        pageSize: Int = 400
    ): Result<TelegramPageScanOutcome> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runCatching {
                tokenStore.saveSelectedMusicChat(chatId, chatTitle)
                val scanResult = if (beforeMessageId == null) {
                    telegramChannelFeedGateway.scanChatAudio(
                        chatId = chatId,
                        afterMessageId = afterMessageId,
                        maxMessages = pageSize
                    )
                } else {
                    telegramChannelFeedGateway.scanChatAudioPage(
                        chatId = chatId,
                        beforeMessageId = beforeMessageId,
                        afterMessageId = afterMessageId,
                        maxMessages = pageSize
                    )
                }.getOrThrow()

                val msgIds = scanResult.messages.map { it.messageId }.distinct()
                val existingByTrackCodec = if (msgIds.isEmpty()) {
                    emptyMap()
                } else {
                    msgIds.chunked(900)
                        .flatMap { chunk -> appleCatalogDao.getVariantsByMessages(chatId, chunk) }
                        .associateBy { it.appleTrackId to it.codec }
                }
                val variants = buildVariantsFromMessages(scanResult.messages, existingByTrackCodec)
                if (variants.isNotEmpty()) {
                    appleCatalogDao.upsertVariants(variants)
                    val trackIds = variants.map { it.appleTrackId }.distinct()
                    fetchMissingMetadata(trackIds)
                } else if (scanResult.reachedHistoryEnd) {
                    refreshMusicLibraryProjection()
                }
                TelegramPageScanOutcome(
                    scannedMessages = scanResult.messages.size,
                    parsedItems = variants.size,
                    oldestScannedMessageId = scanResult.oldestScannedMessageId,
                    newestScannedMessageId = scanResult.messages.maxOfOrNull { it.messageId },
                    reachedHistoryEnd = scanResult.reachedHistoryEnd
                )
            }
        }
    }

    suspend fun ingestIncomingAudioMessages(
        chatId: Long,
        chatTitle: String,
        messages: List<TelegramCatalogAudioMessage>
    ): Result<CatalogSyncReport> = withContext(Dispatchers.IO) {
        if (messages.isEmpty()) {
            return@withContext Result.success(CatalogSyncReport(0, 0, 0, 0, 0))
        }
        syncMutex.withLock {
            runCatching {
                tokenStore.saveSelectedMusicChat(chatId, chatTitle)
                ingestDeltaAudioMessagesLocked(chatId, messages)
            }
        }
    }

    private suspend fun ingestDeltaAudioMessagesLocked(
        chatId: Long,
        messages: List<TelegramCatalogAudioMessage>
    ): CatalogSyncReport {
        val msgIds = messages.map { it.messageId }.distinct()
        val existingByTrackCodec = msgIds.chunked(900)
            .flatMap { chunk -> appleCatalogDao.getVariantsByMessages(chatId, chunk) }
            .associateBy { it.appleTrackId to it.codec }
        val variants = buildVariantsFromMessages(messages, existingByTrackCodec)
        if (variants.isNotEmpty()) {
            appleCatalogDao.upsertVariants(variants)
        }
        val distinctTrackIds = variants.map { it.appleTrackId }.distinct()
        val (fetchedCount, unresolvedCount, cachedHits) = if (distinctTrackIds.isNotEmpty()) {
            fetchMissingMetadata(distinctTrackIds)
        } else {
            Triple(0, 0, 0)
        }
        if (variants.isNotEmpty()) {
            refreshMusicLibraryProjection()
        }
        return CatalogSyncReport(
            scannedMessages = messages.size,
            parsedVariants = variants.size,
            cachedHits = cachedHits,
            fetchedFromApple = fetchedCount,
            unresolvedTrackIds = unresolvedCount
        )
    }

    private fun buildVariantsFromMessages(
        messages: List<TelegramCatalogAudioMessage>,
        existingByTrackCodec: Map<Pair<String, String>, TelegramTrackVariantEntity>
    ): List<TelegramTrackVariantEntity> = messages.mapNotNull { msg ->
        val parsed = TrackCaptionParser.parse(msg.caption) ?: return@mapNotNull null
        val existingSameVariant = existingByTrackCodec[parsed.trackId to parsed.codec]
        val preservedLocalPath = existingSameVariant?.localPath
            ?.takeIf { path ->
                path.isNotBlank() &&
                    localFileExists(path) &&
                    (existingSameVariant.uniqueFileId.isBlank() ||
                        existingSameVariant.uniqueFileId == msg.uniqueFileId ||
                        existingSameVariant.fileId == msg.fileId)
            }
        if (existingSameVariant?.localPath != null && preservedLocalPath == null) {
            deleteOfflineFile(existingSameVariant.localPath)
        }
        TelegramTrackVariantEntity(
            appleTrackId = parsed.trackId,
            codec = parsed.codec,
            telegramChatId = msg.chatId,
            telegramMessageId = msg.messageId,
            fileId = msg.fileId,
            uniqueFileId = msg.uniqueFileId,
            fileName = msg.fileName,
            mimeType = msg.mimeType,
            fileSizeBytes = msg.fileSizeBytes,
            durationSec = msg.durationSec,
            localPath = preservedLocalPath,
            addedAt = msg.dateEpochSec * 1000L
        )
    }

    suspend fun syncTelegramChat(
        chatId: Long,
        chatTitle: String,
        maxMessages: Int = 2_000
    ): Result<CatalogSyncReport> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runCatching {
                tokenStore.saveSelectedMusicChat(chatId, chatTitle)
                val scanResult = telegramChannelFeedGateway.scanChatAudio(
                    chatId = chatId,
                    afterMessageId = null,
                    maxMessages = maxMessages
                ).getOrThrow()
                val messages = scanResult.messages
                val existingForChat = appleCatalogDao.getVariantsForChat(chatId)
                val existingByTrackCodec = existingForChat.associateBy { it.appleTrackId to it.codec }
                val scannedMessageIds = messages.map { it.messageId }.toSet()

                val variants = buildVariantsFromMessages(messages, existingByTrackCodec)

                val newKeys = variants.mapTo(HashSet()) { it.appleTrackId to it.codec }
                val oldestScanned = scanResult.oldestScannedMessageId
                val removedVariants = existingForChat.filter { old ->
                    val keyStillActive = (old.appleTrackId to old.codec) in newKeys
                    if (keyStillActive) return@filter false
                    when {
                        old.telegramMessageId in scannedMessageIds -> true
                        scanResult.reachedHistoryEnd -> true
                        oldestScanned != null && old.telegramMessageId >= oldestScanned -> true
                        else -> false
                    }
                }

                removedVariants.forEach { stale ->
                    deleteOfflineFile(stale.localPath)
                    appleCatalogDao.deleteVariant(stale.appleTrackId, stale.codec)
                }

                if (variants.isNotEmpty()) {
                    appleCatalogDao.upsertVariants(variants)
                }
                if (removedVariants.isNotEmpty()) {
                    appleCatalogDao.deleteOrphanAppleTracks()
                }

                val distinctTrackIds = variants.map { it.appleTrackId }.distinct()
                val (fetchedCount, unresolvedCount, cachedHits) = fetchMissingMetadata(distinctTrackIds)
                refreshMusicLibraryProjection()

                CatalogSyncReport(
                    scannedMessages = messages.size,
                    parsedVariants = variants.size,
                    cachedHits = cachedHits,
                    fetchedFromApple = fetchedCount,
                    unresolvedTrackIds = unresolvedCount,
                    removedVariants = removedVariants.size
                )
            }
        }
    }

    suspend fun applyChannelMutation(mutation: TelegramChannelMutation): Boolean = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            when (mutation) {
                is TelegramChannelMutation.Deleted -> {
                    val ids = mutation.messageIds.distinct()
                    if (ids.isEmpty()) return@withLock false
                    val existing = ids.chunked(900)
                        .flatMap { chunk -> appleCatalogDao.getVariantsByMessages(mutation.chatId, chunk) }
                    if (existing.isEmpty()) return@withLock false

                    existing.forEach { variant ->
                        deleteOfflineFile(variant.localPath)
                    }
                    ids.chunked(900).forEach { chunk ->
                        appleCatalogDao.deleteVariantsByMessages(mutation.chatId, chunk)
                    }
                    appleCatalogDao.deleteOrphanAppleTracks()
                    refreshMusicLibraryProjection()
                    Timber.i(
                        "Reconciled %d deleted channel post(s) for chat=%d",
                        existing.size,
                        mutation.chatId
                    )
                    true
                }

                is TelegramChannelMutation.Edited -> {
                    val existingForMsg = appleCatalogDao.getVariantsByMessages(
                        chatId = mutation.chatId,
                        messageIds = listOf(mutation.messageId)
                    )
                    val audioMsg = mutation.audioMessage
                    val parsed = audioMsg?.let { TrackCaptionParser.parse(it.caption) }

                    if (audioMsg == null || parsed == null) {
                        if (existingForMsg.isEmpty()) return@withLock false
                        existingForMsg.forEach { stale -> deleteOfflineFile(stale.localPath) }
                        appleCatalogDao.deleteVariantsByMessages(mutation.chatId, listOf(mutation.messageId))
                        appleCatalogDao.deleteOrphanAppleTracks()
                        refreshMusicLibraryProjection()
                        return@withLock true
                    }

                    val matchingExisting = existingForMsg.firstOrNull {
                        it.appleTrackId == parsed.trackId && it.codec == parsed.codec
                    }
                    // Delete any prior variant identity tied to this message if trackId or codec changed.
                    existingForMsg
                        .filterNot { it.appleTrackId == parsed.trackId && it.codec == parsed.codec }
                        .forEach { old ->
                            deleteOfflineFile(old.localPath)
                            appleCatalogDao.deleteVariant(old.appleTrackId, old.codec)
                        }

                    val preservedLocalPath = matchingExisting?.localPath?.takeIf { path ->
                        path.isNotBlank() &&
                            localFileExists(path) &&
                            (matchingExisting.uniqueFileId.isBlank() ||
                                matchingExisting.uniqueFileId == audioMsg.uniqueFileId ||
                                matchingExisting.fileId == audioMsg.fileId)
                    }
                    if (matchingExisting?.localPath != null && preservedLocalPath == null) {
                        deleteOfflineFile(matchingExisting.localPath)
                    }

                    appleCatalogDao.upsertVariants(
                        listOf(
                            TelegramTrackVariantEntity(
                                appleTrackId = parsed.trackId,
                                codec = parsed.codec,
                                telegramChatId = mutation.chatId,
                                telegramMessageId = mutation.messageId,
                                fileId = audioMsg.fileId,
                                uniqueFileId = audioMsg.uniqueFileId,
                                fileName = audioMsg.fileName,
                                mimeType = audioMsg.mimeType,
                                fileSizeBytes = audioMsg.fileSizeBytes,
                                durationSec = audioMsg.durationSec,
                                localPath = preservedLocalPath,
                                addedAt = matchingExisting?.addedAt ?: (audioMsg.dateEpochSec * 1000L)
                            )
                        )
                    )
                    if (existingForMsg.any { it.appleTrackId != parsed.trackId }) {
                        appleCatalogDao.deleteOrphanAppleTracks()
                    }
                    fetchMissingMetadata(listOf(parsed.trackId))
                    refreshMusicLibraryProjection()
                    Timber.i(
                        "Reconciled edited channel post chat=%d msg=%d -> track=%s codec=%s",
                        mutation.chatId,
                        mutation.messageId,
                        parsed.trackId,
                        parsed.codec
                    )
                    true
                }
            }
        }
    }

    suspend fun fetchMissingMetadata(candidateTrackIds: List<String>? = null): Triple<Int, Int, Int> =
        withContext(Dispatchers.IO) {
            val allIds = (candidateTrackIds ?: appleCatalogDao.getAllVariantTrackIds()).distinct()
            if (allIds.isEmpty()) return@withContext Triple(0, 0, 0)

            val alreadyCached = allIds.chunked(900)
                .flatMap { chunk -> appleCatalogDao.getCachedTrackIds(chunk) }
                .toSet()
            val missing = allIds.filterNot { it in alreadyCached }

            if (missing.isEmpty()) {
                return@withContext Triple(0, 0, alreadyCached.size)
            }

            val resolvedById = LinkedHashMap<String, com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata>()
            // Persist each chunk immediately so large catalogs never lose enriched tracks on transient
            // HTTP errors or foreground scope cancellation.
            try {
                for (batch in missing.chunked(METADATA_FLUSH_BATCH_SIZE)) {
                    val fetched = runCatching { appleMusicScraper.fetchSongsByIds(batch) }
                        .onFailure { err ->
                            Timber.w(err, "Apple Music metadata fetch failed for %d track ID(s)", batch.size)
                        }
                        .getOrNull()
                        .orEmpty()
                    if (fetched.isNotEmpty()) {
                        appleCatalogDao.upsertTracks(fetched.values.map { it.toEntity() })
                        resolvedById.putAll(fetched)
                    }
                }

                // Delisted compilation track IDs return 0 matches across storefronts; resolve them
                // via Apple Music catalog search using hints parsed from their Telegram filename.
                val stillMissing = missing.filterNot { it in resolvedById }
                if (stillMissing.isNotEmpty() && stillMissing.size <= MAX_SEARCH_FALLBACK_PER_SYNC) {
                    val variantsByTrack = runCatching { appleCatalogDao.getAllVariants() }
                        .getOrDefault(emptyList())
                        .groupBy { it.appleTrackId }
                    val searchRecovered = ArrayList<com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata>()
                    for (trackId in stillMissing) {
                        val preferredVariant = variantsByTrack[trackId]
                            ?.sortedByDescending { AudioCodecVariantSelector.preferenceScore(it.codec) }
                            ?.firstOrNull()
                            ?: continue
                        val hint = parseSearchHintFromFileName(preferredVariant.fileName) ?: continue
                        val matched = runCatching {
                            appleMusicScraper.searchSongMetadata(
                                query = hint.query,
                                hintTokens = hint.tokens,
                                targetDurationSec = preferredVariant.durationSec
                            )
                        }.getOrNull() ?: continue
                        // Key by the variant's original apple_track_id so variants & songs link directly.
                        val remapped = matched.copy(trackId = trackId)
                        resolvedById[trackId] = remapped
                        searchRecovered += remapped
                    }
                    if (searchRecovered.isNotEmpty()) {
                        appleCatalogDao.upsertTracks(searchRecovered.map { it.toEntity() })
                    }
                }
            } finally {
                if (resolvedById.isNotEmpty()) {
                    withContext(NonCancellable) {
                        refreshMusicLibraryProjection()
                    }
                }
            }
            Triple(
                resolvedById.size,
                (missing.size - resolvedById.size).coerceAtLeast(0),
                alreadyCached.size
            )
        }

    suspend fun retryMissingMetadataIfNeeded(force: Boolean = false): Triple<Int, Int, Int> =
        withContext(Dispatchers.IO) {
            val allIds = runCatching { appleCatalogDao.getAllVariantTrackIds() }.getOrDefault(emptyList()).distinct()
            if (allIds.isEmpty()) return@withContext Triple(0, 0, 0)

            val alreadyCached = allIds.chunked(900)
                .flatMap { chunk -> runCatching { appleCatalogDao.getCachedTrackIds(chunk) }.getOrDefault(emptyList()) }
                .toSet()
            val missing = allIds.filterNot { it in alreadyCached }
            if (missing.isEmpty()) {
                return@withContext Triple(0, 0, alreadyCached.size)
            }

            val nowMs = System.currentTimeMillis()
            val previousState = runCatching { tokenStore.getMetadataRetryState() }.getOrNull()
            val withinCooldown = previousState != null &&
                previousState.third == METADATA_RETRY_STRATEGY_VERSION &&
                previousState.second == missing.size &&
                (nowMs - previousState.first) in 0L until UNRESOLVED_RETRY_COOLDOWN_MS
            if (!force && withinCooldown) {
                return@withContext Triple(0, missing.size, alreadyCached.size)
            }

            val (fetched, unresolved, cached) = fetchMissingMetadata(missing)
            runCatching {
                tokenStore.saveMetadataRetryState(nowMs, unresolved, METADATA_RETRY_STRATEGY_VERSION)
            }
            Triple(fetched, unresolved, cached)
        }

    suspend fun refreshMusicLibraryProjection() = withContext(Dispatchers.IO) {
        val allVariants = appleCatalogDao.getAllVariants()
        val existingTelegramSongIds = musicDao.getSongIdsBySourceType(SourceType.TELEGRAM)

        if (allVariants.isEmpty()) {
            if (existingTelegramSongIds.isNotEmpty()) {
                musicDao.deleteSongsAndRelatedData(existingTelegramSongIds)
            }
            return@withContext
        }

        val existingSongsById = existingTelegramSongIds
            .chunked(900)
            .flatMap { chunk -> musicDao.getSongsByIdsForSync(chunk) }
            .associateBy { it.id }

        val enrichedRelations = appleCatalogDao.getCachedTracksWithVariants()
        val metaByTrackId = enrichedRelations.associate { it.track.trackId to it.track }
        val selectedChatTitle = tokenStore.getSelectedMusicChat()?.second ?: "Telegram Music"
        val dolbySupported = codecSupport.supportsDolbyEac3()
        val preferredCodec = userPreferencesRepository.telegramPreferredCodecFlow.first()

        val songsToUpsert = mutableListOf<SongEntity>()
        val albumsById = LinkedHashMap<Long, AlbumEntity>()
        val artistsById = LinkedHashMap<Long, ArtistEntity>()
        val crossRefs = mutableListOf<SongArtistCrossRef>()

        allVariants.groupBy { it.appleTrackId }.forEach { (trackId, variantEntities) ->
            val domainVariants = variantEntities.map { it.toDomainModel() }
            val preferred = AudioCodecVariantSelector.selectPreferredForPlayback(
                variants = domainVariants,
                dolbySupported = dolbySupported,
                preferredCodec = preferredCodec,
                isLocalFileAvailable = localFileExists
            ) ?: return@forEach
            val validLocalPath = preferred.localPath
                ?.takeIf { it.isNotBlank() && localFileExists(it) }
                .orEmpty()
            val meta = metaByTrackId[trackId]?.toDomainModel()

            val title = meta?.title?.takeIf { it.isNotBlank() }
                ?: preferred.fileName.substringBeforeLast('.').ifBlank { "Track $trackId" }
            val artistName = meta?.artistName?.takeIf { it.isNotBlank() } ?: "Telegram Music"
            val albumName = meta?.albumName?.takeIf { it.isNotBlank() } ?: selectedChatTitle
            val genre = meta?.genres?.firstOrNull()?.takeIf { it.isNotBlank() }
            val artworkUrl = meta?.artworkUrl(1200)
            val releaseYear = meta?.releaseDate?.take(4)?.toIntOrNull() ?: 0
            val durationMs = when {
                (meta?.durationMs ?: 0L) > 0L -> meta!!.durationMs
                preferred.durationSec > 0 -> preferred.durationSec * 1000L
                else -> 0L
            }

            val songId = stableNegativeId("tg_song", trackId)
            val artistKey = meta?.artistCatalogIds?.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: artistName.lowercase(Locale.ROOT)
            val artistId = stableNegativeId("tg_artist", artistKey)
            val albumKey = meta?.albumCatalogId?.takeIf { it.isNotBlank() }
                ?: "${artistName.lowercase(Locale.ROOT)}|${albumName.lowercase(Locale.ROOT)}"
            val albumId = stableNegativeId("tg_album", albumKey)

            val existing = existingSongsById[songId]
            val addedAt = variantEntities.maxOfOrNull { it.addedAt }?.takeIf { it > 0L }
                ?: System.currentTimeMillis()

            artistsById.putIfAbsent(
                artistId,
                ArtistEntity(
                    id = artistId,
                    name = artistName,
                    trackCount = 0
                )
            )

            val currentAlbum = albumsById[albumId]
            albumsById[albumId] = AlbumEntity(
                id = albumId,
                title = albumName,
                artistName = artistName,
                artistId = artistId,
                albumArtUriString = currentAlbum?.albumArtUriString ?: artworkUrl,
                songCount = 0,
                dateAdded = maxOf(currentAlbum?.dateAdded ?: 0L, addedAt),
                year = maxOf(currentAlbum?.year ?: 0, releaseYear),
                albumArtist = artistName
            )

            songsToUpsert += SongEntity(
                id = songId,
                title = title,
                artistName = artistName,
                artistId = artistId,
                albumArtist = artistName,
                albumArtistId = artistId,
                albumName = albumName,
                albumId = albumId,
                contentUriString = buildTelegramStreamUri(
                    chatId = preferred.telegramChatId,
                    messageId = preferred.telegramMessageId,
                    fileId = preferred.fileId
                ),
                albumArtUriString = artworkUrl,
                duration = durationMs,
                genre = genre,
                filePath = validLocalPath,
                parentDirectoryPath = "",
                isFavorite = existing?.isFavorite ?: false,
                lyrics = existing?.lyrics,
                trackNumber = meta?.trackNumber ?: 0,
                discNumber = meta?.discNumber,
                year = releaseYear,
                dateAdded = addedAt,
                mimeType = preferred.mimeType?.takeIf { it.isNotBlank() }
                    ?: if (preferred.codec == "ec-3") "audio/eac3" else "audio/mp4",
                bitrate = estimateBitrateBps(
                    codec = preferred.codec,
                    fileSizeBytes = preferred.fileSizeBytes,
                    durationSec = preferred.durationSec
                ),
                sampleRate = if (preferred.codec == "alac") 44_100 else 48_000,
                sourceType = SourceType.TELEGRAM
            )
            crossRefs += SongArtistCrossRef(
                songId = songId,
                artistId = artistId,
                isPrimary = true
            )
        }

        val keepSongIds = songsToUpsert.map { it.id }.toSet()
        val deletedSongIds = existingTelegramSongIds.filterNot { it in keepSongIds }

        musicDao.incrementalSyncMusicData(
            songs = songsToUpsert,
            albums = albumsById.values.toList(),
            artists = artistsById.values.toList(),
            crossRefs = crossRefs,
            deletedSongIds = deletedSongIds
        )
    }

    suspend fun markVariantLocalPath(trackId: String, codec: String, localPath: String) {
        appleCatalogDao.updateVariantLocalPath(trackId, codec, localPath)
    }

    fun buildTrackFromVariant(variant: AppleMusicAudioVariant): AppleMusicTrackWithVariants =
        AppleMusicTrackWithVariants(
            appleTrackId = variant.appleTrackId,
            metadata = null,
            variants = listOf(variant),
            preferredVariant = variant
        )

    companion object {
        private const val METADATA_FLUSH_BATCH_SIZE = 100
        private const val MAX_SEARCH_FALLBACK_PER_SYNC = 25
        private const val METADATA_RETRY_STRATEGY_VERSION = 2L
        private const val UNRESOLVED_RETRY_COOLDOWN_MS = 12L * 60L * 60L * 1000L

        internal data class FileNameSearchHint(
            val query: String,
            val tokens: Set<String>
        )

        private val TRAILING_CODEC_TAG_REGEX =
            Regex("""\s*\[(?:ALAC|AAC|FLAC|MP3|ATMOS|DOLBY[^\]]*|EC-?3)]\s*$""", RegexOption.IGNORE_CASE)
        private val LEADING_TRACK_NUM_REGEX = Regex("""^\s*\d{1,3}(?:\s*\.\s*|\s*_\s*|\s+-\s+)""")
        private val FROM_PARENTHETICAL_REGEX = Regex("""\(?\s*from\s+[^)]+\)?""", RegexOption.IGNORE_CASE)
        private val TOKEN_SPLIT_REGEX = Regex("""[^a-z0-9]+""")

        internal fun parseSearchHintFromFileName(fileName: String): FileNameSearchHint? {
            var base = fileName.substringBeforeLast('.')
                .replace(TRAILING_CODEC_TAG_REGEX, "")
                .replace(LEADING_TRACK_NUM_REGEX, "")
                .replace('_', ' ')
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (base.isBlank()) return null

            val tokens = base.lowercase(Locale.ROOT)
                .split(TOKEN_SPLIT_REGEX)
                .filter { it.length >= 3 && it != "from" }
                .toSet()

            val dashIdx = base.indexOf(" - ")
            val query = if (dashIdx > 0) {
                val titlePart = base.substring(0, dashIdx)
                    .replace(FROM_PARENTHETICAL_REGEX, " ")
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                val artistPart = base.substring(dashIdx + 3).trim()
                "$titlePart $artistPart".trim()
            } else {
                val beforeFrom = base.split(Regex("""\bfrom\b""", RegexOption.IGNORE_CASE), limit = 2)
                    .firstOrNull()
                    ?.trim()
                    .orEmpty()
                beforeFrom.ifBlank {
                    base.split(' ').filter { !it.equals("from", ignoreCase = true) }.take(5).joinToString(" ")
                }
            }.trim()

            return query.takeIf { it.isNotBlank() }?.let { FileNameSearchHint(query = it, tokens = tokens) }
        }

        fun buildTelegramStreamUri(chatId: Long, messageId: Long, fileId: Int): String =
            "tg://chat/$chatId/msg/$messageId?file=$fileId"

        internal fun stableNegativeId(namespace: String, key: String): Long {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$namespace:$key".toByteArray(Charsets.UTF_8))
            var raw = 0L
            for (i in 0 until 8) {
                raw = (raw shl 8) or (digest[i].toLong() and 0xffL)
            }
            val positive = (raw ushr 2) + 10_000_000L
            return -positive
        }

        private fun estimateBitrateBps(codec: String, fileSizeBytes: Long, durationSec: Int): Int? {
            if (fileSizeBytes > 0L && durationSec > 0) {
                return ((fileSizeBytes * 8L) / durationSec).toInt().coerceAtLeast(64_000)
            }
            return when (codec.lowercase(Locale.ROOT)) {
                "alac" -> 1_411_000
                "ec-3" -> 768_000
                "aac" -> 256_000
                else -> null
            }
        }
    }
}
