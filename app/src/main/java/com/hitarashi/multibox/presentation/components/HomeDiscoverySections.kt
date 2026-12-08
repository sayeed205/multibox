@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class
)

package com.hitarashi.multibox.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.size.Size
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistSummary
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.ui.theme.ShapeCache

private val DiscoveryCardWidth = 148.dp
private val DiscoveryArtistItemWidth = 104.dp
private val DiscoveryArtSize = Size(360, 360)

private data class HomeQuickNavAction(
    val label: String,
    val icon: ImageVector,
    val highlighted: Boolean,
    val onClick: () -> Unit
)

/**
 * M3 Expressive standard ButtonGroup for persistent Music Home navigation destinations.
 * Replaces outlined chips with spring-animated, overflow-safe tonal buttons.
 */
@Composable
fun HomeDiscoveryQuickLinksRow(
    onOpenCharts: () -> Unit,
    onOpenClassical: () -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val actions = listOf(
        HomeQuickNavAction("Charts", Icons.Rounded.GraphicEq, highlighted = true, onClick = onOpenCharts),
        HomeQuickNavAction("Classical", Icons.Rounded.MusicNote, highlighted = false, onClick = onOpenClassical),
        HomeQuickNavAction("Genres", Icons.Rounded.AutoAwesome, highlighted = false, onClick = onOpenCharts)
    )
    val interactions = remember(actions.size) { List(actions.size) { MutableInteractionSource() } }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        ButtonGroup(
            overflowIndicator = { menuState ->
                ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            actions.forEachIndexed { idx, action ->
                customItem(
                    buttonGroupContent = {
                        val interaction = interactions[idx]
                        FilledTonalButton(
                            onClick = action.onClick,
                            shapes = ButtonDefaults.shapes(),
                            interactionSource = interaction,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = if (action.highlighted) {
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            } else {
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            modifier = Modifier
                                .animateWidth(interaction)
                                .height(40.dp)
                        ) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelLarge,
                                softWrap = false,
                                maxLines = 1,
                                overflow = TextOverflow.Visible
                            )
                        }
                    },
                    menuContent = {
                        DropdownMenuItem(
                            leadingIcon = { Icon(action.icon, contentDescription = null) },
                            text = { Text(action.label) },
                            onClick = action.onClick
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun HomeDiscoverySectionHeader(
    title: String,
    subtitle: String? = null,
    actionIcon: ImageVector = Icons.AutoMirrored.Rounded.ArrowForward,
    actionDescription: String = "Show all",
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onActionClick != null) {
            FilledIconButton(
                modifier = Modifier
                    .height(40.dp)
                    .width(56.dp),
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.secondary
                ),
                onClick = onActionClick
            ) {
                Icon(
                    imageVector = actionIcon,
                    contentDescription = actionDescription,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun HomeOfflineReadySection(
    songs: List<Song>,
    currentSongId: String?,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onPlayAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) return
    val carouselState = rememberCarouselState(itemCount = { songs.size })

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HomeDiscoverySectionHeader(
            title = "Offline Ready",
            subtitle = "${songs.size} tracks ready without network",
            actionIcon = Icons.Rounded.PlayArrow,
            actionDescription = "Play all offline tracks",
            onActionClick = onPlayAllClick
        )
        HorizontalUncontainedCarousel(
            state = carouselState,
            itemWidth = DiscoveryCardWidth,
            itemSpacing = 12.dp,
            contentPadding = PaddingValues(start = 16.dp, end = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) { index ->
            val song = songs[index]
            val isPlayingThis = song.id == currentSongId
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .maskClip(MaterialTheme.shapes.extraLarge)
                    .combinedClickable(
                        onClick = { onSongClick(song) },
                        onLongClick = { onSongLongClick(song) }
                    ),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = if (isPlayingThis) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ),
                border = if (isPlayingThis) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(122.dp)
                            .clip(RoundedCornerShape(18.dp))
                    ) {
                        SmartImage(
                            model = song.albumArtUriString,
                            contentDescription = song.title,
                            contentScale = ContentScale.Crop,
                            targetSize = DiscoveryArtSize,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = "Offline ready",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(13.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.displayArtist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun HomeTopArtistsSection(
    artists: List<Artist>,
    onArtistClick: (Artist) -> Unit,
    onShowAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (artists.isEmpty()) return
    val carouselState = rememberCarouselState(itemCount = { artists.size })

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HomeDiscoverySectionHeader(
            title = "Your Top Artists",
            subtitle = "From your library",
            onActionClick = onShowAllClick
        )
        HorizontalUncontainedCarousel(
            state = carouselState,
            itemWidth = DiscoveryArtistItemWidth,
            itemSpacing = 12.dp,
            contentPadding = PaddingValues(start = 16.dp, end = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) { index ->
            val artist = artists[index]
            val avatarShape = ShapeCache.expressiveAvatar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .maskClip(MaterialTheme.shapes.large)
                    .combinedClickable(onClick = { onArtistClick(artist) })
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val portraitUrl = artist.customImageUri?.takeIf { it.isNotBlank() } ?: artist.imageUrl
                if (!portraitUrl.isNullOrBlank()) {
                    SmartImage(
                        model = portraitUrl,
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        targetSize = DiscoveryArtSize,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(avatarShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(avatarShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun HomeAppleAlbumsCarouselSection(
    title: String,
    subtitle: String? = null,
    albums: List<AppleMusicAlbumSummary>,
    ownedAlbumIds: Set<String>,
    onAlbumClick: (AppleMusicAlbumSummary) -> Unit,
    onShowAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (albums.isEmpty()) return
    val carouselState = rememberCarouselState(itemCount = { albums.size })

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HomeDiscoverySectionHeader(
            title = title,
            subtitle = subtitle,
            onActionClick = onShowAllClick
        )
        HorizontalUncontainedCarousel(
            state = carouselState,
            itemWidth = DiscoveryCardWidth,
            itemSpacing = 12.dp,
            contentPadding = PaddingValues(start = 16.dp, end = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) { index ->
            val album = albums[index]
            val isOwned = album.albumId in ownedAlbumIds
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .maskClip(MaterialTheme.shapes.extraLarge)
                    .combinedClickable(onClick = { onAlbumClick(album) }),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(122.dp)
                            .clip(RoundedCornerShape(18.dp))
                    ) {
                        SmartImage(
                            model = album.artworkUrl(420),
                            contentDescription = album.title,
                            contentScale = ContentScale.Crop,
                            targetSize = DiscoveryArtSize,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isOwned) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "In your library",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(13.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = album.artistName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun HomeApplePlaylistsCarouselSection(
    title: String,
    subtitle: String? = null,
    playlists: List<AppleMusicPlaylistSummary>,
    onPlaylistClick: (AppleMusicPlaylistSummary) -> Unit,
    onShowAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (playlists.isEmpty()) return
    val carouselState = rememberCarouselState(itemCount = { playlists.size })

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HomeDiscoverySectionHeader(
            title = title,
            subtitle = subtitle,
            onActionClick = onShowAllClick
        )
        HorizontalUncontainedCarousel(
            state = carouselState,
            itemWidth = DiscoveryCardWidth,
            itemSpacing = 12.dp,
            contentPadding = PaddingValues(start = 16.dp, end = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) { index ->
            val playlist = playlists[index]
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .maskClip(MaterialTheme.shapes.extraLarge)
                    .combinedClickable(onClick = { onPlaylistClick(playlist) }),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    SmartImage(
                        model = playlist.artworkUrl(420),
                        contentDescription = playlist.name,
                        contentScale = ContentScale.Crop,
                        targetSize = DiscoveryArtSize,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(122.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = playlist.curatorName ?: "Apple Music",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun HomeAppleDiscoveryLoadingStrip(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Loading Apple Music discovery…",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}
