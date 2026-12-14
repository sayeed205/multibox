package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicGenre
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistSummary
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.AppleHomeDiscoveryBundle
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.CollagePattern
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.worker.LibrarySyncGateway
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class HomeDiscoveryUiState(
    val offlineModeEnabled: Boolean = false,
    val offlineReadySongs: List<Song> = emptyList(),
    val topArtists: List<Artist> = emptyList(),
    val featuredAlbums: List<Album> = emptyList(),
    val chartAlbums: List<AppleMusicAlbumSummary> = emptyList(),
    val chartPlaylists: List<AppleMusicPlaylistSummary> = emptyList(),
    val classicalAlbums: List<AppleMusicAlbumSummary> = emptyList(),
    val genres: List<AppleMusicGenre> = emptyList(),
    val ownedAlbumIds: Set<String> = emptySet(),
    val isLoadingAppleDiscovery: Boolean = false,
    val collagePattern: CollagePattern = CollagePattern.default,
    val collageAutoRotate: Boolean = false
)

open class HomeDiscoveryViewModel(
    private val appleCatalogRepository: AppleCatalogRepository,
    musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val librarySyncGateway: LibrarySyncGateway
) : ViewModel() {

    private val appleBundleState = MutableStateFlow<AppleHomeDiscoveryBundle?>(null)
    private val isLoadingAppleState = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            userPreferencesRepository.offlineModeEnabledFlow
                .distinctUntilChanged()
                .collect { offlineEnabled ->
                    if (!offlineEnabled && appleBundleState.value == null) {
                        refreshAppleDiscovery(forceRefresh = false)
                    }
                }
        }
    }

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
        musicRepository.getAudioFiles(),
        musicRepository.getArtists(),
        musicRepository.getAlbums(),
        combine(appleBundleState, isLoadingAppleState) { bundle, loading -> bundle to loading }
    ) { (offlineEnabled, collagePattern, collageAutoRotate), allSongs, allArtists, allAlbums, (appleBundle, isLoadingApple) ->
        val offlineSongs = allSongs
            .asSequence()
            .filter { it.isPlayableOffline }
            .sortedByDescending { it.dateAdded }
            .take(12)
            .toList()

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

        val visibleApple = if (offlineEnabled) null else appleBundle

        HomeDiscoveryUiState(
            offlineModeEnabled = offlineEnabled,
            offlineReadySongs = offlineSongs,
            topArtists = topArtists,
            featuredAlbums = featuredAlbums,
            chartAlbums = visibleApple?.charts?.albums.orEmpty().take(15),
            chartPlaylists = visibleApple?.charts?.playlists.orEmpty().take(15),
            classicalAlbums = visibleApple?.classicalCharts?.albums.orEmpty().take(15),
            genres = visibleApple?.genres.orEmpty().take(12),
            ownedAlbumIds = visibleApple?.ownedAlbumIds.orEmpty(),
            isLoadingAppleDiscovery = !offlineEnabled && isLoadingApple,
            collagePattern = collagePattern,
            collageAutoRotate = collageAutoRotate
        )
    }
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

    fun refreshAppleDiscovery(forceRefresh: Boolean = true) {
        if (isLoadingAppleState.value) return
        viewModelScope.launch(platformIoDispatcher) {
            isLoadingAppleState.value = true
            try {
                appleBundleState.value = runCatching {
                    appleCatalogRepository.getHomeAppleDiscovery(forceRefresh = forceRefresh)
                }.getOrNull() ?: appleBundleState.value
            } finally {
                isLoadingAppleState.value = false
            }
        }
    }
}
