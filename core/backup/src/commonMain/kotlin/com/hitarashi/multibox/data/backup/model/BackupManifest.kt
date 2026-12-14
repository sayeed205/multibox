package com.hitarashi.multibox.data.backup.model

import kotlin.time.Clock
import kotlinx.serialization.Serializable

@Serializable
data class BackupManifest(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appVersion: String = "",
    val appVersionCode: Int = 0,
    val createdAt: Long = Clock.System.now().toEpochMilliseconds(),
    val deviceInfo: DeviceInfo = DeviceInfo(),
    val modules: Map<String, BackupModuleInfo> = emptyMap()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MIN_SUPPORTED_VERSION = 1
        const val MANIFEST_FILENAME = "manifest.json"
    }
}

@Serializable
data class DeviceInfo(
    val manufacturer: String = "",
    val model: String = "",
    val androidVersion: Int = 0
)

@Serializable
data class BackupModuleInfo(
    val checksum: String = "",
    val entryCount: Int = 0,
    val sizeBytes: Long = 0
)
