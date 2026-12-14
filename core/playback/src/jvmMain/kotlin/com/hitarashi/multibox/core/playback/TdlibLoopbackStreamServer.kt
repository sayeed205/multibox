package com.hitarashi.multibox.core.playback

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import java.io.BufferedInputStream
import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlinx.coroutines.runBlocking

internal data class ByteRangeRequest(
    val start: Long,
    val endInclusive: Long,
    val isPartial: Boolean
)

internal object HttpRangeParser {
    fun parse(rangeHeader: String?, totalSize: Long): ByteRangeRequest? {
        if (totalSize <= 0L) return ByteRangeRequest(0L, -1L, isPartial = false)
        val raw = rangeHeader?.trim().orEmpty()
        if (raw.isEmpty() || !raw.startsWith("bytes=", ignoreCase = true)) {
            return ByteRangeRequest(0L, totalSize - 1L, isPartial = false)
        }
        val spec = raw.substringAfter("=").substringBefore(",").trim()
        val dashIdx = spec.indexOf('-')
        if (dashIdx < 0) return null
        val startPart = spec.substring(0, dashIdx).trim()
        val endPart = spec.substring(dashIdx + 1).trim()
        return if (startPart.isEmpty()) {
            // Suffix byte range: bytes=-500
            val suffixLen = endPart.toLongOrNull()?.takeIf { it > 0L } ?: return null
            val start = (totalSize - suffixLen).coerceAtLeast(0L)
            ByteRangeRequest(start = start, endInclusive = totalSize - 1L, isPartial = true)
        } else {
            val start = startPart.toLongOrNull()?.takeIf { it >= 0L } ?: return null
            if (start >= totalSize) return null
            val requestedEnd = if (endPart.isEmpty()) totalSize - 1L else endPart.toLongOrNull() ?: return null
            val clampedEnd = min(requestedEnd, totalSize - 1L)
            if (clampedEnd < start) return null
            ByteRangeRequest(start = start, endInclusive = clampedEnd, isPartial = true)
        }
    }
}

/**
 * Local loopback HTTP/1.1 range server (`127.0.0.1:<ephemeral-port>`) that exposes
 * `tg://chat/{chatId}/msg/{messageId}?file={fileId}` URIs to Desktop `mpv` processes using
 * [TelegramFileStreamGateway] progressive chunk awaits.
 */
class TdlibLoopbackStreamServer(
    private val telegramGateway: TelegramFileStreamGateway
) {
    private val log = Logger.withTag("TdlibLoopbackServer")
    private val lock = Any()
    private val running = AtomicBoolean(false)
    private val sessionToken: String = ByteArray(24).also { SecureRandom().nextBytes(it) }
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }
    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var executor: ExecutorService? = null
    @Volatile
    private var acceptThread: Thread? = null

    val port: Int
        get() = serverSocket?.localPort ?: -1

    fun startIfNeeded(): Int {
        serverSocket?.let { if (!it.isClosed) return it.localPort }
        synchronized(lock) {
            serverSocket?.let { if (!it.isClosed) return it.localPort }
            val socket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            val pool = Executors.newCachedThreadPool { r ->
                Thread(r, "multibox-tg-loopback").apply { isDaemon = true }
            }
            serverSocket = socket
            executor = pool
            running.set(true)
            acceptThread = Thread({ acceptLoop(socket, pool) }, "multibox-tg-accept").apply {
                isDaemon = true
                start()
            }
            log.i { "Started TDLib loopback range proxy on 127.0.0.1:${socket.localPort}" }
            return socket.localPort
        }
    }

    /**
     * Converts any local path, HTTP URL, or `tg://` URI into an `mpv`-playable location.
     */
    fun resolvePlayableTarget(uriOrPath: String): String {
        val trimmed = uriOrPath.trim()
        val ref = TelegramStreamLocator.parse(trimmed) ?: return trimmed
        val activePort = startIfNeeded()
        return "http://127.0.0.1:$activePort/tg/${ref.chatId}/${ref.messageId}?file=${ref.fileId}&token=$sessionToken"
    }

    fun close() {
        synchronized(lock) {
            running.set(false)
            runCatching { serverSocket?.close() }
            serverSocket = null
            executor?.shutdownNow()
            executor = null
            acceptThread?.interrupt()
            acceptThread = null
        }
    }

    private fun acceptLoop(server: ServerSocket, pool: ExecutorService) {
        while (running.get() && !server.isClosed) {
            val client = runCatching { server.accept() }.getOrNull() ?: break
            pool.execute { handleClient(client) }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val headers = readHttpHeaders(input) ?: return
            val requestLine = headers.first
            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                writeSimpleStatus(output, "400 Bad Request")
                return
            }
            val method = parts[0].uppercase()
            val target = parts[1]
            if (method != "GET" && method != "HEAD") {
                writeSimpleStatus(output, "405 Method Not Allowed")
                return
            }

            val parsed = parseHttpTarget(target)
            if (parsed == null) {
                writeSimpleStatus(output, "404 Not Found")
                return
            }
            val (ref, providedToken) = parsed
            if (!isTokenValid(providedToken)) {
                writeSimpleStatus(output, "403 Forbidden")
                return
            }

            val resolvedFileId = runBlocking {
                telegramGateway.resolvePlayableFileId(
                    fileId = ref.fileId,
                    chatId = ref.chatId,
                    messageId = ref.messageId
                )
            }.getOrElse { err ->
                log.w(err) { "Failed to resolve TDLib fileId for $ref" }
                writeSimpleStatus(output, "502 Bad Gateway")
                return
            }

            val initialState = runBlocking {
                telegramGateway.awaitFileBytes(fileId = resolvedFileId, position = 0L)
            }.getOrElse { err ->
                log.w(err) { "Initial TDLib stream wait failed for fileId=$resolvedFileId" }
                writeSimpleStatus(output, "504 Gateway Timeout")
                return
            }

            val path = initialState.localPath?.takeIf { it.isNotBlank() }
            if (path == null) {
                writeSimpleStatus(output, "503 Service Unavailable")
                return
            }
            val fileObj = File(path)
            val totalSize = initialState.totalSize.takeIf { it > 0L }
                ?: fileObj.takeIf { initialState.isDownloadingCompleted && it.exists() }?.length()
                ?: 0L

            if (totalSize <= 0L) {
                writeSimpleStatus(output, "503 Service Unavailable")
                return
            }

            val rangeHeader = headers.second["range"]
            val parsedRange = HttpRangeParser.parse(rangeHeader, totalSize)
            if (parsedRange == null) {
                output.write(
                    (
                        "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                            "Content-Range: bytes */$totalSize\r\n" +
                            "Connection: close\r\n\r\n"
                        ).encodeToByteArray()
                )
                output.flush()
                return
            }

            val contentLength = parsedRange.endInclusive - parsedRange.start + 1L
            val headerBlock = buildString {
                if (parsedRange.isPartial) {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Range: bytes ${parsedRange.start}-${parsedRange.endInclusive}/$totalSize\r\n")
                } else {
                    append("HTTP/1.1 200 OK\r\n")
                }
                append("Accept-Ranges: bytes\r\n")
                append("Content-Type: application/octet-stream\r\n")
                append("Content-Length: $contentLength\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(headerBlock.encodeToByteArray())
            output.flush()

            if (method == "HEAD") return

            streamRange(
                output = output,
                fileId = resolvedFileId,
                start = parsedRange.start,
                endInclusive = parsedRange.endInclusive
            )
        }
    }

    private fun streamRange(
        output: OutputStream,
        fileId: Int,
        start: Long,
        endInclusive: Long
    ) {
        var pos = start
        val buffer = ByteArray(64 * 1024)
        var openedPath: String? = null
        var raf: RandomAccessFile? = null
        try {
            while (pos <= endInclusive && running.get()) {
                val state = runBlocking {
                    telegramGateway.awaitFileBytes(fileId = fileId, position = pos)
                }.getOrThrow()
                val path = state.localPath?.takeIf { it.isNotBlank() } ?: break
                if (path != openedPath || raf == null) {
                    runCatching { raf?.close() }
                    raf = RandomAccessFile(File(path), "r")
                    openedPath = path
                }
                val available = state.availableBytesFrom(pos)
                val remaining = (endInclusive - pos + 1L).coerceAtLeast(0L)
                val toRead = min(buffer.size.toLong(), min(available.coerceAtLeast(1L), remaining)).toInt()
                if (toRead <= 0) break
                raf.seek(pos)
                val read = raf.read(buffer, 0, toRead)
                if (read <= 0) {
                    if (state.isDownloadingCompleted) break
                    continue
                }
                output.write(buffer, 0, read)
                pos += read
            }
            output.flush()
        } catch (_: Exception) {
            // Client closed early (e.g. mpv seeked to another offset) — expected during scrubbing.
        } finally {
            runCatching { raf?.close() }
        }
    }

    private fun isTokenValid(providedToken: String?): Boolean {
        if (providedToken.isNullOrEmpty()) return false
        return MessageDigest.isEqual(
            providedToken.encodeToByteArray(),
            sessionToken.encodeToByteArray()
        )
    }

    private fun parseHttpTarget(target: String): Pair<TelegramStreamRef, String?>? {
        val pathOnly = target.substringBefore('?')
        val query = target.substringAfter('?', "")
        val segments = pathOnly.trimStart('/').split('/')
        if (segments.size < 3 || segments[0] != "tg") return null
        val chatId = segments[1].toLongOrNull() ?: return null
        val messageId = segments[2].toLongOrNull() ?: return null
        val params = query.split('&')
        val fileId = params
            .firstOrNull { it.startsWith("file=") }
            ?.substringAfter("file=")
            ?.toIntOrNull()
            ?: 0
        val token = params
            .firstOrNull { it.startsWith("token=") }
            ?.substringAfter("token=")
        return TelegramStreamRef(chatId = chatId, messageId = messageId, fileId = fileId) to token
    }

    private fun readHttpHeaders(input: BufferedInputStream): Pair<String, Map<String, String>>? {
        val lines = mutableListOf<String>()
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) break
            if (b == '\n'.code) {
                val line = sb.toString().trimEnd('\r')
                sb.clear()
                if (line.isEmpty()) break
                lines.add(line)
                if (lines.size > 64) break
            } else {
                sb.append(b.toChar())
            }
        }
        val firstLine = lines.firstOrNull() ?: return null
        val map = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val idx = line.indexOf(':')
            if (idx > 0) {
                map[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        return firstLine to map
    }

    private fun writeSimpleStatus(output: OutputStream, status: String) {
        output.write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".encodeToByteArray())
        output.flush()
    }
}
