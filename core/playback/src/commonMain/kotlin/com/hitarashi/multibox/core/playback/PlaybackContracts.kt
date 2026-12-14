package com.hitarashi.multibox.core.playback

import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import kotlinx.coroutines.flow.StateFlow

/**
 * Multiplatform repeat mode mirroring standard 0/1/2 values (`OFF`, `ONE`, `ALL`) without
 * importing `androidx.media3.common.Player`.
 */
enum class PlaybackRepeatMode(val code: Int) {
    OFF(0),
    ONE(1),
    ALL(2);

    companion object {
        fun fromCode(code: Int): PlaybackRepeatMode =
            entries.firstOrNull { it.code == code } ?: OFF
    }
}

/**
 * Immutable snapshot of audio playback state consumed by shared UI & ViewModels.
 */
data class AudioPlaybackSnapshot(
    val currentSong: Song? = null,
    val currentQueueIndex: Int = -1,
    val queue: List<Song> = emptyList(),
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val totalDurationMs: Long = 0L,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: PlaybackRepeatMode = PlaybackRepeatMode.OFF,
    val isBuffering: Boolean = false,
    val playbackSpeed: Float = 1f,
    val audioMimeType: String? = null,
    val audioBitrate: Int? = null,
    val audioSampleRate: Int? = null,
    val audioBitDepth: Int? = null,
    val errorMessage: String? = null
)

/**
 * Platform-agnostic audio player engine contract.
 * - Android implements this via Media3 `DualPlayerEngine` + `MediaController`.
 * - Desktop JVM implements this via `mpv` JSON IPC + TDLib loopback stream server.
 */
interface AudioPlayerEngine {
    val state: StateFlow<AudioPlaybackSnapshot>
    val currentPositionMs: StateFlow<Long>

    fun playSongs(
        songs: List<Song>,
        startIndex: Int = 0,
        playImmediately: Boolean = true,
        startPositionMs: Long = 0L
    )
    fun playPause()
    fun play()
    fun pause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun skipToQueueItem(index: Int)
    fun setRepeatMode(mode: PlaybackRepeatMode)
    fun setShuffleEnabled(enabled: Boolean)
    fun setPlaybackSpeed(speed: Float)
    fun setQueue(songs: List<Song>)
    fun removeQueueItem(index: Int)
    fun moveQueueItem(fromIndex: Int, toIndex: Int)
    fun setFastProgressUpdatesEnabled(enabled: Boolean) {}
    fun stop()
    fun release()
}

/**
 * Immutable snapshot of video playback state consumed by shared video player UI & ViewModels.
 */
data class VideoPlaybackSnapshot(
    val media: MediaTitleWithStreams? = null,
    val episode: MediaEpisodeGroup? = null,
    val bundle: ResolvedPlaybackBundle? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val volume: Float = 1f,
    val errorMessage: String? = null
)

/**
 * Platform-agnostic split-stream video player contract supporting separate video, audio dub,
 * and external ASS/SRT/MKS subtitle tracks.
 */
interface VideoPlayerEngine {
    val state: StateFlow<VideoPlaybackSnapshot>

    suspend fun load(
        media: MediaTitleWithStreams,
        episode: MediaEpisodeGroup,
        bundle: ResolvedPlaybackBundle,
        startPositionMs: Long = 0L
    )

    fun playPause()
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setPlaybackSpeed(speed: Float)
    fun setVolume(volume: Float)
    fun stop()
    fun release()
}

/**
 * Parsed coordinates of a `tg://chat/{chatId}/msg/{messageId}?file={fileId}` stream URI.
 */
data class TelegramStreamRef(
    val chatId: Long,
    val messageId: Long,
    val fileId: Int
)

object TelegramStreamLocator {
    private val URI_REGEX = Regex("""^tg://chat/(-?\d+)/msg/(\d+)(?:\?.*?\bfile=(\d+))?.*$""")

    fun buildUri(chatId: Long, messageId: Long, fileId: Int): String =
        "tg://chat/$chatId/msg/$messageId?file=$fileId"

    fun parse(uri: String): TelegramStreamRef? {
        val match = URI_REGEX.matchEntire(uri.trim()) ?: return null
        val chatId = match.groupValues[1].toLongOrNull() ?: return null
        val messageId = match.groupValues[2].toLongOrNull() ?: return null
        val fileId = match.groupValues[3].toIntOrNull() ?: 0
        return TelegramStreamRef(chatId = chatId, messageId = messageId, fileId = fileId)
    }
}
