package com.hitarashi.multibox.data.video

import com.hitarashi.multibox.core.model.media.MediaStreamKind
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.utils.MultiboxDirectories
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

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
@Singleton
class VideoDownloadManager internal constructor(
    private val telegramGateway: TelegramMediaCatalogGateway,
    private val mediaCatalogDao: MediaCatalogDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val destinationResolver: (title: String, stream: TelegramMediaStreamEntity) -> File,
    private val deleteFile: (String?) -> Boolean
) {
    @Inject
    constructor(
        telegramGateway: TelegramMediaCatalogGateway,
        mediaCatalogDao: MediaCatalogDao
    ) : this(
        telegramGateway = telegramGateway,
        mediaCatalogDao = mediaCatalogDao,
        ioDispatcher = Dispatchers.IO,
        destinationResolver = { title, stream ->
            MultiboxDirectories.offlineVideoStreamFile(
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

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val concurrencySemaphore = Semaphore(2)
    private val activeJobs = ConcurrentHashMap<TelegramVideoStreamKey, Job>()
    private val activeFileIds = ConcurrentHashMap<TelegramVideoStreamKey, Int>()

    private val _downloadStates = MutableStateFlow<Map<TelegramVideoStreamKey, VideoDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<TelegramVideoStreamKey, VideoDownloadState>> = _downloadStates.asStateFlow()

    fun enqueueEpisodesDownload(
        showTitle: String,
        episodes: List<MediaEpisodeGroup>,
        preferredQualityLabel: String? = null,
        selectedAudioLangs: Set<String> = emptySet(),
        selectedSubLangs: Set<String> = emptySet(),
        includeVideo: Boolean = true,
        includeFonts: List<TelegramMediaStreamEntity> = emptyList()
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
            addAll(includeFonts)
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
        if (!existingLocal.isNullOrBlank() && File(existingLocal).exists()) return false

        val key = TelegramVideoStreamKey(stream.telegramChatId, stream.telegramMessageId)
        if (activeJobs[key]?.isActive == true) return false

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
                Timber.w(
                    t,
                    "Failed video download for chat=%d msg=%d",
                    stream.telegramChatId,
                    stream.telegramMessageId
                )
                updateState(key, VideoDownloadState.Failed(t.localizedMessage ?: "Download failed"))
            } finally {
                activeJobs.remove(key)
                activeFileIds.remove(key)
            }
        }
        activeJobs[key] = job
        return true
    }

    fun cancelDownload(chatId: Long, messageId: Long) {
        val key = TelegramVideoStreamKey(chatId, messageId)
        val activeFileId = activeFileIds.remove(key)
        activeJobs.remove(key)?.cancel()
        removeState(key)
        if (activeFileId != null) {
            scope.launch {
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
        activeFileIds[key] = resolvedFileId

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

        val sourcePath = try {
            val initialReady = streamState.localPath?.takeIf {
                streamState.isDownloadingCompleted && File(it).exists()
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

        val sourceFile = File(sourcePath)
        check(sourceFile.exists() && sourceFile.length() > 0L) {
            "Downloaded Telegram file is missing or empty."
        }

        val destination = destinationResolver(showTitle, stream)
        destination.parentFile?.let { parent ->
            if (!parent.exists()) parent.mkdirs()
        }
        val tempDest = File(destination.parentFile, ".${destination.name}.part")
        sourceFile.inputStream().use { input ->
            tempDest.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        if (destination.exists()) {
            destination.delete()
        }
        if (!tempDest.renameTo(destination)) {
            tempDest.copyTo(destination, overwrite = true)
            tempDest.delete()
        }

        mediaCatalogDao.updateStreamLocalPath(
            chatId = stream.telegramChatId,
            messageId = stream.telegramMessageId,
            localPath = destination.absolutePath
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
            episode.videoStreams.any { !it.localPath.isNullOrBlank() && File(it.localPath).exists() }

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
