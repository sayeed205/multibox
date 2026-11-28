package com.hitarashi.multibox.data.service.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamState
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.applemusic.TelegramStreamCacheManager
import kotlinx.coroutines.runBlocking
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Media3 [DataSource.Factory] delegating `tg://` URIs to [TdlibAudioDataSource] for progressive
 * byte-range streaming while forwarding standard `content://`, `file://`, and `http(s)://` URIs
 * to [DefaultDataSource.Factory].
 */
@OptIn(UnstableApi::class)
internal class MultiboxMediaDataSourceFactory(
    context: Context,
    private val telegramGateway: TelegramMediaCatalogGateway,
    streamCacheManager: TelegramStreamCacheManager? = null
) : DataSource.Factory {
    private val defaultFactory = DefaultDataSource.Factory(context)
    private val telegramFactory: DataSource.Factory =
        streamCacheManager?.createTelegramDataSourceFactory()
            ?: DataSource.Factory { TdlibAudioDataSource(telegramGateway) }

    override fun createDataSource(): DataSource {
        return RoutingDataSource(
            defaultDataSource = defaultFactory.createDataSource(),
            telegramDataSource = telegramFactory.createDataSource()
        )
    }

    private class RoutingDataSource(
        private val defaultDataSource: DataSource,
        private val telegramDataSource: DataSource
    ) : DataSource {
        private var active: DataSource? = null

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            defaultDataSource.addTransferListener(transferListener)
            telegramDataSource.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val target = if (dataSpec.uri.scheme.equals("tg", ignoreCase = true)) {
                telegramDataSource
            } else {
                defaultDataSource
            }
            active = target
            return target.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        }

        override fun getUri(): Uri? = active?.uri

        override fun close() {
            try {
                active?.close()
            } finally {
                active = null
            }
        }
    }
}

/**
 * Streams audio progressively from TDLib's local temp/cached file without waiting for the entire
 * multi-megabyte track to finish downloading first.
 */
@OptIn(UnstableApi::class)
internal class TdlibAudioDataSource(
    private val telegramGateway: TelegramMediaCatalogGateway
) : BaseDataSource(/* isNetwork = */ true) {

    private val closed = AtomicBoolean(false)
    private var currentUri: Uri? = null
    private var activeFileId: Int = 0
    private var currentPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var streamState: TelegramFileStreamState? = null
    private var randomAccessFile: RandomAccessFile? = null
    private var openedPath: String? = null

    override fun open(dataSpec: DataSpec): Long {
        closed.set(false)
        currentUri = dataSpec.uri
        transferInitializing(dataSpec)

        val segments = dataSpec.uri.pathSegments
        val chatId = segments.getOrNull(0)?.toLongOrNull()
        val messageId = segments.getOrNull(2)?.toLongOrNull()
        val requestedFileId = dataSpec.uri.getQueryParameter("file")?.toIntOrNull() ?: 0

        activeFileId = runBlocking {
            telegramGateway.resolvePlayableFileId(
                fileId = requestedFileId,
                chatId = chatId,
                messageId = messageId
            )
        }.getOrElse { err ->
            throw IOException("Failed resolving Telegram audio file: ${err.message}", err)
        }

        currentPosition = dataSpec.position.coerceAtLeast(0L)
        val initialState = awaitStateForPosition(currentPosition)
        streamState = initialState
        ensureRandomAccessFile(initialState)

        val totalSize = initialState.totalSize
        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            totalSize > 0L -> (totalSize - currentPosition).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }

        Timber.d(
            "Opened Telegram stream fileId=%d pos=%d totalSize=%d path=%s",
            activeFileId,
            currentPosition,
            totalSize,
            initialState.localPath
        )
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L || closed.get()) return C.RESULT_END_OF_INPUT

        var state = streamState
        var available = state?.availableBytesFrom(currentPosition) ?: 0L
        if (available <= 0L) {
            if (state != null && state.isDownloadingCompleted &&
                state.totalSize > 0L && currentPosition >= state.totalSize
            ) {
                return C.RESULT_END_OF_INPUT
            }
            if (closed.get()) return C.RESULT_END_OF_INPUT
            state = awaitStateForPosition(currentPosition)
            streamState = state
            available = state.availableBytesFrom(currentPosition)
            if (available <= 0L) {
                return C.RESULT_END_OF_INPUT
            }
        }

        val currentState = state!!
        ensureRandomAccessFile(currentState)
        val raf = randomAccessFile ?: return C.RESULT_END_OF_INPUT

        val maxToRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            minOf(length.toLong(), available)
        } else {
            minOf(length.toLong(), available, bytesRemaining)
        }.toInt()

        if (maxToRead <= 0) return C.RESULT_END_OF_INPUT

        raf.seek(currentPosition)
        val readCount = raf.read(buffer, offset, maxToRead)
        if (readCount <= 0) {
            if (currentState.isDownloadingCompleted) {
                return C.RESULT_END_OF_INPUT
            }
            // OS file flush slightly behind TDLib UpdateFile counter; retry on next poll cycle.
            Thread.sleep(25L)
            return read(buffer, offset, length)
        }

        currentPosition += readCount
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= readCount
        }
        bytesTransferred(readCount)
        return readCount
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        closed.set(true)
        currentUri = null
        openedPath = null
        streamState = null
        val hadActiveFile = randomAccessFile != null
        try {
            randomAccessFile?.close()
        } catch (err: IOException) {
            Timber.w(err, "Error closing Telegram RandomAccessFile")
        } finally {
            randomAccessFile = null
            if (hadActiveFile) {
                transferEnded()
            }
        }
    }

    private fun awaitStateForPosition(position: Long): TelegramFileStreamState {
        if (closed.get()) {
            throw IOException("Telegram stream closed.")
        }
        return runBlocking {
            telegramGateway.awaitFileBytes(fileId = activeFileId, position = position)
        }.getOrElse { err ->
            throw IOException("Telegram stream stalled at offset $position: ${err.message}", err)
        }
    }

    private fun ensureRandomAccessFile(state: TelegramFileStreamState) {
        val path = state.localPath?.takeIf { it.isNotBlank() }
            ?: throw IOException("Telegram file $activeFileId has no local cache path yet.")
        if (path == openedPath && randomAccessFile != null) return

        randomAccessFile?.let { previous ->
            runCatching { previous.close() }
        }
        randomAccessFile = RandomAccessFile(File(path), "r")
        openedPath = path
    }
}
