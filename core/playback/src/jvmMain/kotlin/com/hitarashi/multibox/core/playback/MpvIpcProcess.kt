package com.hitarashi.multibox.core.playback

import co.touchlab.kermit.Logger
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface MpvTransport {
    val messages: SharedFlow<MpvCommandSpec.MpvMessage>
    suspend fun ensureStarted(): Result<Unit>
    fun nextRequestId(): Int
    fun sendRaw(commandJsonLine: String): Boolean
    fun release()
}

/**
 * Manages a single Desktop `mpv --idle` process and its JSON IPC Unix domain socket.
 */
class MpvIpcProcess(
    private val buildLaunchArgs: (socketPath: String) -> List<String>,
    private val observedProperties: List<String> = listOf(
        "time-pos",
        "duration",
        "pause",
        "paused-for-cache",
        "speed",
        "volume",
        "audio-codec-name",
        "audio-bitrate",
        "audio-params/samplerate",
        "audio-params/format"
    )
) : MpvTransport {
    private val log = Logger.withTag("MpvIpcProcess")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requestCounter = AtomicInteger(1)
    private val closed = AtomicBoolean(false)
    private val writeLock = Any()

    private var socketPath: File? = null
    private var process: Process? = null
    private var channel: SocketChannel? = null
    private var writer: OutputStreamWriter? = null
    private var readerJob: Job? = null

    private val _messages = MutableSharedFlow<MpvCommandSpec.MpvMessage>(extraBufferCapacity = 128)
    override val messages: SharedFlow<MpvCommandSpec.MpvMessage> = _messages.asSharedFlow()

    override suspend fun ensureStarted(): Result<Unit> = withContext(Dispatchers.IO) {
        if (closed.get()) {
            return@withContext Result.failure(IllegalStateException("MpvIpcProcess is released"))
        }
        val activeProc = process
        val activeWriter = writer
        if (activeProc != null && activeProc.isAlive && activeWriter != null) {
            return@withContext Result.success(Unit)
        }

        closeConnectionOnly()
        val tempSock = Files.createTempFile("multibox-mpv-", ".sock").toFile().apply {
            delete()
            deleteOnExit()
        }
        socketPath = tempSock
        val args = buildLaunchArgs(tempSock.absolutePath)
        val launched = runCatching {
            ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()
        }.getOrElse { err ->
            log.e(err) { "Failed to launch mpv process. Ensure 'mpv' is installed on PATH." }
            return@withContext Result.failure(err)
        }
        process = launched

        // Drain stdout to avoid blocking child process buffers.
        scope.launch {
            runCatching {
                launched.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> log.v { "mpv: $line" } }
                }
            }
        }

        // Wait up to 3s for mpv to create the Unix IPC socket.
        var connected: SocketChannel? = null
        repeat(120) {
            if (!launched.isAlive) {
                return@withContext Result.failure(
                    IllegalStateException("mpv exited immediately with code ${launched.exitValue()}")
                )
            }
            if (tempSock.exists()) {
                connected = runCatching {
                    val ch = SocketChannel.open(StandardProtocolFamily.UNIX)
                    ch.connect(UnixDomainSocketAddress.of(tempSock.toPath()))
                    ch
                }.getOrNull()
                if (connected != null) return@repeat
            }
            delay(25L)
        }

        val sockChannel = connected ?: return@withContext Result.failure(
            IllegalStateException("Timed out waiting for mpv IPC socket at ${tempSock.absolutePath}")
        )
        channel = sockChannel
        val outWriter = OutputStreamWriter(Channels.newOutputStream(sockChannel), StandardCharsets.UTF_8)
        writer = outWriter
        val inReader = BufferedReader(InputStreamReader(Channels.newInputStream(sockChannel), StandardCharsets.UTF_8))

        readerJob = scope.launch {
            runCatching {
                while (isActive && !closed.get()) {
                    val line = inReader.readLine() ?: break
                    MpvCommandSpec.parseMessage(line)?.let { msg ->
                        _messages.tryEmit(msg)
                    }
                }
            }
        }

        observedProperties.forEachIndexed { idx, prop ->
            sendRaw(MpvCommandSpec.observePropertyCommand(nextRequestId(), idx + 1, prop))
        }
        Result.success(Unit)
    }

    override fun nextRequestId(): Int = requestCounter.getAndIncrement()

    override fun sendRaw(commandJsonLine: String): Boolean {
        val activeWriter = writer ?: return false
        return synchronized(writeLock) {
            runCatching {
                activeWriter.write(commandJsonLine)
                activeWriter.flush()
                true
            }.getOrElse { err ->
                log.w(err) { "Failed writing mpv IPC command" }
                false
            }
        }
    }

    private fun closeConnectionOnly() {
        readerJob?.cancel()
        readerJob = null
        runCatching { writer?.close() }
        writer = null
        runCatching { channel?.close() }
        channel = null
        process?.let { proc ->
            runCatching {
                if (proc.isAlive) proc.destroy()
            }
        }
        process = null
        runCatching { socketPath?.delete() }
        socketPath = null
    }

    override fun release() {
        if (!closed.compareAndSet(false, true)) return
        sendRaw(MpvCommandSpec.quitCommand(nextRequestId()))
        closeConnectionOnly()
        scope.cancel()
    }
}
