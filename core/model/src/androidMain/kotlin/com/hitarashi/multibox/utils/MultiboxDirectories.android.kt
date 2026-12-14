package com.hitarashi.multibox.utils

import android.os.Environment

internal actual fun multiboxDownloadsRootPath(): String =
    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)?.absolutePath.orEmpty()
