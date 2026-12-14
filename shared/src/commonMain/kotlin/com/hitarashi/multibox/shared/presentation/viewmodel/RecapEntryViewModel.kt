package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.stats.PlaybackStatsRepository
import com.hitarashi.multibox.di.DispatcherProvider
import com.hitarashi.multibox.presentation.recap.RecapEntry
import com.hitarashi.multibox.presentation.recap.RecapSchedule
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/**
 * Decides which recaps the Stats screen and the seasonal Home card offer. Both flows only
 * compute while collected, so a screen that shows one of them never pays for the other.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
open class RecapEntryViewModel(
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    dispatchers: DispatcherProvider
) : ViewModel() {

    /** Optional test hook supplying (epochMillis, timeZone); null uses the system clock and zone. */
    @Volatile
    protected var nowProvider: (() -> Pair<Long, TimeZone>)? = null

    /**
     * Today's date, emitted again whenever it changes while collected: at midnight, and within
     * [DATE_CHECK_INTERVAL_MS] of the clock or time zone being changed. Without it a screen left
     * open across midnight would keep offering yesterday's recaps.
     */
    private val today: Flow<LocalDate> = flow {
        while (true) {
            val (epochMs, zone) = nowProvider?.invoke()
                ?: (Clock.System.now().toEpochMilliseconds() to TimeZone.currentSystemDefault())
            val localNow = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(zone)
            emit(localNow.date)
            val nextMidnight = localNow.date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
            delay((nextMidnight.toEpochMilliseconds() - epochMs).coerceIn(1L, DATE_CHECK_INTERVAL_MS))
        }
    }.distinctUntilChanged()

    /** Recaps offered on the Stats screen, most relevant first; empty when none qualifies. */
    val statsEntries: StateFlow<ImmutableList<RecapEntry>> = combine(
        playbackStatsRepository.refreshFlow,
        today
    ) { _, today -> today }
        .mapLatest { today ->
            val totals = playbackStatsRepository.loadRecapYearTotals()
            RecapSchedule.statsEntries(today, totals).toImmutableList()
        }
        .distinctUntilChanged()
        .catch { throwable ->
            Logger.e(throwable) { "Failed to load recap entries" }
            emit(persistentListOf())
        }
        .flowOn(dispatchers.default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), persistentListOf())

    /**
     * The seasonal recap card on Home: December through mid-January, for a year with enough
     * listening, until the user dismisses it for that year. History is only read in season.
     */
    val homeCard: StateFlow<RecapEntry?> = combine(
        playbackStatsRepository.refreshFlow,
        userPreferencesRepository.recapHomeCardDismissedYearFlow,
        today
    ) { _, dismissedYear, today -> dismissedYear to today }
        .mapLatest { (dismissedYear, today) ->
            val year = RecapSchedule.homeCardYear(today)
            if (year == null || year == dismissedYear) return@mapLatest null
            val totals = playbackStatsRepository.loadRecapYearTotals()
            if (!RecapSchedule.hasEnoughListening(year, totals)) return@mapLatest null
            RecapEntry(year = year, isSoFar = RecapSchedule.isSoFar(year, today))
        }
        .distinctUntilChanged()
        .catch { throwable ->
            Logger.e(throwable) { "Failed to load the seasonal recap card" }
            emit(null)
        }
        .flowOn(dispatchers.default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun dismissHomeCard(year: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setRecapHomeCardDismissedYear(year)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L

        /** How often a collected date looks again, in case the clock or time zone was changed. */
        const val DATE_CHECK_INTERVAL_MS: Long = 60_000L
    }
}
