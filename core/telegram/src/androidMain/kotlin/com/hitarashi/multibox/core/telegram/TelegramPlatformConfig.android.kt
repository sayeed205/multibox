package com.hitarashi.multibox.core.telegram

import android.content.Context
import android.os.Build
import java.io.File

fun createAndroidTelegramPlatformConfig(context: Context): TelegramPlatformConfig {
    val appContext = context.applicationContext
    val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
    val model = Build.MODEL?.trim().orEmpty()
    val deviceModel = when {
        model.isBlank() -> "Android"
        manufacturer.isBlank() || model.startsWith(manufacturer, ignoreCase = true) -> model
        else -> "$manufacturer $model"
    }
    return TelegramPlatformConfig(
        preferencesFilePath = File(appContext.filesDir, "datastore/multibox_telegram_credentials.preferences_pb").absolutePath,
        tdlibDatabaseDirectory = File(appContext.filesDir, "tdlib").apply { mkdirs() }.absolutePath,
        tdlibFilesDirectory = File(appContext.filesDir, "tdlib_files").apply { mkdirs() }.absolutePath,
        deviceModel = deviceModel,
        systemVersion = Build.VERSION.RELEASE ?: "Android"
    )
}
