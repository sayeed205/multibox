package com.hitarashi.multibox.data.stats

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone

internal expect fun nextHourSliceEndMillis(timeZone: TimeZone, cursorMs: Long): Long

internal expect fun formatDayHourLabel(epochMillis: Long, timeZone: TimeZone): String

internal expect fun formatDayOfWeekShortStandalone(dayOfWeek: DayOfWeek): String

internal expect fun formatDayOfWeekFull(dayOfWeek: DayOfWeek): String

internal expect fun formatMonthShortStandalone(monthNumber: Int): String
