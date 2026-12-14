package com.hitarashi.multibox.shared.presentation.viewmodel

data class SetupPermissionsSnapshot(
    val mediaPermissionGranted: Boolean = false,
    val notificationsPermissionGranted: Boolean = false,
    val alarmsPermissionGranted: Boolean = false,
    val requiresNotificationPermission: Boolean = true
)

interface SetupPermissionsGateway {
    fun checkPermissions(): SetupPermissionsSnapshot
}

object DesktopSetupPermissionsGateway : SetupPermissionsGateway {
    override fun checkPermissions(): SetupPermissionsSnapshot = SetupPermissionsSnapshot(
        mediaPermissionGranted = true,
        notificationsPermissionGranted = true,
        alarmsPermissionGranted = false,
        requiresNotificationPermission = false
    )
}

interface BackupTransferTextProvider {
    fun invalidBackupFormat(detail: String?): String
    fun preparingRestoreTitle(): String
    fun startingTaskDetail(): String
    fun restoreCompletedSuccess(): String
    fun restoreCompletedPartialIssues(): String
    fun restoreCouldNotComplete(error: String?): String
    fun restoreFailed(error: String?): String
    fun preparingBackupTitle(): String
    fun startingBackupTaskDetail(): String
    fun dataExportedSuccess(): String
    fun exportFailed(detail: String?): String
    fun dataRestoredSuccess(): String
    fun restorePartialUnresolved(failedSectionNames: String): String
    fun unknownError(): String
}

object DefaultBackupTransferTextProvider : BackupTransferTextProvider {
    override fun invalidBackupFormat(detail: String?): String =
        "Invalid backup file: ${detail ?: unknownError()}"

    override fun preparingRestoreTitle(): String = "Preparing restore..."
    override fun startingTaskDetail(): String = "Starting task..."
    override fun restoreCompletedSuccess(): String = "Restore completed successfully."
    override fun restoreCompletedPartialIssues(): String = "Restore completed with some partial issues."
    override fun restoreCouldNotComplete(error: String?): String =
        "Restore could not complete: ${error ?: unknownError()}"

    override fun restoreFailed(error: String?): String =
        "Restore failed: ${error ?: unknownError()}"

    override fun preparingBackupTitle(): String = "Preparing backup..."
    override fun startingBackupTaskDetail(): String = "Starting backup task..."
    override fun dataExportedSuccess(): String = "Data exported successfully."
    override fun exportFailed(detail: String?): String =
        "Export failed: ${detail ?: unknownError()}"

    override fun dataRestoredSuccess(): String = "Data restored successfully."
    override fun restorePartialUnresolved(failedSectionNames: String): String =
        "Partial restore completed; unresolved sections: $failedSectionNames"

    override fun unknownError(): String = "Unknown error"
}
