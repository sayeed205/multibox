package com.hitarashi.multibox.data.backup.format

import com.hitarashi.multibox.data.backup.model.BackupManifest

interface BackupArchiveReader {
    suspend fun readManifest(uriString: String): Result<BackupManifest>
    suspend fun readModulePayload(uriString: String, moduleKey: String): Result<String>
    suspend fun readAllModulePayloads(uriString: String): Result<Map<String, String>>
    suspend fun detectFormat(uriString: String): Result<BackupFormatDetector.Format>
}
