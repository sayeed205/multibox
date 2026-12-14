package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.hitarashi.multibox.shared.di.AndroidPlaybackDelegateHolder
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import org.koin.compose.koinInject

@Composable
actual fun MultiboxVideoSurface(
    modifier: Modifier,
    title: String?,
    artworkUrl: String?,
    isPlaying: Boolean,
    playbackSpeed: Float
) {
    val playbackHolder: AndroidPlaybackDelegateHolder = koinInject()
    val renderer = playbackHolder.videoSurfaceRenderer
    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (renderer != null) {
            renderer(Modifier.matchParentSize())
        } else {
            MultiboxArtwork(
                model = artworkUrl,
                contentDescription = title,
                placeholderSymbol = MaterialSymbols.Movie,
                modifier = Modifier.matchParentSize()
            )
            SymbolIcon(
                symbol = MaterialSymbols.Movie,
                contentDescription = title,
                tint = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}
