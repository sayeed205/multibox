package com.hitarashi.multibox.data.applemusic

import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.AudioCodecVariantSelector
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import com.hitarashi.multibox.core.model.applemusic.TrackCaptionParser
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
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
import com.hitarashi.multibox.utils.MultiboxDirectories
import kotlinx.coroutines.Dispatchers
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

/**
 * Coordinates Telegram audio channel scanning, live edit/delete reconciliation, caption JSON parsing
 * (`codec` + `track_id`), Room caching, batched on-device Apple Music catalog scraping, and
 * projection into [MusicDao] so synced tracks appear natively across Home, Songs, Albums, Artists,
 * and Search.
 */
@Singleton
class AppleCatalogRepository internal constructor(
    private val telegramCatalogGateway: TelegramMediaCatalogGateway,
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
        telegramCatalogGateway: TelegramMediaCatalogGateway,
        appleMusicScraper: AppleMusicCatalogClient,
        appleCatalogDao: AppleCatalogDao,
        musicDao: MusicDao,
        tokenStore: AppleMusicTokenStore,
        codecSupport: PlatformAudioCodecSupport,
        userPreferencesRepository: UserPreferencesRepository
    ) : this(
        telegramCatalogGateway = telegramCatalogGateway,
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

    fun observeBotBinding(): Flow<TelegramBotBinding?> = tokenStore.observeBotBinding()

    suspend fun getSelectedChat(): Pair<Long, String>? = tokenStore.getSelectedMusicChat()

    suspend fun listAccessibleChats(limit: Int = 60): Result<List<TelegramChatSummary>> =
        telegramCatalogGateway.listChats(limit)

    suspend fun listKnownBots(limit: Int = 60): Result<List<TelegramBotSummary>> =
        telegramCatalogGateway.listKnownBots(limit)

    suspend fun searchBotByUsername(username: String): Result<TelegramBotSummary> =
        telegramCatalogGateway.searchBotByUsername(username)

    suspend fun connectAndConfigureBot(bot: TelegramBotSummary): Result<BotHandshakeOutcome> {
        val outcomeResult = telegramCatalogGateway.connectBot(bot)
        val outcome = outcomeResult.getOrNull()
        if (outcome is BotHandshakeOutcome.Connected) {
            tokenStore.saveBotBinding(
                TelegramBotBinding(
                    bot = outcome.bot,
                    channels = outcome.channels
                )
            )
            val musicChannels = outcome.channels.filter {
                it.purpose == TelegramChannelPurpose.MUSIC
            }
            if (musicChannels.isEmpty()) {
                refreshMusicLibraryProjection()
            } else {
                musicChannels.forEach { musicChannel ->
                    syncTelegramChat(musicChannel.chatId, musicChannel.title)
                }
            }
        }
        return outcomeResult
    }

    suspend fun clearBotBinding() {
        tokenStore.clearBotBinding()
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

    /**
     * Delta-only sync for background/foreground open: fetches only audio messages newer than
     * the latest synced message ID, falling back to full sync only when the chat is empty.
     */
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
                val scanResult = telegramCatalogGateway.scanChatAudioSince(chatId, latestId, maxMessages)
                    .getOrThrow()
                if (scanResult.messages.isEmpty()) {
                    return@runCatching CatalogSyncReport(
                        scannedMessages = 0,
                        parsedVariants = 0,
                        cachedHits = 0,
                        fetchedFromApple = 0,
                        unresolvedTrackIds = 0
                    )
                }
                ingestDeltaAudioMessagesLocked(chatId, scanResult.messages)
            }
        }
    }

    /**
     * Directly ingests newly received TDLib audio channel posts without refetching chat history.
     */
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
                val scanResult = telegramCatalogGateway.scanChatAudioHistory(chatId, maxMessages)
                    .getOrThrow()
                val messages = scanResult.messages
                val existingForChat = appleCatalogDao.getVariantsForChat(chatId)
                val existingByTrackCodec = existingForChat.associateBy { it.appleTrackId to it.codec }
                val scannedMessageIds = messages.map { it.messageId }.toSet()

                val variants = buildVariantsFromMessages(messages, existingByTrackCodec)

                // Reconcile edits/deletions within the scanned window (or entire chat when complete).
                val newKeys = variants.mapTo(HashSet()) { it.appleTrackId to it.codec }
                val oldestScanned = scanResult.oldestScannedMessageId
                val removedVariants = existingForChat.filter { old ->
                    val keyStillActive = (old.appleTrackId to old.codec) in newKeys
                    if (keyStillActive) return@filter false
                    when {
                        // Case 1: message still exists in channel but caption/codec changed or became non-music.
                        old.telegramMessageId in scannedMessageIds -> true
                        // Case 2: complete history scanned -> any missing message was deleted from channel.
                        scanResult.reachedHistoryEnd -> true
                        // Case 3: within partial scan window -> message inside scanned ID range is gone.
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

    /**
     * Reconciles a live TDLib [TelegramChannelMutation] (channel message deletion or content/caption edit).
     * Under strict-mirror mode, deleted or de-cataloged posts also remove their downloaded offline files.
     */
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

            val fetched = appleMusicScraper.fetchSongsByIds(missing)
            if (fetched.isNotEmpty()) {
                appleCatalogDao.upsertTracks(fetched.values.map { it.toEntity() })
            }
            refreshMusicLibraryProjection()
            Triple(
                fetched.size,
                (missing.size - fetched.size).coerceAtLeast(0),
                alreadyCached.size
            )
        }

    /**
     * Projects synced Telegram music variants + Apple Music metadata into [MusicDao] (`songs`,
     * `albums`, `artists`, `song_artist_cross_ref`) with [SourceType.TELEGRAM] and deterministic
     * negative IDs so synced tracks appear natively alongside local music.
     */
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
