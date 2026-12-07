package com.hitarashi.multibox.core.model.dsp

import kotlinx.coroutines.flow.Flow

fun interface DspLogger {
    fun logDac(message: String)
}

interface UsbDacPreferences {
    val exclusiveUsbAudioEnabledFlow: Flow<Boolean>
}

interface EqualizerSettingsStore {
    val equalizerEnabledFlow: Flow<Boolean>
    val equalizerPresetFlow: Flow<String>
    val equalizerCustomBandsFlow: Flow<List<Int>>
    val bassBoostEnabledFlow: Flow<Boolean>
    val bassBoostStrengthFlow: Flow<Int>
    val virtualizerEnabledFlow: Flow<Boolean>
    val virtualizerStrengthFlow: Flow<Int>
    val loudnessEnhancerEnabledFlow: Flow<Boolean>
    val loudnessEnhancerStrengthFlow: Flow<Int>

    suspend fun findCustomPresetBandLevels(presetName: String): List<Int>?
}
