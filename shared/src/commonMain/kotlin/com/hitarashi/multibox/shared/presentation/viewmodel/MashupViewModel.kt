package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.presentation.viewmodel.DeckState
import com.hitarashi.multibox.presentation.viewmodel.MashupUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

open class MashupViewModel(
    private val musicRepository: MusicRepository,
    private val deckControllerFactory: MashupDeckControllerFactory = NoopMashupDeckControllerFactory
) : ViewModel() {

    private val _uiState = MutableStateFlow(MashupUiState())
    val uiState = _uiState.asStateFlow()

    private val deck1Controller: MashupDeckController = deckControllerFactory.create()
    private val deck2Controller: MashupDeckController = deckControllerFactory.create()

    private var progressJob: Job? = null
    private var deck1PlayObserver: Job? = null
    private var deck2PlayObserver: Job? = null

    init {
        observePlayingStates()
        loadAllSongs()
        startProgressUpdater()
    }

    private fun observePlayingStates() {
        deck1PlayObserver = viewModelScope.launch {
            deck1Controller.isPlaying.collect { playing ->
                updateDeckState(1) { it.copy(isPlaying = playing) }
            }
        }
        deck2PlayObserver = viewModelScope.launch {
            deck2Controller.isPlaying.collect { playing ->
                updateDeckState(2) { it.copy(isPlaying = playing) }
            }
        }
    }

    private fun loadAllSongs() {
        viewModelScope.launch {
            musicRepository.getAudioFiles().collect { songs ->
                _uiState.update { it.copy(allSongs = songs) }
            }
        }
    }

    fun loadSong(deck: Int, song: Song) {
        updateDeckState(deck) { it.copy(song = song) }
        val controller = if (deck == 1) deck1Controller else deck2Controller
        controller.loadSong(song.contentUriString)
        closeSongPicker()
    }

    private fun updateDeckState(deck: Int, update: (DeckState) -> DeckState) {
        if (deck == 1) _uiState.update { it.copy(deck1 = update(it.deck1)) }
        else _uiState.update { it.copy(deck2 = update(it.deck2)) }
    }

    fun playPause(deck: Int) { if (deck == 1) deck1Controller.playPause() else deck2Controller.playPause() }
    fun seek(deck: Int, progress: Float) { if (deck == 1) deck1Controller.seek(progress) else deck2Controller.seek(progress) }
    fun nudge(deck: Int, amountMs: Long) { if (deck == 1) deck1Controller.nudge(amountMs) else deck2Controller.nudge(amountMs) }

    fun setVolume(deck: Int, volume: Float) {
        updateDeckState(deck) { it.copy(volume = volume.coerceIn(0f, 1f)) }
        updateCrossfaderAndVolumes()
    }

    fun onCrossfaderChange(value: Float) {
        _uiState.update { it.copy(crossfaderValue = value) }
        updateCrossfaderAndVolumes()
    }

    fun setSpeed(deck: Int, speed: Float) {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        if (deck == 1) deck1Controller.setSpeed(safeSpeed) else deck2Controller.setSpeed(safeSpeed)
        updateDeckState(deck) { it.copy(speed = safeSpeed) }
    }

    private fun updateCrossfaderAndVolumes() {
        val state = _uiState.value
        val vol1Multiplier = (1f - ((state.crossfaderValue + 1f) / 2f)).coerceIn(0f, 1f)
        val vol2Multiplier = ((state.crossfaderValue + 1f) / 2f).coerceIn(0f, 1f)

        deck1Controller.setDeckVolume(state.deck1.volume * vol1Multiplier)
        deck2Controller.setDeckVolume(state.deck2.volume * vol2Multiplier)
    }

    private fun startProgressUpdater() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                updateDeckState(1) { it.copy(progress = deck1Controller.getProgress()) }
                updateDeckState(2) { it.copy(progress = deck2Controller.getProgress()) }
                delay(100)
            }
        }
    }

    fun openSongPicker(deck: Int) { _uiState.update { it.copy(showSongPickerForDeck = deck) } }
    fun closeSongPicker() { _uiState.update { it.copy(showSongPickerForDeck = null) } }

    override fun onCleared() {
        super.onCleared()
        deck1PlayObserver?.cancel()
        deck2PlayObserver?.cancel()
        deck1Controller.release()
        deck2Controller.release()
        progressJob?.cancel()
    }
}
