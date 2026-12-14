package com.hitarashi.multibox.data.applemusic

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.AudioCodecVariantSelector
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.toDomainModel
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.MultiboxDirectories
import com.hitarashi.multibox.utils.PlatformLock
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM

data class TelegramVariantKey(
    val appleTrackId: String,
    val codec: String
)

sealed interface TelegramDownloadState {
    data object Queued : TelegramDownloadState
    data class Downloading(
        val fileId: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : TelegramDownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data class Failed(val message: String) : TelegramDownloadState
}

/**
 * Deep offline-download coordinator for Telegram music variants.
 * Streams full files through TDLib, writes them cleanly under `Download/Multibox/Music/...`,
 * updates [AppleCatalogDao] `local_path`, and refreshes [AppleCatalogRepository] so playback
 * switches seamlessly between streaming and local files with zero library duplication.
 */
class TelegramDownloadManager internal constructor(
    private val telegramGateway: TelegramFileStreamGateway,
    private val appleCatalogDao: AppleCatalogDao,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val codecSupport: PlatformAudioCodecSupport,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val ioDispatcher: CoroutineDispatcher,
    private val destinationResolver: (artist: String, album: String, title: String, codecLabel: String, fileName: String, mimeType: String?) -> String,
    private val deleteFile: (String?) -> Boolean
) {
    constructor(
        telegramGateway: TelegramFileStreamGateway,
        appleCatalogDao: AppleCatalogDao,
        appleCatalogRepository: AppleCatalogRepository,
        codecSupport: PlatformAudioCodecSupport,
        userPreferencesRepository: UserPreferencesRepository
    ) : this(
        telegramGateway = telegramGateway,
        appleCatalogDao = appleCatalogDao,
        appleCatalogRepository = appleCatalogRepository,
        codecSupport = codecSupport,
        userPreferencesRepository = userPreferencesRepository,
        ioDispatcher = platformIoDispatcher,
        destinationResolver = { artist, album, title, codecLabel, fileName, mimeType ->
            MultiboxDirectories.offlineMusicTrackPath(
                artist = artist,
                album = album,
                title = title,
                codecLabel = codecLabel,
                originalFileName = fileName,
                mimeType = mimeType
            )
        },
        deleteFile = MultiboxDirectories::deleteManagedAudioFile
    )
    private val log = Logger.withTag("TelegramDownloadMgr")
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val concurrencySemaphore = Semaphore(2)
    private val trackingLock = PlatformLock()
    private val activeJobs = HashMap<TelegramVariantKey, Job>()
    private val activeFileIds = HashMap<TelegramVariantKey, Int>()

    private val _downloadStates = MutableStateFlow<Map<TelegramVariantKey, TelegramDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<TelegramVariantKey, TelegramDownloadState>> = _downloadStates.asStateFlow()

    suspend fun enqueueDownload(trackId: String, codec: String? = null) {
        val variant = resolveVariantToDownload(trackId, codec) ?: return
        val existingLocal = variant.localPath
        if (!existingLocal.isNullOrBlank() && FileSystem.SYSTEM.exists(existingLocal.toPath())) return

        val key = TelegramVariantKey(variant.appleTrackId, variant.codec)
        if (trackingLock.withLock { activeJobs[key]?.isActive == true }) return

        updateState(key, TelegramDownloadState.Queued)
        val job = scope.launch {
            try {
                concurrencySemaphore.withPermit {
                    performDownload(variant, key)
                }
            } catch (cancel: CancellationException) {
                removeState(key)
                throw cancel
            } catch (t: Throwable) {
                log.w(t) { "Failed offline download for track=${variant.appleTrackId} codec=${variant.codec}" }
                updateState(
                    key,
                    TelegramDownloadState.Failed(t.message ?: "Download failed.")
                )
            } finally {
                trackingLock.withLock {
                    activeJobs.remove(key)
                    activeFileIds.remove(key)
                }
            }
        }
        trackingLock.withLock {
            activeJobs[key] = job
        }
    }

    suspend fun enqueueBatchDownload(trackIds: List<String>) {
        trackIds.distinct().forEach { trackId ->
            enqueueDownload(trackId, codec = null)
        }
    }

    /**
     * Queues offline downloads for Telegram tracks matching [songIds] whose best variant is not yet
     * downloaded. Returns the number of tracks newly queued.
     */
    suspend fun enqueueBatchDownloadBySongIds(songIds: List<Long>): Int = withContext(ioDispatcher) {
        val targetNegativeIds = songIds.filter { it < 0L }.toSet()
        if (targetNegativeIds.isEmpty()) return@withContext 0
        val allVariants = appleCatalogDao.getAllVariants()
        val variantsByTrackId = allVariants.groupBy { it.appleTrackId }
        val dolbySupported = codecSupport.supportsDolbyEac3()
        val preferredCodec = userPreferencesRepository.telegramPreferredCodecFlow.first()

        var queuedCount = 0
        for ((trackId, entityVariants) in variantsByTrackId) {
            val mappedSongId = AppleCatalogRepository.stableNegativeId("tg_song", trackId)
            if (mappedSongId !in targetNegativeIds) continue
            val domainVariants = entityVariants.map { it.toDomainModel() }
            val localExists = domainVariants.any {
                val lp = it.localPath
                !lp.isNullOrBlank() && FileSystem.SYSTEM.exists(lp.toPath())
            }
            if (localExists) {
                continue
            }
            val selected = AudioCodecVariantSelector.selectDefault(
                domainVariants,
                dolbySupported,
                preferredCodec
            ) ?: continue
            enqueueDownload(trackId, selected.codec)
            queuedCount++
        }
        queuedCount
    }

    suspend fun enqueueDownloadBySongId(songId: Long): Boolean =
        enqueueBatchDownloadBySongIds(listOf(songId)) > 0

    suspend fun deleteBatchDownloadsBySongIds(songIds: List<Long>): Int = withContext(ioDispatcher) {
        val targetNegativeIds = songIds.filter { it < 0L }.toSet()
        if (targetNegativeIds.isEmpty()) return@withContext 0
        val allVariants = appleCatalogDao.getAllVariants()
        val variantsByTrackId = allVariants.groupBy { it.appleTrackId }
        var removedCount = 0
        for ((trackId, entityVariants) in variantsByTrackId) {
            val mappedSongId = AppleCatalogRepository.stableNegativeId("tg_song", trackId)
            if (mappedSongId !in targetNegativeIds) continue
            for (entity in entityVariants) {
                cancelDownload(trackId, entity.codec)
                if (!entity.localPath.isNullOrBlank()) {
                    deleteFile(entity.localPath)
                    appleCatalogDao.clearVariantLocalPath(trackId, entity.codec)
                    removedCount++
                }
            }
        }
        if (removedCount > 0) {
            appleCatalogRepository.refreshMusicLibraryProjection()
        }
        removedCount
    }

    suspend fun resolveTrackIdMapForSongIds(songIds: List<Long>): Map<Long, String> =
        withContext(ioDispatcher) {
            val targetNegativeIds = songIds.filter { it < 0L }.toSet()
            if (targetNegativeIds.isEmpty()) return@withContext emptyMap()
            val trackIds = appleCatalogDao.getAllVariantTrackIds()
            buildMap {
                for (trackId in trackIds) {
                    val songId = AppleCatalogRepository.stableNegativeId("tg_song", trackId)
                    if (songId in targetNegativeIds) {
                        put(songId, trackId)
                    }
                }
            }
        }

    fun cancelDownload(trackId: String, codec: String) {
        val key = TelegramVariantKey(trackId, codec)
        val (activeFileId, activeJob) = trackingLock.withLock {
            activeFileIds.remove(key) to activeJobs.remove(key)
        }
        activeJob?.cancel()
        removeState(key)
        if (activeFileId != null) {
            scope.launch {
                runCatching { telegramGateway.cancelFileDownload(activeFileId) }
            }
        }
    }

    suspend fun deleteDownload(trackId: String, codec: String) = withContext(ioDispatcher) {
        val key = TelegramVariantKey(trackId, codec)
        cancelDownload(trackId, codec)
        val variants = appleCatalogDao.getAllVariants()
            .filter { it.appleTrackId == trackId && it.codec == codec }
        variants.forEach { entity ->
            deleteFile(entity.localPath)
        }
        appleCatalogDao.clearVariantLocalPath(trackId, codec)
        appleCatalogRepository.refreshMusicLibraryProjection()
    }

    suspend fun deleteAllDownloads() = withContext(ioDispatcher) {
        val activeKeys = trackingLock.withLock { activeJobs.keys.toList() }
        activeKeys.forEach { key ->
            cancelDownload(key.appleTrackId, key.codec)
        }
        val paths = appleCatalogDao.getDownloadedLocalPaths()
        paths.forEach { path -> deleteFile(path) }
        appleCatalogDao.clearAllLocalPaths()
        appleCatalogRepository.refreshMusicLibraryProjection()
    }

    suspend fun findTrackBySongId(songId: Long): AppleMusicTrackWithVariants? = withContext(ioDispatcher) {
        if (songId >= 0L) return@withContext null
        val allVariants = appleCatalogDao.getAllVariants()
        val matchingTrackId = allVariants
            .asSequence()
            .map { it.appleTrackId }
            .distinct()
            .firstOrNull { trackId ->
                AppleCatalogRepository.stableNegativeId("tg_song", trackId) == songId
            } ?: return@withContext null

        val trackEntity = appleCatalogDao.getTracksByIds(listOf(matchingTrackId)).firstOrNull()
        val dolbySupported = codecSupport.supportsDolbyEac3()
        val preferredCodec = userPreferencesRepository.telegramPreferredCodecFlow.first()
        val domainVariants = allVariants
            .filter { it.appleTrackId == matchingTrackId }
            .map { it.toDomainModel() }
            .sortedByDescending { AudioCodecVariantSelector.preferenceScore(it.codec) }
        AppleMusicTrackWithVariants(
            appleTrackId = matchingTrackId,
            metadata = trackEntity?.toDomainModel(),
            variants = domainVariants,
            preferredVariant = AudioCodecVariantSelector.selectDefault(
                domainVariants,
                dolbySupported,
                preferredCodec
            )
        )
    }

    fun observeTrackBySongId(songId: Long): Flow<AppleMusicTrackWithVariants?> {
        if (songId >= 0L) return kotlinx.coroutines.flow.flowOf(null)
        return appleCatalogRepository.observeCatalogTracks().map { tracks ->
            tracks.firstOrNull { track ->
                AppleCatalogRepository.stableNegativeId("tg_song", track.appleTrackId) == songId
            }
        }
    }

    private suspend fun resolveVariantToDownload(
        trackId: String,
        requestedCodec: String?
    ): AppleMusicAudioVariant? = withContext(ioDispatcher) {
        val variants = appleCatalogDao.getAllVariants()
            .filter { it.appleTrackId == trackId }
            .map { it.toDomainModel() }
        if (variants.isEmpty()) return@withContext null
        if (!requestedCodec.isNullOrBlank()) {
            variants.firstOrNull { it.codec.equals(requestedCodec, ignoreCase = true) }
                ?: variants.firstOrNull()
        } else {
            val dolbySupported = codecSupport.supportsDolbyEac3()
            val preferredCodec = userPreferencesRepository.telegramPreferredCodecFlow.first()
            AudioCodecVariantSelector.selectDefault(variants, dolbySupported, preferredCodec)
        }
    }

    private suspend fun performDownload(variant: AppleMusicAudioVariant, key: TelegramVariantKey) {
        val resolvedFileId = telegramGateway.resolvePlayableFileId(
            fileId = variant.fileId,
            chatId = variant.telegramChatId,
            messageId = variant.telegramMessageId
        ).getOrThrow()
        trackingLock.withLock { activeFileIds[key] = resolvedFileId }

        var streamState = telegramGateway.requestFileStream(resolvedFileId, offset = 0L).getOrThrow()
        updateState(
            key,
            TelegramDownloadState.Downloading(
                fileId = resolvedFileId,
                downloadedBytes = streamState.downloadedPrefixSize,
                totalBytes = maxOf(streamState.totalSize, variant.fileSizeBytes)
            )
        )

        val progressCollector = scope.launch {
            telegramGateway.fileStreamUpdates.collect { update ->
                if (update.fileId == resolvedFileId) {
                    updateState(
                        key,
                        TelegramDownloadState.Downloading(
                            fileId = resolvedFileId,
                            downloadedBytes = update.downloadedPrefixSize,
                            totalBytes = maxOf(update.totalSize, variant.fileSizeBytes)
                        )
                    )
                }
            }
        }

        val fs = FileSystem.SYSTEM
        val sourcePath = try {
            val initialReady = streamState.localPath?.takeIf {
                streamState.isDownloadingCompleted && fs.exists(it.toPath())
            }
            initialReady ?: run {
                val path = telegramGateway.ensureLocalFile(
                    fileId = resolvedFileId,
                    chatId = variant.telegramChatId,
                    messageId = variant.telegramMessageId
                ).getOrThrow()
                delay(50L)
                path
            }
        } finally {
            progressCollector.cancel()
        }

        val sourceOkioPath = sourcePath.toPath()
        val sourceSize = fs.metadataOrNull(sourceOkioPath)?.size ?: 0L
        check(fs.exists(sourceOkioPath) && sourceSize > 0L) {
            "Downloaded Telegram file is missing or empty."
        }

        val meta = appleCatalogDao.getTracksByIds(listOf(variant.appleTrackId)).firstOrNull()
        val artist = meta?.artistName?.takeIf { it.isNotBlank() } ?: "Telegram Music"
        val album = meta?.albumName?.takeIf { it.isNotBlank() } ?: "Singles"
        val title = meta?.title?.takeIf { it.isNotBlank() }
            ?: variant.fileName.substringBeforeLast('.').ifBlank { variant.appleTrackId }
        val destinationStr = destinationResolver(
            artist,
            album,
            title,
            variant.codecBadge,
            variant.fileName,
            variant.mimeType
        )
        val destination = destinationStr.toPath()
        destination.parent?.let { parent ->
            fs.createDirectories(parent)
        }

        val parentDir = destination.parent?.toString()?.trimEnd('/', '\\') ?: "."
        val tempDest = "$parentDir/.${destination.name}.part".toPath()
        fs.copy(sourceOkioPath, tempDest)
        if (fs.exists(destination)) {
            runCatching { fs.delete(destination) }
        }
        val moved = runCatching {
            fs.atomicMove(tempDest, destination)
            true
        }.getOrDefault(false)
        if (!moved) {
            fs.copy(tempDest, destination)
            runCatching { fs.delete(tempDest) }
        }

        appleCatalogDao.updateVariantLocalPath(
            trackId = variant.appleTrackId,
            codec = variant.codec,
            localPath = destinationStr
        )
        appleCatalogRepository.refreshMusicLibraryProjection()
        removeState(key)
    }

    private fun updateState(key: TelegramVariantKey, state: TelegramDownloadState) {
        _downloadStates.update { current -> current + (key to state) }
    }

    private fun removeState(key: TelegramVariantKey) {
        _downloadStates.update { current -> current - key }
    }
}
