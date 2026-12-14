package com.hitarashi.multibox.presentation.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Kind of local audio output, used for icons and labels in the output picker. */
enum class AudioOutputKind { PhoneSpeaker, Wired, Usb, Bluetooth, HearingAid, Other }

data class AudioOutputDevice(
    val id: Int,
    val name: String,
    val kind: AudioOutputKind,
    /** Where playback is currently heard (explicit choice or the system's route). */
    val isActive: Boolean,
)

interface AudioOutputGateway {
    val outputs: StateFlow<List<AudioOutputDevice>>
    fun start()
    fun stop()
    fun select(deviceId: Int)
    fun openSystemOutputSwitcher() = Unit
}

object NoopAudioOutputGateway : AudioOutputGateway {
    private val _outputs = MutableStateFlow<List<AudioOutputDevice>>(emptyList())
    override val outputs: StateFlow<List<AudioOutputDevice>> = _outputs.asStateFlow()
    override fun start() = Unit
    override fun stop() = Unit
    override fun select(deviceId: Int) = Unit
}
