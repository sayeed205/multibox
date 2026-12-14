package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.CollagePattern
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.worker.LibrarySyncGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val HOME_OFFLINE_PREVIEW_LIMIT = 12

@Immutable
data class HomeDiscoveryUiState(
    val offlineModeEnabled: Boolean = false,
    val offlineReadySongs: List<Song> = emptyList(),
    val topArtists: List<Artist> = emptyList(),
    val featuredAlbums: List<Album> = emptyList(),
    val collagePattern: CollagePattern = CollagePattern.default,
    val collageAutoRotate: Boolean = false
)

open class HomeDiscoveryViewModel(
    musicRepository: MusicRepository,
    userPreferencesRepository: UserPreferencesRepository,
    private val librarySyncGateway: LibrarySyncGateway
) : ViewModel() {

    val isSyncing: StateFlow<Boolean> = librarySyncGateway.isSyncing
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false
        )

    private val homePrefsFlow = combine(
        userPreferencesRepository.offlineModeEnabledFlow,
        userPreferencesRepository.collagePatternFlow,
        userPreferencesRepository.collageAutoRotateFlow
    ) { offlineEnabled, collagePattern, collageAutoRotate ->
        Triple(offlineEnabled, collagePattern, collageAutoRotate)
    }

    val uiState: StateFlow<HomeDiscoveryUiState> = combine(
        homePrefsFlow,
        musicRepository.getOfflineReadyPreviewSongs(HOME_OFFLINE_PREVIEW_LIMIT),
        musicRepository.getArtists(),
        musicRepository.getAlbums()
    ) { (offlineEnabled, collagePattern, collageAutoRotate), offlineSongs, allArtists, allAlbums ->
        val offlineArtistIds = if (offlineEnabled) {
            offlineSongs.mapTo(HashSet()) { it.artistId }
        } else {
            emptySet()
        }

        val topArtists = allArtists
            .asSequence()
            .filter { artist ->
                !offlineEnabled || artist.id in offlineArtistIds
            }
            .sortedWith(
                compareByDescending<Artist> { !(it.customImageUri ?: it.imageUrl).isNullOrBlank() }
                    .thenByDescending { it.songCount }
            )
            .take(14)
            .toList()

        val featuredAlbums = if (offlineEnabled) {
            val offlineAlbumIds = offlineSongs.mapTo(HashSet()) { it.albumId }
            allAlbums.filter { it.id in offlineAlbumIds }.take(12)
        } else {
            allAlbums.sortedByDescending { it.dateAdded }.take(12)
        }

        HomeDiscoveryUiState(
            offlineModeEnabled = offlineEnabled,
            offlineReadySongs = offlineSongs,
            topArtists = topArtists,
            featuredAlbums = featuredAlbums,
            collagePattern = collagePattern,
            collageAutoRotate = collageAutoRotate
        )
    }
        .conflate()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeDiscoveryUiState()
        )

    fun refreshLibrary() {
        viewModelScope.launch {
            if (isSyncing.value) return@launch
            librarySyncGateway.forceRefresh()
        }
    }
}
