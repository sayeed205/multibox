package com.hitarashi.multibox.data.backup.format

import com.hitarashi.multibox.data.backup.model.BackupManifest
import com.hitarashi.multibox.data.backup.model.BackupModuleInfo
import com.hitarashi.multibox.utils.platformIoDispatcher
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import okio.ByteString.Companion.toByteString

class BackupWriter(
    private val openOutputStream: (String) -> OutputStream?,
    json: Json
) {
    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    suspend fun write(
        uriString: String,
        manifest: BackupManifest,
        modulePayloads: Map<String, String>,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        passphrase: String? = null
    ): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            val totalSteps = modulePayloads.size + 1
            var currentStep = 0

            val modulesInfo = mutableMapOf<String, BackupModuleInfo>()
            val payloadBytes = mutableMapOf<String, ByteArray>()

            modulePayloads.forEach { (key, jsonPayload) ->
                val bytes = jsonPayload.encodeToByteArray()
                payloadBytes[key] = bytes
                modulesInfo[key] = BackupModuleInfo(
                    checksum = "sha256:${bytes.toByteString().sha256().hex()}",
                    entryCount = countJsonArrayEntries(jsonPayload),
                    sizeBytes = bytes.size.toLong()
                )
            }

            val finalManifest = manifest.copy(modules = modulesInfo)
            val manifestJson = backupJson.encodeToString(finalManifest)

            openOutputStream(uriString)?.use { rawOutput ->
                rawOutput.write(BackupFormatDetector.PXPL_MAGIC)

                // With a passphrase, everything after the magic is the
                // encrypted container (header + AES-GCM ciphertext of the ZIP).
                val archiveOutput = if (passphrase != null) {
                    BackupCrypto.encryptingStream(rawOutput, passphrase)
                } else {
                    rawOutput
                }

                ZipOutputStream(archiveOutput).use { zip ->
                    zip.putNextEntry(ZipEntry(BackupManifest.MANIFEST_FILENAME))
                    zip.write(manifestJson.encodeToByteArray())
                    zip.closeEntry()
                    onProgress(++currentStep, totalSteps)

                    payloadBytes.forEach { (key, bytes) ->
                        zip.putNextEntry(ZipEntry("$key.json"))
                        zip.write(bytes)
                        zip.closeEntry()
                        onProgress(++currentStep, totalSteps)
                    }
                }
            } ?: throw IllegalStateException("Unable to open output stream for backup")
        }
    }

    private fun countJsonArrayEntries(rawJson: String): Int {
        return try {
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) {
                backupJson.parseToJsonElement(trimmed).jsonArray.size
            } else {
                1
            }
        } catch (_: Exception) {
            0
        }
    }
}
