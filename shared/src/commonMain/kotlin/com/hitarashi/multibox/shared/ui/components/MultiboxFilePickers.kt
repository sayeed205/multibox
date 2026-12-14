package com.hitarashi.multibox.shared.ui.components

import androidx.compose.runtime.Composable

/**
 * Multiplatform folder picker returning a selected directory path or tree URI string, or null if cancelled.
 */
@Composable
expect fun rememberDirectoryPickerLauncher(
    onPicked: (String?) -> Unit
): () -> Unit

/**
 * Multiplatform file open picker returning a selected file path or content URI string, or null if cancelled.
 */
@Composable
expect fun rememberOpenFilePickerLauncher(
    mimeTypes: List<String> = listOf("*/*"),
    onPicked: (String?) -> Unit
): () -> Unit

data class PickedFilePayload(
    val fileName: String?,
    val mimeType: String?,
    val reportedSizeBytes: Long?,
    val bytes: ByteArray?,
    val exceedsLimit: Boolean = false
)

/**
 * Reads bounded file bytes for a user-picked file path or platform URI.
 */
expect suspend fun readPickedFilePayload(
    uriOrPath: String,
    maxBytes: Int
): PickedFilePayload?

/**
 * Multiplatform file save/create picker returning the target file path or content URI string, or null if cancelled.
 */
@Composable
expect fun rememberCreateFilePickerLauncher(
    mimeType: String = "application/octet-stream",
    suggestedName: String = "multibox_backup.mbx",
    onPicked: (String?) -> Unit
): () -> Unit
