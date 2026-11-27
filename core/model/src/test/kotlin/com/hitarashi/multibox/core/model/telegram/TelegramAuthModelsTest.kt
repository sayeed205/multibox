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
}
