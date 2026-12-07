package com.hitarashi.multibox.data.telegram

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

class TelegramBotBindingStoreTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `persists observes and clears TelegramBotBinding`() = runTest {
        val store = TelegramBotBindingStore(
            PreferenceDataStoreFactory.create(
                produceFile = { File(tempDir, "bot_binding.preferences_pb") }
            )
        )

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
