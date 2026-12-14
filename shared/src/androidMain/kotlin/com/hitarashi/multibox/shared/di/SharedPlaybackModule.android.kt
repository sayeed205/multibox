package com.hitarashi.multibox.shared.di

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack
import com.hitarashi.multibox.shared.ui.platform.VideoChapter
import com.hitarashi.multibox.shared.ui.platform.VideoResizeMode
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Android-only video controls implemented by `:app`'s ExoPlayer/libass adapter and consumed by
 * `:shared` video player UI through Koin.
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

fun interface VideoSurfaceRenderer {
    @Composable
    fun Content(modifier: Modifier)
}

interface VideoOrientationController {
    fun applyVideoOrientation(activity: Activity, landscape: Boolean)
    fun exitVideoOrientation(activity: Activity)
}

internal actual fun platformPlaybackModule(): Module = module {}
