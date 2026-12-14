package com.hitarashi.multibox.data.backup

import com.hitarashi.multibox.data.backup.format.BackupCrypto
import com.hitarashi.multibox.data.backup.format.BackupEncryptedException
import com.hitarashi.multibox.data.backup.format.BackupFormatDetector
import com.hitarashi.multibox.data.backup.format.BackupReader
import com.hitarashi.multibox.data.backup.format.BackupWrongPassphraseException
import com.hitarashi.multibox.data.backup.format.BackupWriter
import com.hitarashi.multibox.data.backup.history.BackupHistoryRepository
import com.hitarashi.multibox.data.backup.model.BackupHistoryEntry
import com.hitarashi.multibox.data.backup.model.BackupManifest
import com.hitarashi.multibox.data.backup.model.BackupOperationType
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.BackupTransferProgressUpdate
import com.hitarashi.multibox.data.backup.model.BackupValidationResult
import com.hitarashi.multibox.data.backup.model.DeviceInfo
import com.hitarashi.multibox.data.backup.model.RestorePlan
import com.hitarashi.multibox.data.backup.model.RestoreResult
import com.hitarashi.multibox.data.backup.module.BackupModuleHandler
import com.hitarashi.multibox.data.backup.restore.RestoreExecutor
import com.hitarashi.multibox.data.backup.restore.RestorePlanner
import com.hitarashi.multibox.data.backup.validation.BackupFileValidator
import com.hitarashi.multibox.data.backup.validation.ValidationPipeline
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.crypto.AEADBadTagException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Shared JVM/Android implementation of [BackupGateway] built directly on `:core:backup` primitives.
 */
class KmpBackupGateway(
    private val cacheDirPath: String,
    private val openInputStream: (String) -> InputStream?,
    private val fileDisplayMetadata: (String) -> Pair<String, Long> = { uri ->
        val file = File(uri)
        (file.name.ifBlank { "backup.pxpl" }) to file.length()
    },
    private val backupWriter: BackupWriter,
    private val backupReader: BackupReader,
    private val restorePlanner: RestorePlanner,
    private val restoreExecutor: RestoreExecutor,
    private val validationPipeline: ValidationPipeline,
    private val backupHistoryRepository: BackupHistoryRepository,
    private val handlers: Map<BackupSection, BackupModuleHandler>,
    private val appVersion: String = "1.0.0",
    private val appVersionCode: Int = 1,
    private val deviceInfoProvider: () -> DeviceInfo = {
        DeviceInfo(
            manufacturer = System.getProperty("os.name").orEmpty(),
            model = System.getProperty("os.arch").orEmpty(),
            androidVersion = 0
        )
    }
) : BackupGateway {

    private val decryptedBackups = mutableMapOf<String, File>()
    private val decryptedDir: File
        get() = File(cacheDirPath, "backup_dec").apply { mkdirs() }

    override fun getBackupHistory(): Flow<List<BackupHistoryEntry>> =
        backupHistoryRepository.historyFlow

    override suspend fun removeBackupHistoryEntry(uri: String) {
        backupHistoryRepository.removeEntry(uri)
    }

    override fun discardDecryptedBackup(uri: String) {
        val temp = synchronized(decryptedBackups) { decryptedBackups.remove(uri) }
        temp?.let { runCatching { it.delete() } }
    }

    override suspend fun export(
        uri: String,
        sections: Set<BackupSection>,
        passphrase: String?,
        onProgress: (BackupTransferProgressUpdate) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val selectedSections = sections.toList()
            val totalSteps = selectedSections.size + 3
            var step = 0

            reportProgress(
                onProgress, BackupOperationType.EXPORT, ++step, totalSteps,
                "Preparing backup", "Building your selected backup sections."
            )

            val modulePayloads = mutableMapOf<String, String>()
            selectedSections.forEach { section ->
                reportProgress(
                    onProgress, BackupOperationType.EXPORT, ++step, totalSteps,
                    "Collecting ${section.label}", section.description, section
                )
                val handler = handlers[section]
                    ?: throw IllegalStateException("No handler for module ${section.key}")
                modulePayloads[section.key] = handler.export()
            }

            val manifest = BackupManifest(
                schemaVersion = BackupManifest.CURRENT_SCHEMA_VERSION,
                appVersion = appVersion,
                appVersionCode = appVersionCode,
                createdAt = System.currentTimeMillis(),
                deviceInfo = deviceInfoProvider()
            )

            reportProgress(
                onProgress, BackupOperationType.EXPORT, ++step, totalSteps,
                "Packaging backup", "Creating .pxpl archive."
            )

            backupWriter.write(uri, manifest, modulePayloads, passphrase = passphrase).getOrThrow()

            reportProgress(
                onProgress, BackupOperationType.EXPORT, ++step, totalSteps,
                "Backup complete", "Your Multibox backup was created successfully."
            )
        }
    }

    override suspend fun inspectBackup(
        uri: String,
        passphrase: String?
    ): Result<RestorePlan> = withContext(Dispatchers.IO) {
        runCatching {
            val readableUri = resolveReadableUri(uri, passphrase)
            val fileValidation = validationPipeline.validateFile(readableUri)
            val warnings = mutableListOf<String>()
            if (fileValidation is BackupValidationResult.Invalid && fileValidation.fatalErrors.isNotEmpty()) {
                throw IllegalArgumentException(fileValidation.fatalErrors.first().message)
            }
            if (fileValidation is BackupValidationResult.Invalid) {
                warnings.addAll(fileValidation.warnings.map { it.message })
            }

            val plan = restorePlanner.buildRestorePlan(readableUri).getOrThrow()
            val manifestValidation = validationPipeline.validateManifest(plan.manifest)
            warnings.addAll(plan.warnings)
            if (manifestValidation is BackupValidationResult.Invalid) {
                if (manifestValidation.fatalErrors.isNotEmpty()) {
                    throw IllegalArgumentException(manifestValidation.fatalErrors.first().message)
                }
                warnings.addAll(manifestValidation.warnings.map { it.message })
            }

            plan.availableModules.toList().sortedBy { it.key }.forEach { section ->
                val moduleInfo = plan.manifest.modules[section.key]
                if (moduleInfo != null && moduleInfo.sizeBytes > BackupReader.MAX_MODULE_PAYLOAD_BYTES) {
                    warnings.add(
                        "${section.label}: payload is ${moduleInfo.sizeBytes / (1024 * 1024)}MB, " +
                            "so preview validation was skipped to avoid running out of memory."
                    )
                    return@forEach
                }

                val payload = backupReader.readModulePayload(readableUri, section.key).getOrThrow()
                val moduleValidation = validationPipeline.validateModulePayload(
                    section = section,
                    payload = payload,
                    manifest = plan.manifest
                )
                if (moduleValidation is BackupValidationResult.Invalid) {
                    if (moduleValidation.fatalErrors.isNotEmpty()) {
                        throw IllegalArgumentException(
                            "${section.label}: ${moduleValidation.fatalErrors.first().message}"
                        )
                    }
                    warnings.addAll(
                        moduleValidation.warnings.map { warning ->
                            "${section.label}: ${warning.message}"
                        }
                    )
                }
            }

            plan.copy(backupUri = uri, warnings = warnings)
        }
    }

    override suspend fun restore(
        uri: String,
        plan: RestorePlan,
        onProgress: (BackupTransferProgressUpdate) -> Unit
    ): Result<RestoreResult> = withContext(Dispatchers.IO) {
        runCatching {
            val readableUri = try {
                resolveReadableUri(uri, passphrase = null)
            } catch (_: BackupEncryptedException) {
                return@runCatching RestoreResult.TotalFailure(
                    "This backup is encrypted. Inspect it with its password before restoring."
                )
            }

            val fileValidation = validationPipeline.validateFile(readableUri)
            if (fileValidation is BackupValidationResult.Invalid && fileValidation.fatalErrors.isNotEmpty()) {
                discardDecryptedBackup(uri)
                return@runCatching RestoreResult.TotalFailure(
                    "Backup file failed validation: ${fileValidation.fatalErrors.first().message}"
                )
            }

            val result = try {
                restoreExecutor.execute(readableUri, plan, onProgress)
            } finally {
                discardDecryptedBackup(uri)
            }

            if (result is RestoreResult.Success) {
                runCatching {
                    val (displayName, sizeBytes) = fileDisplayMetadata(uri)
                    backupHistoryRepository.addEntry(
                        BackupHistoryEntry(
                            uri = uri,
                            displayName = displayName,
                            createdAt = plan.manifest.createdAt,
                            schemaVersion = plan.manifest.schemaVersion,
                            modules = plan.manifest.modules.keys,
                            sizeBytes = sizeBytes,
                            appVersion = plan.manifest.appVersion
                        )
                    )
                }
            }

            result
        }
    }

    private suspend fun resolveReadableUri(uri: String, passphrase: String?): String {
        val isEncrypted = backupReader.detectFormat(uri).getOrNull() == BackupFormatDetector.Format.PXPL_V4_ENCRYPTED
        if (!isEncrypted) return uri

        synchronized(decryptedBackups) { decryptedBackups[uri] }
            ?.takeIf { it.exists() }
            ?.let { return it.absolutePath }

        if (passphrase == null) throw BackupEncryptedException()

        val temp = File(decryptedDir, "decrypted_${System.currentTimeMillis()}.pxpl")
        try {
            openInputStream(uri)?.use { raw ->
                skipFully(raw, BackupFormatDetector.PXPL_MAGIC_SIZE)
                BackupCrypto.decryptingStream(raw, passphrase).use { decrypted ->
                    temp.outputStream().buffered().use { out ->
                        out.write(BackupFormatDetector.PXPL_MAGIC)
                        copyLimited(decrypted, out, BackupFileValidator.MAX_BACKUP_SIZE_BYTES)
                    }
                }
            } ?: throw IllegalStateException("Unable to open backup file")
        } catch (e: Exception) {
            runCatching { temp.delete() }
            if (e is AEADBadTagException || (e is IOException && e.cause is AEADBadTagException)) {
                throw BackupWrongPassphraseException()
            }
            throw e
        }

        synchronized(decryptedBackups) {
            decryptedBackups.values.forEach { stale -> runCatching { stale.delete() } }
            decryptedBackups.clear()
            decryptedBackups[uri] = temp
        }
        return temp.absolutePath
    }

    private fun copyLimited(input: InputStream, output: OutputStream, maxBytes: Long) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("Decrypted backup exceeds maximum allowed size")
            }
            output.write(buffer, 0, read)
        }
    }

    private fun skipFully(input: InputStream, count: Int) {
        var remaining = count.toLong()
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                if (input.read() == -1) throw IOException("Unexpected EOF skipping backup header")
                remaining--
            }
        }
    }

    private fun reportProgress(
        onProgress: (BackupTransferProgressUpdate) -> Unit,
        operation: BackupOperationType,
        step: Int,
        totalSteps: Int,
        title: String,
        detail: String,
        section: BackupSection? = null
    ) {
        onProgress(
            BackupTransferProgressUpdate(
                operation = operation,
                step = step,
                totalSteps = totalSteps,
                title = title,
                detail = detail,
                section = section
            )
        )
    }
}
