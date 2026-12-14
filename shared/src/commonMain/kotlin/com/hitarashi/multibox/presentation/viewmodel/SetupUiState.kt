package com.hitarashi.multibox.presentation.viewmodel

import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.backup.model.BackupTransferProgressUpdate
import com.hitarashi.multibox.data.backup.model.RestorePlan
import com.hitarashi.multibox.data.preferences.AppThemeMode
import com.hitarashi.multibox.presentation.components.TelegramBotSetupUiState

data class SetupUiState(
    val mediaPermissionGranted: Boolean = false,
    val notificationsPermissionGranted: Boolean = false,
    val isLoadingDirectories: Boolean = false,
    val blockedDirectories: Set<String> = emptySet(),
    val libraryNavigationMode: String = "tab_row",
    val navBarStyle: String = "default",
    val navBarCornerRadius: Int = 28,
    val externalLyricsEnabled: Boolean = false,
    val alarmsPermissionGranted: Boolean = false,
    val appThemeMode: String = AppThemeMode.DARK,
    val isInspectingBackup: Boolean = false,
    val isRestoringBackup: Boolean = false,
    val restorePlan: RestorePlan? = null,
    val backupTransferProgress: BackupTransferProgressUpdate? = null,
    val telegramAuthState: TelegramAuthState = TelegramAuthState.Initializing,
    val telegramUser: TelegramSessionUser? = null,
    val telegramApiIdInput: String = "",
    val telegramApiHashInput: String = "",
    val telegramPhoneInput: String = "",
    val telegramCodeInput: String = "",
    val telegramPasswordInput: String = "",
    val telegramEditingPhone: Boolean = false,
    val telegramHasBuildCredentials: Boolean = false,
    val telegramIsBusy: Boolean = false,
    val telegramInlineError: String? = null,
    val telegramBot: TelegramBotSetupUiState = TelegramBotSetupUiState(),
    val requiresNotificationPermission: Boolean = true
) {
    val allPermissionsGranted: Boolean
        get() {
            val mediaOk = mediaPermissionGranted
            val notificationsOk = if (requiresNotificationPermission) notificationsPermissionGranted else true
            return mediaOk && notificationsOk
        }

    val telegramAuthenticated: Boolean
        get() = telegramAuthState is TelegramAuthState.Ready

    val telegramBotConfigured: Boolean
        get() = telegramBot.isConfigured

    val allSetupGatesSatisfied: Boolean
        get() = allPermissionsGranted && telegramAuthenticated && telegramBotConfigured
}

sealed interface SetupEvent {
    data class Message(val value: String) : SetupEvent
    data class RestoreCompleted(val message: String) : SetupEvent
}
