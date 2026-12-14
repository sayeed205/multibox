package com.hitarashi.multibox.data.backup.module

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.database.LyricsDao
import com.hitarashi.multibox.data.database.LyricsEntity
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class LyricsModuleHandler(
    private val lyricsDao: LyricsDao,
    json: Json
) : BackupModuleHandler {

    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.LYRICS

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        backupJson.encodeToString(lyricsDao.getAll())
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        lyricsDao.getAll().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val lyrics: List<LyricsEntity> = backupJson.decodeFromString(payload)
        lyricsDao.replaceAll(lyrics)
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)
}
