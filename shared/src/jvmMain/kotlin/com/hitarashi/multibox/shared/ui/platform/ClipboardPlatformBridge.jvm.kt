@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.hitarashi.multibox.shared.ui.platform

import androidx.compose.ui.platform.ClipEntry
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable

internal actual fun plainTextClipEntry(text: String): ClipEntry =
    ClipEntry(StringSelection(text))

internal actual suspend fun ClipEntry.readPlainText(): String? =
    runCatching {
        (nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
    }.getOrNull()
