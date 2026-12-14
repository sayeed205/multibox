package com.hitarashi.multibox.shared.presentation.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface MashupDeckController {
    val isPlaying: StateFlow<Boolean>
    fun loadSong(uriString: String)
    fun playPause()
    fun seek(progress: Float)
    fun setSpeed(speed: Float)
    fun nudge(amountMs: Long)
    fun setDeckVolume(deckVolume: Float)
    fun getProgress(): Float
    fun release()
}

fun interface MashupDeckControllerFactory {
    fun create(): MashupDeckController
}

object NoopMashupDeckControllerFactory : MashupDeckControllerFactory {
    override fun create(): MashupDeckController = object : MashupDeckController {
        private val _isPlaying = MutableStateFlow(false)
        override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()
        override fun loadSong(uriString: String) { _isPlaying.value = false }
        override fun playPause() { _isPlaying.value = !_isPlaying.value }
        override fun seek(progress: Float) = Unit
        override fun setSpeed(speed: Float) = Unit
        override fun nudge(amountMs: Long) = Unit
        override fun setDeckVolume(deckVolume: Float) = Unit
        override fun getProgress(): Float = 0f
        override fun release() { _isPlaying.value = false }
    }
}
