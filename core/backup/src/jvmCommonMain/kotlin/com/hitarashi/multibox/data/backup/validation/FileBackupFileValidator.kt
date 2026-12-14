package com.hitarashi.multibox.data.backup.validation

import com.hitarashi.multibox.data.backup.format.BackupFormatDetector
import com.hitarashi.multibox.data.backup.format.readHeader
import com.hitarashi.multibox.data.backup.model.BackupValidationResult
import com.hitarashi.multibox.data.backup.model.Severity
import com.hitarashi.multibox.data.backup.model.ValidationError
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * Filesystem-backed [BackupFileValidator] for JVM / Desktop KMP targets using standard [File]
 * paths (whereas Android handles SAF content URIs).
 */
class FileBackupFileValidator(
    private val formatDetector: BackupFormatDetector
) : BackupFileValidator {

    override fun validate(uriString: String): BackupValidationResult {
        val errors = mutableListOf<ValidationError>()

        val file = File(uriString)
        if (!file.exists() || !file.isFile) {
            return BackupValidationResult.Invalid(
                errors = listOf(ValidationError(code = "UNREADABLE_FILE", message = "Cannot open backup file."))
            )
        }

        val fileSize = file.length()
        if (fileSize <= 0L) {
            errors.add(ValidationError(code = "EMPTY_FILE", message = "Backup file is empty."))
            return BackupValidationResult.Invalid(errors)
        }
        if (fileSize > BackupFileValidator.MAX_BACKUP_SIZE_BYTES) {
            errors.add(
                ValidationError(
                    code = "FILE_TOO_LARGE",
                    message = "Backup file exceeds maximum allowed size (${fileSize / (1024 * 1024)} MB > 50 MB)."
                )
            )
            return BackupValidationResult.Invalid(errors)
        }

        val header = file.inputStream().use { stream -> formatDetector.readHeader(stream) }
        val format = formatDetector.detect(header)

        if (format == BackupFormatDetector.Format.UNKNOWN) {
            errors.add(
                ValidationError(
                    code = "UNKNOWN_FORMAT",
                    message = "Unrecognized file format. Expected a Multibox backup file (.multibox)."
                )
            )
            return BackupValidationResult.Invalid(errors)
        }

        if (format == BackupFormatDetector.Format.PXPL_V3_ZIP) {
            validateZipBombs(file, fileSize, errors)
        } else if (
            format == BackupFormatDetector.Format.PXPL_V2_GZIP ||
            format == BackupFormatDetector.Format.LEGACY_GZIP
        ) {
            validateGzipStream(file, format, fileSize, errors)
        }

        return if (errors.any { it.severity == Severity.ERROR }) {
            BackupValidationResult.Invalid(errors)
        } else {
            BackupValidationResult.Valid
        }
    }

    private fun validateZipBombs(
        file: File,
        compressedSize: Long,
        errors: MutableList<ValidationError>
    ) {
        try {
            file.inputStream().use { rawStream ->
                val magic = ByteArray(4)
                val read = rawStream.read(magic)
                if (read < 4) {
                    errors.add(ValidationError(code = "CORRUPT_HEADER", message = "Truncated PXPL header."))
                    return
                }
                ZipInputStream(rawStream).use { zis ->
                    var totalDecompressed = 0L
                    var entryCount = 0
                    val buffer = ByteArray(8192)
                    var entry = zis.nextEntry
                    while (entry != null) {
                        entryCount++
                        if (entryCount > 50) {
                            errors.add(
                                ValidationError(
                                    code = "TOO_MANY_ENTRIES",
                                    message = "Archive contains too many entries ($entryCount)."
                                )
                            )
                            return
                        }
                        if (entry.name.contains("..")) {
                            errors.add(
                                ValidationError(
                                    code = "PATH_TRAVERSAL",
                                    message = "Archive contains invalid path entry: ${entry.name}"
                                )
                            )
                            return
                        }
                        var len: Int
                        while (zis.read(buffer).also { len = it } > 0) {
                            totalDecompressed += len
                            if (totalDecompressed > BackupFileValidator.MAX_TOTAL_DECOMPRESSED_BYTES) {
                                errors.add(
                                    ValidationError(
                                        code = "DECOMPRESSED_TOO_LARGE",
                                        message = "Decompressed size exceeds safety limit (${BackupFileValidator.MAX_TOTAL_DECOMPRESSED_BYTES / (1024 * 1024)} MB)."
                                    )
                                )
                                return
                            }
                            if (compressedSize > 0 && totalDecompressed / compressedSize > BackupFileValidator.MAX_ZIP_RATIO) {
                                errors.add(
                                    ValidationError(
                                        code = "ZIP_BOMB_RATIO",
                                        message = "Suspicious compression ratio detected (possible decompression bomb)."
                                    )
                                )
                                return
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        } catch (e: Exception) {
            errors.add(
                ValidationError(
                    code = "ARCHIVE_CORRUPT",
                    message = "Archive integrity check failed: ${e.message}"
                )
            )
        }
    }

    private fun validateGzipStream(
        file: File,
        format: BackupFormatDetector.Format,
        compressedSize: Long,
        errors: MutableList<ValidationError>
    ) {
        try {
            file.inputStream().use { rawStream ->
                if (format == BackupFormatDetector.Format.PXPL_V2_GZIP) {
                    rawStream.skip(4)
                }
                GZIPInputStream(rawStream).use { gis ->
                    val buffer = ByteArray(8192)
                    var totalDecompressed = 0L
                    var len: Int
                    while (gis.read(buffer).also { len = it } > 0) {
                        totalDecompressed += len
                        if (totalDecompressed > BackupFileValidator.MAX_TOTAL_DECOMPRESSED_BYTES) {
                            errors.add(
                                ValidationError(
                                    code = "DECOMPRESSED_TOO_LARGE",
                                    message = "Decompressed backup exceeds safety limit."
                                )
                            )
                            return
                        }
                        if (compressedSize > 0 && totalDecompressed / compressedSize > BackupFileValidator.MAX_ZIP_RATIO) {
                            errors.add(
                                ValidationError(
                                    code = "ZIP_BOMB_RATIO",
                                    message = "Suspicious compression ratio detected."
                                )
                            )
                            return
                        }
                    }
                }
            }
        } catch (e: Exception) {
            errors.add(
                ValidationError(
                    code = "STREAM_CORRUPT",
                    message = "Backup stream integrity check failed: ${e.message}"
                )
            )
        }
    }
}
