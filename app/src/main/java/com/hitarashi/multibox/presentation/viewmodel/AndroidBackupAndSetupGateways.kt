package com.hitarashi.multibox.presentation.viewmodel

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import com.hitarashi.multibox.R
import com.hitarashi.multibox.data.backup.BackupGateway
import com.hitarashi.multibox.data.backup.BackupManager
import com.hitarashi.multibox.data.backup.model.BackupHistoryEntry
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.BackupTransferProgressUpdate
import com.hitarashi.multibox.data.backup.model.RestorePlan
import com.hitarashi.multibox.data.backup.model.RestoreResult
import com.hitarashi.multibox.data.model.AudioOutputMode
import com.hitarashi.multibox.data.model.isBitPerfectUsbAvailable
import com.hitarashi.multibox.data.preferences.AlbumArtPaletteStyle
import com.hitarashi.multibox.data.service.player.HiFiCapabilityChecker
import com.hitarashi.multibox.shared.presentation.viewmodel.BackupTransferTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupPermissionsGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupPermissionsSnapshot
import com.hitarashi.multibox.utils.AlbumArtCacheManager
import com.hitarashi.multibox.utils.AppLocaleManager
import com.hitarashi.multibox.utils.FolderArtworkSettingsCoordinator
import kotlinx.coroutines.flow.Flow

internal class AndroidBackupGateway(
    private val backupManager: BackupManager
) : BackupGateway {
    override fun getBackupHistory(): Flow<List<BackupHistoryEntry>> =
        backupManager.getBackupHistory()

    override suspend fun export(
        uri: String,
        sections: Set<BackupSection>,
        passphrase: String?,
        onProgress: (BackupTransferProgressUpdate) -> Unit
    ): Result<Unit> =
        backupManager.export(Uri.parse(uri), sections, passphrase, onProgress)

    override suspend fun inspectBackup(
        uri: String,
        passphrase: String?
    ): Result<RestorePlan> =
        backupManager.inspectBackup(Uri.parse(uri), passphrase)

    override suspend fun restore(
        uri: String,
        plan: RestorePlan,
        onProgress: (BackupTransferProgressUpdate) -> Unit
    ): Result<RestoreResult> =
        Result.success(backupManager.restore(Uri.parse(uri), plan, onProgress))

    override fun discardDecryptedBackup(uri: String) {
        backupManager.discardDecryptedBackup(Uri.parse(uri))
    }

    override suspend fun removeBackupHistoryEntry(uri: String) {
        backupManager.removeBackupHistoryEntry(uri)
    }
}

internal class AndroidBackupTransferTextProvider(
    private val context: Context
) : BackupTransferTextProvider {
    override fun invalidBackupFormat(detail: String?): String =
        context.getString(R.string.backup_invalid_format, detail ?: unknownError())

    override fun preparingRestoreTitle(): String =
        context.getString(R.string.backup_progress_preparing_restore)

    override fun startingTaskDetail(): String =
        context.getString(R.string.backup_progress_starting_task)

    override fun restoreCompletedSuccess(): String =
        context.getString(R.string.restore_completed_success)

    override fun restoreCompletedPartialIssues(): String =
        context.getString(R.string.restore_completed_partial_issues)

    override fun restoreCouldNotComplete(error: String?): String =
        context.getString(R.string.restore_could_not_complete, error ?: unknownError())

    override fun restoreFailed(error: String?): String =
        context.getString(R.string.restore_failed_format, error ?: unknownError())

    override fun preparingBackupTitle(): String =
        context.getString(R.string.backup_progress_preparing_backup)

    override fun startingBackupTaskDetail(): String =
        context.getString(R.string.backup_progress_starting_backup_task)

    override fun dataExportedSuccess(): String =
        context.getString(R.string.data_exported_successfully)

    override fun exportFailed(detail: String?): String =
        context.getString(R.string.export_failed_format, detail ?: unknownError())

    override fun dataRestoredSuccess(): String =
        context.getString(R.string.data_restored_successfully)

    override fun restorePartialUnresolved(failedSectionNames: String): String =
        context.getString(R.string.restore_partial_unresolved_format, failedSectionNames)

    override fun unknownError(): String =
        context.getString(R.string.error_unknown)
}

internal class AndroidSetupPermissionsGateway(
    private val context: Context
) : SetupPermissionsGateway {
    override fun checkPermissions(): SetupPermissionsSnapshot {
        val mediaPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

        val requiresNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val notificationsPermissionGranted = if (requiresNotificationPermission) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val alarmsPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        return SetupPermissionsSnapshot(
            mediaPermissionGranted = mediaPermissionGranted,
            notificationsPermissionGranted = notificationsPermissionGranted,
            alarmsPermissionGranted = alarmsPermissionGranted,
            requiresNotificationPermission = requiresNotificationPermission
        )
    }
}

internal class AndroidSettingsPlatformGateway(
    private val context: Context,
    private val colorSchemeProcessor: ColorSchemeProcessor,
    private val folderArtworkSettingsCoordinator: FolderArtworkSettingsCoordinator
) : SettingsPlatformGateway {
    override val pcmFloatOutputSupported: Boolean = HiFiCapabilityChecker.isSupported()
    override val bitPerfectUsbOutputSupported: Boolean =
        AudioOutputMode.isBitPerfectUsbAvailable(pcmFloatSupported = pcmFloatOutputSupported)

    override fun currentLanguageTag(): String = AppLocaleManager.currentLanguageTag(context)

    override fun applyLanguage(normalizedTag: String) {
        AppLocaleManager.applyLanguage(context, normalizedTag)
    }

    override suspend fun getPreviewColorScheme(
        albumArtUri: String,
        paletteStyle: AlbumArtPaletteStyle,
        colorAccuracyLevel: Int
    ): ColorSchemePair? = colorSchemeProcessor.getPreviewColorScheme(
        albumArtUri = albumArtUri,
        paletteStyle = paletteStyle,
        colorAccuracyLevel = colorAccuracyLevel
    )

    override suspend fun setFolderArtworkEnabled(enabled: Boolean) {
        folderArtworkSettingsCoordinator.setEnabled(enabled)
    }

    override fun updateAlbumArtCacheLimitMb(limitMb: Int) {
        AlbumArtCacheManager.configuredCacheLimitMb = limitMb.toLong()
    }

    override fun testCrashMessage(): String =
        context.getString(R.string.dev_test_crash_message)
}
