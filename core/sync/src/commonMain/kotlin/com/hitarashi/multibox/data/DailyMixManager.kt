package com.hitarashi.multibox.data

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.database.EngagementDao
import com.hitarashi.multibox.data.database.SongEngagementEntity
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.utils.PlatformLock
import kotlin.concurrent.Volatile
import kotlin.random.Random
import kotlin.time.Clock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM

class DailyMixManager(
    private val engagementDao: EngagementDao,
    private val legacyScoresFilePath: String? = null
) {

    private val log = Logger.withTag(TAG)
    private val json = Json { ignoreUnknownKeys = true }
    private val fileLock = PlatformLock()

    private val migrationMutex = Mutex()

    @Volatile
    private var legacyMigrationComplete = false

    @Serializable
    data class SongEngagementStats(
        val playCount: Int = 0,
        val totalPlayDurationMs: Long = 0L,
        val lastPlayedTimestamp: Long = 0L
    )

    private suspend fun ensureLegacyDataMigrated() {
        if (legacyMigrationComplete) return
        migrationMutex.withLock {
            if (!legacyMigrationComplete) {
                migrateLegacyDataIfNeeded()
            }
        }
    }

    /**
     * Migrates engagements from legacy JSON file to Room database.
     * Runs once, lazily, inside the first caller that needs engagement data.
     * Suspend fun running on the caller's coroutine, so no runBlocking needed.
     * The lock only guards the file read (no suspension points inside).
     */
    private suspend fun migrateLegacyDataIfNeeded() {
        val rawPath = legacyScoresFilePath?.takeIf { it.isNotBlank() }
        val scoresPath = rawPath?.toPath()
        val fs = FileSystem.SYSTEM
        if (legacyMigrationComplete || scoresPath == null || !fs.exists(scoresPath)) {
            legacyMigrationComplete = true
            return
        }

        val entitiesToInsert: List<SongEngagementEntity>? = fileLock.withLock {
            if (legacyMigrationComplete) return@withLock null

            try {
                val legacyData = readLegacyEngagementsLocked(scoresPath)
                if (legacyData.isNotEmpty()) {
                    legacyData.map { (songId, stats) ->
                        SongEngagementEntity(
                            songId = songId,
                            playCount = stats.playCount.coerceAtLeast(0),
                            totalPlayDurationMs = stats.totalPlayDurationMs.coerceAtLeast(0L),
                            lastPlayedTimestamp = stats.lastPlayedTimestamp.coerceAtLeast(0L)
                        )
                    }
                } else null
            } catch (e: Exception) {
                log.e(e) { "Failed to read legacy engagement data" }
                null
            }
        }

        if (entitiesToInsert != null) {
            try {
                engagementDao.upsertEngagements(entitiesToInsert)
                log.i { "Migrated ${entitiesToInsert.size} engagement records from JSON to Room" }

                val backupPath = "${scoresPath}.bak".toPath()
                runCatching {
                    if (fs.exists(backupPath)) fs.delete(backupPath)
                    fs.atomicMove(scoresPath, backupPath)
                }
            } catch (e: Exception) {
                log.e(e) { "Failed to insert legacy engagement data into Room" }
            }
        }

        legacyMigrationComplete = true
    }

    /**
     * Reads engagements from Room database.
     * Awaits migration completion before querying, ensuring data consistency
     * without blocking any thread at startup.
     */
    private suspend fun readEngagements(): Map<String, SongEngagementStats> {
        ensureLegacyDataMigrated()
        return engagementDao.getAllEngagements().associate { entity ->
            entity.songId to SongEngagementStats(
                playCount = entity.playCount,
                totalPlayDurationMs = entity.totalPlayDurationMs,
                lastPlayedTimestamp = entity.lastPlayedTimestamp
            )
        }
    }

    /**
     * Legacy method to read from JSON file during migration.
     */
    private fun readLegacyEngagementsLocked(scoresPath: okio.Path): MutableMap<String, SongEngagementStats> {
        val fs = FileSystem.SYSTEM
        if (!fs.exists(scoresPath)) {
            return mutableMapOf()
        }

        val raw = runCatching { fs.read(scoresPath) { readUtf8() } }
            .onFailure { log.e(it) { "Failed to read legacy song scores file" } }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return mutableMapOf()

        return runCatching {
            val element = json.parseToJsonElement(raw)
            parseEngagementElement(element)
        }.getOrElse { throwable ->
            log.e(throwable) { "Failed to parse legacy song scores file" }
            mutableMapOf()
        }
    }

    private fun parseEngagementElement(element: JsonElement?): MutableMap<String, SongEngagementStats> {
        if (element == null || element is JsonNull) {
            return mutableMapOf()
        }

        if (element is JsonObject) {
            return parseEngagementObject(element)
        }

        return runCatching {
            val parsed: Map<String, SongEngagementStats> = json.decodeFromJsonElement(
                kotlinx.serialization.builtins.MapSerializer(
                    kotlinx.serialization.serializer<String>(),
                    SongEngagementStats.serializer()
                ),
                element
            )
            parsed.mapValuesTo(mutableMapOf()) { (_, stats) -> sanitizeStats(stats) }
        }.getOrElse {
            log.w { "Unsupported song engagement format, ignoring it" }
            mutableMapOf()
        }
    }

    private fun parseEngagementObject(obj: JsonObject): MutableMap<String, SongEngagementStats> {
        val result = mutableMapOf<String, SongEngagementStats>()
        for ((key, value) in obj.entries) {
            val stats = parseStatsValue(key, value)
            if (stats != null) {
                result[key] = stats
            } else {
                log.w { "Skipping song engagement entry for \"$key\" because it could not be parsed: $value" }
            }
        }
        return result
    }

    private fun parseStatsValue(key: String, value: JsonElement): SongEngagementStats? {
        if (value is JsonObject) {
            val parsedStats = runCatching {
                json.decodeFromJsonElement(SongEngagementStats.serializer(), value)
            }.getOrNull()

            if (parsedStats != null) {
                return sanitizeStats(parsedStats)
            }

            val extracted = extractScore(value)
            if (extracted != null) {
                return SongEngagementStats(playCount = extracted)
            }
        } else {
            val extracted = extractScore(value)
            if (extracted != null) {
                return SongEngagementStats(playCount = extracted)
            }
        }

        log.w { "Encountered unsupported engagement value for \"$key\": $value" }
        return null
    }

    private fun extractScore(value: JsonElement): Int? {
        if (value is JsonPrimitive) {
            return value.intOrNull ?: value.content.toIntOrNull()
        }

        if (value is JsonObject) {
            for (key in SCORE_KEY_CANDIDATES) {
                val candidate = value[key]
                if (candidate is JsonPrimitive) {
                    val parsed = candidate.intOrNull ?: candidate.content.toIntOrNull()
                    if (parsed != null) {
                        return parsed
                    }
                }
            }
        }

        return null
    }

    private fun sanitizeStats(stats: SongEngagementStats): SongEngagementStats {
        return stats.copy(
            playCount = stats.playCount.coerceAtLeast(0),
            totalPlayDurationMs = stats.totalPlayDurationMs.coerceAtLeast(0L),
            lastPlayedTimestamp = stats.lastPlayedTimestamp.coerceAtLeast(0L)
        )
    }

    /**
     * Records a song play using Room's atomic upsert operation.
     * More efficient than JSON read-modify-write.
     */
    suspend fun recordPlay(
        songId: String,
        songDurationMs: Long = 0L,
        timestamp: Long = Clock.System.now().toEpochMilliseconds()
    ) {
        engagementDao.recordPlay(
            songId = songId,
            durationMs = songDurationMs.coerceAtLeast(0L),
            timestamp = timestamp.coerceAtLeast(0L)
        )
    }

    suspend fun incrementScore(songId: String) {
        recordPlay(songId)
    }

    suspend fun getScore(songId: String): Int {
        return engagementDao.getPlayCount(songId) ?: 0
    }

    suspend fun getEngagementStats(songId: String): SongEngagementStats? {
        return engagementDao.getEngagement(songId)?.let { entity ->
            SongEngagementStats(
                playCount = entity.playCount,
                totalPlayDurationMs = entity.totalPlayDurationMs,
                lastPlayedTimestamp = entity.lastPlayedTimestamp
            )
        }
    }

    suspend fun getAllEngagementStats(): Map<String, SongEngagementStats> {
        return readEngagements()
    }

    private suspend fun computeRankedSongs(
        allSongs: List<Song>,
        favoriteSongIds: Set<String>,
        random: Random
    ): List<RankedSong> {
        if (allSongs.isEmpty()) return emptyList()

        val engagements = readEngagements()
        val songById = allSongs.associateBy { it.id }
        val now = Clock.System.now().toEpochMilliseconds()

        val artistAffinity = mutableMapOf<Long, Double>()
        val genreAffinity = mutableMapOf<String, Double>()

        engagements.forEach { (songId, stats) ->
            val song = songById[songId] ?: return@forEach
            val weight = stats.playCount.toDouble() + (stats.totalPlayDurationMs / 60000.0)
            if (weight <= 0) return@forEach
            artistAffinity[song.artistId] = (artistAffinity[song.artistId] ?: 0.0) + weight
            normalizeGenreKey(song.genre)?.let { key ->
                genreAffinity[key] = (genreAffinity[key] ?: 0.0) + weight
            }
        }

        val favoriteArtistWeights = mutableMapOf<Long, Int>()
        favoriteSongIds.forEach { id ->
            val song = songById[id] ?: return@forEach
            favoriteArtistWeights[song.artistId] = (favoriteArtistWeights[song.artistId] ?: 0) + 1
        }

        val maxPlayCount = engagements.values.maxOfOrNull { it.playCount }?.takeIf { it > 0 } ?: 1
        val maxDuration = engagements.values.maxOfOrNull { it.totalPlayDurationMs }?.takeIf { it > 0L } ?: 1L
        val maxArtistAffinity = artistAffinity.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        val maxGenreAffinity = genreAffinity.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        val maxFavoriteArtist = favoriteArtistWeights.values.maxOrNull()?.takeIf { it > 0 } ?: 1

        return allSongs.map { song ->
            val stats = engagements[song.id]
            val playCountScore = (stats?.playCount?.toDouble() ?: 0.0) / maxPlayCount
            val durationScore = (stats?.totalPlayDurationMs?.toDouble() ?: 0.0) / maxDuration
            val affinityScore = (playCountScore * 0.7 + durationScore * 0.3).coerceIn(0.0, 1.0)

            val genreKey = normalizeGenreKey(song.genre)
            val artistPreference = artistAffinity[song.artistId]?.div(maxArtistAffinity) ?: 0.0
            val genrePreference = genreKey?.let { (genreAffinity[it] ?: 0.0) / maxGenreAffinity } ?: 0.0
            val favoriteArtistPreference = favoriteArtistWeights[song.artistId]?.toDouble()?.div(maxFavoriteArtist) ?: 0.0
            val preferenceScore = if (genreKey == null) {
                (artistPreference * 0.6) + (favoriteArtistPreference * 0.4)
            } else {
                (artistPreference * 0.45) +
                    (genrePreference * 0.35) +
                    (favoriteArtistPreference * 0.20)
            }

            val recencyScore = computeRecencyScore(stats?.lastPlayedTimestamp, now)
            val noveltyScore = computeNoveltyScore(song.dateAdded, now)
            val favoriteScore = if (favoriteSongIds.contains(song.id)) 1.0 else 0.0
            val baselineScore = if (stats == null) 0.1 else 0.0
            // Large enough to rotate songs with similar scores day to day; the seed is per day.
            val noise = random.nextDouble() * DAILY_VARIETY_NOISE

            val finalScore = (preferenceScore * 0.45) +
                (affinityScore * 0.25) +
                (recencyScore * 0.15) +
                (favoriteScore * 0.1) +
                (noveltyScore * 0.05) +
                baselineScore +
                noise

            val discoveryScore = ((1.0 - affinityScore).coerceIn(0.0, 1.0) * 0.6) +
                (noveltyScore * 0.25) +
                (preferenceScore * 0.15)

            RankedSong(
                song = song,
                finalScore = if (finalScore.isNaN() || finalScore.isInfinite()) 0.0 else finalScore,
                discoveryScore = if (discoveryScore.isNaN() || discoveryScore.isInfinite()) 0.0 else discoveryScore,
                affinityScore = affinityScore,
                recencyScore = recencyScore,
                noveltyScore = noveltyScore,
                favoriteScore = favoriteScore
            )
        }
            .sortedWith(compareByDescending<RankedSong> { it.finalScore }.thenBy { it.song.id })
    }

    suspend fun generateDailyMix(
        allSongs: List<Song>,
        favoriteSongIds: Set<String> = emptySet(),
        limit: Int = 30,
        date: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    ): List<Song> {
        if (allSongs.isEmpty()) {
            return emptyList()
        }

        val seed = date.year * 1000 + date.dayOfYear
        val random = Random(seed.toLong())

        val rankedSongs = computeRankedSongs(allSongs, favoriteSongIds, random)
        if (rankedSongs.isEmpty()) {
            return allSongs.shuffled(random).take(limit.coerceAtMost(allSongs.size))
        }

        val diversityState = DiversityState()
        val selected = pickWithDiversity(rankedSongs, favoriteSongIds, limit, diversityState)
        if (selected.size >= limit || selected.size == rankedSongs.size) {
            return selected
        }

        val remainingRanked = rankedSongs.filterNot { candidate ->
            selected.any { it.id == candidate.song.id }
        }
        val quotaFill = pickWithDiversity(remainingRanked, favoriteSongIds, limit - selected.size, diversityState)
        val combined = (selected + quotaFill).distinctBy { it.id }.toMutableList()

        if (combined.size < limit) {
            val remaining = allSongs
                .filterNot { song -> combined.any { it.id == song.id } }
                .shuffled(random)
            for (song in remaining) {
                combined.add(song)
                if (combined.size >= limit) break
            }
        }

        return combined.take(limit.coerceAtMost(combined.size))
    }

    suspend fun generateYourMix(
        allSongs: List<Song>,
        favoriteSongIds: Set<String> = emptySet(),
        limit: Int = 60
    ): List<Song> {
        if (allSongs.isEmpty()) {
            return emptyList()
        }

        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val seed = today.year * 1000 + today.dayOfYear + 17
        val random = Random(seed.toLong())
        val rankedSongs = computeRankedSongs(allSongs, favoriteSongIds, random)

        if (rankedSongs.isEmpty()) {
            return allSongs.shuffled(random).take(limit.coerceAtMost(allSongs.size))
        }

        val favoriteSectionSize = (limit * 0.3).toInt().coerceAtLeast(5).coerceAtMost(limit)
        val coreSectionSize = (limit * 0.45).toInt().coerceAtLeast(10).coerceAtMost(limit)
        val discoverySectionSize = (limit - favoriteSectionSize - coreSectionSize).coerceAtLeast(0)

        val diversityState = DiversityState()

        val favoriteSection = pickWithDiversity(
            rankedSongs.filter { favoriteSongIds.contains(it.song.id) },
            favoriteSongIds,
            favoriteSectionSize,
            diversityState
        )

        val alreadySelectedIds = favoriteSection.map { it.id }.toMutableSet()

        val coreSection = pickWithDiversity(
            rankedSongs.filterNot { alreadySelectedIds.contains(it.song.id) },
            favoriteSongIds,
            coreSectionSize,
            diversityState
        )

        alreadySelectedIds.addAll(coreSection.map { it.id })

        val discoveryCandidates = rankedSongs
            .filterNot { alreadySelectedIds.contains(it.song.id) }
            .sortedWith(compareByDescending<RankedSong> { it.discoveryScore }.thenBy { it.song.id })

        val discoverySection = pickWithDiversity(
            discoveryCandidates,
            favoriteSongIds,
            discoverySectionSize,
            diversityState
        )

        val orderedResult = LinkedHashSet<Song>()
        orderedResult.addAll(favoriteSection)
        orderedResult.addAll(coreSection)
        orderedResult.addAll(discoverySection)

        if (orderedResult.size < limit) {
            val quotaFill = pickWithDiversity(
                rankedSongs.filterNot { orderedResult.any { selected -> selected.id == it.song.id } },
                favoriteSongIds,
                limit - orderedResult.size,
                diversityState
            )
            orderedResult.addAll(quotaFill)
        }

        if (orderedResult.size < limit) {
            val resultIds = orderedResult.mapTo(HashSet()) { it.id }
            val filler = allSongs
                .filterNot { it.id in resultIds }
                .shuffled(random)
            for (song in filler) {
                orderedResult.add(song)
                if (orderedResult.size >= limit) break
            }
        }

        return orderedResult.take(limit.coerceAtMost(orderedResult.size))
    }

    private fun pickWithDiversity(
        rankedSongs: List<RankedSong>,
        favoriteSongIds: Set<String>,
        limit: Int,
        state: DiversityState = DiversityState()
    ): List<Song> {
        if (limit <= 0 || rankedSongs.isEmpty()) return emptyList()

        val selected = mutableListOf<Song>()

        for (candidate in rankedSongs) {
            if (selected.size >= limit) break
            val artistId = candidate.song.artistId
            val isFavorite = favoriteSongIds.contains(candidate.song.id)
            val maxPerArtist = if (isFavorite) 3 else 2
            val currentCount = state.artistCounts[artistId] ?: 0
            if (currentCount >= maxPerArtist) continue

            val genreKey = normalizeGenreKey(candidate.song.genre)
            val maxPerGenre = if (genreKey == null) {
                maxUnknownGenreCount(limit, isFavorite)
            } else {
                maxKnownGenreCount(limit, isFavorite)
            }
            if (genreKey == null) {
                if (state.unknownGenreCount >= maxPerGenre) continue
            } else {
                val currentGenreCount = state.genreCounts[genreKey] ?: 0
                if (currentGenreCount >= maxPerGenre) continue
            }

            selected += candidate.song
            state.artistCounts[artistId] = currentCount + 1
            if (genreKey == null) {
                state.unknownGenreCount += 1
            } else {
                state.genreCounts[genreKey] = (state.genreCounts[genreKey] ?: 0) + 1
            }
        }

        if (selected.size < limit) {
            val selectedIds = selected.mapTo(HashSet()) { it.id }
            for (candidate in rankedSongs) {
                if (selected.size >= limit) break
                if (candidate.song.id in selectedIds) continue
                selected += candidate.song
                selectedIds += candidate.song.id
            }
        }

        return selected.take(limit)
    }

    private fun normalizeGenreKey(rawGenre: String?): String? {
        val normalized = rawGenre
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotBlank() }
            ?: return null

        return if (normalized.contains("unknown")) {
            null
        } else {
            normalized
        }
    }

    private fun maxKnownGenreCount(limit: Int, isFavorite: Boolean): Int {
        val baseCap = when {
            limit <= 12 -> 2
            limit <= 30 -> 3
            else -> 4
        }
        return baseCap + if (isFavorite) 1 else 0
    }

    private fun maxUnknownGenreCount(limit: Int, isFavorite: Boolean): Int {
        val baseCap = when {
            limit <= 12 -> 1
            limit <= 30 -> 2
            else -> 3
        }
        return baseCap + if (isFavorite) 1 else 0
    }

    private fun computeRecencyScore(lastPlayedTimestamp: Long?, now: Long): Double {
        if (lastPlayedTimestamp == null || lastPlayedTimestamp <= 0L) return 0.6
        val daysSinceLastPlay = ((now - lastPlayedTimestamp).coerceAtLeast(0L) / MILLIS_PER_DAY).toDouble()
        return when {
            daysSinceLastPlay < 1 -> 0.2
            daysSinceLastPlay < 3 -> 0.5
            daysSinceLastPlay < 7 -> 0.7
            daysSinceLastPlay < 14 -> 0.85
            else -> 1.0
        }
    }

    private fun computeNoveltyScore(dateAdded: Long, now: Long): Double {
        if (dateAdded <= 0L) return 0.0
        val dateAddedMillis = if (dateAdded < 10_000_000_000L) {
            dateAdded * 1_000L
        } else {
            dateAdded
        }
        val daysSinceAdded = ((now - dateAddedMillis).coerceAtLeast(0L) / MILLIS_PER_DAY).toDouble()
        return (1.0 - (daysSinceAdded / 60.0)).coerceIn(0.0, 1.0)
    }

    private data class RankedSong(
        val song: Song,
        val finalScore: Double,
        val discoveryScore: Double,
        val affinityScore: Double,
        val recencyScore: Double,
        val noveltyScore: Double,
        val favoriteScore: Double
    )

    private data class DiversityState(
        val artistCounts: MutableMap<Long, Int> = mutableMapOf(),
        val genreCounts: MutableMap<String, Int> = mutableMapOf(),
        var unknownGenreCount: Int = 0
    )

    companion object {
        private const val TAG = "DailyMixManager"
        private const val MILLIS_PER_DAY = 86_400_000L
        private val SCORE_KEY_CANDIDATES = listOf("score", "count", "value")
        private const val DAILY_VARIETY_NOISE = 0.25
    }
}
