package com.hitarashi.multibox.data.backup.restore

import com.hitarashi.multibox.data.backup.format.BackupArchiveReader
import com.hitarashi.multibox.data.backup.model.BackupManifest
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.ModuleRestoreDetail
import com.hitarashi.multibox.data.backup.model.RestorePlan
import com.hitarashi.multibox.data.backup.module.BackupModuleHandler
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext

class RestorePlanner(
    private val backupReader: BackupArchiveReader,
    private val handlers: Map<BackupSection, BackupModuleHandler>
) {
    /**
     * Reads the backup manifest and builds a RestorePlan showing what modules
     * are available, their sizes, and what will be overwritten.
     */
    suspend fun buildRestorePlan(uriString: String): Result<RestorePlan> = withContext(platformIoDispatcher) {
        runCatching {
            val manifest = backupReader.readManifest(uriString).getOrThrow()

            val availableModules = manifest.modules.keys.mapNotNull { key ->
                BackupSection.fromKey(key)
            }.toSet()

            val moduleDetails = mutableMapOf<BackupSection, ModuleRestoreDetail>()
            availableModules.forEach { section ->
                val info = manifest.modules[section.key]
                moduleDetails[section] = ModuleRestoreDetail(
                    entryCount = info?.entryCount ?: 0,
                    sizeBytes = info?.sizeBytes ?: 0,
                    willOverwrite = true
                )
            }

            val warnings = mutableListOf<String>()
            if (manifest.schemaVersion < BackupManifest.MIN_SUPPORTED_VERSION) {
                warnings.add("This is a legacy backup (v${manifest.schemaVersion}). Some new modules may not be available.")
            }

            RestorePlan(
                manifest = manifest,
                backupUri = uriString,
                availableModules = availableModules,
                selectedModules = availableModules,
                moduleDetails = moduleDetails,
                warnings = warnings
            )
        }
    }
}
