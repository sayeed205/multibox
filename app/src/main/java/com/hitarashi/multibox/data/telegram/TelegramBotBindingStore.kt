package com.hitarashi.multibox.data.telegram

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import kotlinx.coroutines.flow.Flow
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

@Singleton
class TelegramBotBindingStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val BOT_BINDING_JSON = stringPreferencesKey("telegram_bot_binding_json")
    }

    fun observeBotBinding(): Flow<TelegramBotBinding?> =
        dataStore.data.map { prefs ->
            val raw = prefs[Keys.BOT_BINDING_JSON]?.takeIf { it.isNotBlank() } ?: return@map null
            runCatching { json.decodeFromString<TelegramBotBinding>(raw) }.getOrNull()
        }

    suspend fun saveBotBinding(binding: TelegramBotBinding) {
        val encoded = json.encodeToString(binding)
        dataStore.edit { prefs ->
            prefs[Keys.BOT_BINDING_JSON] = encoded
        }
    }

    suspend fun clearBotBinding() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.BOT_BINDING_JSON)
        }
    }
}
