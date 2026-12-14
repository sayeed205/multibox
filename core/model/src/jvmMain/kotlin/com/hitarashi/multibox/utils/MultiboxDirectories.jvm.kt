package com.hitarashi.multibox.utils

import java.io.File

internal actual fun multiboxDownloadsRootPath(): String =
    File(System.getProperty("user.home") ?: ".", "Downloads").absolutePath
