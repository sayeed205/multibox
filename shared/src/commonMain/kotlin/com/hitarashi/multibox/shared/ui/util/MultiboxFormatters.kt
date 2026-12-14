package com.hitarashi.multibox.shared.ui.util

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.stats.PlaybackStatsRepository
import com.hitarashi.multibox.data.stats.StatsTimeRange
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.duration_hours_medium
import multibox.shared.generated.resources.duration_hours_minutes_long
import multibox.shared.generated.resources.duration_hours_minutes_medium
import multibox.shared.generated.resources.duration_hours_minutes_short
import multibox.shared.generated.resources.duration_hours_short
import multibox.shared.generated.resources.duration_minutes_long
import multibox.shared.generated.resources.duration_minutes_medium
import multibox.shared.generated.resources.duration_minutes_short
import multibox.shared.generated.resources.duration_seconds_medium
import multibox.shared.generated.resources.duration_seconds_short
import multibox.shared.generated.resources.presentation_batch_g_stats_range_all_time
import multibox.shared.generated.resources.presentation_batch_g_stats_range_month_to_date
import multibox.shared.generated.resources.presentation_batch_g_stats_range_today
import multibox.shared.generated.resources.presentation_batch_g_stats_range_week_to_date
import multibox.shared.generated.resources.presentation_batch_g_stats_range_year_to_date
import multibox.shared.generated.resources.song_count
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Formats a floating-point value cleanly in multiplatform Kotlin without JVM String.format. */
fun formatFixedDecimal(
    value: Float,
    decimals: Int,
    signed: Boolean = false
): String {
    if (decimals <= 0) {
        val rounded = value.roundToLong()
        val prefix = if (signed && rounded > 0L) "+" else ""
        return "$prefix$rounded"
    }
    var factor = 1L
    repeat(decimals) { factor *= 10L }
    val scaled = (value.toDouble() * factor).roundToLong()
    val sign = when {
        scaled < 0L -> "-"
        signed && scaled > 0L -> "+"
        else -> ""
    }
    val absScaled = abs(scaled)
    val whole = absScaled / factor
    val frac = (absScaled % factor).toString().padStart(decimals, '0')
    return "$sign$whole.$frac"
}

/** Formats track/playlist duration (`m:ss` or `h:mm:ss`) identically to Android Formats.kt. */
fun formatDuration(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val ss = seconds.toString().padStart(2, '0')
    return if (hours > 0L) {
        val mm = minutes.toString().padStart(2, '0')
        "$hours:$mm:$ss"
    } else {
        "$minutes:$ss"
    }
}

/** Formats a localized song count ("1 Song", "12 Songs"). */
@Composable
fun formatSongCount(count: Int): String = pluralStringResource(Res.plurals.song_count, count, count)

fun getContrastColor(color: Color): Color {
    val luminance = (0.299f * color.red + 0.587f * color.green + 0.114f * color.blue)
    return if (luminance > 0.5f) Color.Black else Color.White
}

fun resolvePlaylistCoverContentColor(
    colorArgb: Int,
    scheme: ColorScheme
): Color = when (colorArgb) {
    scheme.primary.toArgb() -> scheme.onPrimary
    scheme.primaryContainer.toArgb() -> scheme.onPrimaryContainer
    scheme.secondary.toArgb() -> scheme.onSecondary
    scheme.secondaryContainer.toArgb() -> scheme.onSecondaryContainer
    scheme.tertiary.toArgb() -> scheme.onTertiary
    scheme.tertiaryContainer.toArgb() -> scheme.onTertiaryContainer
    scheme.error.toArgb() -> scheme.onError
    scheme.errorContainer.toArgb() -> scheme.onErrorContainer
    scheme.surfaceContainerHigh.toArgb() -> scheme.onSurface
    scheme.inverseSurface.toArgb() -> scheme.inverseOnSurface
    else -> getContrastColor(Color(colorArgb))
}

fun StatsTimeRange.stringResource(): StringResource = when (this) {
    StatsTimeRange.DAY -> Res.string.presentation_batch_g_stats_range_today
    StatsTimeRange.WEEK -> Res.string.presentation_batch_g_stats_range_week_to_date
    StatsTimeRange.MONTH -> Res.string.presentation_batch_g_stats_range_month_to_date
    StatsTimeRange.YEAR -> Res.string.presentation_batch_g_stats_range_year_to_date
    StatsTimeRange.ALL -> Res.string.presentation_batch_g_stats_range_all_time
}

@Composable
fun formatTotalDuration(songs: List<Song>): String {
    val totalMillis = songs.sumOf { it.duration }.coerceAtLeast(0L)
    val totalMinutes = totalMillis / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0) {
        stringResource(Res.string.duration_hours_minutes_long, hours, minutes.toString().padStart(2, '0'))
    } else {
        stringResource(Res.string.duration_minutes_long, minutes)
    }
}

@Composable
fun formatListeningDurationLong(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0 && minutes > 0 -> stringResource(
            Res.string.duration_hours_minutes_medium,
            hours,
            minutes.toString().padStart(2, '0')
        )
        hours > 0 -> stringResource(Res.string.duration_hours_medium, hours)
        minutes > 0 -> stringResource(Res.string.duration_minutes_medium, minutes)
        else -> stringResource(Res.string.duration_seconds_medium, seconds)
    }
}

@Composable
fun formatListeningDurationCompact(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0 && minutes > 0 -> stringResource(
            Res.string.duration_hours_minutes_short,
            hours,
            minutes.toString().padStart(2, '0')
        )
        hours > 0 -> stringResource(Res.string.duration_hours_short, hours)
        minutes > 0 -> stringResource(Res.string.duration_minutes_short, minutes)
        else -> stringResource(Res.string.duration_seconds_short, seconds)
    }
}

data class SongTimelineItem(
    val song: Song,
    val timestampMillis: Long
)

data class RecentlyPlayedSongUiModel(
    val song: Song,
    val lastPlayedTimestamp: Long
)

fun normalizeEpochMillis(rawTimestamp: Long): Long = when {
    rawTimestamp <= 0L -> 0L
    rawTimestamp < 10_000_000_000L -> rawTimestamp * 1_000L
    else -> rawTimestamp
}

@OptIn(ExperimentalTime::class)
fun mapRecentlyAddedSongs(
    songs: List<Song>,
    range: StatsTimeRange? = null,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    maxItems: Int = Int.MAX_VALUE
): List<SongTimelineItem> {
    if (maxItems <= 0 || songs.isEmpty()) return emptyList()

    val (startBound, endBound) = range.resolveBounds(
        nowMillis = nowMillis.coerceAtLeast(0L),
        timeZone = TimeZone.currentSystemDefault()
    )

    val sorted = songs.asSequence()
        .map { song -> song to normalizeEpochMillis(song.dateAdded) }
        .sortedWith(
            compareByDescending<Pair<Song, Long>> { it.second }
                .thenByDescending { it.first.id }
        )

    val result = ArrayList<SongTimelineItem>(songs.size.coerceAtMost(maxItems))
    for ((song, timestampMillis) in sorted) {
        if (result.size >= maxItems) break
        val effectiveTimestamp = timestampMillis.coerceAtMost(endBound)
        if (startBound != null && (timestampMillis <= 0L || effectiveTimestamp < startBound)) continue
        result += SongTimelineItem(
            song = song,
            timestampMillis = effectiveTimestamp
        )
    }
    return result
}

@OptIn(ExperimentalTime::class)
fun mapRecentlyPlayedSongs(
    playbackHistory: List<PlaybackStatsRepository.PlaybackHistoryEntry>,
    songs: List<Song>,
    range: StatsTimeRange? = null,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    maxItems: Int = Int.MAX_VALUE
): List<RecentlyPlayedSongUiModel> {
    if (maxItems <= 0 || playbackHistory.isEmpty() || songs.isEmpty()) return emptyList()

    val songById = songs.associateBy { it.id }
    val recentSongIds = collectRecentlyPlayedSongIds(
        playbackHistory = playbackHistory,
        range = range,
        nowMillis = nowMillis,
        maxItems = maxItems
    )
    if (recentSongIds.isEmpty()) return emptyList()

    val recentSongIdSet = recentSongIds.toHashSet()
    val (startBound, endBound) = range.resolveBounds(
        nowMillis = nowMillis.coerceAtLeast(0L),
        timeZone = TimeZone.currentSystemDefault()
    )

    val seenSongIds = HashSet<String>()
    val deduped = ArrayList<RecentlyPlayedSongUiModel>(maxItems.coerceAtMost(playbackHistory.size))

    val sortedHistory = playbackHistory.sortedWith(
        compareByDescending<PlaybackStatsRepository.PlaybackHistoryEntry> { it.timestamp }
            .thenBy { it.songId }
    )

    for (entry in sortedHistory) {
        if (deduped.size >= maxItems) break
        val safeTimestamp = entry.timestamp.coerceAtLeast(0L)
        if (safeTimestamp > endBound) continue
        if (startBound != null && safeTimestamp < startBound) continue
        if (!seenSongIds.add(entry.songId)) continue
        if (entry.songId !in recentSongIdSet) continue

        val song = songById[entry.songId] ?: continue
        deduped += RecentlyPlayedSongUiModel(
            song = song,
            lastPlayedTimestamp = safeTimestamp
        )
    }
    return deduped
}

fun List<RecentlyPlayedSongUiModel>.withoutSong(songId: String): List<RecentlyPlayedSongUiModel> {
    if (none { it.song.id == songId }) return this
    return filterNot { it.song.id == songId }
}

fun List<RecentlyPlayedSongUiModel>.withUpdatedSongs(
    latest: List<RecentlyPlayedSongUiModel>
): List<RecentlyPlayedSongUiModel> {
    if (isEmpty() || latest.isEmpty()) return this
    val latestSongById = latest.associate { it.song.id to it.song }
    var changed = false
    val updated = map { item ->
        val latestSong = latestSongById[item.song.id]
        if (latestSong == null || latestSong == item.song) {
            item
        } else {
            changed = true
            item.copy(song = latestSong)
        }
    }
    return if (changed) updated else this
}

@OptIn(ExperimentalTime::class)
fun collectRecentlyPlayedSongIds(
    playbackHistory: List<PlaybackStatsRepository.PlaybackHistoryEntry>,
    range: StatsTimeRange? = null,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    maxItems: Int = Int.MAX_VALUE
): List<String> {
    if (maxItems <= 0 || playbackHistory.isEmpty()) return emptyList()

    val (startBound, endBound) = range.resolveBounds(
        nowMillis = nowMillis.coerceAtLeast(0L),
        timeZone = TimeZone.currentSystemDefault()
    )

    val seenSongIds = LinkedHashSet<String>()
    val sortedHistory = playbackHistory.sortedWith(
        compareByDescending<PlaybackStatsRepository.PlaybackHistoryEntry> { it.timestamp }
            .thenBy { it.songId }
    )

    for (entry in sortedHistory) {
        if (seenSongIds.size >= maxItems) break
        val safeTimestamp = entry.timestamp.coerceAtLeast(0L)
        if (safeTimestamp > endBound) continue
        if (startBound != null && safeTimestamp < startBound) continue
        seenSongIds.add(entry.songId)
    }
    return seenSongIds.toList()
}

@OptIn(ExperimentalTime::class)
private fun StatsTimeRange?.resolveBounds(
    nowMillis: Long,
    timeZone: TimeZone
): Pair<Long?, Long> {
    val safeNow = nowMillis.coerceAtLeast(0L)
    val localDate = Instant.fromEpochMilliseconds(safeNow).toLocalDateTime(timeZone).date

    return when (this) {
        StatsTimeRange.DAY -> {
            val start = localDate.atStartOfDayIn(timeZone).toEpochMilliseconds()
            start to safeNow
        }
        StatsTimeRange.WEEK -> {
            val daysFromMonday = localDate.dayOfWeek.ordinal
            val startOfWeek = localDate.minus(DatePeriod(days = daysFromMonday))
            val start = startOfWeek.atStartOfDayIn(timeZone).toEpochMilliseconds()
            start to safeNow
        }
        StatsTimeRange.MONTH -> {
            val startOfMonth = LocalDateTime(localDate.year, localDate.month, 1, 0, 0).date
            val start = startOfMonth.atStartOfDayIn(timeZone).toEpochMilliseconds()
            start to safeNow
        }
        StatsTimeRange.YEAR -> {
            val startOfYear = LocalDateTime(localDate.year, 1, 1, 0, 0).date
            val start = startOfYear.atStartOfDayIn(timeZone).toEpochMilliseconds()
            start to safeNow
        }
        StatsTimeRange.ALL, null -> null to safeNow
    }
}
