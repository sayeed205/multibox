package com.hitarashi.multibox.presentation.viewmodel

import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.repository.LyricsSearchResult
import kotlinx.collections.immutable.ImmutableList

sealed interface LyricsSearchUiState {
    object Idle : LyricsSearchUiState
    object Loading : LyricsSearchUiState
    data class PickResult(
        val query: String,
        val results: ImmutableList<LyricsSearchResult>,
        val isSearchingMore: Boolean = false,
        val completedProviders: Int = 0,
        val totalProviders: Int = 0
    ) : LyricsSearchUiState
    data class Success(val lyrics: Lyrics) : LyricsSearchUiState
    data class NotFound(val message: String, val allowManualSearch: Boolean = true) : LyricsSearchUiState
    data class Error(val message: String, val query: String? = null) : LyricsSearchUiState
}
