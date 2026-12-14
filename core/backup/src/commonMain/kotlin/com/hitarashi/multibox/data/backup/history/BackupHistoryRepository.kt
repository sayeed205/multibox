package com.hitarashi.multibox.data.backup.history

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hitarashi.multibox.data.backup.model.BackupHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class BackupHistoryRepository(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    companion object {
        private val BACKUP_HISTORY_KEY = stringPreferencesKey("backup_history_json")
        const val MAX_HISTORY_ENTRIES = 10
    }

    val historyFlow: Flow<List<BackupHistoryEntry>> = dataStore.data.map { preferences ->
        val raw = preferences[BACKUP_HISTORY_KEY]
        if (raw != null) {
            try {
                json.decodeFromString<List<BackupHistoryEntry>>(raw)
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
    }

    suspend fun addEntry(entry: BackupHistoryEntry) {
        dataStore.edit { preferences ->
            val current = readHistory(preferences)
            val updated = current.filter { it.uri != entry.uri }.toMutableList()
            updated.add(0, entry)
            val trimmed = updated.take(MAX_HISTORY_ENTRIES)
            preferences[BACKUP_HISTORY_KEY] = json.encodeToString(trimmed)
        }
    }

    suspend fun removeEntry(uri: String) {
        dataStore.edit { preferences ->
            val current = readHistory(preferences)
            val updated = current.filter { it.uri != uri }
            preferences[BACKUP_HISTORY_KEY] = json.encodeToString(updated)
        }
    }

    suspend fun clear() {
        dataStore.edit { preferences ->
            preferences.remove(BACKUP_HISTORY_KEY)
        }
    }

    private fun readHistory(preferences: Preferences): List<BackupHistoryEntry> {
        val raw = preferences[BACKUP_HISTORY_KEY] ?: return emptyList()
        return try {
            json.decodeFromString<List<BackupHistoryEntry>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }
}
