package com.hitarashi.multibox.data.applemusic

import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.AudioCodecVariantSelector
import com.hitarashi.multibox.core.model.applemusic.TrackCaptionParser
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.TelegramTrackVariantEntity
import com.hitarashi.multibox.data.database.toDomainModel
import com.hitarashi.multibox.data.database.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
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
 * Room caching, and batched on-device Apple Music catalog scraping for missing tracks.
 */
@Singleton
class AppleCatalogRepository @Inject constructor(
    private val telegramCatalogGateway: TelegramMediaCatalogGateway,
    private val appleMusicScraper: AppleMusicScraperService,
    private val appleCatalogDao: AppleCatalogDao,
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

    suspend fun getSelectedChat(): Pair<Long, String>? = tokenStore.getSelectedMusicChat()

    suspend fun listAccessibleChats(limit: Int = 60): Result<List<TelegramChatSummary>> =
        telegramCatalogGateway.listChats(limit)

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
            Triple(
                fetched.size,
                (missing.size - fetched.size).coerceAtLeast(0),
                alreadyCached.size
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
}
