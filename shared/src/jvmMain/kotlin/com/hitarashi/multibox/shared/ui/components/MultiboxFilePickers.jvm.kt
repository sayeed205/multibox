package com.hitarashi.multibox.shared.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import java.io.File
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

@Composable
actual fun rememberDirectoryPickerLauncher(
    onPicked: (String?) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onPicked)
    return {
        scope.launch(Dispatchers.IO) {
            val selected = showSwingChooser(mode = JFileChooser.DIRECTORIES_ONLY, save = false, suggestedName = null)
            currentOnPicked(selected)
        }
    }
}

@Composable
actual fun rememberOpenFilePickerLauncher(
    mimeTypes: List<String>,
    onPicked: (String?) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onPicked)
    return {
        scope.launch(Dispatchers.IO) {
            val selected = showSwingChooser(mode = JFileChooser.FILES_ONLY, save = false, suggestedName = null)
            currentOnPicked(selected)
        }
    }
}

@Composable
actual fun rememberCreateFilePickerLauncher(
    mimeType: String,
    suggestedName: String,
    onPicked: (String?) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onPicked)
    return {
        scope.launch(Dispatchers.IO) {
            val selected = showSwingChooser(mode = JFileChooser.FILES_ONLY, save = true, suggestedName = suggestedName)
            currentOnPicked(selected)
        }
    }
}

private suspend fun showSwingChooser(
    mode: Int,
    save: Boolean,
    suggestedName: String?
): String? = suspendCancellableCoroutine { cont ->
    SwingUtilities.invokeLater {
        val chooser = JFileChooser().apply {
            fileSelectionMode = mode
            if (save && !suggestedName.isNullOrBlank()) {
                selectedFile = File(currentDirectory, suggestedName)
            }
        }
        val result = if (save) chooser.showSaveDialog(null) else chooser.showOpenDialog(null)
        val path = if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile?.absolutePath else null
        if (cont.isActive) {
            cont.resume(path)
        }
    }
}

actual suspend fun readPickedFilePayload(
    uriOrPath: String,
    maxBytes: Int
): PickedFilePayload? = withContext(Dispatchers.IO) {
    val file = File(uriOrPath)
    if (!file.exists() || !file.canRead()) return@withContext null
    val mimeType = runCatching { Files.probeContentType(file.toPath()) }.getOrNull()
    val size = file.length()
    if (size > maxBytes) {
        return@withContext PickedFilePayload(file.name, mimeType, size, null, exceedsLimit = true)
    }
    val bytes = runCatching { file.readBytes() }.getOrNull()
    PickedFilePayload(file.name, mimeType, size, bytes, exceedsLimit = false)
}
