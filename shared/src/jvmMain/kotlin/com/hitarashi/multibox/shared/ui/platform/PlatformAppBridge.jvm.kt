package com.hitarashi.multibox.shared.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import java.awt.Desktop
import java.io.File
import java.net.URI
import javax.sound.sampled.AudioSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

@Composable
actual fun rememberPlatformAppBridge(): PlatformAppBridge = remember { DesktopPlatformAppBridge() }

@Composable
actual fun rememberReduceMotionEnabled(): Boolean = false

private class DesktopPlatformAppBridge : PlatformAppBridge {
    override val versionName: String = "0.0.1"
    override val versionCode: Long = 1L
    override val isDebugBuild: Boolean = true
    override val platformName: String =
        "${System.getProperty("os.name").orEmpty()} ${System.getProperty("os.arch").orEmpty()}".trim()

    override fun openUrl(url: String): Boolean {
        val opened = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url))
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (opened) return true
        return runCatching {
            ProcessBuilder("xdg-open", url).start()
            true
        }.getOrDefault(false)
    }

    override fun shareText(title: String, text: String): Boolean = true

    override suspend fun shareGraphicsLayerImage(
        layer: GraphicsLayer,
        fileName: String,
        text: String,
        chooserTitle: String
    ): Boolean {
        val skiaBitmap = layer.toImageBitmap().asSkiaBitmap()
        val encoded = Image.makeFromBitmap(skiaBitmap).encodeToData(EncodedImageFormat.PNG) ?: return false
        return withContext(Dispatchers.IO) {
            val dir = File(System.getProperty("user.home"), "Pictures/Multibox").apply { mkdirs() }
            val out = File(dir, fileName)
            out.writeBytes(encoded.bytes)
            runCatching {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    Desktop.getDesktop().open(out)
                }
            }
            true
        }
    }

    override fun showToast(message: String) {
        println("[Multibox] $message")
    }

    override fun openSystemEqualizer(): Boolean = false

    override fun openNotificationSettings(): Boolean = false

    override fun openAppSettings(): Boolean = false

    override fun canWriteSystemSettings(): Boolean = false

    override fun isIgnoringBatteryOptimizations(): Boolean = true

    override fun openBatteryOptimizationSettings(): Boolean = false

    override fun openInstallUnknownAppsSettings(): Boolean = false

    override fun openAppUninstall(): Boolean = false

    override fun launchPlatformPrompt(payload: Any?): Boolean = false

    override fun defaultStorageRoots(): List<PlatformStorageRoot> {
        val roots = mutableListOf<PlatformStorageRoot>()
        val home = System.getProperty("user.home")?.let { File(it) }
        if (home != null && home.exists()) {
            roots += PlatformStorageRoot(home.absolutePath, "Home")
            val music = File(home, "Music")
            if (music.exists() && music.isDirectory) {
                roots += PlatformStorageRoot(music.absolutePath, "Music")
            }
        }
        File.listRoots()?.forEach { root ->
            if (root.exists() && roots.none { it.path == root.absolutePath }) {
                roots += PlatformStorageRoot(root.absolutePath, root.absolutePath)
            }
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
                PlatformDirectoryChild(
                    path = child.absolutePath,
                    canonicalPath = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath),
                    name = child.name
                )
            }
            ?.sortedBy { it.name.lowercase() }
            ?.toList()
            ?: emptyList()
    }

    override fun fileSizeIfExists(path: String): Long? {
        val file = File(path)
        return if (file.exists() && file.isFile) file.length() else null
    }

    override suspend fun inspectRuntimeCapabilities(): PlatformRuntimeCapabilities = withContext(Dispatchers.IO) {
        val rt = Runtime.getRuntime()
        val home = File(System.getProperty("user.home") ?: "/")
        val outputs = runCatching {
            AudioSystem.getMixerInfo().map { info ->
                val lower = info.name.lowercase()
                val cat = when {
                    "usb" in lower || "dac" in lower -> PlatformAudioOutputCategory.Usb
                    "bluetooth" in lower || "bluez" in lower -> PlatformAudioOutputCategory.Bluetooth
                    "hdmi" in lower || "spdif" in lower -> PlatformAudioOutputCategory.Digital
                    "headphone" in lower -> PlatformAudioOutputCategory.Wired
                    else -> PlatformAudioOutputCategory.BuiltIn
                }
                PlatformAudioOutputInfo(name = info.name, category = cat)
            }
        }.getOrDefault(emptyList())

        val deviceMap = linkedMapOf(
            "OS" to "${System.getProperty("os.name").orEmpty()} ${System.getProperty("os.version").orEmpty()}".trim(),
            "Architecture" to System.getProperty("os.arch").orEmpty(),
            "Java Runtime" to System.getProperty("java.version").orEmpty(),
            "CPU Cores" to rt.availableProcessors().toString()
        )

        PlatformRuntimeCapabilities(
            deviceInfo = deviceMap,
            outputSampleRate = 48_000,
            outputFramesPerBuffer = 512,
            isLowLatencySupported = false,
            isProAudioSupported = false,
            isPcmFloatSupported = true,
            offloadSupportedFormats = emptyList(),
            outputRoutes = outputs,
            supportedCodecs = listOf(
                PlatformCodecInfo("FFmpeg (Desktop Software)", listOf("audio/flac", "audio/mpeg", "audio/mp4", "audio/ogg", "audio/opus", "audio/wav"), false, 16)
            ),
            totalRamBytes = rt.totalMemory(),
            availableRamBytes = rt.freeMemory(),
            memoryClassMb = (rt.maxMemory() / (1024L * 1024L)).toInt(),
            isLowRamDevice = false,
            isSystemLowMemory = false,
            deviceAvailableBytes = home.usableSpace,
            deviceTotalBytes = home.totalSpace,
            decoderSummaryVersion = "Desktop / JVM + FFmpeg",
            decoderSummaryRenderers = "Java Sound / FFmpeg",
            decoderSummaryCounters = "${outputs.size} audio mixers detected"
        )
    }

    override suspend fun buildDiagnosticsReport(): String {
        val caps = inspectRuntimeCapabilities()
        return buildString {
            appendLine("=== Multibox Desktop Diagnostics ===")
            caps.deviceInfo.forEach { (k, v) -> appendLine("$k: $v") }
            appendLine("Audio mixers: ${caps.outputRoutes.joinToString { it.name }}")
        }
    }
}
