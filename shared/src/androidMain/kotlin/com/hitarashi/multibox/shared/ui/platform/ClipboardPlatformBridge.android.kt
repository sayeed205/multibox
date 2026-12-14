package com.hitarashi.multibox.shared.ui.platform

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

internal actual fun plainTextClipEntry(text: String): ClipEntry =
    ClipEntry(ClipData.newPlainText("text", text))

internal actual suspend fun ClipEntry.readPlainText(): String? =
    if (clipData.itemCount > 0) clipData.getItemAt(0).text?.toString() else null
