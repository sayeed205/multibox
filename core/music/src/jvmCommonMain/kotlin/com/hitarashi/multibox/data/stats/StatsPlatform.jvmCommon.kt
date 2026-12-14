package com.hitarashi.multibox.data.stats

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaDayOfWeek
import kotlinx.datetime.toJavaZoneId
import java.time.Instant
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private val DAY_HOUR_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("ha", Locale.US)

internal actual fun nextHourSliceEndMillis(timeZone: TimeZone, cursorMs: Long): Long {
    val zoneId = timeZone.toJavaZoneId()
    val instant = Instant.ofEpochMilli(cursorMs)
    val zoned = instant.atZone(zoneId)
    val nextHour = zoned.toLocalDateTime()
        .truncatedTo(ChronoUnit.HOURS)
        .plusHours(1)
        .toInstant(zoned.offset)
        .toEpochMilli()
    val nextOffsetChange = zoneId.rules.nextTransition(instant)?.instant?.toEpochMilli() ?: Long.MAX_VALUE
    return minOf(nextHour, nextOffsetChange)
}

internal actual fun formatDayHourLabel(epochMillis: Long, timeZone: TimeZone): String =
    DAY_HOUR_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(timeZone.toJavaZoneId())).lowercase(Locale.US)

internal actual fun formatDayOfWeekShortStandalone(dayOfWeek: DayOfWeek): String =
    dayOfWeek.toJavaDayOfWeek().getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())

internal actual fun formatDayOfWeekFull(dayOfWeek: DayOfWeek): String =
    dayOfWeek.toJavaDayOfWeek().getDisplayName(TextStyle.FULL, Locale.getDefault())

internal actual fun formatMonthShortStandalone(monthNumber: Int): String =
    Month.of(monthNumber).getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())
