package com.hitarashi.multibox.data.applemusic

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the scraped Apple Music MusicKit developer JWT and active Telegram catalog channel ID
 * in DataStore Preferences so restarts reuse valid tokens without hitting music.apple.com on launch.
 */
@Singleton
class AppleMusicTokenStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val DEVELOPER_TOKEN = stringPreferencesKey("apple_music_dev_token")
        val DEVELOPER_TOKEN_EXPIRES_AT = longPreferencesKey("apple_music_dev_token_expires_at")
        val TELEGRAM_MUSIC_CHAT_ID = longPreferencesKey("telegram_music_catalog_chat_id")
        val TELEGRAM_MUSIC_CHAT_TITLE = stringPreferencesKey("telegram_music_catalog_chat_title")
    }

    suspend fun getValidToken(nowMs: Long = System.currentTimeMillis()): String? {
        val prefs = dataStore.data.first()
        val token = prefs[Keys.DEVELOPER_TOKEN]?.takeIf { it.isNotBlank() } ?: return null
        val expiresAt = prefs[Keys.DEVELOPER_TOKEN_EXPIRES_AT] ?: 0L
        return if (expiresAt > nowMs) token else null
    }

    suspend fun saveToken(token: String, expiresAtMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.DEVELOPER_TOKEN] = token
            prefs[Keys.DEVELOPER_TOKEN_EXPIRES_AT] = expiresAtMs
        }
    }

    suspend fun invalidateToken(token: String? = null) {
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
}
