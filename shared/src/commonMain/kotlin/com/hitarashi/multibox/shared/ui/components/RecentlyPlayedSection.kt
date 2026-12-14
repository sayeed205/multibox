@file:OptIn(ExperimentalFoundationApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.util.RecentlyPlayedSongUiModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.presentation_batch_b_more_options
import multibox.shared.generated.resources.presentation_batch_g_recently_played_title
import org.jetbrains.compose.resources.stringResource

private const val HomeSongPillCarouselLimit = 10
private const val HomeSongPillCarouselMaxRows = 3
const val RecentlyPlayedSectionMinSongsToShow = 4
private val HomeSongPillHeight = 58.dp
private val HomeSongPillSpacing = 8.dp
private val HomeSongPillArtSize = 38.dp
private val HomeSongPillWidthSteps = listOf(148.dp, 166.dp, 184.dp, 202.dp, 220.dp)
private val HomeSongPillDefaultContentPadding = PaddingValues(horizontal = 8.dp)

private data class SongPillCell(
    val song: Song,
    val width: Dp
)

private data class SongPillRow(
    val pills: List<SongPillCell>,
    val contentWidth: Dp
)

/**
 * Home section displaying recent playback entries using the shared 3-row pill carousel.
 */
@Composable
fun RecentlyPlayedSection(
    songs: ImmutableList<RecentlyPlayedSongUiModel>,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onOpenAllClick: () -> Unit,
    playerViewModel: SharedPlayerViewModel,
    currentSongId: String? = null,
    contentPadding: PaddingValues = HomeSongPillDefaultContentPadding,
    modifier: Modifier = Modifier
) {
    val rawSongs = remember(songs) { songs.map { it.song }.toImmutableList() }
    SongPillCarouselSection(
        title = stringResource(Res.string.presentation_batch_g_recently_played_title),
        songs = rawSongs,
        minSongsToShow = RecentlyPlayedSectionMinSongsToShow,
        onSongClick = onSongClick,
        onSongLongClick = onSongLongClick,
        onOpenAllClick = onOpenAllClick,
        playerViewModel = playerViewModel,
        currentSongId = currentSongId,
        contentPadding = contentPadding,
        modifier = modifier
    )
}

/**
 * Horizontally scrolling 3-row pill carousel shared by Home song discovery sections.
 */
@Composable
fun SongPillCarouselSection(
    title: String,
    songs: ImmutableList<Song>,
    minSongsToShow: Int,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onOpenAllClick: () -> Unit,
    playerViewModel: SharedPlayerViewModel,
    currentSongId: String? = null,
    openAllContentDescription: String? = null,
    contentPadding: PaddingValues = HomeSongPillDefaultContentPadding,
    modifier: Modifier = Modifier
) {
    val visibleSongs = remember(songs) { songs.take(HomeSongPillCarouselLimit) }
    if (visibleSongs.size < minSongsToShow) return

    val rowCount = visibleSongs.size.coerceIn(1, HomeSongPillCarouselMaxRows)
    val layoutDirection = LocalLayoutDirection.current
    val startContentPadding = remember(contentPadding, layoutDirection) {
        contentPadding.calculateLeftPadding(layoutDirection)
    }
    val endContentPadding = remember(contentPadding, layoutDirection) {
        contentPadding.calculateRightPadding(layoutDirection)
    }
    val songRows = remember(visibleSongs, rowCount, startContentPadding, endContentPadding) {
        buildSongPillRows(
            visibleSongs = visibleSongs,
            rowCount = rowCount,
            startContentPadding = startContentPadding,
            endContentPadding = endContentPadding
        )
    }
    val maxRowContentWidth = remember(songRows) {
        songRows.maxOfOrNull { it.contentWidth } ?: 0.dp
    }
    val sharedScrollState = rememberScrollState()

    val sectionHeight = HomeSongPillHeight * rowCount +
        HomeSongPillSpacing * (rowCount - 1).coerceAtLeast(0)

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
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            FilledIconButton(
                modifier = Modifier
                    .height(40.dp)
                    .width(64.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.secondary
                ),
                onClick = onOpenAllClick
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.ArrowBack,
                    contentDescription = openAllContentDescription,
                    size = 18.dp,
                    modifier = Modifier.graphicsLayer { scaleX = -1f }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = sectionHeight)
                .horizontalScroll(state = sharedScrollState)
        ) {
            Column(
                modifier = Modifier
                    .width(maxRowContentWidth)
                    .height(sectionHeight),
                verticalArrangement = Arrangement.spacedBy(HomeSongPillSpacing),
                horizontalAlignment = Alignment.Start
            ) {
                songRows.forEach { row ->
                    if (row.pills.isEmpty()) {
                        Spacer(modifier = Modifier.height(HomeSongPillHeight))
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HomeSongPillHeight),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(HomeSongPillSpacing)
                        ) {
                            if (startContentPadding > 0.dp) {
                                Spacer(modifier = Modifier.width(startContentPadding))
                            }
                            row.pills.forEach { cell ->
                                key(cell.song.id) {
                                    SongPill(
                                        song = cell.song,
                                        isCurrentSong = currentSongId == cell.song.id,
                                        playerViewModel = playerViewModel,
                                        modifier = Modifier.width(cell.width),
                                        onClick = { onSongClick(cell.song) },
                                        onLongClick = { onSongLongClick(cell.song) }
                                    )
                                }
                            }
                            if (endContentPadding > 0.dp) {
                                Spacer(modifier = Modifier.width(endContentPadding))
                            }
                            val trailingGap = (maxRowContentWidth - row.contentWidth).coerceAtLeast(0.dp)
                            if (trailingGap > 0.dp) {
                                Spacer(modifier = Modifier.width(trailingGap))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildSongPillRows(
    visibleSongs: List<Song>,
    rowCount: Int,
    startContentPadding: Dp,
    endContentPadding: Dp
): List<SongPillRow> {
    val rows = MutableList(rowCount) { mutableListOf<SongPillCell>() }
    val rowPillsWidths = MutableList(rowCount) { 0.dp }
    val rowTargets = resolveSongPillRowTargets(visibleSongs.size, rowCount)

    var itemIndex = 0
    for (columnIndex in 0 until rowTargets[0]) {
        for (rowIndex in 0 until rowCount) {
            if (itemIndex >= visibleSongs.size) break
            if (columnIndex >= rowTargets[rowIndex]) continue

            val song = visibleSongs[itemIndex++]
            val cellWidth = resolveSongPillWidth(song = song)
            val spacingBefore = if (rows[rowIndex].isNotEmpty()) HomeSongPillSpacing else 0.dp
            rows[rowIndex] += SongPillCell(
                song = song,
                width = cellWidth
            )
            rowPillsWidths[rowIndex] = rowPillsWidths[rowIndex] + spacingBefore + cellWidth
        }
    }

    return rows.mapIndexed { rowIndex, pills ->
        val rowWidth = rowPillsWidths[rowIndex] + startContentPadding + endContentPadding
        SongPillRow(
            pills = pills,
            contentWidth = rowWidth
        )
    }
}

private fun resolveSongPillRowTargets(totalItems: Int, rowCount: Int): IntArray {
    val base = totalItems / rowCount
    val remainder = totalItems % rowCount
    return IntArray(rowCount) { index ->
        base + if (index < remainder) 1 else 0
    }
}

@Composable
private fun SongPill(
    song: Song,
    isCurrentSong: Boolean,
    playerViewModel: SharedPlayerViewModel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val albumColorSchemeState by remember(song.albumArtUriString, playerViewModel) {
        playerViewModel.observeAlbumColorScheme(song.albumArtUriString)
    }.collectAsStateWithLifecycle()

    val albumColorScheme = remember(albumColorSchemeState, isDark) {
        albumColorSchemeState?.let { if (isDark) it.dark else it.light }
    }

    val targetContainerColor = albumColorScheme?.primaryContainer ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val targetTitleColor = albumColorScheme?.onPrimaryContainer ?: MaterialTheme.colorScheme.onSurface
    val targetArtistColor = targetTitleColor.copy(alpha = 0.80f)

    val animatedCorner by animateDpAsState(
        targetValue = if (isCurrentSong) 14.dp else (HomeSongPillHeight / 2),
        animationSpec = tween(durationMillis = 280),
        label = "pillCorner"
    )
    val animatedContainer by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = 280),
        label = "pillContainer"
    )
    val titleColor by animateColorAsState(
        targetValue = targetTitleColor,
        animationSpec = tween(durationMillis = 280),
        label = "pillTitleColor"
    )
    val artistColor by animateColorAsState(
        targetValue = targetArtistColor,
        animationSpec = tween(durationMillis = 280),
        label = "pillArtistColor"
    )
    val shape = RoundedCornerShape(animatedCorner)
    val artStartPadding = (HomeSongPillHeight - HomeSongPillArtSize) / 2

    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = animatedContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .height(HomeSongPillHeight)
            .clip(shape)
            .combinedClickable(
                onLongClickLabel = stringResource(Res.string.presentation_batch_b_more_options),
                onLongClick = onLongClick,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeSongPillHeight)
                .padding(start = artStartPadding, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                shape = CircleShape,
                targetSize = SmartImageCompactListTargetSize,
                onState = { state ->
                    if (state is AsyncImagePainter.State.Success && albumColorSchemeState == null) {
                        playerViewModel.requestAlbumColorSchemeRefresh(song.albumArtUriString)
                    }
                },
                modifier = Modifier.size(HomeSongPillArtSize)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = titleColor
                )
                ArtistLineWithOfflineBadge(
                    text = song.displayArtist,
                    isDownloaded = song.isOfflineDownloaded,
                    style = MaterialTheme.typography.bodySmall,
                    color = artistColor,
                    badgeTint = titleColor.copy(alpha = 0.9f),
                    iconSize = 12.dp
                )
            }
        }
    }
}

private fun resolveSongPillWidth(song: Song): Dp {
    val titleLength = song.title.trim().length
    val artistLength = song.displayArtist.trim().length
    val weightedTextLength = titleLength + (artistLength * 0.55f)

    val baseStep = when {
        weightedTextLength < 18f -> 0
        weightedTextLength < 28f -> 1
        weightedTextLength < 40f -> 2
        weightedTextLength < 54f -> 3
        else -> 4
    }

    return HomeSongPillWidthSteps[baseStep.coerceIn(0, HomeSongPillWidthSteps.lastIndex)]
}
