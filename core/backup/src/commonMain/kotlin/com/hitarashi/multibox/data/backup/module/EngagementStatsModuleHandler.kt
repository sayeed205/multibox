package com.hitarashi.multibox.data.backup.module

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.database.EngagementDao
import com.hitarashi.multibox.data.database.SongEngagementEntity
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

class EngagementStatsModuleHandler(
    private val engagementDao: EngagementDao,
    json: Json
) : BackupModuleHandler {

    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.ENGAGEMENT_STATS

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        backupJson.encodeToString(engagementDao.getAllEngagements())
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        engagementDao.getAllEngagements().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val parsed = backupJson.parseToJsonElement(payload)
        require(parsed is JsonArray) { "Engagement stats payload must be a JSON array." }

        val sourceEntries = parsed.size
        val stats = parseEntries(parsed)
        if (sourceEntries > 0 && stats.isEmpty()) {
            throw IllegalArgumentException("Engagement stats backup does not contain any valid entries.")
        }

        engagementDao.replaceAll(stats)
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)

    private fun parseEntries(array: JsonArray): List<SongEngagementEntity> {
        val merged = linkedMapOf<String, SongEngagementEntity>()
        array.forEach { element ->
            val entry = parseEntry(element) ?: return@forEach
            val existing = merged[entry.songId]
            merged[entry.songId] = if (existing == null) entry else mergeEntries(existing, entry)
        }
        return merged.values.toList()
    }

    private fun parseEntry(element: JsonElement): SongEngagementEntity? {
        if (element !is JsonObject) return null

        val songId = readString(element, "songId", "song_id")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        return SongEngagementEntity(
            songId = songId,
            playCount = (readInt(element, "playCount", "play_count", "score", "plays") ?: 0).coerceAtLeast(0),
            totalPlayDurationMs = (
                readLong(
                    element,
                    "totalPlayDurationMs",
                    "total_play_duration_ms",
                    "totalDuration",
                    "total_duration",
                    "durationMs",
                    "duration_ms"
                ) ?: 0L
            ).coerceAtLeast(0L),
            lastPlayedTimestamp = (
                readLong(
                    element,
                    "lastPlayedTimestamp",
                    "last_played_timestamp",
                    "lastPlayedAt",
                    "last_played_at",
                    "timestamp"
                ) ?: 0L
            ).coerceAtLeast(0L)
        )
    }

    private fun mergeEntries(
        existing: SongEngagementEntity,
        incoming: SongEngagementEntity
    ): SongEngagementEntity {
        return SongEngagementEntity(
            songId = existing.songId,
            playCount = maxOf(existing.playCount, incoming.playCount),
            totalPlayDurationMs = maxOf(existing.totalPlayDurationMs, incoming.totalPlayDurationMs),
            lastPlayedTimestamp = maxOf(existing.lastPlayedTimestamp, incoming.lastPlayedTimestamp)
        )
    }

    private fun readString(obj: JsonObject, vararg keys: String): String? {
        return keys.asSequence()
            .mapNotNull { key ->
                (obj[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
            }
            .firstOrNull()
    }

    private fun readInt(obj: JsonObject, vararg keys: String): Int? {
        return keys.asSequence()
            .mapNotNull { key -> readLongValue(obj[key])?.toInt() }
            .firstOrNull()
    }

    private fun readLong(obj: JsonObject, vararg keys: String): Long? {
        return keys.asSequence()
            .mapNotNull { key -> readLongValue(obj[key]) }
            .firstOrNull()
    }

    private fun readLongValue(element: JsonElement?): Long? {
        val primitive = (element as? JsonPrimitive)?.takeIf { it !is JsonNull } ?: return null
        return primitive.longOrNull ?: primitive.contentOrNull?.toLongOrNull()
    }
}
