package com.hitarashi.multibox.core.telegram

/**
 * Platform environment parameters required by TDLib and [TelegramCredentialStore].
 */
data class TelegramPlatformConfig(
    val preferencesFilePath: String,
    val tdlibDatabaseDirectory: String,
    val tdlibFilesDirectory: String,
    val deviceModel: String,
    val systemVersion: String
)

internal expect fun telegramFileExists(path: String): Boolean

internal expect fun ensureTelegramDirectoryExists(path: String)
