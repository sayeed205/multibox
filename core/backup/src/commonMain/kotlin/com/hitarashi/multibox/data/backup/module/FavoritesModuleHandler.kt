package com.hitarashi.multibox.data.backup.module

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.database.FavoritesDao
import com.hitarashi.multibox.data.database.FavoritesEntity
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class FavoritesModuleHandler(
    private val favoritesDao: FavoritesDao,
    json: Json
) : BackupModuleHandler {

    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.FAVORITES

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        backupJson.encodeToString(favoritesDao.getAllFavoritesOnce())
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        favoritesDao.getAllFavoritesOnce().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val favorites: List<FavoritesEntity> = backupJson.decodeFromString(payload)
        favoritesDao.replaceAll(favorites)
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)
}
