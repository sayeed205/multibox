package com.hitarashi.multibox.shared.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.hitarashi.multibox.core.playback.VideoPlayerEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.compose.koinInject

private class JvmVideoPlayerPlatformController(
    private val engine: VideoPlayerEngine
) : VideoPlayerPlatformController {
    override val is24HourClock: Boolean = true
    override val initialBrightnessFraction: Float = 0.7f
    override val initialVolumeFraction: Float
        get() = engine.state.value.volume

    private val _chapters = MutableStateFlow<List<VideoChapter>>(emptyList())
    override val chapters: StateFlow<List<VideoChapter>> = _chapters.asStateFlow()

    private val _embeddedSubtitleTracks = MutableStateFlow<List<PlayerSubtitleTrack>>(emptyList())
    override val embeddedSubtitleTracks: StateFlow<List<PlayerSubtitleTrack>> = _embeddedSubtitleTracks.asStateFlow()

    override fun setBrightness(fraction: Float) = Unit
    override fun setVolume(fraction: Float) {
        engine.setVolume(fraction.coerceIn(0f, 1f))
    }

    override fun enterPlayerMode(isLandscape: Boolean) = Unit
    override fun updateOrientation(isLandscape: Boolean) = Unit
    override fun exitPlayerMode() = Unit
    override fun applyResizeMode(mode: VideoResizeMode) = Unit
    override fun applySubtitleScale(scale: Float, fractionalTextSize: Float) = Unit
    override fun preparePreferredSubtitleLanguages(bundleHasSubtitle: Boolean, preferredLangs: List<String>) = Unit
    override fun selectEmbeddedSubtitleTrack(track: PlayerSubtitleTrack) = Unit
    override fun setEmbeddedSubtitlesDisabled(disabled: Boolean) = Unit
    override fun retryPlayback() {
        engine.play()
    }
}

@Composable
actual fun rememberVideoPlayerPlatformController(): VideoPlayerPlatformController {
    val engine: VideoPlayerEngine = koinInject()
    return remember(engine) { JvmVideoPlayerPlatformController(engine) }
}
