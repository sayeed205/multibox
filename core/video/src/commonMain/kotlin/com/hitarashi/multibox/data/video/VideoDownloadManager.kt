package com.hitarashi.multibox.data.video

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.utils.MultiboxDirectories
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM

data class TelegramVideoStreamKey(
    val chatId: Long,
    val messageId: Long
)

sealed interface VideoDownloadState {
    data object Queued : VideoDownloadState
    data class Downloading(
        val fileId: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : VideoDownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data class Failed(val message: String) : VideoDownloadState
}

/**
 * Offline download manager for Telegram show, anime, and movie streams.
 * Downloads requested video/audio/subtitle streams via TDLib into `Download/Multibox/<Type>/<Title>/...`
 * and updates `local_path` in [MediaCatalogDao] for seamless offline playback.
 */
class VideoDownloadManager internal constructor(
    private val telegramGateway: TelegramFileStreamGateway,
    private val mediaCatalogDao: MediaCatalogDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val destinationResolver: (title: String, stream: TelegramMediaStreamEntity) -> String,
    private val deleteFile: (String?) -> Boolean
) {
    constructor(
        telegramGateway: TelegramFileStreamGateway,
        mediaCatalogDao: MediaCatalogDao
    ) : this(
        telegramGateway = telegramGateway,
        mediaCatalogDao = mediaCatalogDao,
        ioDispatcher = platformIoDispatcher,
        destinationResolver = { title, stream ->
            MultiboxDirectories.offlineVideoStreamPath(
                mediaType = stream.mediaType,
                title = title,
                seasonNumber = stream.seasonNumber,
                episodeNumber = stream.episodeNumber,
                kind = stream.kind,
                lang = stream.lang,
                originalFileName = stream.fileName,
                mimeType = stream.mimeType
            )
        },
        deleteFile = MultiboxDirectories::deleteManagedVideoFile
    )

    private val logger = Logger.withTag("VideoDownload")
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val concurrencySemaphore = Semaphore(2)
    private val jobsMutex = Mutex()
    private val activeJobs = mutableMapOf<TelegramVideoStreamKey, Job>()
    private val activeFileIds = mutableMapOf<TelegramVideoStreamKey, Int>()

    private val _downloadStates = MutableStateFlow<Map<TelegramVideoStreamKey, VideoDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<TelegramVideoStreamKey, VideoDownloadState>> = _downloadStates.asStateFlow()

    fun enqueueEpisodesDownload(
        showTitle: String,
        episodes: List<MediaEpisodeGroup>,
        preferredQualityLabel: String? = null,
        selectedAudioLangs: Set<String> = emptySet(),
        selectedSubLangs: Set<String> = emptySet(),
        includeVideo: Boolean = true
    ): Int {
        var queued = 0
        val streamsToQueue = buildList {
            for (ep in episodes) {
                if (includeVideo && ep.videoStreams.isNotEmpty()) {
                    val chosenVideo = preferredQualityLabel?.takeIf { it.isNotBlank() }?.let { pref ->
                        ep.videoStreams.firstOrNull { it.qualityLabel.equals(pref, ignoreCase = true) }
                    } ?: ep.videoStreams.maxWithOrNull(
                        compareBy<TelegramMediaStreamEntity> { it.height }.thenBy { it.fileSizeBytes }
                    ) ?: ep.videoStreams.first()
                    add(chosenVideo)
                }
                if (selectedAudioLangs.isNotEmpty()) {
                    ep.audioStreams
                        .filter { it.lang?.lowercase() in selectedAudioLangs }
                        .forEach { add(it) }
                }
                if (selectedSubLangs.isNotEmpty()) {
                    ep.subtitleStreams
                        .filter { it.lang?.lowercase() in selectedSubLangs }
                        .forEach { add(it) }
                }
            }
        }

        streamsToQueue.distinctBy { it.telegramChatId to it.telegramMessageId }.forEach { stream ->
            if (enqueueStreamDownload(showTitle, stream)) {
                queued++
            }
        }
        return queued
    }

    fun enqueueStreamDownload(showTitle: String, stream: TelegramMediaStreamEntity): Boolean {
        val existingLocal = stream.localPath
        if (!existingLocal.isNullOrBlank() && FileSystem.SYSTEM.exists(existingLocal.toPath())) return false

        val key = TelegramVideoStreamKey(stream.telegramChatId, stream.telegramMessageId)
        val alreadyActive = _downloadStates.value[key].let {
            it is VideoDownloadState.Queued || it is VideoDownloadState.Downloading
        }
        if (alreadyActive) return false

        updateState(key, VideoDownloadState.Queued)
        val job = scope.launch {
            try {
                concurrencySemaphore.withPermit {
                    performDownload(showTitle, stream, key)
                }
            } catch (cancel: CancellationException) {
                removeState(key)
                throw cancel
            } catch (t: Throwable) {
                logger.w(t) {
                    "Failed video download for chat=${stream.telegramChatId} msg=${stream.telegramMessageId}"
                }
                updateState(key, VideoDownloadState.Failed(t.message ?: "Download failed"))
            } finally {
                jobsMutex.withLock {
                    activeJobs.remove(key)
                    activeFileIds.remove(key)
                }
            }
        }
        scope.launch {
            jobsMutex.withLock {
                activeJobs[key] = job
            }
        }
        return true
    }

    fun cancelDownload(chatId: Long, messageId: Long) {
        val key = TelegramVideoStreamKey(chatId, messageId)
        removeState(key)
        scope.launch {
            val (job, activeFileId) = jobsMutex.withLock {
                activeJobs.remove(key) to activeFileIds.remove(key)
            }
            job?.cancel()
            if (activeFileId != null) {
                runCatching { telegramGateway.cancelFileDownload(activeFileId) }
            }
        }
    }

    suspend fun deleteEpisodeDownloads(episode: MediaEpisodeGroup) = withContext(ioDispatcher) {
        val allStreams = episode.videoStreams + episode.audioStreams + episode.subtitleStreams
        allStreams.forEach { stream ->
            cancelDownload(stream.telegramChatId, stream.telegramMessageId)
            deleteFile(stream.localPath)
            mediaCatalogDao.updateStreamLocalPath(stream.telegramChatId, stream.telegramMessageId, null)
        }
    }

    private suspend fun performDownload(
        showTitle: String,
        stream: TelegramMediaStreamEntity,
        key: TelegramVideoStreamKey
    ) {
        val resolvedFileId = telegramGateway.resolvePlayableFileId(
            fileId = stream.fileId,
            chatId = stream.telegramChatId,
            messageId = stream.telegramMessageId
        ).getOrThrow()
        jobsMutex.withLock {
            activeFileIds[key] = resolvedFileId
        }

        val streamState = telegramGateway.requestFileStream(resolvedFileId, offset = 0L).getOrThrow()
        updateState(
            key,
            VideoDownloadState.Downloading(
                fileId = resolvedFileId,
                downloadedBytes = streamState.downloadedPrefixSize,
                totalBytes = maxOf(streamState.totalSize, stream.fileSizeBytes)
            )
        )

        val progressCollector = scope.launch {
            telegramGateway.fileStreamUpdates.collect { update ->
                if (update.fileId == resolvedFileId) {
                    updateState(
                        key,
                        VideoDownloadState.Downloading(
                            fileId = resolvedFileId,
                            downloadedBytes = update.downloadedPrefixSize,
                            totalBytes = maxOf(update.totalSize, stream.fileSizeBytes)
                        )
                    )
                }
            }
        }

        val fs = FileSystem.SYSTEM
        val sourcePathStr = try {
            val initialReady = streamState.localPath?.takeIf {
                streamState.isDownloadingCompleted && fs.exists(it.toPath())
            }
            initialReady ?: run {
                val path = telegramGateway.ensureLocalFile(
                    fileId = resolvedFileId,
                    chatId = stream.telegramChatId,
                    messageId = stream.telegramMessageId
                ).getOrThrow()
                delay(50L)
                path
            }
        } finally {
            progressCollector.cancel()
        }

        val sourcePath = sourcePathStr.toPath()
        val sourceSize = fs.metadataOrNull(sourcePath)?.size ?: 0L
        check(fs.exists(sourcePath) && sourceSize > 0L) {
            "Downloaded Telegram file is missing or empty."
        }

        val destinationStr = destinationResolver(showTitle, stream)
        val destination = destinationStr.toPath()
        destination.parent?.let { parent ->
            fs.createDirectories(parent)
        }
        val tempDest = destination.parent!!.resolve(".${destination.name}.part")
        fs.copy(sourcePath, tempDest)
        if (fs.exists(destination)) {
            fs.delete(destination)
        }
        runCatching { fs.atomicMove(tempDest, destination) }.getOrElse {
            fs.copy(tempDest, destination)
            runCatching { fs.delete(tempDest) }
        }

        mediaCatalogDao.updateStreamLocalPath(
            chatId = stream.telegramChatId,
            messageId = stream.telegramMessageId,
            localPath = destination.toString()
        )
        removeState(key)
    }

    private fun updateState(key: TelegramVideoStreamKey, state: VideoDownloadState) {
        _downloadStates.update { current -> current + (key to state) }
    }

    private fun removeState(key: TelegramVideoStreamKey) {
        _downloadStates.update { current -> current - key }
    }

    companion object {
        fun isEpisodeDownloaded(episode: MediaEpisodeGroup): Boolean =
            episode.videoStreams.any { !it.localPath.isNullOrBlank() && FileSystem.SYSTEM.exists(it.localPath!!.toPath()) }

        fun isEpisodeDownloading(
            episode: MediaEpisodeGroup,
            states: Map<TelegramVideoStreamKey, VideoDownloadState>
        ): Boolean =
            episode.videoStreams.any { stream ->
                val state = states[TelegramVideoStreamKey(stream.telegramChatId, stream.telegramMessageId)]
                state is VideoDownloadState.Queued || state is VideoDownloadState.Downloading
            }

        fun episodeDownloadProgress(
            episode: MediaEpisodeGroup,
            states: Map<TelegramVideoStreamKey, VideoDownloadState>
        ): Float? {
            val active = episode.videoStreams.firstNotNullOfOrNull { stream ->
                states[TelegramVideoStreamKey(stream.telegramChatId, stream.telegramMessageId)] as? VideoDownloadState.Downloading
            }
            return active?.progress
        }
    }
}
