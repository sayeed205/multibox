package com.hitarashi.multibox.data.backup.format

object BackupLimits {
    const val MAX_MANIFEST_BYTES = 512 * 1024
    const val MAX_MODULE_PAYLOAD_BYTES = 16 * 1024 * 1024
    const val MAX_LEGACY_BACKUP_BYTES = 32 * 1024 * 1024
}
