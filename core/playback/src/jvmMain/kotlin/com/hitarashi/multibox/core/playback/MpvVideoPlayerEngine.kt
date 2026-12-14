package com.hitarashi.multibox.core.playback

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Desktop JVM [VideoPlayerEngine] backed by `mpv` JSON IPC + [TdlibLoopbackStreamServer].
 * Supports split Telegram video + audio dub + ASS/MKS/SRT external subtitle streams.
 */
class MpvVideoPlayerEngine(
    private val loopbackServer: TdlibLoopbackStreamServer,
    private val transport: MpvTransport = MpvIpcProcess(MpvCommandSpec::buildVideoLaunchArgs),
    dispatcher: CoroutineDispatcher = Dispatchers.IO
) : VideoPlayerEngine {

    private val log = Logger.withTag("MpvVideoEngine")
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val _state = MutableStateFlow(VideoPlaybackSnapshot())
    override val state: StateFlow<VideoPlaybackSnapshot> = _state.asStateFlow()

    private var pendingResumeSec: Double? = null
    private var pendingAudioUrl: String? = null
    private var pendingSubUrl: String? = null
    private var pendingAudioMeta: Pair<String?, String?> = null to null
    private var pendingSubMeta: Pair<String?, String?> = null to null

    init {
        scope.launch {
            transport.messages.collect { msg ->
                handleMpvMessage(msg)
            }
        }
    }

    override suspend fun load(
        media: MediaTitleWithStreams,
        episode: MediaEpisodeGroup,
        bundle: ResolvedPlaybackBundle,
        startPositionMs: Long
    ) {
        _state.update {
            it.copy(
                media = media,
                episode = episode,
                bundle = bundle,
                positionMs = startPositionMs.coerceAtLeast(0L),
                isBuffering = true,
                errorMessage = null
            )
        }

        transport.ensureStarted().onFailure { err ->
            log.e(err) { "Failed to start mpv video process" }
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = err.message ?: "Failed to start mpv"
                )
            }
            return
        }

        val videoUrl = resolveStreamTarget(bundle.videoStream)
        pendingAudioUrl = bundle.audioStream?.let(::resolveStreamTarget)
        pendingAudioMeta = bundle.audioStream?.qualityLabel to bundle.audioStream?.lang
        pendingSubUrl = bundle.subtitleStream?.let(::resolveStreamTarget)
        pendingSubMeta = bundle.subtitleStream?.qualityLabel to bundle.subtitleStream?.lang
        pendingResumeSec = startPositionMs.takeIf { it > 0L }?.let { it / 1000.0 }

        transport.sendRaw(
            MpvCommandSpec.setPropertyCommand(transport.nextRequestId(), "pause", false)
        )
        transport.sendRaw(
            MpvCommandSpec.loadFileCommand(
                requestId = transport.nextRequestId(),
                urlOrPath = videoUrl,
                mode = "replace"
            )
        )
    }

    override fun playPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    override fun play() {
        transport.sendRaw(MpvCommandSpec.setPropertyCommand(transport.nextRequestId(), "pause", false))
    }

    override fun pause() {
        transport.sendRaw(MpvCommandSpec.setPropertyCommand(transport.nextRequestId(), "pause", true))
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = clamped) }
        transport.sendRaw(
            MpvCommandSpec.seekAbsoluteCommand(transport.nextRequestId(), clamped / 1000.0)
        )
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _state.update { it.copy(playbackSpeed = clamped) }
        transport.sendRaw(
            MpvCommandSpec.setPropertyCommand(transport.nextRequestId(), "speed", clamped.toDouble())
        )
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1.5f)
        _state.update { it.copy(volume = clamped) }
        transport.sendRaw(
            MpvCommandSpec.setPropertyCommand(transport.nextRequestId(), "volume", (clamped * 100f).toDouble())
        )
    }

    override fun stop() {
        transport.sendRaw(MpvCommandSpec.stopCommand(transport.nextRequestId()))
        _state.update { it.copy(isPlaying = false, isBuffering = false) }
    }

    override fun release() {
        transport.release()
        scope.cancel()
    }

    private fun resolveStreamTarget(stream: TelegramMediaStreamEntity): String {
        val local = stream.localPath?.let(::File)?.takeIf { it.exists() }
        if (local != null) return local.absolutePath
        val uri = TelegramStreamLocator.buildUri(
            chatId = stream.telegramChatId,
            messageId = stream.telegramMessageId,
            fileId = stream.fileId
        )
        return loopbackServer.resolvePlayableTarget(uri)
    }

    private fun handleMpvMessage(msg: MpvCommandSpec.MpvMessage) {
        when (msg) {
            is MpvCommandSpec.MpvMessage.PropertyChange -> when (msg.name) {
                "time-pos" -> msg.doubleValue?.let { sec ->
                    _state.update { it.copy(positionMs = (sec * 1000.0).toLong().coerceAtLeast(0L)) }
                }
                "duration" -> msg.doubleValue?.let { sec ->
                    _state.update { it.copy(durationMs = (sec * 1000.0).toLong().coerceAtLeast(0L)) }
                }
                "pause" -> msg.booleanValue?.let { paused ->
                    _state.update { it.copy(isPlaying = !paused) }
                }
                "paused-for-cache" -> msg.booleanValue?.let { buffering ->
                    _state.update { it.copy(isBuffering = buffering) }
                }
                "speed" -> msg.doubleValue?.let { speed ->
                    _state.update { it.copy(playbackSpeed = speed.toFloat()) }
                }
                "volume" -> msg.doubleValue?.let { vol ->
                    _state.update { it.copy(volume = (vol / 100.0).toFloat()) }
                }
            }

            is MpvCommandSpec.MpvMessage.Event -> when (msg.name) {
                "file-loaded" -> {
                    pendingAudioUrl?.let { audioUrl ->
                        transport.sendRaw(
                            MpvCommandSpec.audioAddCommand(
                                requestId = transport.nextRequestId(),
                                urlOrPath = audioUrl,
                                flags = "select",
                                title = pendingAudioMeta.first,
                                lang = pendingAudioMeta.second
                            )
                        )
                        pendingAudioUrl = null
                    }
                    pendingSubUrl?.let { subUrl ->
                        transport.sendRaw(
                            MpvCommandSpec.subAddCommand(
                                requestId = transport.nextRequestId(),
                                urlOrPath = subUrl,
                                flags = "select",
                                title = pendingSubMeta.first,
                                lang = pendingSubMeta.second
                            )
                        )
                        pendingSubUrl = null
                    }
                    pendingResumeSec?.let { resumeSec ->
                        transport.sendRaw(
                            MpvCommandSpec.seekAbsoluteCommand(transport.nextRequestId(), resumeSec)
                        )
                        pendingResumeSec = null
                    }
                    _state.update { it.copy(isBuffering = false, isPlaying = true) }
                }
                "end-file" -> {
                    if (msg.reason == "error") {
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = false,
                                errorMessage = "Video playback error in mpv"
                            )
                        }
                    } else {
                        _state.update { it.copy(isPlaying = false, isBuffering = false) }
                    }
                }
            }

            is MpvCommandSpec.MpvMessage.CommandReply -> Unit
        }
    }
}
