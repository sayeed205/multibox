package com.hitarashi.multibox.data.applemusic

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hitarashi.multibox.core.clients.AppleMusicDeveloperTokenStore
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class TelegramBotBinding(
    val bot: TelegramBotSummary,
    val channels: List<TelegramAssignedChannel>
)

/**
 * Persists the scraped Apple Music MusicKit developer JWT, active Telegram catalog channel ID,
 * and configured bot-to-channel mapping in DataStore Preferences.
 */
@Singleton
class AppleMusicTokenStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : AppleMusicDeveloperTokenStore {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val DEVELOPER_TOKEN = stringPreferencesKey("apple_music_dev_token")
        val DEVELOPER_TOKEN_EXPIRES_AT = longPreferencesKey("apple_music_dev_token_expires_at")
        val TELEGRAM_MUSIC_CHAT_ID = longPreferencesKey("telegram_music_catalog_chat_id")
        val TELEGRAM_MUSIC_CHAT_TITLE = stringPreferencesKey("telegram_music_catalog_chat_title")
        val TELEGRAM_BOT_BINDING_JSON = stringPreferencesKey("telegram_bot_binding_json")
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

    fun observeBotBinding(): Flow<TelegramBotBinding?> =
        dataStore.data.map { prefs ->
            val raw = prefs[Keys.TELEGRAM_BOT_BINDING_JSON]?.takeIf { it.isNotBlank() }
                ?: return@map null
            runCatching { json.decodeFromString<TelegramBotBinding>(raw) }.getOrNull()
        }

    suspend fun saveBotBinding(binding: TelegramBotBinding) {
        val encoded = json.encodeToString(binding)
        dataStore.edit { prefs ->
            prefs[Keys.TELEGRAM_BOT_BINDING_JSON] = encoded
        }
    }

    suspend fun clearBotBinding() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.TELEGRAM_BOT_BINDING_JSON)
        }
    }
}
