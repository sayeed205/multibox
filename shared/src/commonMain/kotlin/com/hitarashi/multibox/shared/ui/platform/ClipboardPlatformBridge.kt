package com.hitarashi.multibox.shared.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch

internal expect fun plainTextClipEntry(text: String): ClipEntry

internal expect suspend fun ClipEntry.readPlainText(): String?

@Composable
internal fun rememberCopyTextAction(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) {
        { text ->
            scope.launch {
                clipboard.setClipEntry(plainTextClipEntry(text))
            }
        }
    }
}

@Composable
internal fun rememberPasteTextAction(): (onText: (String) -> Unit) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) {
        { onText ->
            scope.launch {
                val pasted = clipboard.getClipEntry()?.readPlainText()?.trim()
                if (!pasted.isNullOrEmpty()) {
                    onText(pasted)
                }
            }
        }
    }
}
