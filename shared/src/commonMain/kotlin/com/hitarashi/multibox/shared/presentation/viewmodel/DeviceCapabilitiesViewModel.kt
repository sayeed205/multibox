package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.data.database.DeviceCapabilitySongRow
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.database.SourceType
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.shared.ui.platform.PlatformAppBridge
import com.hitarashi.multibox.shared.ui.platform.PlatformAudioOutputCategory
import com.hitarashi.multibox.shared.ui.platform.PlatformRuntimeCapabilities
import kotlin.time.TimeSource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class CodecInfo(
    val name: String,
    val supportedTypes: List<String>,
    val isHardwareAccelerated: Boolean,
    val maxSupportedInstances: Int
)

@Immutable
data class AudioOutputInfo(
    val name: String,
    val category: AudioOutputCategory
)

enum class AudioOutputCategory {
    BuiltIn,
    Bluetooth,
    Usb,
    Wired,
    Digital,
    Other
}

@Immutable
data class AudioCapabilities(
    val outputSampleRate: Int,
    val outputFramesPerBuffer: Int,
    val isLowLatencySupported: Boolean,
    val isProAudioSupported: Boolean,
    val isPcmFloatSupported: Boolean,
    val offloadSupportedFormats: List<String>,
    val outputRoutes: List<AudioOutputInfo>,
    val supportedCodecs: List<CodecInfo>
)

@Immutable
data class FormatSupportInfo(
    val label: String,
    val mimeType: String,
    val isDecoderAvailable: Boolean,
    val isHardwareAccelerated: Boolean,
    val isOffloadSupported: Boolean,
    val librarySongCount: Int
)

@Immutable
data class LocalMusicStorageSummary(
    val localSongCount: Int,
    val cloudSongCount: Int,
    val knownLocalFileCount: Int,
    val unavailableLocalFileCount: Int,
    val localMusicBytes: Long,
    val deviceAvailableBytes: Long,
    val deviceTotalBytes: Long
) {
    val deviceUsedBytes: Long
        get() = (deviceTotalBytes - deviceAvailableBytes).coerceAtLeast(0L)

    val localMusicStorageFraction: Float
        get() = if (deviceTotalBytes <= 0L) 0f else {
            (localMusicBytes.toDouble() / deviceTotalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
        }

    val deviceUsedFraction: Float
        get() = if (deviceTotalBytes <= 0L) 0f else {
            (deviceUsedBytes.toDouble() / deviceTotalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
        }
}

@Immutable
data class PlaybackCompatibilitySummary(
    val supportedLibrarySongCount: Int,
    val unsupportedLibrarySongCount: Int,
    val unknownFormatSongCount: Int,
    val unsupportedFormats: List<String>,
    val localHiResSongCount: Int,
    val resampledLocalSongCount: Int,
    val maxLocalSampleRate: Int?,
    val maxLocalBitrate: Int?
)

@Immutable
data class MemorySummary(
    val availableRamBytes: Long,
    val totalRamBytes: Long,
    val memoryClassMb: Int,
    val isLowRamDevice: Boolean,
    val isSystemLowMemory: Boolean
)

@Immutable
data class ExoPlayerInfo(
    val version: String,
    val renderers: String,
    val decoderCounters: String
)

@Immutable
data class ActiveDecoderInfo(
    val name: String,
    val isHardware: Boolean
)

@Immutable
data class DeviceCapabilitiesState(
    val deviceInfo: Map<String, String> = emptyMap(),
    val audioCapabilities: AudioCapabilities? = null,
    val exoPlayerInfo: ExoPlayerInfo? = null,
    val storageSummary: LocalMusicStorageSummary? = null,
    val playbackCompatibility: PlaybackCompatibilitySummary? = null,
    val formatSupport: ImmutableList<FormatSupportInfo> = persistentListOf(),
    val memorySummary: MemorySummary? = null,
    val decoderInfo: ActiveDecoderInfo? = null,
    val isLoading: Boolean = true,
    val isGeneratingReport: Boolean = false,
    val advancedDiagnosticsEnabled: Boolean = false,
    val advancedDiagnosticsExpiresAtEpochMs: Long? = null,
    val performanceReport: String? = null
)

class DeviceCapabilitiesViewModel(
    private val musicDao: MusicDao,
    private val userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _state = MutableStateFlow(DeviceCapabilitiesState())
    val state: StateFlow<DeviceCapabilitiesState> = _state.asStateFlow()

    private val lagMarkers = mutableListOf<String>()
    private var loadedForPlatform: String? = null

    init {
        observeAdvancedDiagnostics()
    }

    fun loadCapabilities(bridge: PlatformAppBridge) {
        if (loadedForPlatform == bridge.platformName && !_state.value.isLoading) return
        loadedForPlatform = bridge.platformName
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val runtime = bridge.inspectRuntimeCapabilities()
                val rows = musicDao.getDeviceCapabilitySongRows()
                val audioCaps = runtime.toAudioCapabilities()
                val storageSummary = buildStorageSummary(rows, runtime, bridge)
                val compatibility = buildCompatibilitySummary(rows, audioCaps)
                val formats = buildFormatSupport(rows, audioCaps)
                val mem = MemorySummary(
                    availableRamBytes = runtime.availableRamBytes,
                    totalRamBytes = runtime.totalRamBytes,
                    memoryClassMb = runtime.memoryClassMb,
                    isLowRamDevice = runtime.isLowRamDevice,
                    isSystemLowMemory = runtime.isSystemLowMemory
                )
                val exo = ExoPlayerInfo(
                    version = runtime.decoderSummaryVersion,
                    renderers = runtime.decoderSummaryRenderers,
                    decoderCounters = runtime.decoderSummaryCounters
                )
                DeviceCapabilitiesState(
                    deviceInfo = runtime.deviceInfo,
                    audioCapabilities = audioCaps,
                    exoPlayerInfo = exo,
                    storageSummary = storageSummary,
                    playbackCompatibility = compatibility,
                    formatSupport = formats.toImmutableList(),
                    memorySummary = mem,
                    decoderInfo = null,
                    isLoading = false,
                    advancedDiagnosticsEnabled = _state.value.advancedDiagnosticsEnabled,
                    advancedDiagnosticsExpiresAtEpochMs = _state.value.advancedDiagnosticsExpiresAtEpochMs,
                    performanceReport = _state.value.performanceReport
                )
            }
            _state.value = loaded
        }
    }

    fun generatePerformanceReport(bridge: PlatformAppBridge) {
        if (_state.value.isGeneratingReport) return
        _state.value = _state.value.copy(isGeneratingReport = true)
        viewModelScope.launch {
            val baseReport = runCatching { bridge.buildDiagnosticsReport() }
                .getOrElse { "Failed to generate report: ${it.message}" }
            val current = _state.value
            val fullReport = buildString {
                appendLine(baseReport)
                current.storageSummary?.let { storage ->
                    appendLine("Library: ${storage.localSongCount} local, ${storage.cloudSongCount} cloud")
                    appendLine("Local size: ${storage.localMusicBytes / (1024L * 1024L)} MB")
                }
                if (lagMarkers.isNotEmpty()) {
                    appendLine("Lag markers: ${lagMarkers.joinToString()}")
                }
            }
            _state.value = _state.value.copy(
                isGeneratingReport = false,
                performanceReport = fullReport
            )
        }
    }

    fun setAdvancedPerformanceDiagnosticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAdvancedPerformanceDiagnosticsEnabled(enabled)
        }
    }

    fun markLagNow() {
        val elapsed = TimeSource.Monotonic.markNow()
        lagMarkers += "Marked at $elapsed"
    }

    private fun observeAdvancedDiagnostics() {
        viewModelScope.launch {
            userPreferencesRepository.disableExpiredAdvancedPerformanceDiagnostics()
            userPreferencesRepository.advancedPerformanceDiagnosticsSettingsFlow.collect { settings ->
                val active = settings.isActive()
                if (!active && settings.enabled) {
                    userPreferencesRepository.disableExpiredAdvancedPerformanceDiagnostics()
                }
                _state.value = _state.value.copy(
                    advancedDiagnosticsEnabled = active,
                    advancedDiagnosticsExpiresAtEpochMs = settings.expiresAtEpochMs.takeIf { active }
                )
            }
        }
    }

    private fun PlatformRuntimeCapabilities.toAudioCapabilities(): AudioCapabilities =
        AudioCapabilities(
            outputSampleRate = outputSampleRate,
            outputFramesPerBuffer = outputFramesPerBuffer,
            isLowLatencySupported = isLowLatencySupported,
            isProAudioSupported = isProAudioSupported,
            isPcmFloatSupported = isPcmFloatSupported,
            offloadSupportedFormats = offloadSupportedFormats,
            outputRoutes = outputRoutes.map {
                AudioOutputInfo(
                    name = it.name,
                    category = when (it.category) {
                        PlatformAudioOutputCategory.BuiltIn -> AudioOutputCategory.BuiltIn
                        PlatformAudioOutputCategory.Bluetooth -> AudioOutputCategory.Bluetooth
                        PlatformAudioOutputCategory.Usb -> AudioOutputCategory.Usb
                        PlatformAudioOutputCategory.Wired -> AudioOutputCategory.Wired
                        PlatformAudioOutputCategory.Digital -> AudioOutputCategory.Digital
                        PlatformAudioOutputCategory.Other -> AudioOutputCategory.Other
                    }
                )
            },
            supportedCodecs = supportedCodecs.map {
                CodecInfo(
                    name = it.name,
                    supportedTypes = it.supportedTypes,
                    isHardwareAccelerated = it.isHardwareAccelerated,
                    maxSupportedInstances = it.maxSupportedInstances
                )
            }
        )

    private fun buildStorageSummary(
        rows: List<DeviceCapabilitySongRow>,
        runtime: PlatformRuntimeCapabilities,
        bridge: PlatformAppBridge
    ): LocalMusicStorageSummary {
        var localCount = 0
        var cloudCount = 0
        var knownLocal = 0
        var unavailableLocal = 0
        var totalLocalBytes = 0L

        rows.forEach { row ->
            if (row.sourceType == SourceType.TELEGRAM) {
                cloudCount++
            } else {
                localCount++
                val size = bridge.fileSizeIfExists(row.filePath)
                if (size != null) {
                    knownLocal++
                    totalLocalBytes += size
                } else {
                    unavailableLocal++
                }
            }
        }

        return LocalMusicStorageSummary(
            localSongCount = localCount,
            cloudSongCount = cloudCount,
            knownLocalFileCount = knownLocal,
            unavailableLocalFileCount = unavailableLocal,
            localMusicBytes = totalLocalBytes,
            deviceAvailableBytes = runtime.deviceAvailableBytes,
            deviceTotalBytes = runtime.deviceTotalBytes
        )
    }

    private fun buildCompatibilitySummary(
        rows: List<DeviceCapabilitySongRow>,
        audioCaps: AudioCapabilities
    ): PlaybackCompatibilitySummary {
        val supportedMimes = audioCaps.supportedCodecs.flatMap { it.supportedTypes }.toSet()
        var supportedCount = 0
        var unsupportedCount = 0
        var unknownCount = 0
        val unsupportedFormats = linkedSetOf<String>()
        var hiResCount = 0
        var resampledCount = 0
        var maxSampleRate: Int? = null
        var maxBitrate: Int? = null

        rows.forEach { row ->
            val mime = normalizeMime(row.mimeType)
            when {
                mime == null -> unknownCount++
                mime in supportedMimes || supportedMimes.isEmpty() || mime.startsWith("audio/") -> supportedCount++
                else -> {
                    unsupportedCount++
                    unsupportedFormats += mime
                }
            }
            val sr = row.sampleRate
            if (sr != null) {
                if (sr > 48_000) hiResCount++
                if (sr != audioCaps.outputSampleRate) resampledCount++
                if (maxSampleRate == null || sr > maxSampleRate) maxSampleRate = sr
            }
            val br = row.bitrate
            if (br != null && (maxBitrate == null || br > maxBitrate)) {
                maxBitrate = br
            }
        }

        return PlaybackCompatibilitySummary(
            supportedLibrarySongCount = supportedCount,
            unsupportedLibrarySongCount = unsupportedCount,
            unknownFormatSongCount = unknownCount,
            unsupportedFormats = unsupportedFormats.toList(),
            localHiResSongCount = hiResCount,
            resampledLocalSongCount = resampledCount,
            maxLocalSampleRate = maxSampleRate,
            maxLocalBitrate = maxBitrate
        )
    }

    private fun buildFormatSupport(
        rows: List<DeviceCapabilitySongRow>,
        audioCaps: AudioCapabilities
    ): List<FormatSupportInfo> {
        val candidates = listOf(
            "FLAC" to "audio/flac",
            "ALAC" to "audio/alac",
            "MP3" to "audio/mpeg",
            "AAC" to "audio/mp4a-latm",
            "Opus" to "audio/opus",
            "Vorbis" to "audio/vorbis",
            "WAV / PCM" to "audio/raw"
        )
        return candidates.map { (label, mime) ->
            val matchingCodecs = audioCaps.supportedCodecs.filter { mime in it.supportedTypes }
            val count = rows.count { normalizeMime(it.mimeType) == mime }
            FormatSupportInfo(
                label = label,
                mimeType = mime,
                isDecoderAvailable = matchingCodecs.isNotEmpty() || audioCaps.supportedCodecs.any { label.lowercase() in it.name.lowercase() },
                isHardwareAccelerated = matchingCodecs.any { it.isHardwareAccelerated },
                isOffloadSupported = audioCaps.offloadSupportedFormats.any { it.equals(label, ignoreCase = true) },
                librarySongCount = count
            )
        }
    }

    private fun normalizeMime(raw: String?): String? {
        val cleaned = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return when (cleaned) {
            "audio/x-flac", "audio/flac" -> "audio/flac"
            "audio/mp4", "audio/aac" -> "audio/mp4a-latm"
            "audio/wav", "audio/x-wav", "audio/l16" -> "audio/raw"
            else -> cleaned
        }
    }
}
