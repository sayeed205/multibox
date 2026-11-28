package com.hitarashi.multibox.data.video

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.TrackerTokenBundle
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class StoredTrackerToken(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAtEpochSec: Long? = null,
    val username: String? = null,
    val avatarUrl: String? = null
)

@Singleton
class DataStoreTrackerTokenStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val json: Json
) : TrackerTokenStore {

    override suspend fun loadToken(provider: MediaTrackerProvider): TrackerTokenBundle? {
        val raw = dataStore.data.first()[tokenKey(provider)] ?: return null
        val stored = runCatching { json.decodeFromString<StoredTrackerToken>(raw) }.getOrNull() ?: return null
        return TrackerTokenBundle(
            accessToken = stored.accessToken,
            refreshToken = stored.refreshToken,
            expiresAtEpochSec = stored.expiresAtEpochSec,
            username = stored.username,
            avatarUrl = stored.avatarUrl
        )
    }

    override suspend fun saveToken(provider: MediaTrackerProvider, bundle: TrackerTokenBundle) {
        val encoded = json.encodeToString(
            StoredTrackerToken(
                accessToken = bundle.accessToken,
                refreshToken = bundle.refreshToken,
                expiresAtEpochSec = bundle.expiresAtEpochSec,
                username = bundle.username,
                avatarUrl = bundle.avatarUrl
            )
        )
        dataStore.edit { prefs ->
            prefs[tokenKey(provider)] = encoded
        }
    }

    override suspend fun clearToken(provider: MediaTrackerProvider) {
        dataStore.edit { prefs ->
            prefs.remove(tokenKey(provider))
        }
    }

    override suspend fun savePkceVerifier(provider: MediaTrackerProvider, verifier: String) {
        dataStore.edit { prefs ->
            prefs[pkceKey(provider)] = verifier
        }
    }

    override suspend fun consumePkceVerifier(provider: MediaTrackerProvider): String? {
        val key = pkceKey(provider)
        val value = dataStore.data.first()[key]
        if (value != null) {
            dataStore.edit { prefs -> prefs.remove(key) }
        }
        return value
    }

    private fun tokenKey(provider: MediaTrackerProvider) =
        stringPreferencesKey("tracker_token_${provider.id}")

    private fun pkceKey(provider: MediaTrackerProvider) =
        stringPreferencesKey("tracker_pkce_${provider.id}")
}
