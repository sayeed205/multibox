package com.hitarashi.multibox.shared.ui.platform

import android.app.Activity
import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaCodecList
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberPlatformAppBridge(): PlatformAppBridge {
    val context = LocalContext.current
    return remember(context) { AndroidPlatformAppBridge(context.applicationContext, context) }
}

@Composable
actual fun rememberReduceMotionEnabled(): Boolean {
    val context = LocalContext.current
    val accessibilityManager = remember(context) {
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
    var reduceMotion by remember {
        mutableStateOf(
            readAndroidReduceMotion(context, accessibilityManager)
        )
    }

    DisposableEffect(context, accessibilityManager) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduceMotion = readAndroidReduceMotion(context, accessibilityManager)
            }
        }
        runCatching {
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                observer
            )
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.TRANSITION_ANIMATION_SCALE),
                false,
                observer
            )
        }
        onDispose {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }
    return reduceMotion
}

private fun readAndroidReduceMotion(
    context: Context,
    accessibilityManager: AccessibilityManager?
): Boolean {
    val animatorScale = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    val accessibilityPrefersReduced = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        accessibilityManager?.isEnabled == true && animatorScale == 0f
    } else {
        false
    }
    return animatorScale == 0f || accessibilityPrefersReduced
}

private class AndroidPlatformAppBridge(
    private val appContext: Context,
    private val uiContext: Context
) : PlatformAppBridge {

    private val pkgInfo by lazy {
        runCatching {
            @Suppress("DEPRECATION")
            appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        }.getOrNull()
    }

    override val versionName: String
        get() = pkgInfo?.versionName ?: "0.0.1"

    override val versionCode: Long
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo?.longVersionCode ?: 1L
        } else {
            @Suppress("DEPRECATION")
            pkgInfo?.versionCode?.toLong() ?: 1L
        }

    override val isDebugBuild: Boolean
        get() = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    override val platformName: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    override fun openUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            uiContext.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    override fun shareText(title: String, text: String): Boolean {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { uiContext.startActivity(chooser) }.isSuccess
    }

    override suspend fun shareGraphicsLayerImage(
        layer: GraphicsLayer,
        fileName: String,
        text: String,
        chooserTitle: String
    ): Boolean {
        val captured = layer.toImageBitmap().asAndroidBitmap()
        val uri = withContext(Dispatchers.IO) {
            val bitmap = if (captured.config == Bitmap.Config.HARDWARE) {
                captured.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                captured
            }
            val directory = File(appContext.cacheDir, "recap").apply { mkdirs() }
            val file = File(directory, fileName)
            file.outputStream().use { stream ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) { "PNG encoding failed" }
            }
            FileProvider.getUriForFile(appContext, "${appContext.packageName}.provider", file)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, chooserTitle)
        if (uiContext !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { uiContext.startActivity(chooser) }.isSuccess
    }

    override fun showToast(message: String) {
        Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
    }

    override fun openSystemEqualizer(): Boolean {
        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, appContext.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            uiContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override fun openNotificationSettings(): Boolean {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { uiContext.startActivity(intent); true }.getOrDefault(false)
    }

    override fun openAppSettings(): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", appContext.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { uiContext.startActivity(intent); true }.getOrDefault(false)
    }

    override fun canWriteSystemSettings(): Boolean =
        Settings.System.canWrite(appContext)

    override fun isIgnoringBatteryOptimizations(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        return pm?.isIgnoringBatteryOptimizations(appContext.packageName) ?: true
    }

    override fun openBatteryOptimizationSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pkgIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            "package:${appContext.packageName}".toUri()
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        if (runCatching { uiContext.startActivity(pkgIntent) }.isSuccess) return true
        val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return runCatching { uiContext.startActivity(listIntent); true }.getOrDefault(false)
    }

    override fun openInstallUnknownAppsSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${appContext.packageName}".toUri()
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { uiContext.startActivity(intent); true }.getOrDefault(false)
    }

    override fun openAppUninstall(): Boolean {
        val intent = Intent(
            Intent.ACTION_DELETE,
            "package:${appContext.packageName}".toUri()
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { uiContext.startActivity(intent); true }.getOrDefault(false)
    }

    override fun launchPlatformPrompt(payload: Any?): Boolean {
        val intent = (payload as? Intent) ?: return false
        val copy = Intent(intent).apply {
            if (uiContext !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { uiContext.startActivity(copy); true }.getOrDefault(false)
    }

    override fun defaultStorageRoots(): List<PlatformStorageRoot> {
        val roots = mutableListOf<PlatformStorageRoot>()
        val primary = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        if (primary != null && primary.exists()) {
            roots += PlatformStorageRoot(primary.absolutePath, "Internal Storage")
        }
        val externalFiles = runCatching { appContext.getExternalFilesDirs(null) }.getOrNull().orEmpty()
        externalFiles.drop(1).forEachIndexed { idx, file ->
            val volumeRoot = file?.absolutePath?.substringBefore("/Android/data")?.let { File(it) }
            if (volumeRoot != null && volumeRoot.exists() && roots.none { it.path == volumeRoot.absolutePath }) {
                roots += PlatformStorageRoot(volumeRoot.absolutePath, "External Storage ${idx + 1}")
            }
        }
        if (roots.isEmpty()) {
            val home = appContext.filesDir
            roots += PlatformStorageRoot(home.absolutePath, "App Storage")
        }
        return roots
    }

    override fun listChildDirectories(path: String): List<PlatformDirectoryChild> {
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.asSequence()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.map { child ->
                val canonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                PlatformDirectoryChild(
                    path = child.absolutePath,
                    canonicalPath = canonical,
                    name = child.name
                )
            }
            ?.sortedBy { it.name.lowercase() }
            ?.toList()
            ?: emptyList()
    }

    override fun fileSizeIfExists(path: String): Long? {
        if (path.startsWith("content://")) {
            return runCatching {
                appContext.contentResolver.query(
                    path.toUri(),
                    arrayOf(OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                    } else null
                }
            }.getOrNull()
        }
        val file = File(path)
        return if (file.exists() && file.isFile) file.length() else null
    }

    override suspend fun inspectRuntimeCapabilities(): PlatformRuntimeCapabilities = withContext(Dispatchers.IO) {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

        val outputSampleRate = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 48_000
        val outputFramesPerBuffer = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 256
        val pm = appContext.packageManager
        val isLowLatency = pm.hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY)
        val isProAudio = pm.hasSystemFeature(PackageManager.FEATURE_AUDIO_PRO)

        val devices = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty().map { d ->
                PlatformAudioOutputInfo(
                    name = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Audio Output #${d.id}",
                    category = when (d.type) {
                        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET -> PlatformAudioOutputCategory.Bluetooth
                        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY, AudioDeviceInfo.TYPE_USB_HEADSET -> PlatformAudioOutputCategory.Usb
                        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> PlatformAudioOutputCategory.Wired
                        AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC -> PlatformAudioOutputCategory.Digital
                        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> PlatformAudioOutputCategory.BuiltIn
                        else -> PlatformAudioOutputCategory.Other
                    }
                )
            }
        }.getOrDefault(emptyList())

        val codecs = runCatching {
            MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
                .asSequence()
                .filter { !it.isEncoder }
                .filter { info -> info.supportedTypes.any { it.startsWith("audio/") } }
                .map { info ->
                    val hw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        info.isHardwareAccelerated
                    } else {
                        !info.name.contains("c2.android.", ignoreCase = true) && !info.name.contains("OMX.google.", ignoreCase = true)
                    }
                    val maxInstances = info.supportedTypes.firstOrNull { it.startsWith("audio/") }?.let { mime ->
                        runCatching { info.getCapabilitiesForType(mime).maxSupportedInstances }.getOrDefault(1)
                    } ?: 1
                    PlatformCodecInfo(
                        name = info.name,
                        supportedTypes = info.supportedTypes.filter { it.startsWith("audio/") },
                        isHardwareAccelerated = hw,
                        maxSupportedInstances = maxInstances
                    )
                }
                .toList()
        }.getOrDefault(emptyList())

        val offloadFormats = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                listOf(
                    "MP3" to AudioFormat.ENCODING_MP3,
                    "AAC LC" to AudioFormat.ENCODING_AAC_LC,
                    "Dolby E-AC3" to AudioFormat.ENCODING_E_AC3,
                    "OPUS" to AudioFormat.ENCODING_OPUS
                ).forEach { (label, enc) ->
                    val format = runCatching {
                        AudioFormat.Builder()
                            .setEncoding(enc)
                            .setSampleRate(48_000)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    }.getOrNull()
                    if (format != null && AudioManager.isOffloadedPlaybackSupported(format, android.media.AudioAttributes.Builder().build())) {
                        add(label)
                    }
                }
            }
        }

        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        val statFs = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()

        val deviceMap = linkedMapOf(
            "Device" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "Android Version" to "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            "Supported ABIs" to Build.SUPPORTED_ABIS.joinToString(", "),
            "App Version" to "$versionName ($versionCode)",
            "CPU Cores" to Runtime.getRuntime().availableProcessors().toString()
        )

        PlatformRuntimeCapabilities(
            deviceInfo = deviceMap,
            outputSampleRate = outputSampleRate,
            outputFramesPerBuffer = outputFramesPerBuffer,
            isLowLatencySupported = isLowLatency,
            isProAudioSupported = isProAudio,
            isPcmFloatSupported = true,
            offloadSupportedFormats = offloadFormats,
            outputRoutes = devices,
            supportedCodecs = codecs,
            totalRamBytes = memInfo.totalMem,
            availableRamBytes = memInfo.availMem,
            memoryClassMb = activityManager?.memoryClass ?: 256,
            isLowRamDevice = activityManager?.isLowRamDevice == true,
            isSystemLowMemory = memInfo.lowMemory,
            deviceAvailableBytes = statFs?.availableBytes ?: 0L,
            deviceTotalBytes = statFs?.totalBytes ?: 0L,
            decoderSummaryVersion = "Media3 ExoPlayer (Android)",
            decoderSummaryRenderers = "AudioTrack + FFmpeg / MediaCodec",
            decoderSummaryCounters = "${codecs.size} audio decoders enumerated"
        )
    }

    override suspend fun buildDiagnosticsReport(): String {
        val caps = inspectRuntimeCapabilities()
        return buildString {
            appendLine("=== Multibox Diagnostics Report ===")
            caps.deviceInfo.forEach { (k, v) -> appendLine("$k: $v") }
            appendLine("Sample rate: ${caps.outputSampleRate} Hz")
            appendLine("Frames/buffer: ${caps.outputFramesPerBuffer}")
            appendLine("Low latency: ${caps.isLowLatencySupported}, Pro audio: ${caps.isProAudioSupported}")
            appendLine("Offload formats: ${caps.offloadSupportedFormats.joinToString()}")
            appendLine("Output routes: ${caps.outputRoutes.joinToString { "${it.name} (${it.category})" }}")
            appendLine("Codecs: ${caps.supportedCodecs.size}")
        }
    }
}
