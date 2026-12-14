package com.hitarashi.multibox.shared.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Multiplatform video viewport:
 * - Android delegates to Media3 `PlayerView` + libass subtitle overlay registered in [AndroidPlaybackDelegateHolder].
 * - Desktop JVM hosts `mpv` playback status for its native hardware-accelerated video window.
 */
@Composable
expect fun MultiboxVideoSurface(
    modifier: Modifier = Modifier,
    title: String? = null,
    artworkUrl: String? = null,
    isPlaying: Boolean = false,
    playbackSpeed: Float = 1f
)
