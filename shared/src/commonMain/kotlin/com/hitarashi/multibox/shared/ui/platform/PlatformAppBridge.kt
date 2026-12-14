package com.hitarashi.multibox.shared.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.layer.GraphicsLayer

@Immutable
data class PlatformStorageRoot(
    val path: String,
    val displayName: String
)

@Immutable
data class PlatformDirectoryChild(
    val path: String,
    val canonicalPath: String,
    val name: String
)

@Immutable
data class PlatformCodecInfo(
    val name: String,
    val supportedTypes: List<String>,
    val isHardwareAccelerated: Boolean,
    val maxSupportedInstances: Int
)

enum class PlatformAudioOutputCategory {
    BuiltIn,
    Bluetooth,
    Usb,
    Wired,
    Digital,
    Other
}

@Immutable
data class PlatformAudioOutputInfo(
    val name: String,
    val category: PlatformAudioOutputCategory
)

@Immutable
data class PlatformRuntimeCapabilities(
    val deviceInfo: Map<String, String> = emptyMap(),
    val outputSampleRate: Int = 48_000,
    val outputFramesPerBuffer: Int = 256,
    val isLowLatencySupported: Boolean = false,
    val isProAudioSupported: Boolean = false,
    val isPcmFloatSupported: Boolean = true,
    val offloadSupportedFormats: List<String> = emptyList(),
    val outputRoutes: List<PlatformAudioOutputInfo> = emptyList(),
    val supportedCodecs: List<PlatformCodecInfo> = emptyList(),
    val totalRamBytes: Long = 0L,
    val availableRamBytes: Long = 0L,
    val memoryClassMb: Int = 256,
    val isLowRamDevice: Boolean = false,
    val isSystemLowMemory: Boolean = false,
    val deviceAvailableBytes: Long = 0L,
    val deviceTotalBytes: Long = 0L,
    val decoderSummaryVersion: String = "Media3 / Multibox",
    val decoderSummaryRenderers: String = "",
    val decoderSummaryCounters: String = ""
)

interface PlatformAppBridge {
    val versionName: String
    val versionCode: Long
    val isDebugBuild: Boolean
    val platformName: String

    fun openUrl(url: String): Boolean
    fun shareText(title: String, text: String): Boolean
    suspend fun shareGraphicsLayerImage(
        layer: GraphicsLayer,
        fileName: String,
        text: String,
        chooserTitle: String
    ): Boolean

    fun showToast(message: String)
    fun openSystemEqualizer(): Boolean
    fun openNotificationSettings(): Boolean
    fun openAppSettings(): Boolean
    fun canWriteSystemSettings(): Boolean
    fun isIgnoringBatteryOptimizations(): Boolean
    fun openBatteryOptimizationSettings(): Boolean
    fun openInstallUnknownAppsSettings(): Boolean
    fun openAppUninstall(): Boolean
    fun launchPlatformPrompt(payload: Any?): Boolean

    fun defaultStorageRoots(): List<PlatformStorageRoot>
    fun listChildDirectories(path: String): List<PlatformDirectoryChild>
    fun fileSizeIfExists(path: String): Long?
    suspend fun inspectRuntimeCapabilities(): PlatformRuntimeCapabilities
    suspend fun buildDiagnosticsReport(): String
}

@Composable
expect fun rememberPlatformAppBridge(): PlatformAppBridge

@Composable
expect fun rememberReduceMotionEnabled(): Boolean
