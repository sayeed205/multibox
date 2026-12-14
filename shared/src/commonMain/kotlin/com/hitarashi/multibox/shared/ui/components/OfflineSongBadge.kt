package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_downloaded_offline
import org.jetbrains.compose.resources.stringResource

@Composable
fun OfflineSongIcon(
    isDownloaded: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    if (!isDownloaded) return
    SymbolIcon(
        symbol = MaterialSymbols.OfflinePin,
        contentDescription = stringResource(Res.string.cd_downloaded_offline),
        tint = tint,
        size = size,
        modifier = modifier
    )
}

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
