package com.hitarashi.multibox.data.applemusic

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AppleMusicTokenStoreTest {

    @TempDir
    lateinit var tempDir: File

    private fun newStore(name: String): AppleMusicTokenStore {
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(tempDir, "$name.preferences_pb") }
        )
        return AppleMusicTokenStore(dataStore)
    }

    @Test
    fun `handles missing, blank, expired, valid, and invalidated tokens`() = runTest {
        val store = newStore("tokens")

        assertThat(store.getValidToken(nowMs = 1_000L)).isNull()

        store.saveToken("   ", expiresAtMs = 5_000L)
        assertThat(store.getValidToken(nowMs = 1_000L)).isNull()

        store.saveToken("jwt-1", expiresAtMs = 2_000L)
        assertThat(store.getValidToken(nowMs = 1_500L)).isEqualTo("jwt-1")
        assertThat(store.getValidToken(nowMs = 2_000L)).isNull()
        assertThat(store.getValidToken(nowMs = 2_500L)).isNull()

        // Invalidating a non-matching token preserves the stored token
        store.invalidateToken("different-jwt")
        assertThat(store.getValidToken(nowMs = 1_500L)).isEqualTo("jwt-1")

        // Invalidating matching token removes it
        store.invalidateToken("jwt-1")
        assertThat(store.getValidToken(nowMs = 1_500L)).isNull()

        // Null invalidation removes unconditionally
        store.saveToken("jwt-2", expiresAtMs = 9_000L)
        store.invalidateToken(null)
        assertThat(store.getValidToken(nowMs = 1_000L)).isNull()
    }

    @Test
    fun `persists and retrieves selected Telegram music chat`() = runTest {
        val store = newStore("chat")

        assertThat(store.getSelectedMusicChat()).isNull()

        store.saveSelectedMusicChat(-10099887766L, "Lossless Channel")
        assertThat(store.getSelectedMusicChat()).isEqualTo(-10099887766L to "Lossless Channel")

        assertThat(store.observeBotBinding().first()).isNull()
        val binding = TelegramBotBinding(
            bot = TelegramBotSummary(100L, 100L, "Multibox", "multibox_bot"),
            channels = listOf(TelegramAssignedChannel(-100111L, TelegramChannelPurpose.MUSIC, "Music"))
        )
        store.saveBotBinding(binding)
        assertThat(store.observeBotBinding().first()).isEqualTo(binding)
        store.clearBotBinding()
        assertThat(store.observeBotBinding().first()).isNull()
    }
}
