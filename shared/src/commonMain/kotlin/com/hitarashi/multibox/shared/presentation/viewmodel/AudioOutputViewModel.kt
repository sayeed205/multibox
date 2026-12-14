package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputDevice
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputGateway
import kotlinx.coroutines.flow.StateFlow

/** Backs the audio output picker; the routing choice itself lives in [AudioOutputGateway]. */
open class AudioOutputViewModel(
    private val audioOutputGateway: AudioOutputGateway,
) : ViewModel() {

    val outputs: StateFlow<List<AudioOutputDevice>> = audioOutputGateway.outputs

    /** Call while the picker is visible, so the list follows devices connecting or leaving. */
    fun setPickerActive(active: Boolean) {
        if (active) audioOutputGateway.start() else audioOutputGateway.stop()
    }

    fun selectOutput(deviceId: Int) {
        audioOutputGateway.select(deviceId)
    }

    fun openSystemOutputSwitcher() {
        audioOutputGateway.openSystemOutputSwitcher()
    }

    override fun onCleared() {
        audioOutputGateway.stop()
    }
}
