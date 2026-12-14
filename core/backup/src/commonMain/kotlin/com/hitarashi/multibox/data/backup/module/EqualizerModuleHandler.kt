package com.hitarashi.multibox.data.backup.module

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.preferences.PreferenceBackupEntry
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class EqualizerModuleHandler(
    private val userPreferencesRepository: UserPreferencesRepository,
    json: Json
) : BackupModuleHandler {

    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.EQUALIZER

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        val entries = userPreferencesRepository.exportPreferencesForBackup()
            .filter { it.key in EQUALIZER_KEYS }
        backupJson.encodeToString(entries)
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        userPreferencesRepository.exportPreferencesForBackup()
            .count { it.key in EQUALIZER_KEYS }
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val entries: List<PreferenceBackupEntry> = backupJson.decodeFromString(payload)
        userPreferencesRepository.clearPreferencesByKeys(EQUALIZER_KEYS)
        if (entries.isNotEmpty()) {
            userPreferencesRepository.importPreferencesFromBackup(entries, clearExisting = false)
        }
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)

    companion object {
        val EQUALIZER_KEYS = setOf(
            "custom_presets_json",
            "pinned_presets_json"
        )
    }
}
