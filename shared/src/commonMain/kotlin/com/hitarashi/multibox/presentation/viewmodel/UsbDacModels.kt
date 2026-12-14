package com.hitarashi.multibox.presentation.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface UsbDacState {
    data object Idle : UsbDacState
    data object PermissionRequested : UsbDacState
    data class Connected(
        val deviceName: String,
        val sampleRate: Int = 48_000
    ) : UsbDacState

    data class Error(val message: String) : UsbDacState
}

data class BitPerfectUsbStatus(
    val deviceName: String,
    val sampleRateHz: Int,
    val channelCount: Int,
    val encoding: Int
)

interface UsbDacGateway {
    val dacState: StateFlow<UsbDacState>
    val dacVolumePercent: StateFlow<Int>
    val isHardwareUacMode: StateFlow<Boolean>
    val isHardwareVolumeControlActive: StateFlow<Boolean>
    val dacVolumeHudVisible: StateFlow<Boolean>
    val bitPerfectUsbStatus: StateFlow<BitPerfectUsbStatus?>
    val activeTargetSampleRate: Int

    fun setVolumeMode(uacLogarithmic: Boolean)
    fun setHardwareVolume(percent: Int)
    fun adjustVolume(delta: Int)
    fun dismissVolumeHud()
}

object NoopUsbDacGateway : UsbDacGateway {
    private val _dacState = MutableStateFlow<UsbDacState>(UsbDacState.Idle)
    private val _dacVolumePercent = MutableStateFlow(100)
    private val _isHardwareUacMode = MutableStateFlow(false)
    private val _isHardwareVolumeControlActive = MutableStateFlow(false)
    private val _dacVolumeHudVisible = MutableStateFlow(false)
    private val _bitPerfectUsbStatus = MutableStateFlow<BitPerfectUsbStatus?>(null)

    override val dacState: StateFlow<UsbDacState> = _dacState.asStateFlow()
    override val dacVolumePercent: StateFlow<Int> = _dacVolumePercent.asStateFlow()
    override val isHardwareUacMode: StateFlow<Boolean> = _isHardwareUacMode.asStateFlow()
    override val isHardwareVolumeControlActive: StateFlow<Boolean> = _isHardwareVolumeControlActive.asStateFlow()
    override val dacVolumeHudVisible: StateFlow<Boolean> = _dacVolumeHudVisible.asStateFlow()
    override val bitPerfectUsbStatus: StateFlow<BitPerfectUsbStatus?> = _bitPerfectUsbStatus.asStateFlow()
    override val activeTargetSampleRate: Int = 48_000

    override fun setVolumeMode(uacLogarithmic: Boolean) = Unit
    override fun setHardwareVolume(percent: Int) = Unit
    override fun adjustVolume(delta: Int) = Unit
    override fun dismissVolumeHud() = Unit
}
