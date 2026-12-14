package com.hitarashi.multibox.shared.di

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack
import com.hitarashi.multibox.shared.ui.platform.VideoChapter
import com.hitarashi.multibox.shared.ui.platform.VideoResizeMode
import com.hitarashi.multibox.core.playback.AudioPlaybackSnapshot
import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.core.playback.PlaybackRepeatMode
import com.hitarashi.multibox.core.playback.VideoPlaybackSnapshot
import com.hitarashi.multibox.core.playback.VideoPlayerEngine
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Fallback/delegating Android playback host for `:shared`; `:app` attaches its live Media3
 * `AudioPlayerEngine` / `VideoPlayerEngine` implementations while preserving AndroidX Media3
 * background service, dual-deck crossfade, USB DAC, and MergingMediaSource pipelines.
 */
interface AndroidVideoPlatformDelegate {
    val chapters: StateFlow<List<VideoChapter>>
    val embeddedSubtitleTracks: StateFlow<List<PlayerSubtitleTrack>>
    fun applyResizeMode(mode: VideoResizeMode)
    fun applySubtitleScale(scale: Float, fractionalTextSize: Float)
    fun preparePreferredSubtitleLanguages(bundleHasSubtitle: Boolean, preferredLangs: List<String>)
    fun selectEmbeddedSubtitleTrack(track: PlayerSubtitleTrack)
    fun setEmbeddedSubtitlesDisabled(disabled: Boolean)
    fun retryPlayback()
}

class AndroidPlaybackDelegateHolder {
    @Volatile
    var audioDelegate: AudioPlayerEngine? = null

    @Volatile
    var videoDelegate: VideoPlayerEngine? = null

    @Volatile
    var videoPlatformDelegate: AndroidVideoPlatformDelegate? = null

    @Volatile
    var videoSurfaceRenderer: (@Composable (Modifier) -> Unit)? = null

    @Volatile
    var applyVideoOrientation: ((Activity, Boolean) -> Unit)? = null

    @Volatile
    var exitVideoOrientation: ((Activity) -> Unit)? = null
}

private class DelegatingAudioPlayerEngine(
    private val holder: AndroidPlaybackDelegateHolder
) : AudioPlayerEngine {
    private val fallbackState = MutableStateFlow(AudioPlaybackSnapshot())
    private val fallbackPos = MutableStateFlow(0L)

    override val state: StateFlow<AudioPlaybackSnapshot>
        get() = holder.audioDelegate?.state ?: fallbackState.asStateFlow()

    override val currentPositionMs: StateFlow<Long>
        get() = holder.audioDelegate?.currentPositionMs ?: fallbackPos.asStateFlow()

    override fun playSongs(songs: List<Song>, startIndex: Int, playImmediately: Boolean) {
        holder.audioDelegate?.playSongs(songs, startIndex, playImmediately)
    }

    override fun playPause() { holder.audioDelegate?.playPause() }
    override fun play() { holder.audioDelegate?.play() }
    override fun pause() { holder.audioDelegate?.pause() }
    override fun next() { holder.audioDelegate?.next() }
    override fun previous() { holder.audioDelegate?.previous() }
    override fun seekTo(positionMs: Long) { holder.audioDelegate?.seekTo(positionMs) }
    override fun skipToQueueItem(index: Int) { holder.audioDelegate?.skipToQueueItem(index) }
    override fun setRepeatMode(mode: PlaybackRepeatMode) { holder.audioDelegate?.setRepeatMode(mode) }
    override fun setShuffleEnabled(enabled: Boolean) { holder.audioDelegate?.setShuffleEnabled(enabled) }
    override fun setPlaybackSpeed(speed: Float) { holder.audioDelegate?.setPlaybackSpeed(speed) }
    override fun setQueue(songs: List<Song>) { holder.audioDelegate?.setQueue(songs) }
    override fun removeQueueItem(index: Int) { holder.audioDelegate?.removeQueueItem(index) }
    override fun moveQueueItem(fromIndex: Int, toIndex: Int) { holder.audioDelegate?.moveQueueItem(fromIndex, toIndex) }
    override fun setFastProgressUpdatesEnabled(enabled: Boolean) {
        holder.audioDelegate?.setFastProgressUpdatesEnabled(enabled)
    }
    override fun stop() { holder.audioDelegate?.stop() }
    override fun release() { holder.audioDelegate?.release() }
}

private class DelegatingVideoPlayerEngine(
    private val holder: AndroidPlaybackDelegateHolder
) : VideoPlayerEngine {
    private val fallbackState = MutableStateFlow(VideoPlaybackSnapshot())

    override val state: StateFlow<VideoPlaybackSnapshot>
        get() = holder.videoDelegate?.state ?: fallbackState.asStateFlow()

    override suspend fun load(
        media: MediaTitleWithStreams,
        episode: MediaEpisodeGroup,
        bundle: ResolvedPlaybackBundle,
        startPositionMs: Long
    ) {
        holder.videoDelegate?.load(media, episode, bundle, startPositionMs)
    }

    override fun playPause() { holder.videoDelegate?.playPause() }
    override fun play() { holder.videoDelegate?.play() }
    override fun pause() { holder.videoDelegate?.pause() }
    override fun seekTo(positionMs: Long) { holder.videoDelegate?.seekTo(positionMs) }
    override fun setPlaybackSpeed(speed: Float) { holder.videoDelegate?.setPlaybackSpeed(speed) }
    override fun setVolume(volume: Float) { holder.videoDelegate?.setVolume(volume) }
    override fun stop() { holder.videoDelegate?.stop() }
    override fun release() { holder.videoDelegate?.release() }
}

internal actual fun platformPlaybackModule(): Module = module {
    single { AndroidPlaybackDelegateHolder() }
    single<AudioPlayerEngine> { DelegatingAudioPlayerEngine(holder = get()) }
    single<VideoPlayerEngine> { DelegatingVideoPlayerEngine(holder = get()) }
}
