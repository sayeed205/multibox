package com.hitarashi.multibox.shared.ui.platform

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow

enum class VideoResizeMode {
    FIT,
    ZOOM,
    FILL
}

data class VideoChapter(
    val title: String,
    val startTimeMs: Long,
    val endTimeMs: Long
)

data class PlayerSubtitleTrack(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean
)

interface VideoPlayerPlatformController {
    val is24HourClock: Boolean
    val initialBrightnessFraction: Float
    val initialVolumeFraction: Float
    val chapters: StateFlow<List<VideoChapter>>
    val embeddedSubtitleTracks: StateFlow<List<PlayerSubtitleTrack>>

    fun setBrightness(fraction: Float)
    fun setVolume(fraction: Float)
    fun enterPlayerMode(isLandscape: Boolean)
    fun updateOrientation(isLandscape: Boolean)
    fun exitPlayerMode()
    fun applyResizeMode(mode: VideoResizeMode)
    fun applySubtitleScale(scale: Float, fractionalTextSize: Float)
    fun preparePreferredSubtitleLanguages(bundleHasSubtitle: Boolean, preferredLangs: List<String>)
    fun selectEmbeddedSubtitleTrack(track: PlayerSubtitleTrack)
    fun setEmbeddedSubtitlesDisabled(disabled: Boolean)
    fun retryPlayback()
}

@Composable
expect fun rememberVideoPlayerPlatformController(): VideoPlayerPlatformController
