package com.hitarashi.multibox.data.backup.module

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.preferences.PreferenceBackupEntry
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class GlobalSettingsModuleHandler(
    private val userPreferencesRepository: UserPreferencesRepository,
    json: Json
) : BackupModuleHandler {

    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.GLOBAL_SETTINGS

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        val entries = userPreferencesRepository.exportPreferencesForBackup()
            .filter { it.key !in EXCLUDED_KEYS }
        backupJson.encodeToString(entries)
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        userPreferencesRepository.exportPreferencesForBackup()
            .count { it.key !in EXCLUDED_KEYS }
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val entries: List<PreferenceBackupEntry> = backupJson.decodeFromString(payload)
        val safeEntries = entries.filter { it.key !in EXCLUDED_KEYS }
        userPreferencesRepository.clearPreferencesExceptKeys(
            PlaylistsModuleHandler.PLAYLIST_KEYS +
            QuickFillModuleHandler.QUICK_FILL_KEYS +
            EqualizerModuleHandler.EQUALIZER_KEYS
        )
        if (safeEntries.isNotEmpty()) {
            userPreferencesRepository.importPreferencesFromBackup(safeEntries, clearExisting = false)
        }
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)

    companion object {
        /** Keys managed by dedicated module handlers, excluded from global settings. */
        val EXCLUDED_KEYS = PlaylistsModuleHandler.PLAYLIST_KEYS +
            QuickFillModuleHandler.QUICK_FILL_KEYS +
            EqualizerModuleHandler.EQUALIZER_KEYS
    }
}
