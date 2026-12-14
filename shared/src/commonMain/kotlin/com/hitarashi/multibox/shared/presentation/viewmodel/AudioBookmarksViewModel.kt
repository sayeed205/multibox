package com.hitarashi.multibox.shared.presentation.viewmodel

import co.touchlab.kermit.Logger
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.data.database.AudioBookmarkEntity
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.repository.AudioBookmarkRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

open class AudioBookmarksViewModel(
    private val bookmarkRepository: AudioBookmarkRepository,
    private val musicRepository: MusicRepository
) : ViewModel() {
    private val log = Logger.withTag("AudioBookmarksVM")

    val allBookmarks: StateFlow<List<AudioBookmarkEntity>> = bookmarkRepository.getAllBookmarksFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun observeSongs(songIds: List<String>): Flow<List<Song>> =
        musicRepository.getSongsByIds(songIds)

    fun addBookmark(song: Song, title: String, timestampMs: Long) {
        viewModelScope.launch(platformIoDispatcher) {
            val bookmark = AudioBookmarkEntity(
                songId = song.id,
                songTitle = song.title,
                artistName = song.displayArtist,
                albumArtUri = song.albumArtUriString,
                title = title,
                timestampMs = timestampMs
            )
            bookmarkRepository.insertBookmark(bookmark)
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch(platformIoDispatcher) {
            bookmarkRepository.deleteBookmark(id)
        }
    }

    fun deleteBookmarks(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch(platformIoDispatcher) {
            bookmarkRepository.deleteBookmarks(ids)
        }
    }

    /**
     * Re-attaches bookmarks whose song id changed (rescan, or a restore before the library was
     * scanned) to the song's current id.
     */
    fun relinkOrphanedBookmarks() {
        viewModelScope.launch(platformIoDispatcher) {
            runCatching { bookmarkRepository.relinkOrphanedBookmarks() }
                .onFailure { log.w(it) { "Failed to relink orphaned bookmarks" } }
        }
    }

    fun renameBookmark(id: Long, title: String) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return

        viewModelScope.launch(platformIoDispatcher) {
            val bookmark = bookmarkRepository.getBookmarkById(id) ?: return@launch
            bookmarkRepository.insertBookmark(bookmark.copy(title = trimmedTitle))
        }
    }
}
