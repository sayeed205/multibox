package com.hitarashi.multibox.data.applemusic

import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.AudioCodecVariantSelector
import com.hitarashi.multibox.core.model.applemusic.TrackCaptionParser
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class CatalogSyncReport(
    val scannedMessages: Int,
    val parsedVariants: Int,
    val cachedHits: Int,
    val fetchedFromApple: Int,
    val unresolvedTrackIds: Int
)

/**
 * Coordinates Telegram audio channel scanning, caption JSON parsing (`codec` + `track_id`),
 * Room caching, batched on-device Apple Music catalog scraping, and projection into [MusicDao]
 * so synced tracks appear natively across Home, Songs, Albums, Artists, and Search.
 */
@Singleton
class AppleCatalogRepository @Inject constructor(
    private val telegramCatalogGateway: TelegramMediaCatalogGateway,
    private val appleMusicScraper: AppleMusicScraperService,
    private val appleCatalogDao: AppleCatalogDao,
    private val musicDao: MusicDao,
    private val tokenStore: AppleMusicTokenStore,
    private val codecSupport: PlatformAudioCodecSupport
) {
    fun observeCatalogTracks(): Flow<List<AppleMusicTrackWithVariants>> {
        val dolbySupported = codecSupport.supportsDolbyEac3()
        return combine(
            appleCatalogDao.observeCachedTracksWithVariants(),
            appleCatalogDao.observeAllVariants()
        ) { enrichedRelations, allVariants ->
            val enrichedMap = enrichedRelations.associateBy { it.track.trackId }
            val variantsByTrack = allVariants.groupBy { it.appleTrackId }
            variantsByTrack.keys.map { trackId ->
                val relation = enrichedMap[trackId]
                if (relation != null) {
                    relation.toDomainModel(dolbySupported)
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
                            dolbySupported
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

    suspend fun syncTelegramChat(
        chatId: Long,
        chatTitle: String,
        maxMessages: Int = 300
    ): Result<CatalogSyncReport> = withContext(Dispatchers.IO) {
        runCatching {
            tokenStore.saveSelectedMusicChat(chatId, chatTitle)
            val messages = telegramCatalogGateway.scanChatAudioMessages(chatId, maxMessages)
                .getOrThrow()

            val variants = messages.mapNotNull { msg ->
                val parsed = TrackCaptionParser.parse(msg.caption) ?: return@mapNotNull null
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
                    localPath = null,
                    addedAt = msg.dateEpochSec * 1000L
                )
            }

            if (variants.isNotEmpty()) {
                appleCatalogDao.upsertVariants(variants)
            }

            val distinctTrackIds = variants.map { it.appleTrackId }.distinct()
            val (fetchedCount, unresolvedCount, cachedHits) = fetchMissingMetadata(distinctTrackIds)
            refreshMusicLibraryProjection()

            CatalogSyncReport(
                scannedMessages = messages.size,
                parsedVariants = variants.size,
                cachedHits = cachedHits,
                fetchedFromApple = fetchedCount,
                unresolvedTrackIds = unresolvedCount
            )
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

        val songsToUpsert = mutableListOf<SongEntity>()
        val albumsById = LinkedHashMap<Long, AlbumEntity>()
        val artistsById = LinkedHashMap<Long, ArtistEntity>()
        val crossRefs = mutableListOf<SongArtistCrossRef>()

        allVariants.groupBy { it.appleTrackId }.forEach { (trackId, variantEntities) ->
            val domainVariants = variantEntities.map { it.toDomainModel() }
            val preferred = AudioCodecVariantSelector.selectDefault(domainVariants, dolbySupported)
                ?: return@forEach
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
                filePath = preferred.localPath ?: "",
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
