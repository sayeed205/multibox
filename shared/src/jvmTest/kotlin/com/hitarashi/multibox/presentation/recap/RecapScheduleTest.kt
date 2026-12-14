package com.hitarashi.multibox.presentation.recap

import com.hitarashi.multibox.data.stats.RecapYearTotal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class RecapScheduleTest {

    private val enough = 5L * 60L * 60L * 1000L
    private val tooLittle = 29L * 60L * 1000L

    @Test
    fun homeCardRunsFromDecemberFirstToJanuaryFifteenth() {
        assertNull(RecapSchedule.homeCardYear(LocalDate(2026, 11, 30)))
        assertEquals(2026, RecapSchedule.homeCardYear(LocalDate(2026, 12, 1)))
        assertEquals(2026, RecapSchedule.homeCardYear(LocalDate(2026, 12, 31)))
        assertEquals(2026, RecapSchedule.homeCardYear(LocalDate(2027, 1, 1)))
        assertEquals(2026, RecapSchedule.homeCardYear(LocalDate(2027, 1, 15)))
        assertNull(RecapSchedule.homeCardYear(LocalDate(2027, 1, 16)))
        assertNull(RecapSchedule.homeCardYear(LocalDate(2026, 10, 23)))
    }

    @Test
    fun runningYearReadsSoFarUntilDecember() {
        assertTrue(RecapSchedule.isSoFar(2026, LocalDate(2026, 10, 23)))
        assertFalse(RecapSchedule.isSoFar(2026, LocalDate(2026, 12, 2)))
        assertFalse(RecapSchedule.isSoFar(2025, LocalDate(2026, 10, 23)))
    }

    @Test
    fun statsEntriesPutYearThatJustEndedFirstUntilDecember() {
        val totals = listOf(RecapYearTotal(2025, enough), RecapYearTotal(2026, enough))

        assertEquals(
            listOf(
                RecapEntry(year = 2025, isSoFar = false),
                RecapEntry(year = 2026, isSoFar = true)
            ),
            RecapSchedule.statsEntries(LocalDate(2026, 10, 23), totals)
        )
        assertEquals(
            listOf(
                RecapEntry(year = 2026, isSoFar = false),
                RecapEntry(year = 2025, isSoFar = false)
            ),
            RecapSchedule.statsEntries(LocalDate(2026, 12, 5), totals)
        )
    }

    @Test
    fun statsEntriesDropYearsWithTooLittleListeningAndOldYears() {
        val totals = listOf(
            RecapYearTotal(2023, enough),
            RecapYearTotal(2024, enough),
            RecapYearTotal(2025, tooLittle),
            RecapYearTotal(2026, enough)
        )

        assertEquals(
            listOf(RecapEntry(year = 2026, isSoFar = true)),
            RecapSchedule.statsEntries(LocalDate(2026, 3, 1), totals)
        )
        assertTrue(RecapSchedule.statsEntries(LocalDate(2026, 3, 1), emptyList()).isEmpty())
    }

    @Test
    fun enoughListeningMeansAtLeastThirtyMinutesInThatYear() {
        val totals = listOf(RecapYearTotal(2025, RecapSchedule.MIN_RECAP_LISTENING_MS))

        assertTrue(RecapSchedule.hasEnoughListening(2025, totals))
        assertFalse(RecapSchedule.hasEnoughListening(2026, totals))
    }
}
