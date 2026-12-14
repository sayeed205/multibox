package com.hitarashi.multibox.data.backup.module

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.database.SearchHistoryDao
import com.hitarashi.multibox.data.database.SearchHistoryEntity
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class SearchHistoryModuleHandler(
    private val searchHistoryDao: SearchHistoryDao,
    json: Json
) : BackupModuleHandler {

    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.SEARCH_HISTORY

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        backupJson.encodeToString(searchHistoryDao.getAll())
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        searchHistoryDao.getAll().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val history: List<SearchHistoryEntity> = backupJson.decodeFromString(payload)
        searchHistoryDao.replaceAll(history)
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)
}
