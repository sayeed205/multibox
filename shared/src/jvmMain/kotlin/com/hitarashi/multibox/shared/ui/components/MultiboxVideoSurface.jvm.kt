package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols

@Composable
actual fun MultiboxVideoSurface(
    modifier: Modifier,
    title: String?,
    artworkUrl: String?,
    isPlaying: Boolean,
    playbackSpeed: Float
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MultiboxArtwork(
            model = artworkUrl,
            contentDescription = title,
            placeholderSymbol = MaterialSymbols.Movie,
            modifier = Modifier.size(160.dp)
        )
        Spacer(Modifier.size(14.dp))
        Text(
            text = if (isPlaying) {
                "Playing in mpv window (${playbackSpeed}x)"
            } else {
                "Ready for mpv playback"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}
