package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.size.Size
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.PlaylistShapeType
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.shapes.RoundedStarShape
import com.hitarashi.multibox.shared.ui.util.resolvePlaylistCoverContentColor
import kotlin.math.floor
import kotlin.math.sqrt
import kotlinx.collections.immutable.ImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_playlist_artwork
import org.jetbrains.compose.resources.stringResource

@Composable
fun PlaylistCover(
    playlist: Playlist,
    playlistSongs: ImmutableList<Song>,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    val shape = remember(
        playlist.coverShapeType,
        playlist.coverShapeDetail1,
        playlist.coverShapeDetail2,
        playlist.coverShapeDetail3,
        size
    ) {
        when (playlist.coverShapeType) {
            PlaylistShapeType.Circle.name -> CircleShape
            PlaylistShapeType.SmoothRect.name -> {
                val scale = size.value / 200f
                val r = ((playlist.coverShapeDetail1 ?: 20f) * scale).dp
                val s = (playlist.coverShapeDetail2 ?: 60f).toInt()
                AbsoluteSmoothCornerShape(r, s, r, s, r, s, r, s)
            }
            PlaylistShapeType.RotatedPill.name -> GenericShape { boxSize, _ ->
                val w = boxSize.width
                val h = boxSize.height
                val pillW = w * 0.75f
                val offset = (w - pillW) / 2f
                addRoundRect(RoundRect(offset, 0f, offset + pillW, h, CornerRadius(pillW / 2f, pillW / 2f)))
            }
            PlaylistShapeType.Star.name -> RoundedStarShape(
                sides = (playlist.coverShapeDetail4 ?: 5f).toInt(),
                curve = (playlist.coverShapeDetail1 ?: 0.15f).toDouble(),
                rotation = playlist.coverShapeDetail2 ?: 0f
            )
            else -> RoundedCornerShape(8.dp)
        }
    }

    val shapeMod = if (playlist.coverShapeType == PlaylistShapeType.RotatedPill.name) Modifier.graphicsLayer(rotationZ = 45f) else Modifier
    val iconMod = if (playlist.coverShapeType == PlaylistShapeType.RotatedPill.name) Modifier.graphicsLayer(rotationZ = -45f) else Modifier
    val scaleMod = if (playlist.coverShapeType == PlaylistShapeType.Star.name) {
        val s = playlist.coverShapeDetail3 ?: 1f
        Modifier.graphicsLayer(scaleX = s, scaleY = s)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(scaleMod)
            .then(shapeMod)
            .clip(shape)
    ) {
        if (playlist.coverImageUri != null) {
            SmartImage(
                model = playlist.coverImageUri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            val coverColor = playlist.coverColorArgb
            if (coverColor != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(coverColor)),
                    contentAlignment = Alignment.Center
                ) {
                    SymbolIcon(
                        symbol = resolvePlaylistCoverSymbol(playlist.coverIconName),
                        contentDescription = null,
                        tint = resolvePlaylistCoverContentColor(coverColor, MaterialTheme.colorScheme),
                        size = size / 2,
                        modifier = iconMod
                    )
                }
            } else {
                PlaylistArtCollage(
                    songs = playlistSongs,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private fun resolvePlaylistCoverSymbol(name: String?): MaterialSymbol = when (name) {
    "MusicNote" -> MaterialSymbols.MusicNote
    "Headphones" -> MaterialSymbols.Headphones
    "Album" -> MaterialSymbols.Album
    "Mic" -> MaterialSymbols.MicExternalOn
    "Speaker" -> MaterialSymbols.Speaker
    "Favorite" -> MaterialSymbols.Favorite
    "Piano" -> MaterialSymbols.Piano
    "Queue" -> MaterialSymbols.QueueMusic
    else -> MaterialSymbols.MusicNote
}

@Composable
fun PlaylistArtCollage(
    songs: ImmutableList<Song>,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) {
        Box(
            modifier = modifier
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.QueueMusic,
                contentDescription = stringResource(Res.string.cd_playlist_artwork),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            )
        }
    } else {
        Surface(
            modifier = modifier.aspectRatio(1f),
            shape = RoundedCornerShape(0.dp),
            color = Color.Transparent
        ) {
            when (songs.size) {
                1 -> {
                    SmartImage(
                        model = songs[0].albumArtUriString,
                        contentDescription = songs[0].title,
                        contentScale = ContentScale.Crop,
                        targetSize = Size(256, 256),
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                }
                2 -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SmartImage(
                            model = songs[0].albumArtUriString,
                            contentDescription = songs[0].title,
                            contentScale = ContentScale.Crop,
                            targetSize = Size(128, 128),
                            modifier = Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                        )
                        SmartImage(
                            model = songs[1].albumArtUriString,
                            contentDescription = songs[1].title,
                            contentScale = ContentScale.Crop,
                            targetSize = Size(128, 128),
                            modifier = Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                        )
                    }
                }
                3 -> {
                    Layout(
                        content = {
                            songs.take(3).forEach { song ->
                                SmartImage(
                                    model = song.albumArtUriString,
                                    contentDescription = song.title,
                                    contentScale = ContentScale.Crop,
                                    targetSize = Size(128, 128),
                                    modifier = Modifier.clip(CircleShape)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    ) { measurables, constraints ->
                        val separation = 2.dp.toPx()
                        val itemSize = floor((constraints.maxWidth * 2f / (2f + sqrt(3f))) - separation).toInt().coerceAtLeast(1)
                        val placeables = measurables.map {
                            it.measure(constraints.copy(minWidth = itemSize, maxWidth = itemSize, minHeight = itemSize, maxHeight = itemSize))
                        }
                        val l = itemSize + separation
                        val h = l * sqrt(3f) / 2f
                        val collageHeight = h + itemSize
                        val collageWidth = l + itemSize
                        val offsetX = ((constraints.maxWidth - collageWidth) / 2f).toInt()
                        val offsetY = ((constraints.maxHeight - collageHeight) / 2f).toInt()
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeables[0].placeRelative(x = (offsetX + (collageWidth - itemSize) / 2f).toInt(), y = offsetY)
                            placeables[1].placeRelative(x = offsetX, y = (offsetY + h).toInt())
                            placeables[2].placeRelative(x = (offsetX + l).toInt(), y = (offsetY + h).toInt())
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            SmartImage(
                                model = songs[0].albumArtUriString,
                                contentDescription = songs[0].title,
                                contentScale = ContentScale.Crop,
                                targetSize = Size(128, 128),
                                modifier = Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                            )
                            SmartImage(
                                model = songs[1].albumArtUriString,
                                contentDescription = songs[1].title,
                                contentScale = ContentScale.Crop,
                                targetSize = Size(128, 128),
                                modifier = Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                            )
                        }
                        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            SmartImage(
                                model = songs[2].albumArtUriString,
                                contentDescription = songs[2].title,
                                contentScale = ContentScale.Crop,
                                targetSize = Size(128, 128),
                                modifier = Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                            )
                            SmartImage(
                                model = songs[3].albumArtUriString,
                                contentDescription = songs[3].title,
                                contentScale = ContentScale.Crop,
                                targetSize = Size(128, 128),
                                modifier = Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}
