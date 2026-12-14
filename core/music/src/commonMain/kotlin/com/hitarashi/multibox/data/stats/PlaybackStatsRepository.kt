package com.hitarashi.multibox.data.stats

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.utils.GenreParser
import com.hitarashi.multibox.utils.PlatformLock
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class PlaybackStatsRepository(
    private val statsRootDir: String = defaultStatsRootDir(),
    private val weekLabelFormatter: (Int) -> String = { week -> "Week $week" }
) {
    private val log = Logger.withTag("PlaybackStatsRepo")
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
    private val historyPath: Path = statsRootDir.toPath().resolve("playback_history.json")
    private val historyTempPath: Path = statsRootDir.toPath().resolve("playback_history.json.tmp")
    private val fileLock = PlatformLock()
    private var cachedEvents: List<PlaybackEvent>? = null
    private val _refreshVersion = MutableStateFlow(0L)
    val refreshFlow: StateFlow<Long> = _refreshVersion.asStateFlow()

    private val sessionGapThresholdMs = 30L * 60_000L

    @Serializable
    data class PlaybackEvent(
        val songId: String,
        val timestamp: Long,
        val durationMs: Long,
        val startTimestamp: Long? = null,
        val endTimestamp: Long? = null
    )

    data class PlaybackHistoryEntry(
        val songId: String,
        val timestamp: Long
    )

    data class SongPlaybackSummary(
        val songId: String,
        val title: String,
        val artist: String,
        val albumArtUri: String?,
        val totalDurationMs: Long,
        val playCount: Int
    )

    data class ArtistPlaybackSummary(
        val artist: String,
        val totalDurationMs: Long,
        val playCount: Int,
        val uniqueSongs: Int
    )

    data class GenrePlaybackSummary(
        val genre: String,
        val totalDurationMs: Long,
        val playCount: Int,
        val uniqueArtists: Int
    )

    data class AlbumPlaybackSummary(
        val album: String,
        val albumArtUri: String?,
        val totalDurationMs: Long,
        val playCount: Int,
        val uniqueSongs: Int
    )

    data class TimelineEntry(
        val label: String,
        val totalDurationMs: Long,
        val playCount: Int
    )

    data class PlaybackSegment(
        val songId: String,
        val startMillis: Long,
        val endMillis: Long
    ) {
        val durationMs: Long
            get() = (endMillis - startMillis).coerceAtLeast(0L)
    }

    data class PlaybackSpan(
        val startMillis: Long,
        val endMillis: Long
    ) {
        val durationMs: Long
            get() = (endMillis - startMillis).coerceAtLeast(0L)
    }

    data class DayListeningDistribution(
        val bucketSizeMinutes: Int,
        val buckets: List<DailyListeningBucket>,
        val maxBucketDurationMs: Long,
        val days: List<DailyListeningDay>
    )

    data class DailyListeningBucket(
        val startMinute: Int,
        val endMinuteExclusive: Int,
        val totalDurationMs: Long
    )

    data class DailyListeningDay(
        val date: LocalDate,
        val buckets: List<DailyListeningBucket>,
        val totalDurationMs: Long
    )

    data class PlaybackStatsSummary(
        val range: StatsTimeRange,
        val startTimestamp: Long?,
        val endTimestamp: Long,
        val totalDurationMs: Long,
        val totalPlayCount: Int,
        val uniqueSongs: Int,
        val averageDailyDurationMs: Long,
        val songs: List<SongPlaybackSummary> = emptyList(),
        val topSongs: List<SongPlaybackSummary> = emptyList(),
        val topGenres: List<GenrePlaybackSummary> = emptyList(),
        val timeline: List<TimelineEntry>,
        val topArtists: List<ArtistPlaybackSummary>,
        val topAlbums: List<AlbumPlaybackSummary>,
        val activeDays: Int,
        val longestStreakDays: Int,
        val totalSessions: Int,
        val averageSessionDurationMs: Long,
        val longestSessionDurationMs: Long,
        val averageSessionsPerDay: Double,
        val dayListeningDistribution: DayListeningDistribution?,
        val peakTimeline: TimelineEntry?,
        val peakDayLabel: String?,
        val peakDayDurationMs: Long
    ) {
        /** True when anything was listened to in [range]; an all-zero summary means no history yet. */
        fun hasListeningActivity(): Boolean =
            totalDurationMs > 0L ||
                totalPlayCount > 0 ||
                uniqueSongs > 0 ||
                activeDays > 0 ||
                totalSessions > 0
    }

    suspend fun recordPlayback(
        songId: String,
        durationMs: Long,
        timestamp: Long = Clock.System.now().toEpochMilliseconds()
    ) = withContext(platformIoDispatcher) {
        if (songId.isBlank()) return@withContext
        val coercedTimestamp = timestamp.coerceAtLeast(0L)
        val coercedDuration = durationMs.coerceAtLeast(0L)
        val start = (coercedTimestamp - coercedDuration).coerceAtLeast(0L)
        val sanitizedEvent = PlaybackEvent(
            songId = songId,
            timestamp = coercedTimestamp,
            durationMs = coercedDuration,
            startTimestamp = start,
            endTimestamp = coercedTimestamp
        )
        val writeSucceeded = updateEventsAtomically { events ->
            val cutoff = sanitizedEvent.endMillis() - MAX_HISTORY_AGE_MS
            if (cutoff > 0) {
                events.removeAll { it.endMillis() < cutoff }
            }
            events += sanitizedEvent
            events
        }
        if (writeSucceeded) {
            notifyStatsChanged()
        }
    }

    /** Ids of the songs with at least one recorded play: the only songs a summary can show. */
    suspend fun loadPlayedSongIds(): Set<String> = withContext(platformIoDispatcher) {
        readEvents().mapTo(HashSet()) { it.songId }
    }

    suspend fun loadSummary(
        range: StatsTimeRange,
        songs: List<Song>,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds()
    ): PlaybackStatsSummary = withContext(platformIoDispatcher) {
        val timeZone = TimeZone.currentSystemDefault()
        val allEvents = readEvents()
        buildSummaryFromEvents(
            range = range,
            songs = songs,
            nowMillis = nowMillis,
            allEvents = allEvents,
            timeZone = timeZone
        )
    }

    fun buildSummaryFromEvents(
        range: StatsTimeRange,
        songs: List<Song>,
        nowMillis: Long,
        allEvents: List<PlaybackEvent>,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
        rankingLimit: Int = TOP_RANKING_LIMIT
    ): PlaybackStatsSummary {
        val (startBound, endBound) = range.resolveBounds(allEvents, nowMillis, timeZone)
        val filteredEvents = clipEvents(allEvents, lowerBound = startBound, upperBound = endBound)

        val songMap = songs.associateBy { it.id }
        val normalizedEvents = filteredEvents

        val segmentsBySong = normalizedEvents
            .groupBy { it.songId }
            .mapValues { (_, eventsForSong) -> mergeSongEvents(eventsForSong) }

        val overallSpans = mergeSpans(segmentsBySong.values.flatten().map { PlaybackSpan(it.startMillis, it.endMillis) })

        val effectiveStart = startBound
            ?: overallSpans.minOfOrNull { it.startMillis }
            ?: normalizedEvents.minOfOrNull { it.startMillis() }
            ?: allEvents.minOfOrNull { it.startMillis() }
        val effectiveEnd = overallSpans.maxOfOrNull { it.endMillis } ?: endBound

        val totalDuration = overallSpans.sumOf { it.durationMs }
        val totalPlays = segmentsBySong.values.sumOf { it.size }
        val uniqueSongs = segmentsBySong.keys.size

        val allSongs = segmentsBySong
            .mapNotNull { (songId, segmentsForSong) ->
                val song = songMap[songId] ?: return@mapNotNull null
                val title = song.title.takeIf { it.isNotBlank() }
                    ?: song.path.substringAfterLast('/').ifBlank { return@mapNotNull null }
                val artist = song.displayArtist.takeIf { it.isNotBlank() } ?: UNKNOWN_ARTIST
                SongPlaybackSummary(
                    songId = songId,
                    title = title,
                    artist = artist,
                    albumArtUri = song.albumArtUriString,
                    totalDurationMs = segmentsForSong.sumOf { it.durationMs },
                    playCount = segmentsForSong.size
                )
            }
            .sortedWith(
                compareByDescending<SongPlaybackSummary> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
            )
            .take(MAX_SONG_STATS_COUNT)
        val topSongs = allSongs.take(rankingLimit)

        // A song tagged "House; Electronic" counts towards both genres.
        val topGenres = segmentsBySong.entries
            .flatMap { entry ->
                GenreParser.split(songMap[entry.key]?.genre)
                    .ifEmpty { listOf(UNKNOWN_GENRE) }
                    .map { genre -> genre to entry }
            }
            .groupBy { (genre, _) -> GenreParser.key(genre) }
            .map { (_, genreEntries) ->
                // Named after the first spelling seen; "rock" and "Rock" are one genre.
                val genre = genreEntries.first().first
                val groupedSongs = genreEntries.map { (_, entry) -> entry }
                val flattened = groupedSongs.flatMap { it.value }
                val uniqueArtists = groupedSongs
                    .flatMap { (songId, _) ->
                        statsArtistNames(songMap[songId])
                    }
                    .distinctBy { it.normalizedArtistKey() }
                    .size
                GenrePlaybackSummary(
                    genre = genre,
                    totalDurationMs = flattened.sumOf { it.durationMs },
                    playCount = flattened.size,
                    uniqueArtists = uniqueArtists
                )
            }
            .sortedWith(
                compareByDescending<GenrePlaybackSummary> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
            )
            .take(rankingLimit)

        var daySpan = 1L
        val averageDailyDuration = if (effectiveStart != null) {
            val startDate = Instant.fromEpochMilliseconds(effectiveStart).toLocalDateTime(timeZone).date
            val endDate = Instant.fromEpochMilliseconds(effectiveEnd).toLocalDateTime(timeZone).date
            daySpan = max(1L, (startDate.daysUntil(endDate) + 1).toLong())
            if (daySpan > 0) totalDuration / daySpan else totalDuration
        } else {
            totalDuration
        }

        val daySlices = overallSpans.flatMap { sliceSpanByDay(it, timeZone) }
        val eventsByDay = daySlices.groupBy { it.date }
        val activeDays = eventsByDay.size
        val sortedDays = eventsByDay.keys.sorted()
        var longestStreak = 0
        var currentStreak = 0
        var lastDay: LocalDate? = null
        sortedDays.forEach { day ->
            if (lastDay == null || day == lastDay.plus(1, DateTimeUnit.DAY)) {
                currentStreak += 1
            } else {
                currentStreak = 1
            }
            if (currentStreak > longestStreak) {
                longestStreak = currentStreak
            }
            lastDay = day
        }

        val sessions = computeListeningSessions(overallSpans)
        val totalSessions = sessions.size
        val totalSessionDuration = sessions.sumOf { it.totalDuration }
        val averageSessionDuration = if (totalSessions > 0) totalSessionDuration / totalSessions else 0L
        val longestSessionDuration = sessions.maxOfOrNull { it.totalDuration } ?: 0L
        val averageSessionsPerDay = if (daySpan > 0) totalSessions.toDouble() / daySpan else 0.0

        val timelineBuckets = createTimelineBuckets(
            range = range,
            timeZone = timeZone,
            now = Instant.fromEpochMilliseconds(endBound),
            spans = overallSpans,
            fallbackStart = effectiveStart ?: endBound
        )
        val timelineEntries = accumulateTimelineEntries(timelineBuckets, overallSpans)

        val topArtists = segmentsBySong.entries
            .flatMap { (songId, segmentsForSong) ->
                statsArtistNames(songMap[songId]).map { artist ->
                    ArtistSongPlayback(
                        artist = artist,
                        songId = songId,
                        segments = segmentsForSong
                    )
                }
            }
            .groupBy { it.artist }
            .map { (artist, artistSongs) ->
                val flattened = artistSongs.flatMap { it.segments }
                val uniqueSongCount = artistSongs
                    .map { it.songId }
                    .toSet()
                    .size
                ArtistPlaybackSummary(
                    artist = artist,
                    totalDurationMs = flattened.sumOf { it.durationMs },
                    playCount = flattened.size,
                    uniqueSongs = uniqueSongCount
                )
            }
            .sortedWith(
                compareByDescending<ArtistPlaybackSummary> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
            )
            .take(rankingLimit)

        val topAlbums = segmentsBySong.entries
            .groupBy { (songId, _) ->
                val song = songMap[songId]
                song?.album?.takeIf { it.isNotBlank() } ?: UNKNOWN_ALBUM
            }
            .map { (album, groupedSongs) ->
                val flattened = groupedSongs.flatMap { it.value }
                val uniqueSongCount = groupedSongs.size
                val firstSong = groupedSongs
                    .asSequence()
                    .mapNotNull { songMap[it.key] }
                    .firstOrNull()
                AlbumPlaybackSummary(
                    album = album,
                    albumArtUri = firstSong?.albumArtUriString,
                    totalDurationMs = flattened.sumOf { it.durationMs },
                    playCount = flattened.size,
                    uniqueSongs = uniqueSongCount
                )
            }
            .sortedWith(
                compareByDescending<AlbumPlaybackSummary> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
            )
            .take(rankingLimit)

        val peakTimeline = timelineEntries
            .filter { it.totalDurationMs > 0L }
            .maxByOrNull { it.totalDurationMs }

        val durationsByDayOfWeek = daySlices.groupBy { slice ->
            slice.date.dayOfWeek
        }
        val peakDay = durationsByDayOfWeek.maxByOrNull { entry ->
            entry.value.sumOf { it.durationMs }
        }
        val peakDayLabel = peakDay?.key?.let(::formatDayOfWeekFull)
        val peakDayDuration = peakDay?.value?.sumOf { it.durationMs } ?: 0L
        val dayListeningDistribution = if (range == StatsTimeRange.DAY || range == StatsTimeRange.WEEK) {
            computeDayListeningDistribution(
                spans = overallSpans,
                timeZone = timeZone,
                range = range,
                startBound = startBound,
                endBound = endBound
            )
        } else null

        return PlaybackStatsSummary(
            range = range,
            startTimestamp = startBound,
            endTimestamp = endBound,
            totalDurationMs = totalDuration,
            totalPlayCount = totalPlays,
            uniqueSongs = uniqueSongs,
            averageDailyDurationMs = averageDailyDuration,
            songs = allSongs,
            topSongs = topSongs,
            timeline = timelineEntries,
            topGenres = topGenres,
            topArtists = topArtists,
            topAlbums = topAlbums,
            activeDays = activeDays,
            longestStreakDays = longestStreak,
            totalSessions = totalSessions,
            averageSessionDurationMs = averageSessionDuration,
            longestSessionDurationMs = longestSessionDuration,
            averageSessionsPerDay = averageSessionsPerDay,
            dayListeningDistribution = dayListeningDistribution,
            peakTimeline = peakTimeline,
            peakDayLabel = peakDayLabel,
            peakDayDurationMs = peakDayDuration
        )
    }

    /**
     * The recap of calendar [year] as of [nowMillis], or null when that year has not started.
     * Its summary is aggregated exactly like the Stats year view, so both screens agree.
     */
    suspend fun loadRecap(
        year: Int,
        songs: List<Song>,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds()
    ): ListeningRecap? {
        val allEvents = withContext(platformIoDispatcher) { readEvents() }
        return withContext(Dispatchers.Default) {
            buildRecapFromEvents(
                year = year,
                songs = songs,
                nowMillis = nowMillis,
                allEvents = allEvents,
                timeZone = TimeZone.currentSystemDefault()
            )
        }
    }

    /** Listened time per local calendar year across the whole history, oldest year first. */
    suspend fun loadRecapYearTotals(): List<RecapYearTotal> {
        val allEvents = withContext(platformIoDispatcher) { readEvents() }
        return withContext(Dispatchers.Default) {
            recapYearTotals(allEvents, TimeZone.currentSystemDefault())
        }
    }

    fun buildRecapFromEvents(
        year: Int,
        songs: List<Song>,
        nowMillis: Long,
        allEvents: List<PlaybackEvent>,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): ListeningRecap? {
        val bounds = recapYearBounds(year, timeZone, nowMillis) ?: return null
        // With "now" at the recap's end, the year range is exactly this calendar year,
        // twelve month buckets included.
        val summary = buildSummaryFromEvents(
            range = StatsTimeRange.YEAR,
            songs = songs,
            nowMillis = bounds.endMillis,
            allEvents = allEvents,
            timeZone = timeZone,
            rankingLimit = RECAP_RANKING_LIMIT
        )

        val songMap = songs.associateBy { it.id }
        val segmentsBySong = clipEvents(allEvents, lowerBound = bounds.startMillis, upperBound = bounds.endMillis)
            .groupBy { it.songId }
            .mapValues { (_, eventsForSong) -> mergeSongEvents(eventsForSong) }
        val spans = mergeSpans(segmentsBySong.values.flatten().map { PlaybackSpan(it.startMillis, it.endMillis) })

        val uniqueArtists = segmentsBySong.keys
            .flatMap { songId -> statsArtistNames(songMap[songId]) }
            .filter { it != UNKNOWN_ARTIST }
            .distinctBy { it.normalizedArtistKey() }
            .size
        val uniqueAlbums = segmentsBySong.keys
            .mapNotNull { songMap[it] }
            .filter { it.album.isNotBlank() }
            .distinctBy { it.albumId }
            .size

        val daySlices = spans.flatMap { sliceSpanByDay(it, timeZone) }
        // Ties go to the earliest date.
        val biggestDay = daySlices
            .groupBy { it.date }
            .mapValues { (_, slices) -> slices.sumOf { it.durationMs } }
            .maxWithOrNull(compareBy<Map.Entry<LocalDate, Long>> { it.value }.thenByDescending { it.key })
        val favoriteDayOfWeek = daySlices
            .groupBy { it.date.dayOfWeek }
            .mapValues { (_, slices) -> slices.sumOf { it.durationMs } }
            .maxByOrNull { it.value }
            ?.key
        val hourly = hourlyDurations(spans, timeZone)

        // Segments are sorted per song, so each song's first one is its earliest play.
        val firstSong = segmentsBySong
            .mapNotNull { (songId, segments) ->
                val song = songMap[songId] ?: return@mapNotNull null
                segments.first().startMillis to song
            }
            .minByOrNull { it.first }
            ?.second
            ?.let { song ->
                RecapSong(
                    songId = song.id,
                    title = song.title.ifBlank { song.path.substringAfterLast('/') },
                    artist = song.displayArtist,
                    albumArtUri = song.albumArtUriString
                )
            }

        // Per-song time, so overlapping plays (crossfades) weigh the same as in the top lists.
        val listenedMsBySong = segmentsBySong.mapValues { (_, segments) -> segments.sumOf { it.durationMs } }
        val listenedMsByReleaseYear = listenedMsBySong.entries
            .groupBy({ (songId, _) -> songMap[songId]?.year ?: 0 }, { it.value })
            .mapValues { (_, durations) -> durations.sum() }
        val decade = dominantDecade(listenedMsByReleaseYear, listenedMsBySong.values.sum())

        return ListeningRecap(
            year = year,
            isYearComplete = bounds.isYearComplete,
            summary = summary,
            daysInRange = bounds.daysInRange,
            uniqueArtists = uniqueArtists,
            uniqueAlbums = uniqueAlbums,
            monthlyDurationsMs = summary.timeline.map { it.totalDurationMs },
            hourlyDurationsMs = hourly.toList(),
            personality = classifyPersonality(hourly),
            favoriteDayOfWeek = favoriteDayOfWeek,
            biggestDay = biggestDay?.key,
            biggestDayDurationMs = biggestDay?.value ?: 0L,
            firstSong = firstSong,
            topDecade = decade?.decade,
            topDecadeShare = decade?.share ?: 0f
        )
    }

    /**
     * Listened time per local calendar year, oldest first. Overlapping events count once, and
     * a play running past midnight on New Year's Eve is split between both years.
     */
    fun recapYearTotals(
        allEvents: List<PlaybackEvent>,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): List<RecapYearTotal> {
        val spans = mergeSpans(
            allEvents
                .map { PlaybackSpan(it.startMillis(), it.endMillis()) }
                .filter { it.durationMs > 0L }
        )
        val totals = HashMap<Int, Long>()
        spans.forEach { span ->
            var cursor = span.startMillis
            while (cursor < span.endMillis) {
                val year = Instant.fromEpochMilliseconds(cursor).toLocalDateTime(timeZone).year
                val nextYearStart = LocalDate(year + 1, 1, 1).atStartOfDayIn(timeZone).toEpochMilliseconds()
                val sliceEnd = min(span.endMillis, nextYearStart)
                totals[year] = (totals[year] ?: 0L) + (sliceEnd - cursor)
                cursor = sliceEnd
            }
        }
        return totals.entries
            .sortedBy { it.key }
            .map { (year, listenedMs) -> RecapYearTotal(year = year, listenedMs = listenedMs) }
    }

    suspend fun exportEventsForBackup(): List<PlaybackEvent> = withContext(platformIoDispatcher) {
        readEvents().map { event -> sanitizeEvent(event) }
    }

    suspend fun loadPlaybackHistory(limit: Int = DEFAULT_PLAYBACK_HISTORY_LIMIT): List<PlaybackHistoryEntry> = withContext(platformIoDispatcher) {
        if (limit <= 0) return@withContext emptyList()
        val safeLimit = limit.coerceAtMost(MAX_PLAYBACK_HISTORY_LIMIT)
        readEvents()
            .asSequence()
            .sortedByDescending { event -> event.timestamp }
            .take(safeLimit)
            .map { event ->
                PlaybackHistoryEntry(
                    songId = event.songId,
                    timestamp = event.timestamp.coerceAtLeast(0L)
                )
            }
            .toList()
    }

    suspend fun importEventsFromBackup(
        events: List<PlaybackEvent>,
        clearExisting: Boolean = true
    ) = withContext(platformIoDispatcher) {
        val writeSucceeded = updateEventsAtomically { existingEvents ->
            val base = if (clearExisting) {
                emptyList()
            } else {
                existingEvents
            }
            val merged = (base + events)
                .map { event -> sanitizeEvent(event) }
                .distinctBy { event ->
                    "${event.songId}:${event.startMillis()}:${event.endMillis()}:${event.durationMs}"
                }
                .sortedBy { event -> event.timestamp }
                .toMutableList()
            merged
        }
        if (writeSucceeded) {
            notifyStatsChanged()
        }
    }

    fun requestRefresh() {
        notifyStatsChanged()
    }

    private fun readEvents(): List<PlaybackEvent> {
        fileLock.withLock { cachedEvents }?.let { return it }
        val raw = fileLock.withLock { readRawHistoryLocked() }
        return parseEvents(raw).also { parsed ->
            fileLock.withLock { if (cachedEvents == null) cachedEvents = parsed }
        }
    }

    private fun readRawHistoryLocked(): String? {
        return runCatching {
            val fs = FileSystem.SYSTEM
            if (!fs.exists(historyPath)) return null
            fs.read(historyPath) { readUtf8() }
        }
            .onFailure { throwable ->
                log.e(throwable) { "Failed reading playback history" }
            }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    private fun parseEvents(raw: String?): MutableList<PlaybackEvent> {
        if (raw.isNullOrBlank()) {
            return mutableListOf()
        }

        return runCatching {
            json.decodeFromString<List<PlaybackEvent>>(raw)
                .mapTo(mutableListOf()) { sanitizeEvent(it) }
        }.getOrElse { throwable ->
            log.e(throwable) { "Failed parsing playback history" }
            mutableListOf()
        }
    }

    private fun sanitizeEvent(event: PlaybackEvent): PlaybackEvent {
        val safeDuration = event.durationMs.coerceAtLeast(0L)
        val safeEnd = (event.endTimestamp ?: event.timestamp).coerceAtLeast(0L)
        val safeStart = when {
            event.startTimestamp != null -> event.startTimestamp.coerceIn(0L, safeEnd)
            safeDuration > 0L -> (safeEnd - safeDuration).coerceAtLeast(0L)
            else -> safeEnd
        }
        val normalizedDuration = (safeEnd - safeStart).coerceAtLeast(0L)
        val finalDuration = when {
            event.startTimestamp == null && safeDuration in 1 until normalizedDuration -> safeDuration
            else -> normalizedDuration
        }
        val finalStart = (safeEnd - finalDuration).coerceAtLeast(0L)
        return event.copy(
            songId = event.songId,
            timestamp = safeEnd,
            durationMs = finalDuration,
            startTimestamp = finalStart,
            endTimestamp = safeEnd
        )
    }

    /** [events] clipped to [lowerBound]..[upperBound]; events with nothing left inside are dropped. */
    private fun clipEvents(
        events: List<PlaybackEvent>,
        lowerBound: Long?,
        upperBound: Long
    ): List<PlaybackEvent> {
        val lower = lowerBound ?: Long.MIN_VALUE
        return events.mapNotNull { event ->
            val start = event.startMillis()
            val end = event.endMillis()
            if (end < lower || start > upperBound) {
                return@mapNotNull null
            }

            val clippedStart = max(start, lower)
            val clippedEnd = min(end, upperBound)
            val clippedDuration = (clippedEnd - clippedStart).coerceAtLeast(0L)
            if (clippedDuration <= 0L) {
                return@mapNotNull null
            }

            event.copy(
                timestamp = clippedEnd,
                durationMs = clippedDuration,
                startTimestamp = clippedStart,
                endTimestamp = clippedEnd
            )
        }
    }

    private fun mergeSongEvents(events: List<PlaybackEvent>): List<PlaybackSegment> {
        if (events.isEmpty()) return emptyList()
        val sorted = events.sortedBy { it.startMillis() }
        val songId = sorted.first().songId
        val segments = mutableListOf<PlaybackSegment>()
        var currentStart = sorted.first().startMillis()
        var currentEnd = sorted.first().endMillis()
        for (index in 1 until sorted.size) {
            val event = sorted[index]
            val start = event.startMillis()
            val end = event.endMillis()
            if (start <= currentEnd + SEGMENT_JOIN_TOLERANCE_MS) {
                currentEnd = max(currentEnd, end)
            } else {
                segments += PlaybackSegment(songId, currentStart, currentEnd)
                currentStart = start
                currentEnd = end
            }
        }
        segments += PlaybackSegment(songId, currentStart, currentEnd)
        return segments
    }

    private fun mergeSpans(spans: List<PlaybackSpan>): List<PlaybackSpan> {
        if (spans.isEmpty()) return emptyList()
        val sorted = spans.sortedBy { it.startMillis }
        val merged = mutableListOf<PlaybackSpan>()
        var currentStart = sorted.first().startMillis
        var currentEnd = sorted.first().endMillis
        for (index in 1 until sorted.size) {
            val span = sorted[index]
            val start = span.startMillis
            val end = span.endMillis
            if (start <= currentEnd + SEGMENT_JOIN_TOLERANCE_MS) {
                currentEnd = max(currentEnd, end)
            } else {
                merged += PlaybackSpan(currentStart, currentEnd)
                currentStart = start
                currentEnd = end
            }
        }
        merged += PlaybackSpan(currentStart, currentEnd)
        return merged
    }

    private data class DaySlice(
        val date: LocalDate,
        val durationMs: Long
    )

    private data class ArtistSongPlayback(
        val artist: String,
        val songId: String,
        val segments: List<PlaybackSegment>
    )

    private fun statsArtistNames(song: Song?): List<String> {
        if (song == null) return listOf(UNKNOWN_ARTIST)

        val separatedArtists = song.artists
            .sortedByDescending { it.isPrimary }
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.normalizedArtistKey() }
        if (separatedArtists.isNotEmpty()) {
            return separatedArtists
        }

        val fallbackArtist = song.displayArtist.trim()
        return listOf(fallbackArtist.ifBlank { UNKNOWN_ARTIST })
    }

    private fun String.normalizedArtistKey(): String = trim().lowercase()

    private fun sliceSpanByDay(span: PlaybackSpan, timeZone: TimeZone): List<DaySlice> {
        if (span.durationMs <= 0L) return emptyList()
        val slices = mutableListOf<DaySlice>()
        var cursor = span.startMillis
        val end = span.endMillis
        while (cursor < end) {
            val localDate = Instant.fromEpochMilliseconds(cursor).toLocalDateTime(timeZone).date
            val nextDayStart = localDate.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone).toEpochMilliseconds()
            val sliceEnd = min(end, nextDayStart)
            val sliceDuration = (sliceEnd - cursor).coerceAtLeast(0L)
            if (sliceDuration > 0L) {
                slices += DaySlice(localDate, sliceDuration)
            }
            cursor = sliceEnd
        }
        return slices
    }

    private fun computeDayListeningDistribution(
        spans: List<PlaybackSpan>,
        timeZone: TimeZone,
        range: StatsTimeRange,
        startBound: Long?,
        endBound: Long,
        bucketSizeMinutes: Int = 5
    ): DayListeningDistribution? {
        if (spans.isEmpty()) return null
        val bucketDurationMs = bucketSizeMinutes.toLong() * 60_000L
        val minutesPerDay = 24L * 60L
        val bucketCount = (minutesPerDay / bucketSizeMinutes).toInt().coerceAtLeast(1)
        val totals = LongArray(bucketCount)
        val totalsByDay = mutableMapOf<LocalDate, LongArray>()
        spans.forEach { span ->
            var cursor = span.startMillis
            val end = span.endMillis
            while (cursor < end) {
                val day = Instant.fromEpochMilliseconds(cursor).toLocalDateTime(timeZone).date
                val dayStart = day.atStartOfDayIn(timeZone).toEpochMilliseconds()
                var bucketIndex = ((cursor - dayStart) / bucketDurationMs).toInt()
                if (bucketIndex >= bucketCount) {
                    bucketIndex = bucketCount - 1
                } else if (bucketIndex < 0) {
                    bucketIndex = 0
                }
                val bucketStart = dayStart + bucketIndex * bucketDurationMs
                val bucketEnd = min(end, bucketStart + bucketDurationMs)
                val contribution = (bucketEnd - cursor).coerceAtLeast(0L)
                if (contribution > 0L) {
                    totals[bucketIndex] += contribution
                    val dayTotals = totalsByDay.getOrPut(day) { LongArray(bucketCount) }
                    dayTotals[bucketIndex] += contribution
                }
                cursor = if (bucketEnd > cursor) bucketEnd else end
            }
        }
        val buckets = buildList {
            for (index in 0 until bucketCount) {
                val durationMs = totals[index]
                if (durationMs > 0L) {
                    add(
                        DailyListeningBucket(
                            startMinute = index * bucketSizeMinutes,
                            endMinuteExclusive = (index + 1) * bucketSizeMinutes,
                            totalDurationMs = durationMs
                        )
                    )
                }
            }
        }
        if (buckets.isEmpty()) return null
        val maxBucketDuration = buckets.maxOf { it.totalDurationMs }.coerceAtLeast(0L)

        val daySequence: List<LocalDate> = when (range) {
            StatsTimeRange.DAY -> {
                val anchor = startBound ?: spans.minOfOrNull { it.startMillis } ?: endBound
                listOf(Instant.fromEpochMilliseconds(anchor).toLocalDateTime(timeZone).date)
            }
            StatsTimeRange.WEEK -> {
                val anchor = startBound ?: spans.minOfOrNull { it.startMillis } ?: endBound
                val startDate = Instant.fromEpochMilliseconds(anchor).toLocalDateTime(timeZone).date
                (0 until 7).map { offset -> startDate.plus(offset, DateTimeUnit.DAY) }
            }
            else -> totalsByDay.keys.sorted()
        }

        val days = daySequence.map { date ->
            val bucketTotals = totalsByDay[date]
            val dayBuckets = buildList {
                if (bucketTotals != null) {
                    for (index in 0 until bucketCount) {
                        val duration = bucketTotals[index]
                        if (duration > 0L) {
                            add(
                                DailyListeningBucket(
                                    startMinute = index * bucketSizeMinutes,
                                    endMinuteExclusive = (index + 1) * bucketSizeMinutes,
                                    totalDurationMs = duration
                                )
                            )
                        }
                    }
                }
            }
            val totalDuration = bucketTotals?.sumOf { it } ?: 0L
            DailyListeningDay(
                date = date,
                buckets = dayBuckets,
                totalDurationMs = totalDuration
            )
        }

        return DayListeningDistribution(
            bucketSizeMinutes = bucketSizeMinutes,
            buckets = buckets,
            maxBucketDurationMs = maxBucketDuration,
            days = days
        )
    }

    private data class ListeningSessionAggregate(
        var start: Long,
        var end: Long,
        var totalDuration: Long,
        var playCount: Int
    )

    private fun computeListeningSessions(spans: List<PlaybackSpan>): List<ListeningSessionAggregate> {
        if (spans.isEmpty()) return emptyList()
        val sorted = spans.sortedBy { it.startMillis }
        val sessions = mutableListOf<ListeningSessionAggregate>()

        var current = ListeningSessionAggregate(
            start = sorted.first().startMillis,
            end = sorted.first().endMillis,
            totalDuration = sorted.first().durationMs,
            playCount = 1
        )

        for (index in 1 until sorted.size) {
            val span = sorted[index]
            val spanStart = span.startMillis
            val spanEnd = span.endMillis
            val gap = spanStart - current.end
            if (gap <= sessionGapThresholdMs) {
                current.end = max(current.end, spanEnd)
                current.totalDuration += span.durationMs
                current.playCount += 1
            } else {
                sessions += current
                current = ListeningSessionAggregate(
                    start = spanStart,
                    end = spanEnd,
                    totalDuration = span.durationMs,
                    playCount = 1
                )
            }
        }

        sessions += current
        return sessions
    }

    private fun updateEventsAtomically(
        transform: (MutableList<PlaybackEvent>) -> MutableList<PlaybackEvent>
    ): Boolean {
        repeat(MAX_FILE_UPDATE_RETRIES) {
            val rawSnapshot = fileLock.withLock { readRawHistoryLocked() }
            val updatedEvents = transform(parseEvents(rawSnapshot))
            val payload = serializeEvents(updatedEvents)

            val writeSucceeded = fileLock.withLock {
                val latestRaw = readRawHistoryLocked()
                if (latestRaw != rawSnapshot) {
                    return@withLock false
                }
                val result = writePayloadLocked(payload)
                if (result) cachedEvents = null
                result
            }
            if (writeSucceeded) {
                return true
            }
        }

        val fallbackRawSnapshot = fileLock.withLock { readRawHistoryLocked() }
        val payload = serializeEvents(transform(parseEvents(fallbackRawSnapshot)))
        return fileLock.withLock {
            val result = writePayloadLocked(payload)
            if (result) cachedEvents = null
            result
        }
    }

    private fun serializeEvents(events: List<PlaybackEvent>): String {
        val sanitized = events.map { sanitizeEvent(it) }
        return json.encodeToString(sanitized)
    }

    private fun writePayloadLocked(payload: String): Boolean {
        val fs = FileSystem.SYSTEM
        return runCatching {
            historyPath.parent?.let { parent ->
                if (!fs.exists(parent)) {
                    fs.createDirectories(parent)
                }
            }
            fs.write(historyTempPath) {
                writeUtf8(payload)
            }
            fs.atomicMove(historyTempPath, historyPath)
            true
        }.onFailure { throwable ->
            runCatching { fs.delete(historyTempPath, mustExist = false) }
            log.e(throwable) { "Failed to persist playback history" }
        }.getOrDefault(false)
    }

    private fun accumulateTimelineEntries(
        buckets: List<TimelineBucket>,
        spans: List<PlaybackSpan>
    ): List<TimelineEntry> {
        if (buckets.isEmpty()) return emptyList()
        val durationByBucket = LongArray(buckets.size)
        val playCountByBucket = DoubleArray(buckets.size)
        spans.forEach { span ->
            val spanStart = span.startMillis
            val spanEnd = span.endMillis
            val spanDuration = span.durationMs
            if (spanDuration <= 0L) return@forEach
            buckets.forEachIndexed { index, bucket ->
                val bucketEndExclusive = if (bucket.inclusiveEnd) bucket.endMillis + 1 else bucket.endMillis
                val overlapStart = max(spanStart, bucket.startMillis)
                val overlapEnd = min(spanEnd, bucketEndExclusive)
                val overlap = (overlapEnd - overlapStart).coerceAtLeast(0L)
                if (overlap > 0) {
                    durationByBucket[index] += overlap
                    playCountByBucket[index] += overlap.toDouble() / spanDuration.toDouble()
                }
            }
        }
        return buckets.mapIndexed { index, bucket ->
            TimelineEntry(
                label = bucket.label,
                totalDurationMs = durationByBucket[index],
                playCount = playCountByBucket[index].roundToInt()
            )
        }
    }

    private fun createTimelineBuckets(
        range: StatsTimeRange,
        timeZone: TimeZone,
        now: Instant,
        spans: List<PlaybackSpan>,
        fallbackStart: Long
    ): List<TimelineBucket> {
        return when (range) {
            StatsTimeRange.DAY -> createDayBuckets(timeZone, now)
            StatsTimeRange.WEEK -> createWeekBuckets(timeZone, now)
            StatsTimeRange.MONTH -> createMonthBuckets(timeZone, now)
            StatsTimeRange.YEAR -> createYearBuckets(timeZone, now)
            StatsTimeRange.ALL -> createAllTimeBuckets(timeZone, spans, fallbackStart, now)
        }
    }

    private fun createDayBuckets(timeZone: TimeZone, now: Instant): List<TimelineBucket> {
        val dayStart = now.toLocalDateTime(timeZone).date.atStartOfDayIn(timeZone)
        // Kept as English "7am"-style labels on purpose: StatsScreen.convertHourLabel parses
        // them and re-formats the hour for the current locale and 12/24-hour setting.
        return (0 until 6).map { index ->
            val bucketStart = dayStart + (index * 4).hours
            val bucketEnd = bucketStart + 4.hours
            val label = formatDayHourLabel(bucketStart.toEpochMilliseconds(), timeZone)
            TimelineBucket(
                label = label,
                startMillis = bucketStart.toEpochMilliseconds(),
                endMillis = bucketEnd.toEpochMilliseconds(),
                inclusiveEnd = false
            )
        }
    }

    private fun createWeekBuckets(timeZone: TimeZone, now: Instant): List<TimelineBucket> {
        val currentDate = now.toLocalDateTime(timeZone).date
        val daysSinceMonday = currentDate.dayOfWeek.isoDayNumber - DayOfWeek.MONDAY.isoDayNumber
        val startOfWeek = currentDate.minus(daysSinceMonday, DateTimeUnit.DAY)
        return (0 until 7).map { index ->
            val day = startOfWeek.plus(index, DateTimeUnit.DAY)
            val start = day.atStartOfDayIn(timeZone)
            val end = day.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone)
            TimelineBucket(
                // Standalone forms: these are chart axis labels, not words inside a date.
                label = formatDayOfWeekShortStandalone(day.dayOfWeek),
                startMillis = start.toEpochMilliseconds(),
                endMillis = end.toEpochMilliseconds(),
                inclusiveEnd = false
            )
        }
    }

    private fun createMonthBuckets(timeZone: TimeZone, now: Instant): List<TimelineBucket> {
        val localDate = now.toLocalDateTime(timeZone).date
        val yearMonth = YearMonth(localDate.year, localDate.month)
        val daysInMonth = yearMonth.numberOfDays
        val bucketCount = 4
        return buildList {
            repeat(bucketCount) { index ->
                val startDay = index * 7 + 1
                if (startDay > daysInMonth) {
                    return@repeat
                }
                val endDay = if (index == bucketCount - 1) {
                    daysInMonth
                } else {
                    minOf(startDay + 6, daysInMonth)
                }
                val start = LocalDate(localDate.year, localDate.month, startDay).atStartOfDayIn(timeZone)
                val end = LocalDate(localDate.year, localDate.month, endDay).plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone)
                add(
                    TimelineBucket(
                        label = weekLabelFormatter(index + 1),
                        startMillis = start.toEpochMilliseconds(),
                        endMillis = end.toEpochMilliseconds(),
                        inclusiveEnd = false
                    )
                )
            }
        }
    }

    private fun createYearBuckets(timeZone: TimeZone, now: Instant): List<TimelineBucket> {
        val year = now.toLocalDateTime(timeZone).year
        return (1..12).map { monthIndex ->
            val monthStart = LocalDate(year, monthIndex, 1)
            val nextMonthStart = monthStart.plus(1, DateTimeUnit.MONTH)
            val start = monthStart.atStartOfDayIn(timeZone)
            val end = nextMonthStart.atStartOfDayIn(timeZone)
            TimelineBucket(
                // Standalone, not the in-date form: Russian would otherwise show "мая" ("of May").
                label = formatMonthShortStandalone(monthIndex),
                startMillis = start.toEpochMilliseconds(),
                endMillis = end.toEpochMilliseconds(),
                inclusiveEnd = false
            )
        }
    }

    private fun createAllTimeBuckets(
        timeZone: TimeZone,
        spans: List<PlaybackSpan>,
        fallbackStart: Long,
        now: Instant
    ): List<TimelineBucket> {
        val allSpans = if (spans.isEmpty()) listOf(PlaybackSpan(fallbackStart, fallbackStart)) else spans
        val minTimestamp = allSpans.minOfOrNull { it.startMillis } ?: fallbackStart
        val maxTimestamp = allSpans.maxOfOrNull { it.endMillis } ?: now.toEpochMilliseconds()
        val startYear = Instant.fromEpochMilliseconds(minTimestamp).toLocalDateTime(timeZone).year
        val endYear = Instant.fromEpochMilliseconds(maxTimestamp).toLocalDateTime(timeZone).year
        if (startYear > endYear) return emptyList()
        return (startYear..endYear).map { yearValue ->
            val start = LocalDate(yearValue, 1, 1).atStartOfDayIn(timeZone)
            val end = LocalDate(yearValue + 1, 1, 1).atStartOfDayIn(timeZone)
            TimelineBucket(
                label = yearValue.toString(),
                startMillis = start.toEpochMilliseconds(),
                endMillis = end.toEpochMilliseconds(),
                inclusiveEnd = false
            )
        }
    }

    private fun StatsTimeRange.resolveBounds(
        events: List<PlaybackEvent>,
        nowMillis: Long,
        timeZone: TimeZone
    ): Pair<Long?, Long> {
        val nowInstant = Instant.fromEpochMilliseconds(nowMillis)
        val localDate = nowInstant.toLocalDateTime(timeZone).date
        return when (this) {
            StatsTimeRange.DAY -> {
                val start = localDate.atStartOfDayIn(timeZone).toEpochMilliseconds()
                start to nowMillis
            }
            StatsTimeRange.WEEK -> {
                val daysSinceMonday = localDate.dayOfWeek.isoDayNumber - DayOfWeek.MONDAY.isoDayNumber
                val start = localDate.minus(daysSinceMonday, DateTimeUnit.DAY)
                    .atStartOfDayIn(timeZone)
                    .toEpochMilliseconds()
                start to nowMillis
            }
            StatsTimeRange.MONTH -> {
                val start = LocalDate(localDate.year, localDate.month.number, 1)
                    .atStartOfDayIn(timeZone)
                    .toEpochMilliseconds()
                start to nowMillis
            }
            StatsTimeRange.YEAR -> {
                val start = LocalDate(localDate.year, 1, 1)
                    .atStartOfDayIn(timeZone)
                    .toEpochMilliseconds()
                start to nowMillis
            }
            StatsTimeRange.ALL -> {
                val start = events.minOfOrNull { it.startMillis() }
                start to nowMillis
            }
        }
    }

    private data class TimelineBucket(
        val label: String,
        val startMillis: Long,
        val endMillis: Long,
        val inclusiveEnd: Boolean
    )

    private fun PlaybackEvent.startMillis(): Long {
        val end = (endTimestamp ?: timestamp).coerceAtLeast(0L)
        val inferredStart = (startTimestamp ?: (end - durationMs)).coerceAtLeast(0L)
        return min(inferredStart, end)
    }

    private fun PlaybackEvent.endMillis(): Long {
        val end = (endTimestamp ?: timestamp).coerceAtLeast(0L)
        val start = startMillis()
        return max(end, start)
    }

    private fun notifyStatsChanged() {
        _refreshVersion.update { current ->
            if (current == Long.MAX_VALUE) {
                1L
            } else {
                current + 1L
            }
        }
    }

    companion object {
        private const val DEFAULT_PLAYBACK_HISTORY_LIMIT = 500
        private const val MAX_PLAYBACK_HISTORY_LIMIT = 5_000
        private const val MAX_FILE_UPDATE_RETRIES = 3

        fun defaultStatsRootDir(): String =
            FileSystem.SYSTEM_TEMPORARY_DIRECTORY.resolve("multibox_stats").toString()

        /**
         * Buckets the summaries use for songs without an artist, album or genre, and for plays of
         * songs no longer in the library. They are grouping keys, not display text.
         */
        const val UNKNOWN_ARTIST = "Unknown Artist"
        const val UNKNOWN_ALBUM = "Unknown Album"
        const val UNKNOWN_GENRE = "Unknown Genre"

        /** Entries in each top list of a summary. */
        private const val TOP_RANKING_LIMIT = 5

        /**
         * Entries in each top list of a recap: enough that its top five stay full once the
         * entries it hides are left out. Genres hide the most: the unknown bucket and every
         * cloud source placeholder.
         */
        private val RECAP_RANKING_LIMIT = TOP_RANKING_LIMIT + 1 + GenreParser.SOURCE_PLACEHOLDERS.size

        private const val MAX_HISTORY_AGE_MS = 730L * 24L * 60L * 60_000L
        private const val SEGMENT_JOIN_TOLERANCE_MS = 0L
        private const val MAX_SONG_STATS_COUNT = 100
    }
}

enum class StatsTimeRange(val displayName: String) {
    DAY("Today"),
    WEEK("Week to Date"),
    MONTH("Month to Date"),
    YEAR("Year to Date"),
    ALL("All Time")
}
