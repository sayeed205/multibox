package com.hitarashi.multibox.presentation.recap

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.hitarashi.multibox.shared.ui.util.formatListeningDurationCompact
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.recap_cd_chart_entry
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun formatRecapDuration(milliseconds: Long): String =
    formatListeningDurationCompact(milliseconds)

internal fun recapListenedMinutes(milliseconds: Long): Long =
    milliseconds.coerceAtLeast(0L) / 60_000L

@Composable
internal fun recapChartEntries(labels: List<String>, values: List<Long>): List<String> =
    labels.zip(values).mapNotNull { (label, milliseconds) ->
        if (milliseconds <= 0L) return@mapNotNull null
        stringResource(Res.string.recap_cd_chart_entry, label, formatRecapDuration(milliseconds))
    }

internal fun recapFormatInt(value: Long): String {
    val negative = value < 0L
    val digits = abs(value).toString()
    val sb = StringBuilder()
    for (i in digits.indices) {
        if (i > 0 && (digits.length - i) % 3 == 0) sb.append(',')
        sb.append(digits[i])
    }
    return if (negative) "-$sb" else sb.toString()
}

internal fun recapFormatInt(value: Int): String = recapFormatInt(value.toLong())

internal fun recapFormatPercent(share: Double): String =
    "${(share * 100.0).roundToInt()}%"

internal fun recapFormatNaturalList(items: List<String>): String = items.joinToString(", ")

internal val RECAP_MONTH_FULL_NAMES = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

internal val RECAP_MONTH_SHORT_NAMES = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

internal val RECAP_MONTH_NARROW_NAMES = listOf(
    "J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"
)

internal fun recapDayFullName(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "Monday"
    DayOfWeek.TUESDAY -> "Tuesday"
    DayOfWeek.WEDNESDAY -> "Wednesday"
    DayOfWeek.THURSDAY -> "Thursday"
    DayOfWeek.FRIDAY -> "Friday"
    DayOfWeek.SATURDAY -> "Saturday"
    DayOfWeek.SUNDAY -> "Sunday"
    else -> day.name.lowercase().replaceFirstChar { it.uppercaseChar() }
}

internal fun recapFormatMediumDate(date: LocalDate): String {
    val month = RECAP_MONTH_SHORT_NAMES.getOrElse(date.month.number - 1) { date.month.number.toString() }
    return "$month ${date.day}, ${date.year}"
}

internal fun recapHourLabel(hour24: Int): String = when {
    hour24 == 0 -> "12 AM"
    hour24 < 12 -> "$hour24 AM"
    hour24 == 12 -> "12 PM"
    else -> "${hour24 - 12} PM"
}
