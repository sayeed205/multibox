package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkParser
import com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.core.playback.PlaybackRepeatMode
import com.hitarashi.multibox.core.playback.TelegramStreamLocator
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.equalizer.EqualizerManager
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.FolderSource
import com.hitarashi.multibox.data.model.Genre
import com.hitarashi.multibox.data.model.LibraryTabId
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.LyricsSourcePreference
import com.hitarashi.multibox.data.model.MusicFolder
import com.hitarashi.multibox.data.model.PlaybackQueueSnapshot
import com.hitarashi.multibox.data.model.SearchFilterType
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SortOption
import com.hitarashi.multibox.data.model.StorageFilter
import com.hitarashi.multibox.data.model.toLibraryTabIdOrNull
import com.hitarashi.multibox.data.model.windowAroundIndex
import com.hitarashi.multibox.data.preferences.AlbumArtQuality
import com.hitarashi.multibox.data.preferences.CarouselStyle
import com.hitarashi.multibox.data.preferences.FullPlayerLoadingTweaks
import com.hitarashi.multibox.data.preferences.LibraryNavigationMode
import com.hitarashi.multibox.data.preferences.NavBarStyle
import com.hitarashi.multibox.data.preferences.PreviousButtonBehavior
import com.hitarashi.multibox.data.preferences.SwipeToQueueAction
import com.hitarashi.multibox.data.preferences.ThemePreference
import com.hitarashi.multibox.data.preferences.ThemePreferencesRepository
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.preferences.restartsAtPosition
import com.hitarashi.multibox.data.repository.LyricsSearchResult
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.stats.PlaybackStatsRepository
import com.hitarashi.multibox.data.worker.LibrarySyncGateway
import com.hitarashi.multibox.data.worker.SyncProgress
import com.hitarashi.multibox.presentation.viewmodel.ArtworkColorSchemeProvider
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputGateway
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputKind
import com.hitarashi.multibox.presentation.viewmodel.BitPerfectUsbStatus
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import com.hitarashi.multibox.presentation.viewmodel.FullPlayerSlice
import com.hitarashi.multibox.presentation.viewmodel.LyricsSearchUiState
import com.hitarashi.multibox.presentation.viewmodel.NoopUsbDacGateway
import com.hitarashi.multibox.presentation.viewmodel.PlaybackAudioMetadata
import com.hitarashi.multibox.presentation.viewmodel.PlayerConfigSlice
import com.hitarashi.multibox.presentation.viewmodel.PlayerSheetState
import com.hitarashi.multibox.presentation.viewmodel.PlayerUiState
import com.hitarashi.multibox.presentation.viewmodel.StablePlayerState
import com.hitarashi.multibox.presentation.viewmodel.UsbDacGateway
import com.hitarashi.multibox.shared.ui.navigation.PlayerSheetBackCoordinator
import com.hitarashi.multibox.shared.ui.selection.effectiveLibraryStorageFilter
import com.hitarashi.multibox.shared.ui.selection.flattenDistinctGroups
import com.hitarashi.multibox.utils.LyricsUtils
import com.hitarashi.multibox.utils.PlatformLock
import com.hitarashi.multibox.utils.ValidatedLyricsImport
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath

data class LocateScrollRequest(
    val tab: LibraryTabId,
    val index: Int
)

/**
 * Multiplatform player & library coordinator backed by [AudioPlayerEngine] (`DualPlayerEngine` on
 * Android, `MpvAudioPlayerEngine` on Desktop JVM). Drives shared Compose Multiplatform screens
 * (`Home`, `Library`, `Search`, `MiniPlayer`, `FullPlayer`, `Queue`) identically on all targets.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SharedPlayerViewModel(
    private val audioPlayerEngine: AudioPlayerEngine,
    private val musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val audioOutputGateway: AudioOutputGateway,
    val syncGateway: LibrarySyncGateway,
    val listeningStatsTracker: ListeningStatsTracker,
    val dailyMixStateHolder: DailyMixStateHolder,
    val lyricsStateHolder: LyricsStateHolder,
    val queueStateHolder: QueueStateHolder,
    val playlistDismissUndoStateHolder: PlaylistDismissUndoStateHolder,
    val searchStateHolder: SearchStateHolder,
    val libraryStateHolder: LibraryStateHolder,
    val libraryTabsStateHolder: LibraryTabsStateHolder,
    val folderNavigationStateHolder: FolderNavigationStateHolder,
    val multiSelectionStateHolder: MultiSelectionStateHolder,
    val playlistSelectionStateHolder: PlaylistSelectionStateHolder,
    private val equalizerManager: EqualizerManager,
    val telegramDownloadManager: TelegramDownloadManager,
    val appleCatalogRepository: AppleCatalogRepository,
    private val colorSchemeProvider: ArtworkColorSchemeProvider,
    val usbDacGateway: UsbDacGateway = NoopUsbDacGateway
) : ViewModel() {

    val bitPerfectUsbStatus: StateFlow<BitPerfectUsbStatus?> = usbDacGateway.bitPerfectUsbStatus

    private val log = Logger.withTag("SharedPlayerVM")

    private val _stablePlayerState = MutableStateFlow(StablePlayerState())
    val stablePlayerState: StateFlow<StablePlayerState> = _stablePlayerState.asStateFlow()

    private val _playerUiState = MutableStateFlow(PlayerUiState())
    val playerUiState: StateFlow<PlayerUiState> = _playerUiState.asStateFlow()

    val queueFlow: StateFlow<ImmutableList<Song>> = _playerUiState
        .map { it.currentPlaybackQueue }
        .stateIn(viewModelScope, SharingStarted.Eagerly, persistentListOf())

    private val _sheetState = MutableStateFlow(PlayerSheetState.COLLAPSED)
    val sheetState: StateFlow<PlayerSheetState> = _sheetState.asStateFlow()
    val isPlayerSheetExpanded: StateFlow<Boolean> = _sheetState
        .map { it == PlayerSheetState.EXPANDED }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _predictiveBackCollapseFraction = MutableStateFlow(0f)
    val predictiveBackCollapseFraction: StateFlow<Float> = _predictiveBackCollapseFraction.asStateFlow()

    private val _predictiveBackSwipeEdge = MutableStateFlow<Int?>(null)
    val predictiveBackSwipeEdge: StateFlow<Int?> = _predictiveBackSwipeEdge.asStateFlow()

    private val _isQueueSheetVisible = MutableStateFlow(false)
    val isQueueSheetVisible: StateFlow<Boolean> = _isQueueSheetVisible.asStateFlow()

    private val _isMiniPlayerDismissing = MutableStateFlow(false)
    val isMiniPlayerDismissing: StateFlow<Boolean> = _isMiniPlayerDismissing.asStateFlow()

    val playerSheetBackCoordinator = PlayerSheetBackCoordinator()

    private val _currentAlbumColorScheme = MutableStateFlow<ColorSchemePair?>(null)
    val currentAlbumColorScheme: StateFlow<ColorSchemePair?> = _currentAlbumColorScheme.asStateFlow()

    val playerThemePreference: StateFlow<String> = themePreferencesRepository.playerThemePreferenceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePreference.ALBUM_ART)

    val activePlayerColorSchemePair: StateFlow<ColorSchemePair?> = combine(
        currentAlbumColorScheme,
        playerThemePreference
    ) { schemePair, pref ->
        if (pref == ThemePreference.ALBUM_ART) schemePair else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val currentThemedAlbumArtUri: StateFlow<String?> = _stablePlayerState
        .map { it.currentSong?.albumArtUriString }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val currentPositionMs: StateFlow<Long> = audioPlayerEngine.currentPositionMs
    val currentPlaybackPosition: StateFlow<Long> = currentPositionMs

    val liveAudioSpectrumFlow: StateFlow<FloatArray> = equalizerManager.liveSpectrumTap.spectrumFlow
    val liveAudioSpectrumArrayFlow: StateFlow<FloatArray> get() = liveAudioSpectrumFlow
    val lyricsSearchUiState: StateFlow<LyricsSearchUiState> = lyricsStateHolder.searchUiState
    val isTranslatingLyrics: StateFlow<Boolean> = lyricsStateHolder.isTranslatingLyrics

    data class LyricsExportRequest(val suggestedFileName: String, val content: String)

    private val _lyricsExportRequest = MutableSharedFlow<LyricsExportRequest>(extraBufferCapacity = 1)
    val lyricsExportRequest: SharedFlow<LyricsExportRequest> = _lyricsExportRequest.asSharedFlow()

    private val _albumNavigationRequests = MutableSharedFlow<Pair<Long, String?>>(extraBufferCapacity = 2)
    val albumNavigationRequests: SharedFlow<Pair<Long, String?>> = _albumNavigationRequests.asSharedFlow()

    private val _artistNavigationRequests = MutableSharedFlow<Long>(extraBufferCapacity = 2)
    val artistNavigationRequests: SharedFlow<Long> = _artistNavigationRequests.asSharedFlow()

    private val _searchNavDoubleTapEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val searchNavDoubleTapEvents: SharedFlow<Unit> = _searchNavDoubleTapEvents.asSharedFlow()
    private var pendingSearchFocus = false

    private val _isImmersiveTemporarilyDisabled = MutableStateFlow(false)

    val previousButtonBehavior: StateFlow<PreviousButtonBehavior> = userPreferencesRepository.previousButtonBehaviorFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PreviousButtonBehavior.DEFAULT)

    private val _activeTimerDurationMinutes = MutableStateFlow<Int?>(null)
    val activeTimerDurationMinutes: StateFlow<Int?> = _activeTimerDurationMinutes.asStateFlow()

    private val _activeTimerValueDisplay = MutableStateFlow<String?>(null)
    val activeTimerValueDisplay: StateFlow<String?> = _activeTimerValueDisplay.asStateFlow()

    private val _isEndOfTrackTimerActive = MutableStateFlow(false)
    val isEndOfTrackTimerActive: StateFlow<Boolean> = _isEndOfTrackTimerActive.asStateFlow()

    private val _playCount = MutableStateFlow(1f)
    val playCount: StateFlow<Float> = _playCount.asStateFlow()

    private var sleepTimerJob: Job? = null
    private var queueUndoDismissJob: Job? = null
    private var endOfTrackArmedSongId: String? = null
    private var countedPlaysRemaining: Int = 0
    private var countedPlayLastSongId: String? = null

    val allSongs: StateFlow<ImmutableList<Song>> = libraryStateHolder.allSongs
    val albums: StateFlow<ImmutableList<Album>> = libraryStateHolder.albums
    val artists: StateFlow<ImmutableList<Artist>> = libraryStateHolder.artists
    val genres: StateFlow<ImmutableList<Genre>> = libraryStateHolder.genres
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), persistentListOf())
    private val loadedGenres: StateFlow<ImmutableList<Genre>?> = libraryStateHolder.genres
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val currentGenreSortOption: StateFlow<SortOption> = libraryStateHolder.currentGenreSortOption
    val libraryGenres: StateFlow<LibraryGenresState?> =
        combine(loadedGenres, currentGenreSortOption) { genres, sortOption ->
            genres?.let {
                LibraryGenresState(
                    genres = sortGenresList(it, sortOption).toImmutableList(),
                    sortOption = sortOption
                )
            }
        }
            .flowOn(kotlinx.coroutines.Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val musicFolders: StateFlow<ImmutableList<MusicFolder>> = libraryStateHolder.musicFolders
    val dailyMixSongs: StateFlow<ImmutableList<Song>> = dailyMixStateHolder.dailyMixSongs
    val yourMixSongs: StateFlow<ImmutableList<Song>> = dailyMixStateHolder.yourMixSongs
    val onlineSearchState: StateFlow<AppleMusicOnlineSearchUiState> = searchStateHolder.onlineSearchState
    val searchQuery: String get() = _playerUiState.value.searchQuery
    val customGenres: StateFlow<Set<String>> = userPreferencesRepository.customGenresFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())
    val customGenreIcons: StateFlow<Map<String, Int>> = userPreferencesRepository.customGenreIconsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    val isGenreGridView: StateFlow<Boolean> = userPreferencesRepository.isGenreGridViewFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val isSyncing: StateFlow<Boolean> = syncGateway.isSyncing
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val syncProgress: StateFlow<SyncProgress> = syncGateway.syncProgress
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SyncProgress())

    val downloadsUiState: StateFlow<com.hitarashi.multibox.shared.ui.components.OfflineDownloadsUiState> =
        combine(
            appleCatalogRepository.observeDownloadedCatalogTracks(),
            telegramDownloadManager.downloadStates
        ) { tracks, downloadStates ->
            val missingActiveIds = if (downloadStates.isEmpty()) {
                emptyList()
            } else {
                val presentIds = tracks.mapTo(HashSet(tracks.size)) { it.appleTrackId }
                downloadStates.keys.map { it.appleTrackId }.filterNot { it in presentIds }
            }
            val tracksWithActiveMetadata = if (missingActiveIds.isEmpty()) {
                tracks
            } else {
                val activeMetadata = appleCatalogRepository.getTrackMetadataMap(missingActiveIds)
                tracks + missingActiveIds.distinct().map { id ->
                    com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants(
                        appleTrackId = id,
                        metadata = activeMetadata[id],
                        variants = emptyList(),
                        preferredVariant = null
                    )
                }
            }
            com.hitarashi.multibox.shared.ui.components.buildOfflineDownloadsUiState(
                tracks = tracksWithActiveMetadata,
                downloadStates = downloadStates
            )
        }
            .flowOn(kotlinx.coroutines.Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = com.hitarashi.multibox.shared.ui.components.OfflineDownloadsUiState()
            )

    private val defaultLibraryTabs: ImmutableList<String> = persistentListOf(
        LibraryTabId.SONGS.storageKey,
        LibraryTabId.ALBUMS.storageKey,
        LibraryTabId.ARTISTS.storageKey,
        LibraryTabId.PLAYLISTS.storageKey,
        LibraryTabId.LIKED.storageKey,
        LibraryTabId.GENRES.storageKey
    )

    val libraryTabsFlow: StateFlow<ImmutableList<String>> = userPreferencesRepository.libraryTabsOrderFlow
        .map { orderJson ->
            if (orderJson != null) {
                runCatching {
                    Json.decodeFromString<List<String>>(orderJson)
                        .filterNot { it == LibraryTabId.FOLDERS.storageKey }
                        .toImmutableList()
                        .ifEmpty { defaultLibraryTabs }
                }.getOrElse { defaultLibraryTabs }
            } else {
                defaultLibraryTabs
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), defaultLibraryTabs)

    val lastLibraryTabIndexFlow: StateFlow<Int> = userPreferencesRepository.lastLibraryTabIndexFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val libraryNavigationMode: StateFlow<String> = userPreferencesRepository.libraryNavigationModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryNavigationMode.TAB_ROW)

    private val _loadedTabs = MutableStateFlow(emptySet<String>())
    private val _currentLibraryTabId = MutableStateFlow(LibraryTabId.SONGS)
    val currentLibraryTabId: StateFlow<LibraryTabId> = _currentLibraryTabId.asStateFlow()

    private val _isSortingSheetVisible = MutableStateFlow(false)
    val isSortingSheetVisible: StateFlow<Boolean> = _isSortingSheetVisible.asStateFlow()

    val availableSortOptions: StateFlow<List<SortOption>> = currentLibraryTabId
        .map { tabId ->
            when (tabId) {
                LibraryTabId.SONGS -> SortOption.SONGS
                LibraryTabId.ALBUMS -> SortOption.ALBUMS
                LibraryTabId.ARTISTS -> SortOption.ARTISTS
                LibraryTabId.PLAYLISTS -> SortOption.PLAYLISTS
                LibraryTabId.FOLDERS -> SortOption.FOLDERS
                LibraryTabId.LIKED -> SortOption.LIKED
                LibraryTabId.GENRES -> SortOption.GENRES
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SortOption.SONGS)

    val favoriteSongIds: StateFlow<Set<String>> = musicRepository.getFavoriteSongIdsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val isCurrentSongFavorite: StateFlow<Boolean> = combine(
        stablePlayerState.map { it.currentSong?.id }.distinctUntilChanged(),
        favoriteSongIds
    ) { currentId, favIds ->
        currentId != null && currentId in favIds
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _scrollToIndexEvent = MutableSharedFlow<LocateScrollRequest>(extraBufferCapacity = 1)
    val scrollToIndexEvent: SharedFlow<LocateScrollRequest> = _scrollToIndexEvent.asSharedFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    val isDspEffectsActive: StateFlow<Boolean> = equalizerManager.settings
        .map { it.anyEnabled }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val offlineModeEnabled: StateFlow<Boolean> = userPreferencesRepository.offlineModeEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val navBarCompactMode: StateFlow<Boolean> = userPreferencesRepository.navBarCompactModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val navBarStyle: StateFlow<String> = userPreferencesRepository.navBarStyleFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, NavBarStyle.DEFAULT)

    val navBarCornerRadius: StateFlow<Int> = userPreferencesRepository.navBarCornerRadiusFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 32)

    private val playerConfigSlicePart1 = combine(
        userPreferencesRepository.navBarCornerRadiusFlow,
        userPreferencesRepository.navBarStyleFlow,
        userPreferencesRepository.carouselStyleFlow,
        userPreferencesRepository.fullPlayerLoadingTweaksFlow,
        userPreferencesRepository.tapBackgroundClosesPlayerFlow
    ) { radius, style, carousel, tweaks, tapClose ->
        PlayerConfigSlice(
            navBarCornerRadius = radius,
            navBarStyle = style,
            carouselStyle = carousel,
            fullPlayerLoadingTweaks = tweaks,
            tapBackgroundClosesPlayer = tapClose
        )
    }

    val playerConfigSlice: StateFlow<PlayerConfigSlice> = combine(
        playerConfigSlicePart1,
        userPreferencesRepository.useSmoothCornersFlow,
        themePreferencesRepository.playerThemePreferenceFlow,
        userPreferencesRepository.miniPlayerSwipeToSkipFlow
    ) { part1, smoothCorners, themePref, swipeToSkip ->
        part1.copy(
            useSmoothCorners = smoothCorners,
            playerThemePreference = themePref,
            miniPlayerSwipeToSkip = swipeToSkip
        )
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlayerConfigSlice())

    private val currentSongArtistsFlow: Flow<ImmutableList<Artist>> = _stablePlayerState
        .map { it.currentSong?.id?.toLongOrNull() }
        .distinctUntilChanged()
        .flatMapLatest { songId ->
            if (songId == null || songId == 0L) {
                flowOf(persistentListOf())
            } else {
                musicRepository.getArtistsForSong(songId).map { it.toImmutableList() }
            }
        }

    private val bluetoothDeviceFlow: Flow<Pair<Boolean, String?>> = audioOutputGateway.outputs
        .map { outputs ->
            val bt = outputs.firstOrNull { it.isActive && it.kind == AudioOutputKind.Bluetooth }
            (bt != null) to bt?.name
        }
        .distinctUntilChanged()

    private val _playbackAudioMetadata = MutableStateFlow(PlaybackAudioMetadata())

    private val fullPlayerSlicePart1 = combine(
        currentSongArtistsFlow,
        lyricsStateHolder.currentSongSyncOffset,
        userPreferencesRepository.albumArtQualityFlow,
        userPreferencesRepository.showPlayerFileInfoFlow,
        userPreferencesRepository.immersiveLyricsEnabledFlow
    ) { artists, syncOffset, artQuality, showFileInfo, immersive ->
        FullPlayerSlice(
            currentSongArtists = artists,
            lyricsSyncOffset = syncOffset,
            albumArtQuality = artQuality,
            showPlayerFileInfo = showFileInfo,
            immersiveLyricsEnabled = immersive
        )
    }

    val fullPlayerSlice: StateFlow<FullPlayerSlice> = combine(
        fullPlayerSlicePart1,
        userPreferencesRepository.immersiveLyricsTimeoutFlow,
        _isImmersiveTemporarilyDisabled,
        bluetoothDeviceFlow,
        _playbackAudioMetadata
    ) { part1, timeout, immersiveDisabled, bt, audioMeta ->
        part1.copy(
            audioMetadata = audioMeta,
            immersiveLyricsTimeout = timeout,
            isImmersiveTemporarilyDisabled = immersiveDisabled,
            isBluetoothEnabled = bt.first,
            bluetoothName = bt.second
        )
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FullPlayerSlice())

    val swipeToQueueAction: StateFlow<SwipeToQueueAction> = userPreferencesRepository.swipeToQueueActionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SwipeToQueueAction.DEFAULT)

    val playbackHistory: StateFlow<List<PlaybackStatsRepository.PlaybackHistoryEntry>> =
        listeningStatsTracker.playbackHistory

    val homeMixPreviewSongs: StateFlow<ImmutableList<Song>> =
        musicRepository.getHomeMixPreviewSongs(24)
            .map { it.toImmutableList() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), persistentListOf())

    private val _selectedSongForInfo = MutableStateFlow<Song?>(null)
    val selectedSongForInfo: StateFlow<Song?> = _selectedSongForInfo.asStateFlow()

    private val albumSchemeLock = PlatformLock()
    private val albumSchemeFlows = LinkedHashMap<String, MutableStateFlow<ColorSchemePair?>>()
    private val albumSchemeCache = LinkedHashMap<String, ColorSchemePair>()
    private val albumSchemeInFlight = HashMap<String, Job>()
    private val albumSchemeSemaphore = Semaphore(4)
    private val emptyAlbumSchemeFlow = MutableStateFlow<ColorSchemePair?>(null).asStateFlow()

    private var lastTrackedSongId: String? = null
    private var lastTrackedIsPlaying: Boolean = false
    private var lastLyricsRequestedSongId: String? = null

    init {
        libraryStateHolder.initialize(viewModelScope)
        searchStateHolder.initialize(viewModelScope)
        dailyMixStateHolder.initialize(viewModelScope)
        listeningStatsTracker.initialize(viewModelScope)
        lyricsStateHolder.initialize(
            coroutineScope = viewModelScope,
            callback = object : LyricsLoadCallback {
                override fun onLoadingStarted(songId: String) {
                    if (_stablePlayerState.value.currentSong?.id == songId) {
                        _stablePlayerState.update { it.copy(isLoadingLyrics = true) }
                    }
                }

                override fun onLyricsLoaded(songId: String, lyrics: Lyrics?) {
                    if (_stablePlayerState.value.currentSong?.id == songId) {
                        _stablePlayerState.update { it.copy(isLoadingLyrics = false, lyrics = lyrics) }
                    }
                }
            },
            stablePlayerState = stablePlayerState
        )

        observeEngineState()
        observeLibraryState()
        observeSearchState()
        observeSyncState()
        observeLyricsUpdates()
        viewModelScope.launch {
            _stablePlayerState
                .map { state -> state.currentSong?.let { it.id to it.contentUriString } }
                .distinctUntilChanged()
                .collect { entry ->
                    val (rawId, uri) = entry ?: return@collect
                    val songId = rawId.toLongOrNull()?.takeIf { it < 0L } ?: return@collect
                    val ref = TelegramStreamLocator.parse(uri) ?: return@collect
                    appleCatalogRepository.ensureSongArtistsHydrated(
                        songId = songId,
                        chatId = ref.chatId,
                        messageId = ref.messageId
                    )
                }
        }
        dailyMixStateHolder.loadPersistedDailyMix()
        dailyMixStateHolder.checkAndUpdateIfNeeded(musicRepository.getFavoriteSongIdsFlow())
    }

    private fun observeEngineState() {
        viewModelScope.launch {
            audioPlayerEngine.state.collect { snapshot ->
                val prevSong = _stablePlayerState.value.currentSong
                val nextSong = snapshot.currentSong
                _stablePlayerState.update { current ->
                    current.copy(
                        currentSong = nextSong,
                        currentMediaItemIndex = snapshot.currentQueueIndex,
                        isPlaying = snapshot.isPlaying,
                        playWhenReady = snapshot.playWhenReady,
                        totalDuration = snapshot.totalDurationMs,
                        isShuffleEnabled = snapshot.isShuffleEnabled,
                        repeatMode = snapshot.repeatMode.code,
                        isBuffering = snapshot.isBuffering,
                        lyrics = if (prevSong?.id == nextSong?.id) current.lyrics else null
                    )
                }
                _playbackAudioMetadata.update { currentMeta ->
                    val nextId = nextSong?.id
                    if (nextId == null) {
                        PlaybackAudioMetadata()
                    } else {
                        val base = if (currentMeta.mediaId == nextId) {
                            currentMeta
                        } else {
                            PlaybackAudioMetadata(mediaId = nextId)
                        }
                        base.copy(
                            mediaId = nextId,
                            mimeType = snapshot.audioMimeType?.takeIf { it.isNotBlank() } ?: base.mimeType,
                            bitrate = snapshot.audioBitrate?.takeIf { it > 0 } ?: base.bitrate,
                            sampleRate = snapshot.audioSampleRate?.takeIf { it > 0 } ?: base.sampleRate,
                            bitDepth = snapshot.audioBitDepth?.takeIf { it > 0 } ?: base.bitDepth
                        )
                    }
                }
                _playerUiState.update { uiState ->
                    val currentPreparingId = uiState.preparingSongId
                    val nextPreparingId = when {
                        !snapshot.playWhenReady || snapshot.isPlaying || nextSong == null -> null
                        snapshot.isBuffering && isRemotePlaybackSong(nextSong) -> nextSong.id
                        currentPreparingId == nextSong.id -> currentPreparingId
                        else -> null
                    }
                    uiState.copy(
                        currentPlaybackQueue = snapshot.queue.toImmutableList(),
                        preparingSongId = nextPreparingId
                    )
                }

                val posMs = audioPlayerEngine.currentPositionMs.value
                if (nextSong?.id != lastTrackedSongId) {
                    lastTrackedSongId = nextSong?.id
                    lastTrackedIsPlaying = snapshot.isPlaying
                    listeningStatsTracker.onSongChanged(
                        song = nextSong,
                        positionMs = posMs,
                        durationMs = snapshot.totalDurationMs,
                        isPlaying = snapshot.isPlaying
                    )
                    updateArtworkScheme(nextSong?.albumArtUriString)
                    handleTrackTransitionTimers(prevSong?.id, nextSong?.id)
                    if (nextSong == null) {
                        lastLyricsRequestedSongId = null
                    } else if (nextSong.id != lastLyricsRequestedSongId) {
                        lastLyricsRequestedSongId = nextSong.id
                        lyricsStateHolder.loadLyricsForSong(nextSong)
                        snapshot.queue.getOrNull(snapshot.currentQueueIndex + 1)
                            ?.takeIf { it.id != nextSong.id }
                            ?.let { upcomingSong -> lyricsStateHolder.prefetchLyricsForSong(upcomingSong) }
                        val windowEnd = (snapshot.currentQueueIndex + 4).coerceAtMost(snapshot.queue.size)
                        val start = snapshot.currentQueueIndex.coerceAtLeast(0)
                        enrichSongsOnDemand(
                            if (start < windowEnd) snapshot.queue.subList(start, windowEnd) else listOf(nextSong)
                        )
                    }
                } else if (snapshot.isPlaying != lastTrackedIsPlaying) {
                    lastTrackedIsPlaying = snapshot.isPlaying
                    listeningStatsTracker.onPlayStateChanged(snapshot.isPlaying, posMs)
                }
                if (snapshot.totalDurationMs > 0L) {
                    listeningStatsTracker.updateDuration(snapshot.totalDurationMs)
                }
            }
        }
    }

    private fun observeLibraryState() {
        viewModelScope.launch {
            combine(
                libraryStateHolder.isLoadingLibrary,
                libraryStateHolder.isLoadingCategories,
                libraryStateHolder.currentSongSortOption,
                libraryStateHolder.musicFolders
            ) { loadingLib, loadingCat, songSort, folders ->
                LibraryFlags(loadingLib, loadingCat, songSort, folders)
            }.collect { flags ->
                _playerUiState.update {
                    it.copy(
                        isLoadingInitialSongs = flags.isLoadingLibrary && allSongs.value.isEmpty(),
                        isLoadingLibrary = flags.isLoadingLibrary,
                        isLoadingLibraryCategories = flags.isLoadingCategories,
                        currentSongSortOption = flags.currentSongSortOption,
                        musicFolders = flags.musicFolders
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                libraryStateHolder.currentAlbumSortOption,
                libraryStateHolder.currentArtistSortOption,
                libraryStateHolder.currentFolderSortOption,
                libraryStateHolder.currentFolderSongSortOption,
                libraryStateHolder.currentFavoriteSortOption
            ) { albumSort, artistSort, folderSort, folderSongSort, favoriteSort ->
                SortSnapshot(albumSort, artistSort, folderSort, folderSongSort, favoriteSort)
            }.collect { snapshot ->
                _playerUiState.update {
                    it.copy(
                        currentAlbumSortOption = snapshot.albumSort,
                        currentArtistSortOption = snapshot.artistSort,
                        currentFolderSortOption = snapshot.folderSort,
                        currentFolderSongSortOption = snapshot.folderSongSort,
                        currentFavoriteSortOption = snapshot.favoriteSort
                    )
                }
            }
        }
        viewModelScope.launch {
            libraryStateHolder.currentStorageFilter.collect { filter ->
                _playerUiState.update { it.copy(currentStorageFilter = filter) }
            }
        }
        viewModelScope.launch {
            combine(
                userPreferencesRepository.hideLocalMediaFlow,
                userPreferencesRepository.isAlbumsListViewFlow,
                userPreferencesRepository.isPlaylistsGridViewFlow,
                userPreferencesRepository.isFoldersPlaylistViewFlow
            ) { hideLocal, albumsList, playlistsGrid, foldersPlaylist ->
                LibraryViewPrefs(hideLocal, albumsList, playlistsGrid, foldersPlaylist)
            }.collect { prefs ->
                _playerUiState.update {
                    it.copy(
                        hideLocalMedia = prefs.hideLocal,
                        isAlbumsListView = prefs.albumsList,
                        isPlaylistsGridView = prefs.playlistsGrid,
                        isFoldersPlaylistView = prefs.foldersPlaylist
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(libraryTabsFlow, lastLibraryTabIndexFlow) { tabs, index ->
                tabs.getOrNull(index.mod(tabs.size.coerceAtLeast(1)))?.toLibraryTabIdOrNull()
                    ?: LibraryTabId.SONGS
            }.collect { tabId ->
                _currentLibraryTabId.value = tabId
            }
        }
    }

    private data class SortSnapshot(
        val albumSort: SortOption,
        val artistSort: SortOption,
        val folderSort: SortOption,
        val folderSongSort: SortOption,
        val favoriteSort: SortOption
    )

    private data class LibraryViewPrefs(
        val hideLocal: Boolean,
        val albumsList: Boolean,
        val playlistsGrid: Boolean,
        val foldersPlaylist: Boolean
    )

    private data class LibraryFlags(
        val isLoadingLibrary: Boolean,
        val isLoadingCategories: Boolean,
        val currentSongSortOption: SortOption,
        val musicFolders: ImmutableList<MusicFolder>
    )

    private fun observeSearchState() {
        viewModelScope.launch {
            combine(
                searchStateHolder.searchResults,
                searchStateHolder.selectedSearchFilter,
                searchStateHolder.searchHistory
            ) { results, filter, history ->
                Triple(results, filter, history)
            }.collect { (results, filter, history) ->
                _playerUiState.update {
                    it.copy(
                        searchResults = results,
                        selectedSearchFilter = filter,
                        searchHistory = history
                    )
                }
            }
        }
    }

    private fun observeSyncState() {
        viewModelScope.launch {
            var wasSyncing = false
            syncGateway.isSyncing.collect { syncing ->
                _playerUiState.update { it.copy(isSyncingLibrary = syncing) }
                if (wasSyncing && !syncing) {
                    dailyMixStateHolder.checkAndUpdateIfNeeded(favoriteSongIds)
                }
                wasSyncing = syncing
            }
        }
        viewModelScope.launch {
            musicRepository.getHomeMixPreviewSongs(1)
                .map { it.isNotEmpty() }
                .distinctUntilChanged()
                .collect { hasSongs ->
                    if (hasSongs && dailyMixStateHolder.dailyMixSongs.value.isEmpty()) {
                        dailyMixStateHolder.checkAndUpdateIfNeeded(favoriteSongIds)
                    }
                }
        }
    }

    private fun observeLyricsUpdates() {
        viewModelScope.launch {
            lyricsStateHolder.songUpdates.collect { (updatedSong, lyrics) ->
                if (_stablePlayerState.value.currentSong?.id == updatedSong.id) {
                    _stablePlayerState.update { it.copy(currentSong = updatedSong, lyrics = lyrics) }
                }
            }
        }
    }

    private fun updateArtworkScheme(artworkUri: String?) {
        if (artworkUri.isNullOrBlank()) {
            _currentAlbumColorScheme.value = null
            return
        }
        viewModelScope.launch {
            _currentAlbumColorScheme.value = runCatching {
                colorSchemeProvider.getOrGenerateColorScheme(artworkUri)
            }.getOrNull()
        }
    }

    fun getAlbumColorSchemeFlow(artworkUri: String): StateFlow<ColorSchemePair?> =
        observeAlbumColorScheme(artworkUri)

    suspend fun ensureAlbumColorScheme(artworkUri: String) {
        val clean = artworkUri.trim().takeIf { it.isNotEmpty() } ?: return
        val existing = albumSchemeLock.withLock { albumSchemeCache[clean] }
        if (existing != null) {
            albumSchemeLock.withLock {
                albumSchemeFlows.getOrPut(clean) { MutableStateFlow(existing) }.value = existing
            }
            return
        }
        val generated = try {
            albumSchemeSemaphore.withPermit {
                colorSchemeProvider.getOrGenerateColorScheme(clean)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (generated != null) {
            albumSchemeLock.withLock {
                cacheAlbumSchemeLocked(clean, generated)
                albumSchemeFlows.getOrPut(clean) { MutableStateFlow(generated) }.value = generated
            }
        }
    }

    fun addCustomGenre(genre: String, iconResId: Int? = null) {
        viewModelScope.launch {
            userPreferencesRepository.addCustomGenre(genre, iconResId)
        }
    }

    fun showAndPlaySong(
        song: Song,
        queue: List<Song> = allSongs.value.ifEmpty { listOf(song) },
        sourceName: String = "Library",
        isQueueGenerated: Boolean = false,
        indexInQueue: Int = -1
    ) {
        val targetQueue = queue.ifEmpty { listOf(song) }
        val startIndex = if (indexInQueue in targetQueue.indices && targetQueue[indexInQueue].id == song.id) {
            indexInQueue
        } else {
            targetQueue.indexOfFirst { it.id == song.id }.let { idx ->
                if (idx >= 0) idx else 0
            }
        }
        playSongs(songs = targetQueue, startIndex = startIndex, sourceName = sourceName)
    }

    fun showAndPlaySongFromLibrary(
        song: Song,
        queueName: String = "Library"
    ) {
        showAndPlaySong(song = song, queue = allSongs.value.ifEmpty { listOf(song) }, sourceName = queueName)
    }

    fun shuffleAllSongs(queueName: String = "Shuffle All") {
        val candidates = if (offlineModeEnabled.value) {
            allSongs.value.filter { it.isPlayableOffline }
        } else {
            allSongs.value
        }
        playShuffled(candidates, sourceName = queueName)
    }

    fun forceUpdateDailyMix() {
        dailyMixStateHolder.forceUpdate(favoriteSongIds)
    }

    fun observeSongs(songIds: List<String>): Flow<List<Song>> =
        musicRepository.getSongsByIds(songIds)

    fun observeRecentlyAddedSongs(limit: Int = 500): Flow<List<Song>> =
        musicRepository.getHomeMixPreviewSongs(limit)

    fun observeAlbumColorScheme(artworkUri: String?): StateFlow<ColorSchemePair?> {
        val clean = artworkUri?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyAlbumSchemeFlow
        return albumSchemeLock.withLock {
            val cached = albumSchemeCache[clean]
            val targetFlow = albumSchemeFlows.getOrPut(clean) { MutableStateFlow(cached) }
            if (cached != null && targetFlow.value == null) {
                targetFlow.value = cached
            }
            if (targetFlow.value == null && albumSchemeInFlight[clean]?.isActive != true) {
                val job = viewModelScope.launch(platformIoDispatcher) {
                    try {
                        val computed = albumSchemeSemaphore.withPermit {
                            colorSchemeProvider.getOrGenerateColorScheme(clean)
                        }
                        if (computed != null) {
                            albumSchemeLock.withLock {
                                cacheAlbumSchemeLocked(clean, computed)
                                targetFlow.value = computed
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log.w(e) { "Failed to generate album color scheme for $clean" }
                    } finally {
                        albumSchemeLock.withLock {
                            if (albumSchemeInFlight[clean] === coroutineContext[Job]) {
                                albumSchemeInFlight.remove(clean)
                            }
                        }
                    }
                }
                albumSchemeInFlight[clean] = job
            }
            targetFlow.asStateFlow()
        }
    }

    fun requestAlbumColorSchemeRefresh(artworkUri: String?) {
        observeAlbumColorScheme(artworkUri)
    }

    private fun cacheAlbumSchemeLocked(key: String, value: ColorSchemePair) {
        albumSchemeCache.remove(key)
        albumSchemeCache[key] = value
        if (albumSchemeCache.size > 128) {
            albumSchemeCache.keys.firstOrNull()?.let { albumSchemeCache.remove(it) }
        }
    }

    val paletteRegenerationTargets: StateFlow<List<Song>> = musicRepository.getDistinctAlbumArtSongs()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    suspend fun forceRegenerateAlbumPaletteForSong(song: Song): Boolean {
        val artUri = song.albumArtUriString?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        albumSchemeCache.remove(artUri)
        val regenerated = runCatching { colorSchemeProvider.getOrGenerateColorScheme(artUri) }.getOrNull()
        if (regenerated != null) {
            albumSchemeCache[artUri] = regenerated
        }
        return regenerated != null
    }

    fun selectSongForInfo(song: Song?) {
        _selectedSongForInfo.value = song
    }

    fun addSongToQueue(song: Song) {
        val currentQueue = _playerUiState.value.currentPlaybackQueue
        if (currentQueue.isEmpty()) {
            showAndPlaySong(song)
            return
        }
        val updated = currentQueue + song
        audioPlayerEngine.setQueue(updated)
        _playerUiState.update { it.copy(currentPlaybackQueue = updated.toImmutableList()) }
    }

    fun addSongNextToQueue(song: Song) {
        val currentQueue = _playerUiState.value.currentPlaybackQueue
        if (currentQueue.isEmpty()) {
            showAndPlaySong(song)
            return
        }
        val currentIdx = _stablePlayerState.value.currentMediaItemIndex.coerceIn(-1, currentQueue.lastIndex)
        val insertIdx = (currentIdx + 1).coerceIn(0, currentQueue.size)
        val updated = currentQueue.toMutableList().apply { add(insertIdx, song) }
        audioPlayerEngine.setQueue(updated)
        _playerUiState.update { it.copy(currentPlaybackQueue = updated.toImmutableList()) }
    }

    fun queueSongFromSwipe(song: Song) {
        when (swipeToQueueAction.value) {
            SwipeToQueueAction.OFF -> Unit
            SwipeToQueueAction.PLAY_NEXT -> addSongNextToQueue(song)
            SwipeToQueueAction.ADD_TO_QUEUE -> addSongToQueue(song)
        }
    }

    private fun isRemotePlaybackSong(song: Song): Boolean {
        if (song.isOfflineDownloaded) return false
        val uri = song.contentUriString.trim()
        return uri.startsWith("tg://", ignoreCase = true) ||
            uri.startsWith("http://", ignoreCase = true) ||
            uri.startsWith("https://", ignoreCase = true)
    }

    private fun applyOptimisticSongSwitch(
        song: Song,
        queueIndex: Int,
        playImmediately: Boolean,
        updatedQueue: List<Song>? = null,
        updatedSourceName: String? = null
    ) {
        val isRemoteLoading = playImmediately && isRemotePlaybackSong(song)
        val prevSongId = _stablePlayerState.value.currentSong?.id
        val songChanged = prevSongId != song.id
        _playerUiState.update { uiState ->
            uiState.copy(
                currentPlaybackQueue = updatedQueue?.toImmutableList() ?: uiState.currentPlaybackQueue,
                currentQueueSourceName = updatedSourceName ?: uiState.currentQueueSourceName,
                preparingSongId = if (isRemoteLoading) song.id else null
            )
        }
        _stablePlayerState.update { current ->
            current.copy(
                currentSong = song,
                currentMediaItemIndex = queueIndex,
                isPlaying = false,
                playWhenReady = playImmediately,
                isBuffering = isRemoteLoading,
                totalDuration = song.duration.coerceAtLeast(0L),
                lyrics = if (songChanged) null else current.lyrics,
                isLoadingLyrics = if (songChanged) true else current.isLoadingLyrics
            )
        }
        if (songChanged) {
            updateArtworkScheme(song.albumArtUriString)
            lastLyricsRequestedSongId = song.id
            lyricsStateHolder.loadLyricsForSong(song)
            updatedQueue?.getOrNull(queueIndex + 1)
                ?.takeIf { it.id != song.id }
                ?.let { upcomingSong -> lyricsStateHolder.prefetchLyricsForSong(upcomingSong) }
            val window = updatedQueue?.let { q ->
                val start = queueIndex.coerceAtLeast(0)
                val end = (queueIndex + 4).coerceAtMost(q.size)
                if (start < end) q.subList(start, end) else listOf(song)
            } ?: listOf(song)
            enrichSongsOnDemand(window)
        }
    }

    fun playSongs(
        songs: List<Song>,
        startIndex: Int = 0,
        sourceName: String = "Queue",
        playImmediately: Boolean = true,
        startPositionMs: Long = 0L
    ) {
        if (songs.isEmpty()) return
        val clampedIndex = startIndex.coerceIn(0, songs.lastIndex)
        val (activeQueue, activeStartIndex) = songs.windowAroundIndex(
            targetIndex = clampedIndex,
            maxItems = PlaybackQueueSnapshot.MAX_ACTIVE_TIMELINE_ITEMS
        )
        val selected = activeQueue[activeStartIndex]
        queueStateHolder.setOriginalQueueOrder(activeQueue)
        applyOptimisticSongSwitch(
            song = selected,
            queueIndex = activeStartIndex,
            playImmediately = playImmediately,
            updatedQueue = activeQueue,
            updatedSourceName = sourceName
        )
        audioPlayerEngine.playSongs(
            songs = activeQueue,
            startIndex = activeStartIndex,
            playImmediately = playImmediately,
            startPositionMs = startPositionMs.coerceAtLeast(0L)
        )
    }

    fun playShuffled(songs: List<Song>, sourceName: String = "Shuffled") {
        if (songs.isEmpty()) return
        viewModelScope.launch {
            val prepared = queueStateHolder.prepareShuffledQueueSuspending(songs) ?: return@launch
            val (shuffledQueue, _) = prepared
            audioPlayerEngine.setShuffleEnabled(true)
            playSongs(shuffledQueue, startIndex = 0, sourceName = sourceName)
        }
    }

    fun playSongsShuffled(
        songsToPlay: List<Song>,
        queueName: String = "Shuffled",
        startAtZero: Boolean = true
    ) {
        playShuffled(songsToPlay, sourceName = queueName)
    }

    fun playSongAtPosition(song: Song, startPositionMs: Long) {
        val targetMs = startPositionMs.coerceAtLeast(0L)
        if (_stablePlayerState.value.currentSong?.id == song.id) {
            seekTo(targetMs)
            play()
        } else {
            val queue = _playerUiState.value.currentPlaybackQueue
            val existingIdx = queue.indexOfFirst { it.id == song.id }
            if (existingIdx >= 0) {
                playSongs(queue, startIndex = existingIdx, playImmediately = true, startPositionMs = targetMs)
            } else {
                playSongs(listOf(song), startIndex = 0, playImmediately = true, startPositionMs = targetMs)
            }
        }
    }

    fun removeFromDailyMix(songId: String) {
        dailyMixStateHolder.removeFromDailyMix(songId)
    }

    fun playPause() = audioPlayerEngine.playPause()
    fun play() = audioPlayerEngine.play()
    fun pause() = audioPlayerEngine.pause()
    fun nextSong() = audioPlayerEngine.next()
    fun previousSong() = audioPlayerEngine.previous()
    fun seekTo(positionMs: Long) = audioPlayerEngine.seekTo(positionMs)
    fun skipToQueueItem(index: Int) {
        _playerUiState.value.currentPlaybackQueue.getOrNull(index)?.let { targetSong ->
            applyOptimisticSongSwitch(
                song = targetSong,
                queueIndex = index,
                playImmediately = true
            )
        }
        audioPlayerEngine.skipToQueueItem(index)
    }
    fun setPlaybackSpeed(speed: Float) = audioPlayerEngine.setPlaybackSpeed(speed)
    fun removeSongFromQueue(index: Int) = audioPlayerEngine.removeQueueItem(index)
    fun removeSongFromQueue(songId: String) {
        val currentQueue = _playerUiState.value.currentPlaybackQueue
        val index = currentQueue.indexOfFirst { it.id == songId }
        if (index !in currentQueue.indices) return
        val removed = currentQueue[index]
        val updated = currentQueue.toMutableList().apply { removeAt(index) }
        _playerUiState.update {
            it.copy(
                currentPlaybackQueue = updated.toImmutableList(),
                showQueueItemUndoBar = true,
                lastRemovedQueueSong = removed,
                lastRemovedQueueIndex = index
            )
        }
        audioPlayerEngine.removeQueueItem(index)
        queueUndoDismissJob?.cancel()
        queueUndoDismissJob = viewModelScope.launch {
            delay(4500L)
            hideQueueItemUndoBar()
        }
    }

    fun undoRemoveSongFromQueue() {
        val state = _playerUiState.value
        val removed = state.lastRemovedQueueSong ?: return
        val currentQueue = state.currentPlaybackQueue.toMutableList()
        val targetIndex = state.lastRemovedQueueIndex.coerceIn(0, currentQueue.size)
        currentQueue.add(targetIndex, removed)
        queueUndoDismissJob?.cancel()
        _playerUiState.update {
            it.copy(
                currentPlaybackQueue = currentQueue.toImmutableList(),
                showQueueItemUndoBar = false,
                lastRemovedQueueSong = null,
                lastRemovedQueueIndex = -1
            )
        }
        audioPlayerEngine.setQueue(currentQueue)
    }

    fun hideQueueItemUndoBar() {
        queueUndoDismissJob?.cancel()
        _playerUiState.update {
            it.copy(
                showQueueItemUndoBar = false,
                lastRemovedQueueSong = null,
                lastRemovedQueueIndex = -1
            )
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) = audioPlayerEngine.moveQueueItem(fromIndex, toIndex)
    fun reorderQueueItem(fromIndex: Int, toIndex: Int) {
        val currentQueue = _playerUiState.value.currentPlaybackQueue.toMutableList()
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices) return
        val moved = currentQueue.removeAt(fromIndex)
        currentQueue.add(toIndex, moved)
        _playerUiState.update { it.copy(currentPlaybackQueue = currentQueue.toImmutableList()) }
        audioPlayerEngine.moveQueueItem(fromIndex, toIndex)
    }

    fun clearQueueExceptCurrent() {
        val current = _stablePlayerState.value.currentSong ?: return
        _playerUiState.update { it.copy(currentPlaybackQueue = persistentListOf(current)) }
        audioPlayerEngine.setQueue(listOf(current))
    }

    fun previousButtonRestartsAt(positionMs: Long): Boolean =
        previousButtonBehavior.value.restartsAtPosition(positionMs)

    fun forcePreviousSong() {
        audioPlayerEngine.seekTo(0L)
        audioPlayerEngine.previous()
    }

    fun cycleRepeatMode() = toggleRepeat()

    fun observeSong(songId: String?): Flow<Song?> {
        if (songId.isNullOrBlank()) return flowOf(null)
        return combine(
            musicRepository.getSong(songId),
            favoriteSongIds
        ) { song, favIds ->
            song?.copy(isFavorite = songId in favIds)
        }.distinctUntilChanged()
    }

    fun deleteFromDevice(song: Song) {
        viewModelScope.launch {
            val idLong = song.id.toLongOrNull() ?: return@launch
            runCatching { musicRepository.deleteById(idLong) }
                .onSuccess { sendToast("Removed \"${song.title}\" from library") }
                .onFailure { sendToast("Failed to remove \"${song.title}\"") }
        }
    }

    fun setLyricsSyncOffset(songId: String, offsetMs: Int) {
        lyricsStateHolder.setSyncOffset(songId, offsetMs)
    }

    fun searchLyricsManually(title: String, artist: String?) {
        lyricsStateHolder.searchLyricsManually(title, artist)
    }

    fun acceptLyricsSearchResultForCurrentSong(result: LyricsSearchResult) {
        val song = _stablePlayerState.value.currentSong ?: return
        lyricsStateHolder.acceptLyricsSearchResult(result, song)
    }

    fun resetLyricsSearchState() {
        lyricsStateHolder.resetSearchState()
    }

    fun importLyricsFromFile(songId: Long, validatedImport: ValidatedLyricsImport) {
        lyricsStateHolder.importLyricsFromFile(songId, validatedImport, _stablePlayerState.value.currentSong)
    }

    fun translateCurrentSongLyrics(targetLanguageCode: String) {
        val song = _stablePlayerState.value.currentSong ?: return
        val lyrics = _stablePlayerState.value.lyrics ?: return
        lyricsStateHolder.translateLyricsForSong(song, lyrics, targetLanguageCode)
    }

    fun saveLyricsToFile(song: Song, lyrics: Lyrics, preferSynced: Boolean) {
        viewModelScope.launch {
            val storedRaw = musicRepository.getStoredLyrics(song)?.second?.trim()
            val hasRawTtml = preferSynced &&
                !storedRaw.isNullOrBlank() &&
                (storedRaw.startsWith("<tt", ignoreCase = true) ||
                    (storedRaw.startsWith("<?xml", ignoreCase = true) && storedRaw.contains("<tt", ignoreCase = true)))

            val (extension, exportContent) = if (hasRawTtml) {
                "ttml" to storedRaw!!
            } else {
                val hasWordTimings = preferSynced &&
                    lyrics.synced?.any { !it.words.isNullOrEmpty() } == true
                val lrcBody = if (hasWordTimings) {
                    LyricsUtils.toEnhancedLrc(lyrics.synced.orEmpty(), includeWordTimings = true)
                } else {
                    LyricsUtils.toLrcString(lyrics, preferSynced)
                }
                "lrc" to lrcBody
            }

            if (exportContent.isBlank()) {
                sendToast("No lyrics to save.")
                return@launch
            }

            val safeStem = "${song.title}_${song.displayArtist}"
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .trim('_')
                .ifBlank { "lyrics" }
            _lyricsExportRequest.emit(
                LyricsExportRequest(
                    suggestedFileName = "$safeStem.$extension",
                    content = exportContent
                )
            )
        }
    }

    fun requestLyricsExport(suggestedFileName: String, content: String) {
        _lyricsExportRequest.tryEmit(LyricsExportRequest(suggestedFileName, content))
    }

    fun writeLyricsExportToUri(uri: String, content: String) {
        viewModelScope.launch {
            runCatching {
                FileSystem.SYSTEM.write(uri.toPath()) { writeUtf8(content) }
            }.onSuccess {
                sendToast("Lyrics exported")
            }.onFailure { err ->
                sendToast(err.message ?: "Failed to export lyrics")
            }
        }
    }

    fun setImmersiveTemporarilyDisabled(disabled: Boolean) {
        _isImmersiveTemporarilyDisabled.value = disabled
    }

    fun setSleepTimer(durationMinutes: Int) {
        sleepTimerJob?.cancel()
        endOfTrackArmedSongId = null
        _isEndOfTrackTimerActive.value = false
        _activeTimerDurationMinutes.value = durationMinutes
        sleepTimerJob = viewModelScope.launch {
            var remainingSeconds = durationMinutes * 60
            while (remainingSeconds > 0) {
                val mins = remainingSeconds / 60
                val secs = remainingSeconds % 60
                _activeTimerValueDisplay.value = "$mins:${secs.toString().padStart(2, '0')}"
                delay(1000L)
                remainingSeconds--
            }
            audioPlayerEngine.pause()
            _activeTimerDurationMinutes.value = null
            _activeTimerValueDisplay.value = null
            sendToast("Sleep timer finished")
        }
    }

    fun setEndOfTrackTimer(enable: Boolean) {
        if (!enable) {
            endOfTrackArmedSongId = null
            _isEndOfTrackTimerActive.value = false
            if (_activeTimerDurationMinutes.value == null) {
                _activeTimerValueDisplay.value = null
            }
            return
        }
        sleepTimerJob?.cancel()
        _activeTimerDurationMinutes.value = null
        endOfTrackArmedSongId = _stablePlayerState.value.currentSong?.id
        _isEndOfTrackTimerActive.value = true
        _activeTimerValueDisplay.value = "End of track"
    }

    fun playCounted(count: Int) {
        val clamped = count.coerceAtLeast(1)
        countedPlaysRemaining = clamped
        countedPlayLastSongId = _stablePlayerState.value.currentSong?.id
        _playCount.value = clamped.toFloat()
        sendToast("Will stop after $clamped tracks")
    }

    fun cancelCountedPlay() {
        countedPlaysRemaining = 0
        countedPlayLastSongId = null
        _playCount.value = 1f
    }

    fun cancelSleepTimer(overrideToastMessage: String? = null, suppressDefaultToast: Boolean = false) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        endOfTrackArmedSongId = null
        _isEndOfTrackTimerActive.value = false
        _activeTimerDurationMinutes.value = null
        _activeTimerValueDisplay.value = null
        if (!overrideToastMessage.isNullOrBlank()) {
            sendToast(overrideToastMessage)
        } else if (!suppressDefaultToast) {
            sendToast("Sleep timer cancelled")
        }
    }

    private fun handleTrackTransitionTimers(previousSongId: String?, nextSongId: String?) {
        if (_isEndOfTrackTimerActive.value && previousSongId != null && previousSongId == endOfTrackArmedSongId && nextSongId != previousSongId) {
            audioPlayerEngine.pause()
            endOfTrackArmedSongId = null
            _isEndOfTrackTimerActive.value = false
            _activeTimerValueDisplay.value = null
            sendToast("Sleep timer: paused at end of track")
        }
        if (countedPlaysRemaining > 0 && previousSongId != null && previousSongId == countedPlayLastSongId && nextSongId != previousSongId) {
            countedPlaysRemaining--
            countedPlayLastSongId = nextSongId
            _playCount.value = countedPlaysRemaining.coerceAtLeast(1).toFloat()
            if (countedPlaysRemaining <= 0) {
                audioPlayerEngine.pause()
                sendToast("Finished playing requested tracks")
            }
        }
    }

    fun clearQueue() {
        audioPlayerEngine.stop()
        _playerUiState.update { it.copy(currentPlaybackQueue = persistentListOf()) }
    }

    fun toggleShuffle() {
        val next = !_stablePlayerState.value.isShuffleEnabled
        audioPlayerEngine.setShuffleEnabled(next)
        viewModelScope.launch {
            userPreferencesRepository.setPersistentShuffleEnabled(next)
        }
    }

    fun toggleRepeat() {
        val nextCode = when (_stablePlayerState.value.repeatMode) {
            PlaybackRepeatMode.OFF.code -> PlaybackRepeatMode.ALL
            PlaybackRepeatMode.ALL.code -> PlaybackRepeatMode.ONE
            else -> PlaybackRepeatMode.OFF
        }
        audioPlayerEngine.setRepeatMode(PlaybackRepeatMode.fromCode(nextCode.code))
        viewModelScope.launch {
            userPreferencesRepository.setRepeatMode(nextCode.code)
        }
    }

    fun toggleFavoriteSpecificSong(song: Song) {
        viewModelScope.launch {
            runCatching {
                musicRepository.toggleFavoriteStatus(song.id)
            }.onFailure { err ->
                log.e(err) { "Failed to toggle favorite for ${song.id}" }
            }
        }
    }

    fun toggleFavoriteCurrentSong() {
        _stablePlayerState.value.currentSong?.let(::toggleFavoriteSpecificSong)
    }

    fun loadLyricsForCurrentSong(preference: LyricsSourcePreference = LyricsSourcePreference.API_FIRST) {
        _stablePlayerState.value.currentSong?.let { song ->
            lyricsStateHolder.loadLyricsForSong(song, preference)
        }
    }

    fun fetchLyricsForCurrentSong(forcePickResults: Boolean = true) {
        val song = _stablePlayerState.value.currentSong ?: return
        lyricsStateHolder.fetchLyricsForSong(
            song = song,
            forcePickResults = forcePickResults,
            contextHelper = { "Lyrics already available" }
        )
    }

    fun resetLyricsForCurrentSong() {
        val idLong = _stablePlayerState.value.currentSong?.id?.toLongOrNull() ?: return
        lyricsStateHolder.resetLyrics(idLong)
    }

    fun onSearchQueryChange(query: String) {
        _playerUiState.update { it.copy(searchQuery = query) }
        searchStateHolder.performSearch(query)
    }

    fun updateSearchQuery(query: String) {
        _playerUiState.update { it.copy(searchQuery = query) }
    }

    fun performSearch(query: String) {
        searchStateHolder.performSearch(query)
    }

    fun updateSearchFilter(filter: SearchFilterType) {
        searchStateHolder.updateSearchFilter(filter)
    }

    fun selectSearchFilter(filter: SearchFilterType) {
        searchStateHolder.updateSearchFilter(filter)
    }

    fun onSearchQuerySubmitted(query: String) {
        searchStateHolder.onSearchQuerySubmitted(query)
    }

    fun deleteSearchHistoryItem(query: String) {
        searchStateHolder.deleteSearchHistoryItem(query)
    }

    fun clearSearchHistory() {
        searchStateHolder.clearSearchHistory()
    }

    suspend fun resolveAlbumIdForOnlineSong(song: AppleMusicTrackMetadata): String? =
        searchStateHolder.resolveAlbumIdForOnlineSong(song)

    suspend fun resolveAppleLinkTarget(rawUrl: String): AppleMusicLinkTarget? =
        AppleMusicLinkParser.parse(rawUrl)

    suspend fun resolveAlbumIdForAppleTrack(trackId: String): String? =
        runCatching { appleCatalogRepository.resolveAlbumIdForTrack(trackId) }.getOrNull()

    fun enrichSongsOnDemand(songs: Collection<Song>) {
        if (songs.isEmpty() || offlineModeEnabled.value) return
        val pairs = songs.asSequence()
            .filter { song ->
                song.isTelegramTrack &&
                    (song.artist.equals("Telegram Music", ignoreCase = true) || song.albumArtUriString.isNullOrBlank())
            }
            .mapNotNull { song ->
                TelegramStreamLocator.parse(song.contentUriString)?.let { it.chatId to it.messageId }
            }
            .distinct()
            .toList()
        if (pairs.isEmpty()) return
        viewModelScope.launch {
            runCatching { appleCatalogRepository.enrichTelegramMessagesOnDemand(pairs) }
        }
    }

    fun toggleGenreViewMode() {
        viewModelScope.launch {
            userPreferencesRepository.setGenreGridView(!isGenreGridView.value)
        }
    }

    fun setGenreGridView(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setGenreGridView(enabled)
        }
    }

    suspend fun getSongs(songIds: List<String>): List<Song> {
        if (songIds.isEmpty()) return emptyList()
        val fetched = musicRepository.getSongsByIdsOnce(songIds)
        val byId = fetched.associateBy { it.id }
        return songIds.mapNotNull { byId[it] }
    }

    suspend fun getSongsForAlbums(albums: List<Album>): List<Song> =
        albums.flatMap { album ->
            musicRepository.getSongsForAlbum(album.id).first()
                .sortedWith(compareBy<Song> { it.discNumber }.thenBy { it.trackNumber })
        }.distinctBy { it.id }

    suspend fun getSongsForGenres(genres: List<Genre>): List<Song> =
        genres.flatMap { genre ->
            musicRepository.getMusicByGenre(genre.name).first()
        }.distinctBy { it.id }

    fun playAlbum(album: Album) {
        viewModelScope.launch {
            val songsList = musicRepository.getSongsForAlbum(album.id).first()
                .sortedWith(compareBy<Song> { it.discNumber }.thenBy { it.trackNumber })
            if (songsList.isNotEmpty()) {
                playSongs(songsList, startIndex = 0, sourceName = album.title)
            }
        }
    }

    fun playArtist(artist: Artist) {
        viewModelScope.launch {
            val songsList = musicRepository.getSongsForArtist(artist.id).first()
            if (songsList.isNotEmpty()) {
                playSongs(songsList, startIndex = 0, sourceName = artist.name)
            }
        }
    }

    fun playSelectedSongs(
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection
    ) {
        if (songs.isEmpty()) return
        playSongs(songs, startIndex = 0, sourceName = "Selected Songs")
        onSelectionFinished()
    }

    fun addSelectedToQueue(
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection
    ) {
        songs.forEach { addSongToQueue(it) }
        onSelectionFinished()
    }

    fun addSelectedAsNext(
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection
    ) {
        songs.reversed().forEach { addSongNextToQueue(it) }
        onSelectionFinished()
    }

    fun toggleLikeSelectedSongs(songs: List<Song>) {
        if (songs.isEmpty()) return
        viewModelScope.launch {
            val favs = favoriteSongIds.value
            val allLiked = songs.all { it.id in favs }
            val targets = if (allLiked) songs else songs.filterNot { it.id in favs }
            targets.forEach { toggleFavoriteSpecificSong(it) }
        }
    }

    fun playSelectedAlbums(albums: List<Album>) {
        if (albums.isEmpty()) return
        viewModelScope.launch {
            val songs = getSongsForAlbums(albums)
            if (songs.isNotEmpty()) {
                playSongs(songs, startIndex = 0, sourceName = albums.first().title)
            }
        }
    }

    fun addSelectedAlbumsAsNext(albums: List<Album>) {
        if (albums.isEmpty()) return
        viewModelScope.launch {
            val songs = getSongsForAlbums(albums)
            songs.reversed().forEach { addSongNextToQueue(it) }
        }
    }

    fun addSelectedAlbumsToQueue(albums: List<Album>) {
        if (albums.isEmpty()) return
        viewModelScope.launch {
            val songs = getSongsForAlbums(albums)
            songs.forEach { addSongToQueue(it) }
        }
    }

    fun playSelectedGenres(genres: List<Genre>) {
        if (genres.isEmpty()) return
        viewModelScope.launch {
            val songs = getSongsForGenres(genres)
            if (songs.isNotEmpty()) {
                playSongs(songs, startIndex = 0, sourceName = genres.first().name)
            }
        }
    }

    fun addSelectedGenresAsNext(genres: List<Genre>) {
        if (genres.isEmpty()) return
        viewModelScope.launch {
            val songs = getSongsForGenres(genres)
            songs.reversed().forEach { addSongNextToQueue(it) }
        }
    }

    fun addSelectedGenresToQueue(genres: List<Genre>) {
        if (genres.isEmpty()) return
        viewModelScope.launch {
            val songs = getSongsForGenres(genres)
            songs.forEach { addSongToQueue(it) }
        }
    }

    suspend fun getSongsForArtists(artists: List<Artist>): List<Song> =
        artists.flatMap { artist ->
            musicRepository.getSongsForArtist(artist.id).first()
        }.distinctBy { it.id }

    fun playSelectedArtists(artists: List<Artist>) {
        if (artists.isEmpty()) return
        viewModelScope.launch {
            val songs = getSongsForArtists(artists)
            if (songs.isNotEmpty()) {
                playSongs(songs, startIndex = 0, sourceName = artists.first().name)
            }
        }
    }

    fun addSelectedArtistsAsNext(artists: List<Artist>) {
        if (artists.isEmpty()) return
        viewModelScope.launch {
            val songs = getSongsForArtists(artists)
            songs.reversed().forEach { addSongNextToQueue(it) }
        }
    }

    fun addSelectedArtistsToQueue(artists: List<Artist>) {
        if (artists.isEmpty()) return
        viewModelScope.launch {
            val songs = getSongsForArtists(artists)
            songs.forEach { addSongToQueue(it) }
        }
    }

    private fun currentEffectiveLibraryStorageFilter(
        state: PlayerUiState = playerUiState.value
    ): StorageFilter = effectiveLibraryStorageFilter(
        selected = state.currentStorageFilter,
        hideLocalMedia = state.hideLocalMedia,
        offlineModeEnabled = offlineModeEnabled.value
    )

    private suspend fun resolvePlaybackQueueFromSortedIds(sortedIds: List<Long>): List<Song> {
        if (sortedIds.isEmpty()) return emptyList()
        return getSongs(sortedIds.map { it.toString() })
    }

    suspend fun getSongsForCurrentLibrarySelection(): List<Song> {
        val state = playerUiState.value
        val sortedIds = musicRepository.getSongIdsSorted(
            state.currentSongSortOption,
            currentEffectiveLibraryStorageFilter(state)
        )
        return resolvePlaybackQueueFromSortedIds(sortedIds)
    }

    suspend fun getSongsForCurrentFavoriteSelection(): List<Song> {
        val state = playerUiState.value
        val sortedIds = musicRepository.getFavoriteSongIdsSorted(
            state.currentFavoriteSortOption,
            currentEffectiveLibraryStorageFilter(state)
        )
        return resolvePlaybackQueueFromSortedIds(sortedIds)
    }

    suspend fun getArtistsForCurrentLibrarySelection(): List<Artist> {
        val state = playerUiState.value
        return musicRepository.getArtistsPage(
            limit = -1,
            offset = 0,
            sortOption = state.currentArtistSortOption,
            storageFilter = currentEffectiveLibraryStorageFilter(state)
        )
    }

    suspend fun resolveAlbumSongsForBatchActions(albums: List<Album>): List<Song> {
        if (albums.isEmpty()) return emptyList()
        val state = playerUiState.value
        val visibleSongIds = musicRepository.getSongIdsSorted(
            sortOption = state.currentSongSortOption,
            storageFilter = currentEffectiveLibraryStorageFilter(state)
        ).mapTo(hashSetOf()) { it.toString() }
        return withContext(kotlinx.coroutines.Dispatchers.Default) {
            flattenDistinctGroups(
                groups = albums.map { album ->
                    musicRepository.getSongsForAlbum(album.id).first()
                        .sortedWith(
                            compareBy<Song> { it.discNumber ?: 1 }
                                .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                                .thenBy { it.title.lowercase() }
                        )
                        .filter { it.id in visibleSongIds }
                },
                keyOf = Song::id
            )
        }
    }

    suspend fun resolveArtistSongsForBatchActions(artists: List<Artist>): List<Song> {
        if (artists.isEmpty()) return emptyList()
        val state = playerUiState.value
        val visibleSongIds = musicRepository.getSongIdsSorted(
            sortOption = state.currentSongSortOption,
            storageFilter = currentEffectiveLibraryStorageFilter(state)
        ).mapTo(hashSetOf()) { it.toString() }
        return withContext(kotlinx.coroutines.Dispatchers.Default) {
            flattenDistinctGroups(
                groups = artists.map { artist ->
                    musicRepository.getSongsForArtist(artist.id).first()
                        .filter { it.id in visibleSongIds }
                },
                keyOf = Song::id
            )
        }
    }

    fun showAndPlaySongFromFavorites(song: Song, queueName: String = "Liked Songs") {
        viewModelScope.launch {
            val state = playerUiState.value
            val ids = musicRepository.getFavoriteSongIdsSorted(
                state.currentFavoriteSortOption,
                currentEffectiveLibraryStorageFilter(state)
            )
            val queue = resolvePlaybackQueueFromSortedIds(ids).ifEmpty { listOf(song) }
            showAndPlaySong(song = song, queue = queue, sourceName = queueName)
        }
    }

    fun requestLocateCurrentSong(tab: LibraryTabId) {
        val currentSong = stablePlayerState.value.currentSong ?: return
        viewModelScope.launch {
            runCatching {
                val state = playerUiState.value
                val storageFilter = currentEffectiveLibraryStorageFilter(state)
                val sortedIds = if (tab == LibraryTabId.LIKED) {
                    musicRepository.getFavoriteSongIdsSorted(state.currentFavoriteSortOption, storageFilter)
                } else {
                    musicRepository.getSongIdsSorted(state.currentSongSortOption, storageFilter)
                }
                val unifiedId = currentSong.id.toLongOrNull()
                    ?: currentSong.contentUriString
                        .takeIf { it.isNotBlank() }
                        ?.let { musicRepository.getSongIdByContentUri(it) }
                val index = unifiedId?.let { sortedIds.indexOf(it) } ?: -1
                if (index != -1) {
                    _scrollToIndexEvent.emit(LocateScrollRequest(tab = tab, index = index))
                } else {
                    sendToast("Current song not found in this list")
                }
            }.onFailure { err ->
                log.e(err) { "Failed to locate current song" }
            }
        }
    }

    fun sendToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    fun shuffleFavoriteSongs() {
        viewModelScope.launch {
            val favSongs = musicRepository.getFavoriteSongsOnce(playerUiState.value.currentStorageFilter)
            if (favSongs.isNotEmpty()) {
                playSongsShuffled(favSongs, queueName = "Liked Songs (Shuffled)")
            }
        }
    }

    fun playRandomAlbum() {
        libraryStateHolder.albums.value.randomOrNull()?.let(::playAlbum)
    }

    fun shuffleRandomGenre() {
        viewModelScope.launch {
            val allGenres = loadedGenres.value ?: libraryStateHolder.genres.first()
            val randomGenre = allGenres
                .filterNot { it.id == UNKNOWN_GENRE_ID }
                .ifEmpty { allGenres }
                .randomOrNull() ?: return@launch
            val genreSongs = musicRepository.getMusicByGenre(randomGenre.name).first()
            if (genreSongs.isNotEmpty()) {
                playSongsShuffled(genreSongs, queueName = randomGenre.name)
            }
        }
    }

    fun shuffleRandomArtist() {
        viewModelScope.launch {
            val randomArtist = libraryStateHolder.artists.value.randomOrNull() ?: return@launch
            val artistSongs = musicRepository.getSongsForArtist(randomArtist.id).first()
            if (artistSongs.isNotEmpty()) {
                playSongsShuffled(artistSongs, queueName = randomArtist.name)
            }
        }
    }

    fun sortSongs(sortOption: SortOption, persist: Boolean = true) =
        libraryStateHolder.sortSongs(sortOption, persist)

    fun sortAlbums(sortOption: SortOption, persist: Boolean = true) =
        libraryStateHolder.sortAlbums(sortOption, persist)

    fun sortArtists(sortOption: SortOption, persist: Boolean = true) =
        libraryStateHolder.sortArtists(sortOption, persist)

    fun sortFavoriteSongs(sortOption: SortOption, persist: Boolean = true) =
        libraryStateHolder.sortFavoriteSongs(sortOption, persist)

    fun sortFolders(sortOption: SortOption, persist: Boolean = true) =
        libraryStateHolder.sortFolders(sortOption, persist)

    fun sortFolderSongs(sortOption: SortOption, persist: Boolean = true) =
        libraryStateHolder.sortFolderSongs(sortOption, persist)

    fun sortGenres(sortOption: SortOption, persist: Boolean = true) =
        libraryStateHolder.sortGenres(sortOption, persist)

    fun setStorageFilter(filter: StorageFilter) =
        libraryStateHolder.setStorageFilter(filter)

    fun toggleStorageFilter() {
        val next = when (_playerUiState.value.currentStorageFilter) {
            StorageFilter.ALL -> StorageFilter.ONLINE
            StorageFilter.ONLINE -> StorageFilter.OFFLINE
            StorageFilter.OFFLINE -> StorageFilter.ALL
        }
        setStorageFilter(next)
    }

    fun setOfflineModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setOfflineModeEnabled(enabled)
        }
    }

    fun toggleOfflineMode() {
        setOfflineModeEnabled(!offlineModeEnabled.value)
    }

    fun setFoldersPlaylistView(isPlaylistView: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFoldersPlaylistView(isPlaylistView)
            folderNavigationStateHolder.setFoldersPlaylistViewState(
                isPlaylistView = isPlaylistView,
                updateUiState = { mutation -> _playerUiState.update(mutation) }
            )
        }
    }

    fun setAlbumsListView(isList: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAlbumsListView(isList)
        }
    }

    fun setPlaylistsGridView(isGrid: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setPlaylistsGridView(isGrid)
        }
    }

    fun navigateToFolder(path: String) {
        folderNavigationStateHolder.navigateToFolder(
            path = path,
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) },
            cachedSongsById = { libraryStateHolder.allSongsById.value },
            onFolderChanged = { _ -> }
        )
    }

    fun navigateBackFolder() {
        folderNavigationStateHolder.navigateBackFolder(
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) },
            cachedSongsById = { libraryStateHolder.allSongsById.value },
            onFolderChanged = { _ -> }
        )
    }

    fun showSortingSheet() {
        libraryTabsStateHolder.showSortingSheet(_isSortingSheetVisible)
    }

    fun hideSortingSheet() {
        libraryTabsStateHolder.hideSortingSheet(_isSortingSheetVisible)
    }

    fun onLibraryTabSelected(tabIndex: Int) {
        libraryTabsStateHolder.onLibraryTabSelected(
            tabIndex = tabIndex,
            libraryTabs = libraryTabsFlow.value,
            loadedTabs = _loadedTabs,
            currentLibraryTabId = _currentLibraryTabId,
            saveLastTabIndex = { index -> userPreferencesRepository.saveLastLibraryTabIndex(index) },
            scope = viewModelScope,
            loadSongs = { libraryStateHolder.loadSongsIfNeeded() },
            loadAlbums = { libraryStateHolder.loadAlbumsIfNeeded() },
            loadArtists = { libraryStateHolder.loadArtistsIfNeeded() },
            loadFolders = { libraryStateHolder.loadFoldersFromRepository() }
        )
    }

    fun saveLibraryTabsOrder(tabs: List<String>) {
        viewModelScope.launch {
            userPreferencesRepository.saveLibraryTabsOrder(Json.encodeToString(tabs))
        }
    }

    fun resetLibraryTabsOrder() {
        viewModelScope.launch {
            userPreferencesRepository.resetLibraryTabsOrder()
        }
    }

    fun deleteDownload(trackId: String, codec: String) {
        viewModelScope.launch {
            telegramDownloadManager.deleteDownload(trackId, codec)
        }
    }

    fun retryDownload(trackId: String, codec: String) {
        viewModelScope.launch {
            telegramDownloadManager.enqueueDownload(trackId, codec)
        }
    }

    fun cancelDownload(trackId: String, codec: String) {
        telegramDownloadManager.cancelDownload(trackId, codec)
    }

    fun clearAllDownloads() {
        viewModelScope.launch {
            telegramDownloadManager.deleteAllDownloads()
        }
    }

    fun downloadSongsForOffline(songs: List<Song>) {
        val songIds = songs
            .filter { it.isTelegramTrack && !it.isOfflineDownloaded }
            .mapNotNull { it.id.toLongOrNull() }
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            telegramDownloadManager.enqueueBatchDownloadBySongIds(songIds)
        }
    }

    suspend fun resolveAppleTrackIdForSong(song: Song): String? {
        val songId = song.id.toLongOrNull() ?: return null
        return runCatching {
            telegramDownloadManager.resolveTrackIdMapForSongIds(listOf(songId))[songId]
        }.getOrNull()
    }

    suspend fun resolveSongSharePayload(song: Song): Pair<String, String> {
        val label = "${song.title} - ${song.displayArtist}".trim().ifBlank { song.title }
        val trackId = resolveAppleTrackIdForSong(song)
        val trackMeta = trackId?.let { tid ->
            runCatching { appleCatalogRepository.getTrackMetadataMap(listOf(tid))[tid] }.getOrNull()
        }
        val appleUrl = trackMeta?.url?.takeIf { it.isNotBlank() }
            ?: trackId?.takeIf { it.isNotBlank() && it.all(Char::isDigit) }?.let { tid ->
                val storefront = trackMeta?.storefront?.takeIf { it.isNotBlank() }
                if (storefront != null) {
                    "https://music.apple.com/$storefront/song/$tid"
                } else {
                    "https://music.apple.com/song/$tid"
                }
            }
        return label to (appleUrl ?: label)
    }

    fun downloadSingleSong(song: Song) {
        val songId = song.id.toLongOrNull() ?: return
        viewModelScope.launch {
            telegramDownloadManager.enqueueDownloadBySongId(songId)
        }
    }

    fun removeSingleSongDownload(song: Song) {
        val songId = song.id.toLongOrNull() ?: return
        viewModelScope.launch {
            telegramDownloadManager.deleteBatchDownloadsBySongIds(listOf(songId))
        }
    }

    fun expandPlayerSheet() {
        _sheetState.value = PlayerSheetState.EXPANDED
    }

    fun collapsePlayerSheet() {
        _sheetState.value = PlayerSheetState.COLLAPSED
    }

    fun togglePlayerSheet() {
        _sheetState.update {
            if (it == PlayerSheetState.EXPANDED) PlayerSheetState.COLLAPSED else PlayerSheetState.EXPANDED
        }
    }

    fun togglePlayerSheetState() = togglePlayerSheet()

    fun updatePredictiveBackCollapseFraction(fraction: Float) {
        _predictiveBackCollapseFraction.value = fraction.coerceIn(0f, 1f)
    }

    fun updatePredictiveBackSwipeEdge(edge: Int?) {
        _predictiveBackSwipeEdge.value = edge
    }

    fun setMiniPlayerDismissing(dismissing: Boolean) {
        _isMiniPlayerDismissing.value = dismissing
    }

    fun updateQueueSheetVisibility(visible: Boolean) {
        _isQueueSheetVisible.value = visible
    }

    fun setSliderUiMounted(mounted: Boolean) {
        audioPlayerEngine.setFastProgressUpdatesEnabled(mounted)
    }

    fun onSearchNavIconDoubleTapped() {
        pendingSearchFocus = true
        _searchNavDoubleTapEvents.tryEmit(Unit)
    }

    fun consumePendingSearchFocus(): Boolean {
        val wasPending = pendingSearchFocus
        pendingSearchFocus = false
        return wasPending
    }

    suspend fun resolveIndexedAlbumId(albumId: Long, songId: String?): Long {
        if (songId == null || (songId.toLongOrNull() ?: 0L) <= 0L) return albumId
        return musicRepository.getSong(songId).first()?.albumId ?: albumId
    }

    fun triggerAlbumNavigationFromPlayer(albumId: Long, songId: String? = null) {
        if (albumId == -1L) return
        collapsePlayerSheet()
        _albumNavigationRequests.tryEmit(albumId to songId)
    }

    fun triggerArtistNavigationFromPlayer(artistId: Long) {
        if (artistId == 0L) return
        collapsePlayerSheet()
        _artistNavigationRequests.tryEmit(artistId)
    }

    fun dismissPlaylistAndShowUndo() {
        setMiniPlayerDismissing(false)
        playlistDismissUndoStateHolder.dismissPlaylistAndShowUndo(
            scope = viewModelScope,
            currentSong = _stablePlayerState.value.currentSong,
            queue = _playerUiState.value.currentPlaybackQueue,
            queueName = _playerUiState.value.currentQueueSourceName,
            position = currentPositionMs.value,
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) },
            disconnectRemoteIfNeeded = {},
            clearPlayback = { audioPlayerEngine.stop() },
            clearStablePlaybackState = {
                _stablePlayerState.update {
                    it.copy(
                        currentSong = null,
                        currentMediaItemIndex = -1,
                        isPlaying = false,
                        playWhenReady = false,
                        totalDuration = 0L
                    )
                }
            },
            setCurrentPosition = {},
            setSheetVisible = { visible -> if (!visible) collapsePlayerSheet() }
        )
    }

    fun undoDismissPlaylist() {
        playlistDismissUndoStateHolder.undoDismissPlaylist(
            scope = viewModelScope,
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) },
            playSongs = { songs, startSong, queueName ->
                showAndPlaySong(song = startSong, queue = songs, sourceName = queueName)
            },
            seekTo = { pos -> seekTo(pos) },
            setSheetVisible = { visible -> if (!visible) collapsePlayerSheet() },
            setSheetCollapsed = { collapsePlayerSheet() },
            emitToast = { msg -> _toastEvents.emit(msg) }
        )
    }

    fun hideDismissUndoBar() {
        playlistDismissUndoStateHolder.hideDismissUndoBar { mutation ->
            _playerUiState.update(mutation)
        }
    }

    fun triggerSync() {
        viewModelScope.launch {
            val hasInitialSetup = userPreferencesRepository.initialSetupDoneFlow.first()
            if (hasInitialSetup) {
                syncGateway.sync()
            } else {
                syncGateway.fullSync(deepScan = false)
            }
        }
    }

    override fun onCleared() {
        listeningStatsTracker.finalizeCurrentSession(forceSynchronousPersistence = true)
        lyricsStateHolder.onCleared(viewModelScope)
        dailyMixStateHolder.onCleared(viewModelScope)
        searchStateHolder.onCleared(viewModelScope)
        libraryStateHolder.onCleared(viewModelScope)
        super.onCleared()
    }
}
