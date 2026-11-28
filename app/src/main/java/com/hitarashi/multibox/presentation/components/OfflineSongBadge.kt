package com.hitarashi.multibox.presentation.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.R

/**
 * Compact rounded M3 offline pin shown when a track has a downloaded local offline copy.
 */
@Composable
fun OfflineSongIcon(
    isDownloaded: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    if (!isDownloaded) return
    Icon(
        imageVector = Icons.Rounded.OfflinePin,
        contentDescription = stringResource(R.string.cd_downloaded_offline),
        tint = tint,
        modifier = modifier.size(size)
    )
}

/**
 * Renders supporting track metadata (typically artist or "Artist • Album") with an inline
 * [OfflineSongIcon] prefix when the track is available offline.
 */
@Composable
fun ArtistLineWithOfflineBadge(
    text: String,
    isDownloaded: Boolean,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    badgeTint: Color = MaterialTheme.colorScheme.primary,
    iconSize: Dp = 14.dp,
    maxLines: Int = 1
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isDownloaded) {
            OfflineSongIcon(
                isDownloaded = true,
                size = iconSize,
                tint = badgeTint
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}
