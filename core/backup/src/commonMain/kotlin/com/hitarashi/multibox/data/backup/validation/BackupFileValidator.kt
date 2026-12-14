package com.hitarashi.multibox.data.backup.validation

import com.hitarashi.multibox.data.backup.model.BackupValidationResult

fun interface BackupFileValidator {
    fun validate(uriString: String): BackupValidationResult

    companion object {
        const val MAX_BACKUP_SIZE_BYTES = 50L * 1024 * 1024
        const val MAX_ZIP_RATIO = 100
        const val MAX_TOTAL_DECOMPRESSED_BYTES = 256L * 1024 * 1024
    }
}
