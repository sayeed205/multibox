package com.hitarashi.multibox.core.telegram

import java.io.File

internal actual fun telegramFileExists(path: String): Boolean =
    path.isNotBlank() && File(path).exists()

internal actual fun ensureTelegramDirectoryExists(path: String) {
    File(path).mkdirs()
}
