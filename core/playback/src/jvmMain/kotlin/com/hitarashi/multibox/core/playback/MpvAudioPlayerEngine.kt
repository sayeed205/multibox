package com.hitarashi.multibox.core.playback

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.model.Song
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Desktop JVM [AudioPlayerEngine] implementation backed by headless `mpv` JSON IPC and
 * [TdlibLoopbackStreamServer] for progressive Telegram audio streaming.
 */
class MpvAudioPlayerEngine(
    private val loopbackServer: TdlibLoopbackStreamServer,
    private val transport: MpvTransport = MpvIpcProcess(MpvCommandSpec::buildAudioLaunchArgs),
    dispatcher: CoroutineDispatcher = Dispatchers.IO
) : AudioPlayerEngine {

    private val log = Logger.withTag("MpvAudioEngine")
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val _state = MutableStateFlow(AudioPlaybackSnapshot())
    override val state: StateFlow<AudioPlaybackSnapshot> = _state.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    override val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private var shuffledOrder: List<Int> = emptyList()
    private var suppressNextEndFile: Boolean = false
    private var pendingStartPositionSec: Double? = null

    init {
        scope.launch {
            transport.messages.collect { msg ->
                handleMpvMessage(msg)
            }
        }
    }

    override fun playSongs(
        songs: List<Song>,
        startIndex: Int,
        playImmediately: Boolean,
        startPositionMs: Long
    ) {
        if (songs.isEmpty()) {
            stop()
            return
        }
        val clampedIndex = startIndex.coerceIn(0, songs.lastIndex)
        val clampedStartMs = startPositionMs.coerceAtLeast(0L)
        val selected = songs[clampedIndex]
        shuffledOrder = if (_state.value.isShuffleEnabled) {
            buildShuffleOrder(songs.size, clampedIndex)
        } else {
            emptyList()
        }
        _state.update {
            it.copy(
                queue = songs.toList(),
                currentQueueIndex = clampedIndex,
                currentSong = selected,
                totalDurationMs = selected.duration.coerceAtLeast(0L),
                playWhenReady = playImmediately,
                isPlaying = false,
                isBuffering = true,
                audioMimeType = null,
                audioBitrate = null,
                audioSampleRate = null,
                audioBitDepth = null,
                errorMessage = null
            )
        }
        _currentPositionMs.value = clampedStartMs
        loadIndexIntoMpv(clampedIndex, playImmediately, clampedStartMs)
    }

    override fun playPause() {
        val current = _state.value
        if (current.isPlaying || current.playWhenReady) pause() else play()
    }

    override fun play() {
        if (_state.value.currentSong == null) return
        _state.update { it.copy(playWhenReady = true) }
        transport.sendRaw(MpvCommandSpec.setPropertyCommand(transport.nextRequestId(), "pause", false))
    }

    override fun pause() {
        _state.update { it.copy(playWhenReady = false, isPlaying = false) }
        transport.sendRaw(MpvCommandSpec.setPropertyCommand(transport.nextRequestId(), "pause", true))
    }

    override fun next() {
        val snap = _state.value
        if (snap.queue.isEmpty()) return
        val nextIdx = resolveNextIndex(snap, wrapOnOff = true)
        if (nextIdx != null) {
            skipToQueueItem(nextIdx)
        }
    }

    override fun previous() {
        val snap = _state.value
        if (snap.queue.isEmpty()) return
        if (_currentPositionMs.value > 3_000L) {
            seekTo(0L)
            return
        }
        val prevIdx = resolvePreviousIndex(snap)
        skipToQueueItem(prevIdx)
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _currentPositionMs.value = clamped
        transport.sendRaw(
            MpvCommandSpec.seekAbsoluteCommand(transport.nextRequestId(), clamped / 1000.0)
        )
    }

    override fun skipToQueueItem(index: Int) {
        val queue = _state.value.queue
        if (index !in queue.indices) return
        val song = queue[index]
        val shouldPlay = _state.value.playWhenReady || _state.value.isPlaying
        _state.update {
            it.copy(
                currentQueueIndex = index,
                currentSong = song,
                totalDurationMs = song.duration.coerceAtLeast(0L),
                isPlaying = false,
                playWhenReady = shouldPlay,
                isBuffering = true,
                errorMessage = null
            )
        }
        _currentPositionMs.value = 0L
        loadIndexIntoMpv(index, shouldPlay)
    }

    override fun setRepeatMode(mode: PlaybackRepeatMode) {
        _state.update { it.copy(repeatMode = mode) }
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        val snap = _state.value
        shuffledOrder = if (enabled && snap.queue.isNotEmpty()) {
            buildShuffleOrder(snap.queue.size, snap.currentQueueIndex.coerceIn(0, snap.queue.lastIndex))
        } else {
            emptyList()
        }
        _state.update { it.copy(isShuffleEnabled = enabled) }
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        _state.update { it.copy(playbackSpeed = clamped) }
        transport.sendRaw(
            MpvCommandSpec.setPropertyCommand(transport.nextRequestId(), "speed", clamped.toDouble())
        )
    }

    override fun setQueue(songs: List<Song>) {
        if (songs.isEmpty()) {
            stop()
            return
        }
        val currentId = _state.value.currentSong?.id
        val newIndex = songs.indexOfFirst { it.id == currentId }
        if (newIndex >= 0) {
            shuffledOrder = if (_state.value.isShuffleEnabled) {
                buildShuffleOrder(songs.size, newIndex)
            } else {
                emptyList()
            }
            _state.update {
                it.copy(
                    queue = songs.toList(),
                    currentQueueIndex = newIndex,
                    currentSong = songs[newIndex]
                )
            }
        } else {
            playSongs(songs, startIndex = 0, playImmediately = _state.value.playWhenReady)
        }
    }

    override fun removeQueueItem(index: Int) {
        val snap = _state.value
        if (index !in snap.queue.indices) return
        val updated = snap.queue.toMutableList().apply { removeAt(index) }
        if (updated.isEmpty()) {
            stop()
            return
        }
        when {
            index == snap.currentQueueIndex -> {
                val nextIndex = index.coerceAtMost(updated.lastIndex)
                playSongs(updated, nextIndex, snap.playWhenReady)
            }
            index < snap.currentQueueIndex -> {
                val shifted = snap.currentQueueIndex - 1
                shuffledOrder = if (snap.isShuffleEnabled) buildShuffleOrder(updated.size, shifted) else emptyList()
                _state.update {
                    it.copy(
                        queue = updated,
                        currentQueueIndex = shifted,
                        currentSong = updated[shifted]
                    )
                }
            }
            else -> {
                shuffledOrder = if (snap.isShuffleEnabled) {
                    buildShuffleOrder(updated.size, snap.currentQueueIndex.coerceIn(0, updated.lastIndex))
                } else {
                    emptyList()
                }
                _state.update { it.copy(queue = updated) }
            }
        }
    }

    override fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val snap = _state.value
        if (fromIndex !in snap.queue.indices || toIndex !in snap.queue.indices || fromIndex == toIndex) return
        val updated = snap.queue.toMutableList()
        val moved = updated.removeAt(fromIndex)
        updated.add(toIndex, moved)
        val cur = snap.currentQueueIndex
        val newCur = when (cur) {
            fromIndex -> toIndex
            in (fromIndex + 1)..toIndex -> cur - 1
            in toIndex until fromIndex -> cur + 1
            else -> cur
        }
        _state.update {
            it.copy(
                queue = updated,
                currentQueueIndex = newCur,
                currentSong = updated.getOrNull(newCur)
            )
        }
    }

    override fun stop() {
        suppressNextEndFile = true
        transport.sendRaw(MpvCommandSpec.stopCommand(transport.nextRequestId()))
        _currentPositionMs.value = 0L
        shuffledOrder = emptyList()
        _state.update {
            AudioPlaybackSnapshot(
                repeatMode = it.repeatMode,
                isShuffleEnabled = it.isShuffleEnabled,
                playbackSpeed = it.playbackSpeed
            )
        }
    }

    override fun release() {
        transport.release()
        scope.cancel()
    }

    private var loadJob: Job? = null

    private fun loadIndexIntoMpv(
        index: Int,
        playImmediately: Boolean,
        startPositionMs: Long = 0L
    ) {
        val song = _state.value.queue.getOrNull(index) ?: return
        loadJob?.cancel()
        suppressNextEndFile = true
        pendingStartPositionSec = startPositionMs.takeIf { it > 0L }?.let { it / 1000.0 }
        _state.update {
            it.copy(
                audioMimeType = null,
                audioBitrate = null,
                audioSampleRate = null,
                audioBitDepth = null
            )
        }
        transport.sendRaw(
            MpvCommandSpec.setPropertyCommand(
                transport.nextRequestId(),
                "pause",
                true
            )
        )
        loadJob = scope.launch {
            transport.ensureStarted().onFailure { err ->
                log.e(err) { "Cannot start mpv audio backend" }
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = err.message ?: "Failed to start mpv"
                    )
                }
                return@launch
            }
            val target = resolveSongTarget(song)
            suppressNextEndFile = true
            transport.sendRaw(
                MpvCommandSpec.setPropertyCommand(
                    transport.nextRequestId(),
                    "pause",
                    !playImmediately
                )
            )
            transport.sendRaw(
                MpvCommandSpec.setPropertyCommand(
                    transport.nextRequestId(),
                    "speed",
                    _state.value.playbackSpeed.toDouble()
                )
            )
            transport.sendRaw(
                MpvCommandSpec.loadFileCommand(
                    requestId = transport.nextRequestId(),
                    urlOrPath = target,
                    mode = "replace"
                )
            )
        }
    }

    private fun resolveSongTarget(song: Song): String {
        val localFile = song.path.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
        if (localFile != null) return localFile.absolutePath
        val uri = song.contentUriString.ifBlank { song.path }
        return loopbackServer.resolvePlayableTarget(uri)
    }

    private fun handleMpvMessage(msg: MpvCommandSpec.MpvMessage) {
        when (msg) {
            is MpvCommandSpec.MpvMessage.PropertyChange -> when (msg.name) {
                "time-pos" -> msg.doubleValue?.let { sec ->
                    _currentPositionMs.value = (sec * 1000.0).toLong().coerceAtLeast(0L)
                }
                "duration" -> msg.doubleValue?.let { sec ->
                    val durationMs = (sec * 1000.0).toLong().coerceAtLeast(0L)
                    if (durationMs > 0L) {
                        _state.update { it.copy(totalDurationMs = durationMs) }
                    }
                }
                "pause" -> msg.booleanValue?.let { paused ->
                    _state.update { it.copy(isPlaying = !paused && it.currentSong != null, playWhenReady = !paused) }
                }
                "paused-for-cache" -> msg.booleanValue?.let { buffering ->
                    _state.update { it.copy(isBuffering = buffering) }
                }
                "speed" -> msg.doubleValue?.let { speed ->
                    _state.update { it.copy(playbackSpeed = speed.toFloat()) }
                }
                "audio-codec-name" -> mpvCodecToMimeType(msg.stringValue)?.let { mime ->
                    _state.update { it.copy(audioMimeType = mime) }
                }
                "audio-bitrate" -> msg.doubleValue?.toInt()?.takeIf { it > 0 }?.let { bps ->
                    _state.update { it.copy(audioBitrate = bps) }
                }
                "audio-params/samplerate" -> msg.doubleValue?.toInt()?.takeIf { it > 0 }?.let { hz ->
                    _state.update { it.copy(audioSampleRate = hz) }
                }
                "audio-params/format" -> mpvSampleFormatToBitDepth(msg.stringValue)?.let { depth ->
                    _state.update { it.copy(audioBitDepth = depth) }
                }
            }

            is MpvCommandSpec.MpvMessage.Event -> when (msg.name) {
                "start-file" -> {
                    suppressNextEndFile = false
                    _state.update { it.copy(isBuffering = true) }
                }
                "file-loaded" -> {
                    pendingStartPositionSec?.let { startSec ->
                        transport.sendRaw(
                            MpvCommandSpec.seekAbsoluteCommand(transport.nextRequestId(), startSec)
                        )
                        pendingStartPositionSec = null
                    }
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = it.playWhenReady
                        )
                    }
                }
                "end-file" -> {
                    if (suppressNextEndFile) {
                        suppressNextEndFile = false
                    } else if (msg.reason == "eof") {
                        onTrackEnded()
                    } else if (msg.reason == "error") {
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = false,
                                errorMessage = "Playback failed in mpv"
                            )
                        }
                    }
                }
            }

            is MpvCommandSpec.MpvMessage.CommandReply -> Unit
        }
    }

    private fun mpvCodecToMimeType(codec: String?): String? = when (codec?.trim()?.lowercase()) {
        "alac" -> "audio/alac"
        "flac" -> "audio/flac"
        "eac3", "ec-3", "ec+3" -> "audio/eac3"
        "ac3" -> "audio/ac3"
        "aac" -> "audio/aac"
        "mp3", "mp3float" -> "audio/mpeg"
        "opus" -> "audio/opus"
        "vorbis" -> "audio/vorbis"
        "dts" -> "audio/vnd.dts"
        else -> codec?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { "audio/$it" }
    }

    private fun mpvSampleFormatToBitDepth(sampleFormat: String?): Int? {
        val norm = sampleFormat?.trim()?.lowercase() ?: return null
        return when {
            norm.startsWith("u8") -> 8
            norm.startsWith("s16") -> 16
            norm.startsWith("s24") -> 24
            norm.startsWith("s32") || norm.startsWith("float") || norm.startsWith("dbl") -> 32
            else -> null
        }
    }

    private fun onTrackEnded() {
        val snap = _state.value
        if (snap.queue.isEmpty()) return
        if (snap.repeatMode == PlaybackRepeatMode.ONE) {
            skipToQueueItem(snap.currentQueueIndex.coerceIn(0, snap.queue.lastIndex))
            return
        }
        val nextIdx = resolveNextIndex(snap, wrapOnOff = false)
        if (nextIdx != null) {
            skipToQueueItem(nextIdx)
        } else {
            _state.update { it.copy(isPlaying = false, playWhenReady = false) }
            _currentPositionMs.value = 0L
        }
    }

    private fun resolveNextIndex(snap: AudioPlaybackSnapshot, wrapOnOff: Boolean): Int? {
        val size = snap.queue.size
        if (size == 0) return null
        val cur = snap.currentQueueIndex.coerceIn(0, size - 1)
        if (snap.isShuffleEnabled && shuffledOrder.size == size) {
            val pos = shuffledOrder.indexOf(cur).takeIf { it >= 0 } ?: 0
            return if (pos + 1 < size) {
                shuffledOrder[pos + 1]
            } else if (snap.repeatMode == PlaybackRepeatMode.ALL || wrapOnOff) {
                shuffledOrder.first()
            } else {
                null
            }
        }
        return if (cur + 1 < size) {
            cur + 1
        } else if (snap.repeatMode == PlaybackRepeatMode.ALL || wrapOnOff) {
            0
        } else {
            null
        }
    }

    private fun resolvePreviousIndex(snap: AudioPlaybackSnapshot): Int {
        val size = snap.queue.size
        if (size == 0) return 0
        val cur = snap.currentQueueIndex.coerceIn(0, size - 1)
        if (snap.isShuffleEnabled && shuffledOrder.size == size) {
            val pos = shuffledOrder.indexOf(cur).takeIf { it >= 0 } ?: 0
            return if (pos > 0) shuffledOrder[pos - 1] else shuffledOrder.last()
        }
        return if (cur > 0) cur - 1 else size - 1
    }

    private fun buildShuffleOrder(size: Int, anchorIndex: Int): List<Int> {
        val remaining = (0 until size).filter { it != anchorIndex }.shuffled()
        return listOf(anchorIndex) + remaining
    }
}
