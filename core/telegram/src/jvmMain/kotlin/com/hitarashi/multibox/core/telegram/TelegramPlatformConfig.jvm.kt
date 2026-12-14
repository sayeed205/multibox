package com.hitarashi.multibox.core.telegram

import java.io.File

fun createJvmTelegramPlatformConfig(
    baseDir: File = File(System.getProperty("user.home") ?: ".", ".multibox")
): TelegramPlatformConfig {
    val tdDbDir = File(baseDir, "tdlib").apply { mkdirs() }
    val tdFilesDir = File(baseDir, "tdlib_files").apply { mkdirs() }
    val prefsDir = File(baseDir, "datastore").apply { mkdirs() }
    val osName = System.getProperty("os.name").orEmpty().ifBlank { "Desktop" }
    val osVersion = System.getProperty("os.version").orEmpty().ifBlank { "1.0" }
    return TelegramPlatformConfig(
        preferencesFilePath = File(prefsDir, "multibox_telegram_credentials.preferences_pb").absolutePath,
        tdlibDatabaseDirectory = tdDbDir.absolutePath,
        tdlibFilesDirectory = tdFilesDir.absolutePath,
        deviceModel = osName,
        systemVersion = osVersion
    )
}
