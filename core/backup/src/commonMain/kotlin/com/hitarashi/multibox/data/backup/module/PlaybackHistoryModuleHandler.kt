package com.hitarashi.multibox.data.backup.module

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.PlaybackHistoryBackupEntry
import com.hitarashi.multibox.data.stats.PlaybackStatsRepository
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class PlaybackHistoryModuleHandler(
    private val playbackStatsRepository: PlaybackStatsRepository,
    json: Json
) : BackupModuleHandler {

    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.PLAYBACK_HISTORY

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        val entries = playbackStatsRepository.exportEventsForBackup().map { event ->
            PlaybackHistoryBackupEntry(
                songId = event.songId,
                timestamp = event.timestamp,
                durationMs = event.durationMs,
                startTimestamp = event.startTimestamp,
                endTimestamp = event.endTimestamp
            )
        }
        backupJson.encodeToString(entries)
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        playbackStatsRepository.exportEventsForBackup().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val entries: List<PlaybackHistoryBackupEntry> = backupJson.decodeFromString(payload)
        playbackStatsRepository.importEventsFromBackup(
            events = entries.map { entry ->
                PlaybackStatsRepository.PlaybackEvent(
                    songId = entry.songId,
                    timestamp = entry.timestamp,
                    durationMs = entry.durationMs,
                    startTimestamp = entry.startTimestamp,
                    endTimestamp = entry.endTimestamp
                )
            },
            clearExisting = true
        )
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)
}
