@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTextApi::class, ExperimentalTime::class)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.stats.StatsTimeRange
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.encodePercentEncoded
import com.hitarashi.multibox.shared.ui.components.EnhancedSongListItem
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedRangeSelector
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSongOptionsSheet
import com.hitarashi.multibox.shared.ui.components.rememberSwipeToQueue
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.LocalUseSystemFont
import com.hitarashi.multibox.shared.ui.util.SongTimelineItem
import com.hitarashi.multibox.shared.ui.util.collectRecentlyPlayedSongIds
import com.hitarashi.multibox.shared.ui.util.mapRecentlyPlayedSongs
import com.hitarashi.multibox.shared.ui.util.stringResource as statsRangeStringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.gflex_variable
import multibox.shared.generated.resources.presentation_batch_b_date_today
import multibox.shared.generated.resources.presentation_batch_b_date_yesterday
import multibox.shared.generated.resources.presentation_batch_b_play_latest
import multibox.shared.generated.resources.presentation_batch_b_queue_recently_played
import multibox.shared.generated.resources.presentation_batch_b_recent_empty_subtitle
import multibox.shared.generated.resources.presentation_batch_b_recent_empty_title
import multibox.shared.generated.resources.presentation_batch_b_recently_played_title
import multibox.shared.generated.resources.shortcut_shuffle_short
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

@Composable
fun RecentlyPlayedScreen(
    playerViewModel: SharedPlayerViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenGenre: (String) -> Unit = {}
) {
    val queueRecentlyPlayed = stringResource(Res.string.presentation_batch_b_queue_recently_played)
    val screenTitle = stringResource(Res.string.presentation_batch_b_recently_played_title)
    val playbackHistory by playerViewModel.playbackHistory.collectAsStateWithLifecycle()

    var selectedRange by rememberSaveable { mutableStateOf(StatsTimeRange.WEEK) }

    val recentSongIds = remember(playbackHistory, selectedRange) {
        collectRecentlyPlayedSongIds(
            playbackHistory = playbackHistory,
            range = selectedRange,
            maxItems = Int.MAX_VALUE
        )
    }
    val recentSongsInitialValue: List<Song>? = remember(recentSongIds) {
        if (recentSongIds.isEmpty()) emptyList() else null
    }
    val recentlyPlayedSourceSongs by remember(recentSongIds, playerViewModel) {
        playerViewModel.observeSongs(recentSongIds)
            .map<List<Song>, List<Song>?> { it }
    }.collectAsStateWithLifecycle(initialValue = recentSongsInitialValue)

    val timelineItems = remember(playbackHistory, recentlyPlayedSourceSongs, selectedRange) {
        val sourceSongs = recentlyPlayedSourceSongs ?: return@remember persistentListOf()
        mapRecentlyPlayedSongs(
            playbackHistory = playbackHistory,
            songs = sourceSongs,
            range = selectedRange,
            maxItems = Int.MAX_VALUE
        ).map { item ->
            SongTimelineItem(
                song = item.song,
                timestampMillis = item.lastPlayedTimestamp
            )
        }.toImmutableList()
    }

    val rangeName = stringResource(selectedRange.statsRangeStringResource()).lowercase()

    SongTimelineScreen(
        title = screenTitle,
        queueName = queueRecentlyPlayed,
        isLoading = recentlyPlayedSourceSongs == null,
        items = timelineItems,
        selectedRange = selectedRange,
        onRangeSelected = { selectedRange = it },
        emptyTitle = stringResource(Res.string.presentation_batch_b_recent_empty_title, rangeName),
        emptySubtitle = stringResource(Res.string.presentation_batch_b_recent_empty_subtitle),
        playerViewModel = playerViewModel,
        onBack = onBack,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist,
        onOpenGenre = onOpenGenre
    )
}

@Composable
internal fun SongTimelineScreen(
    title: String,
    queueName: String,
    isLoading: Boolean,
    items: ImmutableList<SongTimelineItem>,
    selectedRange: StatsTimeRange,
    onRangeSelected: (StatsTimeRange) -> Unit,
    emptyTitle: String,
    emptySubtitle: String,
    playerViewModel: SharedPlayerViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenGenre: (String) -> Unit = {}
) {
    val shuffleLabel = stringResource(Res.string.shortcut_shuffle_short)
    val todayLabel = stringResource(Res.string.presentation_batch_b_date_today)
    val yesterdayLabel = stringResource(Res.string.presentation_batch_b_date_yesterday)

    val currentSongId by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.currentSong?.id }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val isPlaying by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)

    val lazyListState = rememberLazyListState()
    var songForOptions by remember { mutableStateOf<Song?>(null) }

    val groupedSongs = remember(items, selectedRange, todayLabel, yesterdayLabel) {
        groupTimelineSongs(
            songs = items,
            range = selectedRange,
            todayLabel = todayLabel,
            yesterdayLabel = yesterdayLabel
        )
    }
    val queueSongs = remember(items) {
        items.map { it.song }.toImmutableList()
    }
    LaunchedEffect(queueSongs) {
        if (queueSongs.isNotEmpty()) {
            playerViewModel.enrichSongsOnDemand(queueSongs.take(30))
        }
    }

    val surfaceColor = MaterialTheme.colorScheme.surface
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val backgroundBrush = remember(secondaryColor, surfaceColor) {
        Brush.verticalGradient(
            colors = listOf(
                secondaryColor.copy(alpha = 0.24f),
                surfaceColor.copy(alpha = 0.55f),
                surfaceColor
            ),
            endY = 1200f
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                ContainedLoadingIndicator()
            }
        } else {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "timeline_header") {
                    ExpressiveRecentlyPlayedHeader(
                        title = title,
                        scrollState = lazyListState
                    )
                }

                item(key = "timeline_range_selector") {
                    RecentlyPlayedRangeSelector(
                        selected = selectedRange,
                        onRangeSelected = onRangeSelected
                    )
                }

                if (queueSongs.isNotEmpty()) {
                    item(key = "timeline_actions") {
                        RecentlyPlayedActions(
                            onPlay = {
                                if (queueSongs.isEmpty()) return@RecentlyPlayedActions
                                playerViewModel.playSongs(
                                    songs = queueSongs,
                                    startIndex = 0,
                                    sourceName = queueName
                                )
                            },
                            onShuffle = {
                                playerViewModel.playSongsShuffled(
                                    songsToPlay = queueSongs,
                                    queueName = queueName,
                                    startAtZero = true
                                )
                            },
                            shuffleLabel = shuffleLabel,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (items.isEmpty()) {
                    item(key = "timeline_empty") {
                        TimelineEmptyState(
                            title = emptyTitle,
                            subtitle = emptySubtitle,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    groupedSongs.forEachIndexed { groupIndex, group ->
                        item(key = "timeline_time_${groupIndex}_${group.key}") {
                            RecentlyPlayedTimestampDivider(
                                label = group.label,
                                isHourBucket = group.isHourBucket,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        items(
                            items = group.songs,
                            key = { songUi -> songUi.song.id },
                            contentType = { "timeline_song" }
                        ) { item ->
                            EnhancedSongListItem(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                song = item.song,
                                isCurrentSong = currentSongId == item.song.id,
                                isPlaying = currentSongId == item.song.id && isPlaying,
                                onClick = {
                                    val idx = queueSongs.indexOfFirst { it.id == item.song.id }.coerceAtLeast(0)
                                    playerViewModel.playSongs(
                                        songs = queueSongs,
                                        startIndex = idx,
                                        sourceName = queueName
                                    )
                                },
                                onSwipeToQueue = swipeToQueue?.let { { it(item.song) } },
                                onMoreOptionsClick = { song -> songForOptions = song }
                            )
                        }
                    }
                }
            }
        }

        FilledIconButton(
            onClick = onBack,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 10.dp, top = 8.dp)
                .clip(CircleShape)
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.ArrowBack,
                contentDescription = stringResource(Res.string.auth_cd_back)
            )
        }
    }

    songForOptions?.let { song ->
        RecentlyPlayedSongOptionsSheet(
            song = song,
            queueSongs = queueSongs,
            queueName = queueName,
            playerViewModel = playerViewModel,
            onDismiss = { songForOptions = null },
            onNavigateToAlbum = { onOpenAlbum(it.albumId.toString()) },
            onNavigateToArtist = onOpenArtist,
            onNavigateToGenre = { it.genre?.let { genre -> onOpenGenre(encodePercentEncoded(genre)) } }
        )
    }
}

@Composable
private fun ExpressiveRecentlyPlayedHeader(
    title: String,
    scrollState: LazyListState
) {
    val parallaxOffset by remember {
        derivedStateOf {
            if (scrollState.firstVisibleItemIndex == 0) scrollState.firstVisibleItemScrollOffset * 0.36f else 0f
        }
    }
    val headerAlpha by remember {
        derivedStateOf { (1f - (scrollState.firstVisibleItemScrollOffset / 520f)).coerceIn(0f, 1f) }
    }

    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val titleStyle = rememberRecentlyPlayedTitleStyle()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .graphicsLayer {
                translationY = parallaxOffset
                alpha = headerAlpha
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            secondary.copy(alpha = 0.24f),
                            primary.copy(alpha = 0.10f),
                            surface.copy(alpha = 0.95f),
                            surface
                        ),
                        endY = 780f
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = titleStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun rememberRecentlyPlayedTitleStyle(): TextStyle {
    if (LocalUseSystemFont.current) {
        return TextStyle(
            fontWeight = FontWeight(560),
            fontSize = 34.sp,
            lineHeight = 38.sp,
            letterSpacing = (-0.4).sp
        )
    }
    val cachedFamily = com.hitarashi.multibox.shared.ui.theme.LocalBundledFonts.current?.recentlyPlayedHeaderDisplay
    val fontFamily = if (cachedFamily != null) {
        cachedFamily
    } else {
        val font = Font(
            resource = Res.font.gflex_variable,
            weight = FontWeight(560),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(560),
                FontVariation.width(122f),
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
        fontWeight = FontWeight(560),
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.4).sp
    )
}

@Composable
private fun RecentlyPlayedActions(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    shuffleLabel: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onPlay,
            modifier = Modifier
                .weight(1f)
                .fillMaxSize(),
            shape = RoundedCornerShape(
                topStart = 52.dp,
                topEnd = 14.dp,
                bottomStart = 52.dp,
                bottomEnd = 14.dp
            )
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.PlayArrow,
                contentDescription = null,
                size = ButtonDefaults.IconSize
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.presentation_batch_b_play_latest))
        }

        FilledTonalButton(
            onClick = onShuffle,
            modifier = Modifier
                .weight(1f)
                .fillMaxSize(),
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 52.dp,
                bottomStart = 14.dp,
                bottomEnd = 52.dp
            )
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.Shuffle,
                contentDescription = null,
                size = ButtonDefaults.IconSize
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(shuffleLabel)
        }
    }
}

@Composable
private fun RecentlyPlayedTimestampDivider(
    label: String,
    isHourBucket: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val railColor = if (isHourBucket) colors.primary else colors.secondary
    val chipContainer = if (isHourBucket) {
        colors.primaryContainer.copy(alpha = 0.78f)
    } else {
        colors.secondaryContainer.copy(alpha = 0.78f)
    }
    val chipContent = if (isHourBucket) colors.onPrimaryContainer else colors.onSecondaryContainer

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(railColor.copy(alpha = 0f), railColor.copy(alpha = 0.50f))
                    )
                )
        )
        Surface(
            color = chipContainer,
            shape = AbsoluteSmoothCornerShape(
                cornerRadiusTL = 22.dp,
                smoothnessAsPercentTR = 60,
                cornerRadiusTR = 22.dp,
                smoothnessAsPercentBR = 60,
                cornerRadiusBL = 22.dp,
                smoothnessAsPercentBL = 60,
                cornerRadiusBR = 22.dp,
                smoothnessAsPercentTL = 60
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(railColor)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = chipContent
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(railColor.copy(alpha = 0.50f), railColor.copy(alpha = 0f))
                    )
                )
        )
    }
}

@Composable
private fun TimelineEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = AbsoluteSmoothCornerShape(
            cornerRadiusTL = 26.dp,
            smoothnessAsPercentTR = 60,
            cornerRadiusTR = 26.dp,
            smoothnessAsPercentBR = 60,
            cornerRadiusBL = 26.dp,
            smoothnessAsPercentBL = 60,
            cornerRadiusBR = 26.dp,
            smoothnessAsPercentTL = 60
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class TimestampGroup(
    val key: String,
    val label: String,
    val isHourBucket: Boolean,
    val songs: List<SongTimelineItem>
)

private fun groupTimelineSongs(
    songs: List<SongTimelineItem>,
    range: StatsTimeRange,
    todayLabel: String,
    yesterdayLabel: String
): List<TimestampGroup> {
    if (songs.isEmpty()) return emptyList()
    val timeZone = TimeZone.currentSystemDefault()
    val sorted = songs.sortedByDescending { it.timestampMillis }

    val groups = mutableListOf<TimestampGroup>()
    var currentBucketKey: String? = null
    var currentLabel: String? = null
    var currentIsHourBucket = false
    var bucket = mutableListOf<SongTimelineItem>()

    sorted.forEach { item ->
        val timeBucket = resolveTimestampBucket(
            timestamp = item.timestampMillis,
            range = range,
            timeZone = timeZone,
            todayLabel = todayLabel,
            yesterdayLabel = yesterdayLabel
        )
        if (currentBucketKey == null || currentBucketKey == timeBucket.key) {
            currentBucketKey = timeBucket.key
            currentLabel = timeBucket.label
            currentIsHourBucket = timeBucket.isHourBucket
            bucket += item
        } else {
            groups += TimestampGroup(
                key = currentBucketKey,
                label = currentLabel!!,
                isHourBucket = currentIsHourBucket,
                songs = bucket
            )
            currentBucketKey = timeBucket.key
            currentLabel = timeBucket.label
            currentIsHourBucket = timeBucket.isHourBucket
            bucket = mutableListOf(item)
        }
    }

    if (bucket.isNotEmpty() && currentLabel != null && currentBucketKey != null) {
        groups += TimestampGroup(
            key = currentBucketKey,
            label = currentLabel,
            isHourBucket = currentIsHourBucket,
            songs = bucket
        )
    }

    return groups
}

private data class TimestampBucket(
    val key: String,
    val label: String,
    val isHourBucket: Boolean
)

private fun resolveTimestampBucket(
    timestamp: Long,
    range: StatsTimeRange,
    timeZone: TimeZone,
    todayLabel: String,
    yesterdayLabel: String
): TimestampBucket {
    val safeTimestamp = timestamp.coerceAtLeast(0L)
    val safeNow = Clock.System.now().toEpochMilliseconds().coerceAtLeast(0L)
    val localDateTime = Instant.fromEpochMilliseconds(safeTimestamp).toLocalDateTime(timeZone)
    val date = localDateTime.date
    val nowDate = Instant.fromEpochMilliseconds(safeNow).toLocalDateTime(timeZone).date

    if (range == StatsTimeRange.DAY) {
        val hourKey = "${date}_${localDateTime.hour}"
        val hh = localDateTime.hour.toString().padStart(2, '0')
        return TimestampBucket(
            key = hourKey,
            label = "$hh:00",
            isHourBucket = true
        )
    }

    val shortMonth = ShortMonths[(date.month.number - 1).coerceIn(0, 11)]
    val shortDow = ShortWeekdays[date.dayOfWeek.ordinal.coerceIn(0, 6)]

    return when {
        date == nowDate -> TimestampBucket(date.toString(), todayLabel, false)
        date == nowDate.minus(DatePeriod(days = 1)) -> TimestampBucket(date.toString(), yesterdayLabel, false)
        range == StatsTimeRange.YEAR || range == StatsTimeRange.ALL ->
            TimestampBucket(date.toString(), "$shortMonth ${date.day}, ${date.year}", false)
        else ->
            TimestampBucket(date.toString(), "$shortDow, $shortMonth ${date.day}", false)
    }
}

private val ShortMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val ShortWeekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
