package com.hitarashi.multibox.data.applemusic

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hitarashi.multibox.core.clients.AppleMusicDeveloperTokenStore
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the scraped Apple Music MusicKit developer JWT and selected Telegram music catalog chat.
 */
@Singleton
class AppleMusicTokenStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : AppleMusicDeveloperTokenStore {

    private object Keys {
        val DEVELOPER_TOKEN = stringPreferencesKey("apple_music_dev_token")
        val DEVELOPER_TOKEN_EXPIRES_AT = longPreferencesKey("apple_music_dev_token_expires_at")
        val TELEGRAM_MUSIC_CHAT_ID = longPreferencesKey("telegram_music_catalog_chat_id")
        val TELEGRAM_MUSIC_CHAT_TITLE = stringPreferencesKey("telegram_music_catalog_chat_title")
        val METADATA_RETRY_AT_MS = longPreferencesKey("apple_metadata_retry_at_ms")
        val METADATA_RETRY_PENDING_COUNT = stringPreferencesKey("apple_metadata_retry_pending_count")
        val METADATA_RETRY_STRATEGY_VERSION = longPreferencesKey("apple_metadata_retry_strategy_version")
    }

    override suspend fun getValidToken(nowMs: Long): String? {
        val prefs = dataStore.data.first()
        val token = prefs[Keys.DEVELOPER_TOKEN]?.takeIf { it.isNotBlank() } ?: return null
        val expiresAt = prefs[Keys.DEVELOPER_TOKEN_EXPIRES_AT] ?: 0L
        return if (expiresAt > nowMs) token else null
    }

    override suspend fun saveToken(token: String, expiresAtMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.DEVELOPER_TOKEN] = token
            prefs[Keys.DEVELOPER_TOKEN_EXPIRES_AT] = expiresAtMs
        }
    }

    override suspend fun invalidateToken(token: String?) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.DEVELOPER_TOKEN]
            if (token == null || current == token) {
                prefs.remove(Keys.DEVELOPER_TOKEN)
                prefs.remove(Keys.DEVELOPER_TOKEN_EXPIRES_AT)
            }
        }
    }

    suspend fun getSelectedMusicChat(): Pair<Long, String>? {
        val prefs = dataStore.data.first()
        val chatId = prefs[Keys.TELEGRAM_MUSIC_CHAT_ID] ?: return null
        val title = prefs[Keys.TELEGRAM_MUSIC_CHAT_TITLE].orEmpty()
        return chatId to title
    }

    suspend fun saveSelectedMusicChat(chatId: Long, title: String) {
        dataStore.edit { prefs ->
            prefs[Keys.TELEGRAM_MUSIC_CHAT_ID] = chatId
            prefs[Keys.TELEGRAM_MUSIC_CHAT_TITLE] = title
        }
    }

    suspend fun clearSelectedMusicChat() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.TELEGRAM_MUSIC_CHAT_ID)
            prefs.remove(Keys.TELEGRAM_MUSIC_CHAT_TITLE)
        }
    }

    suspend fun getMetadataRetryState(): Triple<Long, Int, Long>? {
        val prefs = dataStore.data.first()
        val atMs = prefs[Keys.METADATA_RETRY_AT_MS] ?: return null
        val count = prefs[Keys.METADATA_RETRY_PENDING_COUNT]?.toIntOrNull() ?: return null
        val version = prefs[Keys.METADATA_RETRY_STRATEGY_VERSION] ?: 0L
        return Triple(atMs, count, version)
    }

    suspend fun saveMetadataRetryState(attemptedAtMs: Long, pendingCount: Int, strategyVersion: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.METADATA_RETRY_AT_MS] = attemptedAtMs
            prefs[Keys.METADATA_RETRY_PENDING_COUNT] = pendingCount.toString()
            prefs[Keys.METADATA_RETRY_STRATEGY_VERSION] = strategyVersion
        }
    }
}
