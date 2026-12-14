package com.hitarashi.multibox.core.telegram

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hitarashi.multibox.core.model.telegram.TelegramApiCredentials
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okio.Path.Companion.toPath

internal class TelegramCredentialStore(
    private val dataStore: DataStore<Preferences>
) {
    constructor(platformConfig: TelegramPlatformConfig) : this(
        dataStore = PreferenceDataStoreFactory.createWithPath(
            produceFile = { platformConfig.preferencesFilePath.toPath() }
        )
    )

    private object Keys {
        val API_ID = intPreferencesKey("tg_api_id_override")
        val API_HASH = stringPreferencesKey("tg_api_hash_override")
    }

    val hasBuildCredentials: Boolean
        get() = TelegramBuildSecrets.TG_API_ID > 0 && TelegramBuildSecrets.TG_API_HASH.isNotBlank()

    suspend fun resolveCredentials(
        override: TelegramApiCredentials? = null
    ): TelegramApiCredentials? {
        if (override != null && override.isValid) {
            return override
        }
        if (hasBuildCredentials) {
            return TelegramApiCredentials(
                apiId = TelegramBuildSecrets.TG_API_ID,
                apiHash = TelegramBuildSecrets.TG_API_HASH
            )
        }
        return dataStore.data.map { prefs ->
            val savedId = prefs[Keys.API_ID] ?: 0
            val savedHash = prefs[Keys.API_HASH].orEmpty()
            TelegramApiCredentials(savedId, savedHash).takeIf { it.isValid }
        }.first()
    }

    suspend fun saveCredentials(credentials: TelegramApiCredentials) {
        dataStore.edit { prefs ->
            prefs[Keys.API_ID] = credentials.apiId
            prefs[Keys.API_HASH] = credentials.apiHash.trim()
        }
    }

    suspend fun clearRuntimeCredentials() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.API_ID)
            prefs.remove(Keys.API_HASH)
        }
    }
}
