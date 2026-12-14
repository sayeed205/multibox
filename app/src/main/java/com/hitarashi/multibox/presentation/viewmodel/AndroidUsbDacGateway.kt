package com.hitarashi.multibox.presentation.viewmodel

import com.hitarashi.multibox.data.service.player.BitPerfectUsbAudioOutputProvider
import com.hitarashi.multibox.data.usb.UsbDacState as NativeUsbDacState
import com.hitarashi.multibox.data.usb.UsbDirectDacManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Exposes [UsbDirectDacManager] and Bit-Perfect USB audio status to `:shared` ViewModels and UI.
 */
class AndroidUsbDacGateway(
    private val usbDirectDacManager: UsbDirectDacManager,
    scope: CoroutineScope
) : UsbDacGateway {

    override val dacState: StateFlow<UsbDacState> = usbDirectDacManager.dacState
        .map { state ->
            when (state) {
                NativeUsbDacState.Idle -> UsbDacState.Idle
                NativeUsbDacState.PermissionRequested -> UsbDacState.PermissionRequested
                is NativeUsbDacState.Connected -> UsbDacState.Connected(
                    deviceName = state.deviceName,
                    sampleRate = state.sampleRate
                )
                is NativeUsbDacState.Error -> UsbDacState.Error(state.message)
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, UsbDacState.Idle)

    override val dacVolumePercent: StateFlow<Int> = usbDirectDacManager.dacVolumePercent
    override val isHardwareUacMode: StateFlow<Boolean> = usbDirectDacManager.isHardwareUacMode
    override val isHardwareVolumeControlActive: StateFlow<Boolean> =
        usbDirectDacManager.isHardwareVolumeControlActive
    override val dacVolumeHudVisible: StateFlow<Boolean> = usbDirectDacManager.dacVolumeHudVisible

    override val bitPerfectUsbStatus: StateFlow<BitPerfectUsbStatus?> =
        BitPerfectUsbAudioOutputProvider.activeStatus
            .map { status ->
                status?.let {
                    BitPerfectUsbStatus(
                        deviceName = it.deviceName,
                        sampleRateHz = it.sampleRateHz,
                        channelCount = it.channelCount,
                        encoding = it.encoding
                    )
                }
            }
            .stateIn(scope, SharingStarted.Eagerly, null)

    override val activeTargetSampleRate: Int
        get() = usbDirectDacManager.activeTargetSampleRate

    override fun setVolumeMode(uacLogarithmic: Boolean) {
        usbDirectDacManager.setVolumeMode(uacLogarithmic)
    }

    override fun setHardwareVolume(percent: Int) {
        usbDirectDacManager.setHardwareVolume(percent)
    }

    override fun adjustVolume(delta: Int) {
        usbDirectDacManager.adjustVolume(delta)
    }

    override fun dismissVolumeHud() {
        usbDirectDacManager.dacVolumeHudVisible.value = false
    }
}
