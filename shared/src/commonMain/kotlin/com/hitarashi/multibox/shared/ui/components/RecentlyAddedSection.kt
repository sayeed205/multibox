@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class
)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.size.Size
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import kotlinx.collections.immutable.ImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_album_art_for_title
import multibox.shared.generated.resources.home_recently_added_play_cd
import multibox.shared.generated.resources.home_recently_added_title
import org.jetbrains.compose.resources.stringResource

private const val HomeRecentlyAddedLimit = 20
private val HomeRecentlyAddedCardWidth = 136.dp
private val HomeRecentlyAddedArtTargetSize = Size(320, 320)

@Composable
fun RecentlyAddedSection(
    songs: ImmutableList<Song>,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onPlayAllClick: () -> Unit,
    currentSongId: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    modifier: Modifier = Modifier
) {
    val visibleSongs = remember(songs) { songs.take(HomeRecentlyAddedLimit) }
    if (visibleSongs.isEmpty()) return

    val carouselState = rememberCarouselState(itemCount = { visibleSongs.size })

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier.padding(start = 6.dp),
                text = stringResource(Res.string.home_recently_added_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            FilledIconButton(
                modifier = Modifier
                    .height(40.dp)
                    .width(64.dp),
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.secondary
                ),
                onClick = onPlayAllClick
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.PlayArrow,
                    contentDescription = stringResource(Res.string.home_recently_added_play_cd),
                    size = 20.dp
                )
            }
        }

        HorizontalUncontainedCarousel(
            state = carouselState,
            itemWidth = HomeRecentlyAddedCardWidth,
            itemSpacing = 12.dp,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxWidth()
        ) { index ->
            val song = visibleSongs[index]
            RecentlyAddedSongCard(
                song = song,
                isCurrentSong = currentSongId == song.id,
                onClick = { onSongClick(song) },
                onLongClick = { onSongLongClick(song) },
                modifier = Modifier.maskClip(MaterialTheme.shapes.extraLarge)
            )
        }
    }
}

@Composable
private fun RecentlyAddedSongCard(
    song: Song,
    isCurrentSong: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = MaterialTheme.shapes.extraLarge
    val containerColor = if (isCurrentSong) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val titleColor = if (isCurrentSong) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val artistColor = if (isCurrentSong) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (isCurrentSong) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = stringResource(Res.string.cd_album_art_for_title, song.title),
                targetSize = HomeRecentlyAddedArtTargetSize,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeRecentlyAddedCardWidth - 16.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            ArtistLineWithOfflineBadge(
                text = song.displayArtist,
                isDownloaded = song.isOfflineDownloaded,
                style = MaterialTheme.typography.bodySmall,
                color = artistColor,
                badgeTint = if (isCurrentSong) titleColor else MaterialTheme.colorScheme.primary,
                iconSize = 12.dp
            )
        }
    }
}
