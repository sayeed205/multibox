package com.hitarashi.multibox.data.backup.module

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.preferences.PreferenceBackupEntry
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class QuickFillModuleHandler(
    private val userPreferencesRepository: UserPreferencesRepository,
    json: Json
) : BackupModuleHandler {

    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.QUICK_FILL

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        val entries = userPreferencesRepository.exportPreferencesForBackup()
            .filter { it.key in QUICK_FILL_KEYS }
        backupJson.encodeToString(entries)
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        userPreferencesRepository.exportPreferencesForBackup()
            .count { it.key in QUICK_FILL_KEYS }
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val entries: List<PreferenceBackupEntry> = backupJson.decodeFromString(payload)
        userPreferencesRepository.clearPreferencesByKeys(QUICK_FILL_KEYS)
        if (entries.isNotEmpty()) {
            userPreferencesRepository.importPreferencesFromBackup(entries, clearExisting = false)
        }
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)

    companion object {
        val QUICK_FILL_KEYS = setOf(
            "custom_genres",
            "custom_genre_icons"
        )
    }
}
