@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTextApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.shapes.RoundedStarShape
import com.hitarashi.multibox.shared.ui.theme.LocalUseSystemFont
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.gflex_variable
import multibox.shared.generated.resources.presentation_batch_g_daily_mix_based_on_history
import multibox.shared.generated.resources.presentation_batch_g_daily_mix_heading
import multibox.shared.generated.resources.presentation_batch_g_daily_mix_queue_name
import multibox.shared.generated.resources.presentation_batch_g_daily_mix_see_all
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

@Composable
fun DailyMixSection(
    songs: ImmutableList<Song>,
    playerViewModel: SharedPlayerViewModel,
    onClickOpen: () -> Unit = {},
    onNavigateToAlbum: (Song) -> Unit = {},
    onNavigateToArtist: (Song) -> Unit = {},
    onNavigateToGenre: (Song) -> Unit = {},
    topSpacing: Dp = 16.dp
) {
    var songForOptions by remember { mutableStateOf<Song?>(null) }
    val dailyMixQueueName = stringResource(Res.string.presentation_batch_g_daily_mix_queue_name)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        if (topSpacing > 0.dp) {
            Spacer(Modifier.height(topSpacing))
        }
        DailyMixCard(
            songs = songs,
            playerViewModel = playerViewModel,
            onClickOpen = onClickOpen,
            onMoreOptionsClick = { song -> songForOptions = song }
        )
    }

    songForOptions?.let { song ->
        RecentlyPlayedSongOptionsSheet(
            song = song,
            queueSongs = songs,
            queueName = dailyMixQueueName,
            playerViewModel = playerViewModel,
            onDismiss = { songForOptions = null },
            onNavigateToAlbum = onNavigateToAlbum,
            onNavigateToArtist = { artistId ->
                if (artistId == song.artistId.toString()) {
                    onNavigateToArtist(song)
                } else {
                    onNavigateToArtist(song.copy(artistId = artistId.toLongOrNull() ?: song.artistId))
                }
            },
            onNavigateToGenre = onNavigateToGenre
        )
    }
}

@Composable
private fun DailyMixCard(
    songs: ImmutableList<Song>,
    onClickOpen: () -> Unit,
    playerViewModel: SharedPlayerViewModel,
    onMoreOptionsClick: (Song) -> Unit
) {
    val headerSongs = remember(songs) { songs.take(3).toImmutableList() }
    val visibleSongs = remember(songs) { songs.take(4).toImmutableList() }
    val cornerRadius = 30.dp
    Card(
        shape = AbsoluteSmoothCornerShape(
            cornerRadiusBR = cornerRadius,
            smoothnessAsPercentTL = 60,
            cornerRadiusTR = cornerRadius,
            smoothnessAsPercentTR = 60,
            cornerRadiusBL = cornerRadius,
            smoothnessAsPercentBL = 60,
            cornerRadiusTL = cornerRadius,
            smoothnessAsPercentBR = 60
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.elevatedCardElevation(0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DailyMixHeader(thumbnails = headerSongs)
            DailyMixSongList(
                songs = visibleSongs,
                playbackQueue = songs,
                playerViewModel = playerViewModel,
                onMoreOptionsClick = onMoreOptionsClick
            )
            ViewAllDailyMixButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                onClickOpen = onClickOpen
            )
        }
    }
}

@Composable
fun DailyMixHeader(thumbnails: ImmutableList<Song>) {
    val titleStyle = rememberDailyMixTitleStyle()

    fun shapeConditionalModifier(index: Int): Modifier = when (index) {
        0 -> Modifier.size(50.dp).padding(top = 4.dp)
        1 -> Modifier.size(44.dp).aspectRatio(1f).padding(bottom = 4.dp)
        else -> Modifier.size(48.dp)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary
                    )
                )
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.presentation_batch_g_daily_mix_heading),
                    style = titleStyle,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Text(
                    modifier = Modifier.padding(start = 1.dp),
                    text = stringResource(Res.string.presentation_batch_g_daily_mix_based_on_history),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy((-16).dp)
            ) {
                thumbnails.forEachIndexed { index, song ->
                    val shape = threeShapeSwitch(index)
                    Box(
                        modifier = shapeConditionalModifier(index)
                            .clip(shape)
                            .border(2.dp, MaterialTheme.colorScheme.surface, shape)
                    ) {
                        SmartImage(
                            model = song.albumArtUriString,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun threeShapeSwitch(index: Int, thirdShapeCornerRadius: Dp = 16.dp): Shape = when (index) {
    0 -> RoundedStarShape(sides = 6, rotation = 10f)
    1 -> CircleShape
    2 -> AbsoluteSmoothCornerShape(
        cornerRadiusBL = thirdShapeCornerRadius,
        cornerRadiusTR = thirdShapeCornerRadius,
        smoothnessAsPercentBL = 60,
        smoothnessAsPercentTR = 60,
        cornerRadiusTL = thirdShapeCornerRadius,
        cornerRadiusBR = thirdShapeCornerRadius,
        smoothnessAsPercentTL = 60,
        smoothnessAsPercentBR = 60
    )
    else -> CircleShape
}

@Composable
private fun DailyMixSongList(
    songs: ImmutableList<Song>,
    playbackQueue: ImmutableList<Song>,
    playerViewModel: SharedPlayerViewModel,
    onMoreOptionsClick: (Song) -> Unit
) {
    val dailyMixQueueName = stringResource(Res.string.presentation_batch_g_daily_mix_queue_name)
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val itemContainerColor = MaterialTheme.colorScheme.surfaceContainerLow

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, start = 8.dp, end = 8.dp)
            .clip(RoundedCornerShape(24.dp)),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        songs.forEach { song ->
            EnhancedSongListItem(
                song = song,
                isCurrentSong = stablePlayerState.currentSong?.id == song.id,
                isPlaying = stablePlayerState.isPlaying && stablePlayerState.currentSong?.id == song.id,
                containerColorOverride = itemContainerColor,
                onMoreOptionsClick = onMoreOptionsClick,
                onLongPress = { onMoreOptionsClick(song) },
                customShape = RoundedCornerShape(10.dp),
                showAlbumArt = false,
                onClick = {
                    playerViewModel.showAndPlaySong(
                        song = song,
                        queue = playbackQueue,
                        sourceName = dailyMixQueueName
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ViewAllDailyMixButton(
    modifier: Modifier = Modifier,
    onClickOpen: () -> Unit
) {
    FilledTonalButton(
        modifier = modifier,
        onClick = onClickOpen,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = Color.Transparent
        ),
        shape = AbsoluteSmoothCornerShape(
            cornerRadiusTL = 10.dp,
            cornerRadiusTR = 10.dp,
            smoothnessAsPercentTL = 70,
            smoothnessAsPercentTR = 70,
            cornerRadiusBL = 60.dp,
            cornerRadiusBR = 60.dp,
            smoothnessAsPercentBL = 70,
            smoothnessAsPercentBR = 70
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.presentation_batch_g_daily_mix_see_all),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            SymbolIcon(
                symbol = MaterialSymbols.ArrowBack,
                contentDescription = null,
                size = 20.dp,
                modifier = Modifier.graphicsLayer { scaleX = -1f }
            )
        }
    }
}

@Composable
private fun rememberDailyMixTitleStyle(): TextStyle {
    if (LocalUseSystemFont.current) {
        return TextStyle(
            fontWeight = FontWeight(630),
            fontSize = 20.sp,
            lineHeight = 22.sp,
            letterSpacing = (-0.35).sp
        )
    }
    val cachedFamily = com.hitarashi.multibox.shared.ui.theme.LocalBundledFonts.current?.dailyMixCardDisplay
    val fontFamily = if (cachedFamily != null) {
        cachedFamily
    } else {
        val font = Font(
            resource = Res.font.gflex_variable,
            weight = FontWeight(630),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(630),
                FontVariation.width(136f),
                FontVariation.grade(40),
                FontVariation.Setting("ROND", 100f),
                FontVariation.Setting("XTRA", 520f),
                FontVariation.Setting("YOPQ", 90f),
                FontVariation.Setting("YTLC", 505f)
            )
        )
        remember(font) { FontFamily(font) }
    }
    return TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight(630),
        fontSize = 20.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.35).sp
    )
}
