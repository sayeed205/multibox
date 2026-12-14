package com.hitarashi.multibox.presentation.viewmodel

import com.hitarashi.multibox.data.model.Song

data class DeckState(
    val song: Song? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val volume: Float = 1f,
    val speed: Float = 1f,
    val stemWaveforms: Map<String, List<Int>> = emptyMap()
)

data class MashupUiState(
    val deck1: DeckState = DeckState(),
    val deck2: DeckState = DeckState(),
    val crossfaderValue: Float = 0f,
    val allSongs: List<Song> = emptyList(),
    val showSongPickerForDeck: Int? = null
)
