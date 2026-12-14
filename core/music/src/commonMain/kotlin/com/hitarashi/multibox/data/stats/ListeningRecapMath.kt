package com.hitarashi.multibox.data.stats

import com.hitarashi.multibox.data.stats.PlaybackStatsRepository.PlaybackSpan
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The part of a calendar year a recap covers. */
data class RecapBounds(
    val startMillis: Long,
    /** Inclusive: the last millisecond of the year, or now while the year is still running. */
    val endMillis: Long,
    val isYearComplete: Boolean,
    /** Calendar days from January 1 to [endMillis], both included. */
    val daysInRange: Int
)

/** Release decade most of the tagged listening came from. */
data class DecadeShare(
    /** Start year of the decade, e.g. 1990. */
    val decade: Int,
    /** Share of all listening, tagged or not, from 0 to 1. */
    val share: Float
)

/** Years a recap can be built for; outside them epoch arithmetic is meaningless or overflows. */
val RecapYearRange = 1970..9999

private const val MIN_TAGGED_SHARE = 0.3f
private const val MIN_DECADE_SHARE_OF_TAGGED = 0.25f
private val PlausibleReleaseYears = 1900..2100

/**
 * Bounds of [year] in [timeZone] as of [nowMillis]: January 1 up to the end of the year, or up to
 * now while the year is still running. Null for a year that has not started yet.
 */
fun recapYearBounds(year: Int, timeZone: TimeZone, nowMillis: Long): RecapBounds? {
    if (year !in RecapYearRange) return null
    val firstDay = LocalDate(year, 1, 1)
    val start = firstDay.atStartOfDayIn(timeZone).toEpochMilliseconds()
    if (start > nowMillis) return null
    val nextYearStart = firstDay.plus(1, DateTimeUnit.YEAR).atStartOfDayIn(timeZone).toEpochMilliseconds()
    val isYearComplete = nowMillis >= nextYearStart
    val end = if (isYearComplete) nextYearStart - 1 else nowMillis
    val lastDay = Instant.fromEpochMilliseconds(end).toLocalDateTime(timeZone).date
    return RecapBounds(
        startMillis = start,
        endMillis = end,
        isYearComplete = isYearComplete,
        daysInRange = firstDay.daysUntil(lastDay) + 1
    )
}

/** Listened time per local hour of the day (index 0 is midnight), splitting spans at hour edges. */
fun hourlyDurations(spans: List<PlaybackSpan>, timeZone: TimeZone): LongArray {
    val totals = LongArray(24)
    spans.forEach { span ->
        var cursor = span.startMillis
        while (cursor < span.endMillis) {
            val localDateTime = Instant.fromEpochMilliseconds(cursor).toLocalDateTime(timeZone)
            val sliceEnd = minOf(span.endMillis, nextHourSliceEndMillis(timeZone, cursor))
            val safeSliceEnd = if (sliceEnd > cursor) sliceEnd else span.endMillis
            totals[localDateTime.hour] += safeSliceEnd - cursor
            cursor = safeSliceEnd
        }
    }
    return totals
}

/**
 * The part of the day with the most listening per hour: early bird 05–11, daytime 11–17,
 * evening 17–22 and night owl 22–05. Windows differ in length, so they are compared by their
 * hourly average rather than their total. Ties go to the earlier window.
 */
fun classifyPersonality(hourly: LongArray): ListeningPersonality {
    require(hourly.size == 24) { "Expected 24 hourly totals, got ${hourly.size}" }
    fun average(hours: List<Int>): Double = hours.sumOf { hourly[it] }.toDouble() / hours.size
    val windows = listOf(
        ListeningPersonality.EARLY_BIRD to (5..10).toList(),
        ListeningPersonality.DAYTIME to (11..16).toList(),
        ListeningPersonality.EVENING to (17..21).toList(),
        ListeningPersonality.NIGHT_OWL to listOf(22, 23, 0, 1, 2, 3, 4)
    )
    var best = windows.first()
    var bestAverage = average(best.second)
    windows.drop(1).forEach { window ->
        val windowAverage = average(window.second)
        if (windowAverage > bestAverage) {
            best = window
            bestAverage = windowAverage
        }
    }
    return best.first
}

/**
 * The release decade with the most listening, from listened time per release year. Untagged
 * years (0 or implausible) are ignored, so the result is null when too little listening is
 * tagged to say anything, or when no decade stands out among the tagged listening.
 */
fun dominantDecade(listenedMsByReleaseYear: Map<Int, Long>, totalMs: Long): DecadeShare? {
    if (totalMs <= 0L) return null
    val byDecade = listenedMsByReleaseYear
        .filterKeys { it in PlausibleReleaseYears }
        .entries
        .groupBy({ (it.key / 10) * 10 }, { it.value })
        .mapValues { (_, durations) -> durations.sum() }
    val taggedMs = byDecade.values.sum()
    if (taggedMs <= 0L || taggedMs < totalMs * MIN_TAGGED_SHARE) return null
    // Most listening first; ties go to the more recent decade.
    val (decade, decadeMs) = byDecade.entries
        .maxWithOrNull(compareBy<Map.Entry<Int, Long>> { it.value }.thenBy { it.key })
        ?.toPair()
        ?: return null
    if (decadeMs < taggedMs * MIN_DECADE_SHARE_OF_TAGGED) return null
    return DecadeShare(decade = decade, share = (decadeMs.toDouble() / totalMs).toFloat().coerceIn(0f, 1f))
}

/** Index of the largest value (the first one on ties), or null when nothing is above zero. */
fun peakIndex(values: List<Long>): Int? {
    val peak = values.maxOrNull()?.takeIf { it > 0L } ?: return null
    return values.indexOf(peak)
}
