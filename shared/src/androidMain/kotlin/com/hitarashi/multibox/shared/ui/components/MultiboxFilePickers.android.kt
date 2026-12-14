package com.hitarashi.multibox.shared.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext
import java.io.ByteArrayOutputStream

@Composable
actual fun rememberDirectoryPickerLauncher(
    onPicked: (String?) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        currentOnPicked(uri?.toString())
    }
    return { launcher.launch(null) }
}

@Composable
actual fun rememberOpenFilePickerLauncher(
    mimeTypes: List<String>,
    onPicked: (String?) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        currentOnPicked(uri?.toString())
    }
    return {
        val types = if (mimeTypes.isEmpty()) arrayOf("*/*") else mimeTypes.toTypedArray()
        launcher.launch(types)
    }
}

@Composable
actual fun rememberCreateFilePickerLauncher(
    mimeType: String,
    suggestedName: String,
    onPicked: (String?) -> Unit
): () -> Unit {
    val currentOnPicked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(mimeType)
    ) { uri: Uri? ->
        currentOnPicked(uri?.toString())
    }
    return { launcher.launch(suggestedName) }
}

actual suspend fun readPickedFilePayload(
    uriOrPath: String,
    maxBytes: Int
): PickedFilePayload? = withContext(Dispatchers.IO) {
    val context = GlobalContext.getOrNull()?.getOrNull<android.content.Context>() ?: return@withContext null
    val uri = runCatching { Uri.parse(uriOrPath) }.getOrNull() ?: return@withContext null
    val contentResolver = context.contentResolver

    var fileName: String? = null
    var fileSize: Long? = null
    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
            if (nameIndex != -1) fileName = cursor.getString(nameIndex)
            if (sizeIndex != -1 && !cursor.isNull(sizeIndex)) {
                fileSize = cursor.getLong(sizeIndex)
            }
        }
    }
    val mimeType = contentResolver.getType(uri)
    if (fileSize != null && fileSize!! > maxBytes) {
        return@withContext PickedFilePayload(fileName, mimeType, fileSize, null, exceedsLimit = true)
    }
    val bytes = contentResolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream(minOf(DEFAULT_BUFFER_SIZE, maxBytes))
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                return@withContext PickedFilePayload(fileName, mimeType, fileSize, null, exceedsLimit = true)
            }
            output.write(buffer, 0, read)
        }
        output.toByteArray()
    }
    PickedFilePayload(fileName, mimeType, fileSize, bytes, exceedsLimit = false)
}
