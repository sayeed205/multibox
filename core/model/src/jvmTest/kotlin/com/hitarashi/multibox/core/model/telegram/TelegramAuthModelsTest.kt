package com.hitarashi.multibox.core.model.telegram

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Test

class TelegramAuthModelsTest {

    @Test
    fun `TelegramSessionUser displayName falls back cleanly across fields`() {
        assertThat(
            TelegramSessionUser(1L, "Ada", "Lovelace", "ada", "+123").displayName
        ).isEqualTo("Ada Lovelace")
        assertThat(
            TelegramSessionUser(1L, "Ada", " ", "ada", "+123").displayName
        ).isEqualTo("Ada")
        assertThat(
            TelegramSessionUser(1L, "", "", "ada", "+123").displayName
        ).isEqualTo("@ada")
        assertThat(
            TelegramSessionUser(1L, "", "", null, "+14155550000").displayName
        ).isEqualTo("+14155550000")
        assertThat(
            TelegramSessionUser(1L, "", "", null, null).displayName
        ).isEqualTo("Telegram User")
    }

    @Test
    fun `TelegramApiCredentials validates positive id and non-blank hash`() {
        assertThat(TelegramApiCredentials(0, "hash").isValid).isFalse()
        assertThat(TelegramApiCredentials(-1, "hash").isValid).isFalse()
        assertThat(TelegramApiCredentials(42, "").isValid).isFalse()
        assertThat(TelegramApiCredentials(42, "   ").isValid).isFalse()
        assertThat(TelegramApiCredentials(42, "hash").isValid).isTrue()
    }

    @Test
    fun `TelegramAuthGateway default resendAuthenticationCode returns failure`() = runBlocking {
        val gateway = object : TelegramAuthGateway {
            override val authState: StateFlow<TelegramAuthState> =
                MutableStateFlow(TelegramAuthState.Initializing)
            override val currentUser: StateFlow<TelegramSessionUser?> = MutableStateFlow(null)
            override val authErrors: SharedFlow<String> = MutableSharedFlow()
            override val hasBuildCredentials: Boolean = false
            override suspend fun ensureInitialized(overrideCredentials: TelegramApiCredentials?) = Unit
            override suspend fun saveRuntimeCredentials(credentials: TelegramApiCredentials) = Result.success(Unit)
            override suspend fun sendPhoneNumber(phoneNumber: String) = Result.success(Unit)
            override suspend fun checkAuthenticationCode(code: String) = Result.success(Unit)
            override suspend fun checkAuthenticationPassword(password: String) = Result.success(Unit)
            override suspend fun logout() = Result.success(Unit)
        }

        val result = gateway.resendAuthenticationCode()
        assertThat(result.isFailure).isTrue()
        assertThat(result.exceptionOrNull()).isInstanceOf(UnsupportedOperationException::class.java)
    }

    @Test
    fun `BotHandshakeConfigParser parses MULTIBOX_CONFIG links, unauthorized, and empty responses`() {
        val connectReply = """
            Tap each one-time request link below to join your Multibox channels.
            • [MUSIC] ALAC Vault: https://t.me/+AbC_123xyz
            • [VIDEO] Video Vault: https://t.me/+DeF_456uvw

            MULTIBOX_CONFIG:{"channels":[{"id":-100111,"purpose":"music","title":"ALAC Vault"},{"id":-100222,"purpose":"video","title":"Video Vault"}]}
        """.trimIndent()

        val parsed = BotHandshakeConfigParser.parseReply(connectReply)!!
        assertThat(parsed.isUnauthorized).isFalse()
        assertThat(parsed.isEmptyChannels).isFalse()
        assertThat(parsed.channels).containsExactly(
            TelegramAssignedChannel(-100111L, TelegramChannelPurpose.MUSIC, "ALAC Vault"),
            TelegramAssignedChannel(-100222L, TelegramChannelPurpose.VIDEO, "Video Vault")
        ).inOrder()
        assertThat(parsed.inviteLinks).containsExactly(
            "https://t.me/+AbC_123xyz",
            "https://t.me/+DeF_456uvw"
        ).inOrder()

        val denied = BotHandshakeConfigParser.parseReply("Access denied.\nShare your ID (42) with admin.")!!
        assertThat(denied.isUnauthorized).isTrue()

        val empty = BotHandshakeConfigParser.parseReply("No channels are registered yet.")!!
        assertThat(empty.isEmptyChannels).isTrue()

        assertThat(BotHandshakeConfigParser.parseReply("   ")).isNull()
        assertThat(BotHandshakeConfigParser.parseReply("random chatter")).isNull()
        assertThat(TelegramChannelPurpose.fromWire("readings")).isEqualTo(TelegramChannelPurpose.READINGS)
        assertThat(TelegramChannelPurpose.fromWire("READINGS")).isEqualTo(TelegramChannelPurpose.READINGS)
        assertThat(TelegramChannelPurpose.fromWire("video")).isEqualTo(TelegramChannelPurpose.VIDEO)
        assertThat(TelegramChannelPurpose.fromWire("audio")).isEqualTo(TelegramChannelPurpose.AUDIO)
        assertThat(TelegramChannelPurpose.fromWire("subtitle")).isEqualTo(TelegramChannelPurpose.SUBTITLE)
        assertThat(TelegramChannelPurpose.fromWire("subs")).isEqualTo(TelegramChannelPurpose.SUBTITLE)
        assertThat(TelegramChannelPurpose.MUSIC.isMusicCatalog).isTrue()
        assertThat(TelegramChannelPurpose.AUDIO.isMusicCatalog).isFalse()
        assertThat(TelegramChannelPurpose.AUDIO.isVideoMediaCatalog).isTrue()
        assertThat(TelegramChannelPurpose.SUBTITLE.isVideoMediaCatalog).isTrue()
        assertThat(TelegramChannelPurpose.fromWire("movie_video")).isEqualTo(TelegramChannelPurpose.MOVIE_VIDEO)
        assertThat(TelegramChannelPurpose.fromWire("show_sub")).isEqualTo(TelegramChannelPurpose.SHOW_SUBTITLE)
        assertThat(TelegramChannelPurpose.fromWire("anime_audio")).isEqualTo(TelegramChannelPurpose.ANIME_AUDIO)
        assertThat(TelegramChannelPurpose.MOVIE_VIDEO.isVideoMediaCatalog).isTrue()
        assertThat(TelegramChannelPurpose.SHOW_SUBTITLE.isVideoMediaCatalog).isTrue()
        assertThat(TelegramChannelPurpose.ANIME_AUDIO.isVideoMediaCatalog).isTrue()
        assertThat(TelegramChannelPurpose.fromWire("other")).isNull()
    }
}
