package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.data.applemusic.TelegramAutoDownloadCoordinator
import com.hitarashi.multibox.data.backup.BackupGateway
import com.hitarashi.multibox.data.backup.format.BackupEncryptedException
import com.hitarashi.multibox.data.backup.format.BackupWrongPassphraseException
import com.hitarashi.multibox.data.backup.model.BackupHistoryEntry
import com.hitarashi.multibox.data.backup.model.BackupOperationType
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.BackupTransferProgressUpdate
import com.hitarashi.multibox.data.backup.model.RestoreResult
import com.hitarashi.multibox.data.model.AudioOutputMode
import com.hitarashi.multibox.data.model.LyricsSourcePreference
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.AlbumArtColorAccuracy
import com.hitarashi.multibox.data.preferences.AlbumArtPaletteStyle
import com.hitarashi.multibox.data.preferences.AlbumArtQuality
import com.hitarashi.multibox.data.preferences.AppLanguage
import com.hitarashi.multibox.data.preferences.CarouselStyle
import com.hitarashi.multibox.data.preferences.CollagePattern
import com.hitarashi.multibox.data.preferences.FullPlayerLoadingTweaks
import com.hitarashi.multibox.data.preferences.LibraryNavigationMode
import com.hitarashi.multibox.data.preferences.LyricsWordHighlightStyle
import com.hitarashi.multibox.data.preferences.PreviousButtonBehavior
import com.hitarashi.multibox.data.preferences.SupplementaryLyricsScale
import com.hitarashi.multibox.data.preferences.SwipeToQueueAction
import com.hitarashi.multibox.data.preferences.ThemePreferencesRepository
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.LyricsRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.worker.LibrarySyncGateway
import com.hitarashi.multibox.data.worker.SyncProgress
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import com.hitarashi.multibox.presentation.viewmodel.FailedSongInfo
import com.hitarashi.multibox.presentation.viewmodel.LyricsRefreshProgress
import com.hitarashi.multibox.presentation.viewmodel.SettingsUiState
import com.hitarashi.multibox.shared.ui.platform.PlatformAppBridge
import com.hitarashi.multibox.utils.DirectoryRuleResolver
import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private sealed interface SettingsUiUpdate {
    data class Group1(
        val appRebrandDialogShown: Boolean,
        val appThemeMode: String,
        val playerThemePreference: String,
        val albumArtPaletteStyle: AlbumArtPaletteStyle,
        val albumArtColorAccuracy: Int,
        val mockGenresEnabled: Boolean,
        val navBarCornerRadius: Int,
        val navBarStyle: String,
        val navBarCompactMode: Boolean,
        val libraryNavigationMode: String,
        val carouselStyle: String,
        val launchTab: String,
        val showPlayerFileInfo: Boolean,
        val globalNowPlayingThemeEnabled: Boolean
    ) : SettingsUiUpdate
    
    data class Group2(
        val keepPlayingInBackground: Boolean,
        val resumeOnHeadsetReconnect: Boolean,
        val showQueueHistory: Boolean,
        val isCrossfadeEnabled: Boolean,
        val audioOutputMode: AudioOutputMode,
        val crossfadeDuration: Int,
        val persistentShuffleEnabled: Boolean,
        val folderBackGestureNavigation: Boolean,
        val lyricsSourcePreference: LyricsSourcePreference,
        val autoScanLrcFiles: Boolean,
        val blockedDirectories: Set<String>,
        val hapticsEnabled: Boolean,
        val immersiveLyricsEnabled: Boolean,
        val immersiveLyricsTimeout: Long,
        val animatedLyricsBlurEnabled: Boolean,
        val animatedLyricsBlurStrength: Float
    ) : SettingsUiUpdate
}

@OptIn(ExperimentalCoroutinesApi::class)
open class SettingsViewModel(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val librarySyncGateway: LibrarySyncGateway,
    private val lyricsRepository: LyricsRepository,
    private val musicRepository: MusicRepository,
    private val backupGateway: BackupGateway,
    private val telegramAutoDownloadCoordinator: TelegramAutoDownloadCoordinator,
    private val platformGateway: SettingsPlatformGateway = DefaultSettingsPlatformGateway,
    private val textProvider: BackupTransferTextProvider = DefaultBackupTransferTextProvider,
    private val appScope: CoroutineScope,
    directoriesLoadingFlow: Flow<Boolean> = emptyFlow()
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    val isLoadingDirectories: StateFlow<Boolean> = _uiState.map { it.isLoadingDirectories }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    private val pcmFloatOutputSupported = platformGateway.pcmFloatOutputSupported
    private val bitPerfectUsbOutputSupported = platformGateway.bitPerfectUsbOutputSupported

    private var hasPendingDirectoryRuleChanges = false
    private var latestDirectoryRuleUpdateJob: Job? = null

    val isSyncing: StateFlow<Boolean> = librarySyncGateway.isSyncing
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val syncProgress: StateFlow<SyncProgress> = librarySyncGateway.syncProgress
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SyncProgress()
        )

    private val _dataTransferEvents = Channel<String>(Channel.BUFFERED)
    val dataTransferEvents: Flow<String> = _dataTransferEvents.receiveAsFlow()

    init {
        viewModelScope.launch {
            backupGateway.getBackupHistory().collect { history ->
                _uiState.update { it.copy(backupHistory = history.toImmutableList()) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.collagePatternFlow.collect { pattern ->
                _uiState.update { it.copy(collagePattern = pattern) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.collageAutoRotateFlow.collect { autoRotate ->
                _uiState.update { it.copy(collageAutoRotate = autoRotate) }
            }
        }

        viewModelScope.launch {
            themePreferencesRepository.themePresetFlow.collect { preset ->
                _uiState.update { it.copy(themePreset = preset) }
            }
        }
        viewModelScope.launch {
            themePreferencesRepository.interfaceAppearanceFlow.collect { appearance ->
                _uiState.update { it.copy(interfaceAppearance = appearance) }
            }
        }
    }

    private val _dataTransferProgress = MutableStateFlow<BackupTransferProgressUpdate?>(null)
    val dataTransferProgress: StateFlow<BackupTransferProgressUpdate?> = _dataTransferProgress.asStateFlow()

    init {
        _uiState.update {
            it.copy(
                pcmFloatOutputSupported = pcmFloatOutputSupported,
                bitPerfectUsbOutputSupported = bitPerfectUsbOutputSupported,
                appLanguageTag = platformGateway.currentLanguageTag()
            )
        }

        viewModelScope.launch {
            combine<Any?, SettingsUiUpdate.Group1>(
                userPreferencesRepository.appRebrandDialogShownFlow,
                themePreferencesRepository.appThemeModeFlow,
                themePreferencesRepository.playerThemePreferenceFlow,
                themePreferencesRepository.albumArtPaletteStyleFlow,
                themePreferencesRepository.albumArtColorAccuracyFlow,
                userPreferencesRepository.mockGenresEnabledFlow,
                userPreferencesRepository.navBarCornerRadiusFlow,
                userPreferencesRepository.navBarStyleFlow,
                userPreferencesRepository.navBarCompactModeFlow,
                userPreferencesRepository.libraryNavigationModeFlow,
                userPreferencesRepository.carouselStyleFlow,
                userPreferencesRepository.launchTabFlow,
                userPreferencesRepository.showPlayerFileInfoFlow,
                themePreferencesRepository.globalNowPlayingThemeEnabledFlow
            ) { values ->
                SettingsUiUpdate.Group1(
                    appRebrandDialogShown = values[0] as Boolean,
                    appThemeMode = values[1] as String,
                    playerThemePreference = values[2] as String,
                    albumArtPaletteStyle = values[3] as AlbumArtPaletteStyle,
                    albumArtColorAccuracy = values[4] as Int,
                    mockGenresEnabled = values[5] as Boolean,
                    navBarCornerRadius = values[6] as Int,
                    navBarStyle = values[7] as String,
                    navBarCompactMode = values[8] as Boolean,
                    libraryNavigationMode = values[9] as String,
                    carouselStyle = values[10] as String,
                    launchTab = values[11] as String,
                    showPlayerFileInfo = values[12] as Boolean,
                    globalNowPlayingThemeEnabled = values[13] as Boolean
                )
            }.collect { update ->
                _uiState.update { state ->
                    state.copy(
                        appRebrandDialogShown = update.appRebrandDialogShown,
                        appThemeMode = update.appThemeMode,
                        playerThemePreference = update.playerThemePreference,
                        albumArtPaletteStyle = update.albumArtPaletteStyle,
                        albumArtColorAccuracy = update.albumArtColorAccuracy,
                        mockGenresEnabled = update.mockGenresEnabled,
                        navBarCornerRadius = update.navBarCornerRadius,
                        navBarStyle = update.navBarStyle,
                        navBarCompactMode = update.navBarCompactMode,
                        libraryNavigationMode = update.libraryNavigationMode,
                        carouselStyle = update.carouselStyle,
                        launchTab = update.launchTab,
                        showPlayerFileInfo = update.showPlayerFileInfo,
                        globalNowPlayingThemeEnabled = update.globalNowPlayingThemeEnabled
                    )
                }
            }
        }
        
        viewModelScope.launch {
            combine<Any?, SettingsUiUpdate.Group2>(
                userPreferencesRepository.keepPlayingInBackgroundFlow,
                userPreferencesRepository.resumeOnHeadsetReconnectFlow,
                userPreferencesRepository.showQueueHistoryFlow,
                userPreferencesRepository.isCrossfadeEnabledFlow,
                userPreferencesRepository.audioOutputModeFlow,
                userPreferencesRepository.crossfadeDurationFlow,
                userPreferencesRepository.persistentShuffleEnabledFlow,
                userPreferencesRepository.folderBackGestureNavigationFlow,
                userPreferencesRepository.lyricsSourcePreferenceFlow,
                userPreferencesRepository.autoScanLrcFilesFlow,
                userPreferencesRepository.blockedDirectoriesFlow,
                userPreferencesRepository.hapticsEnabledFlow,
                userPreferencesRepository.immersiveLyricsEnabledFlow,
                userPreferencesRepository.immersiveLyricsTimeoutFlow,
                userPreferencesRepository.animatedLyricsBlurEnabledFlow,
                userPreferencesRepository.animatedLyricsBlurStrengthFlow
            ) { values ->
                val requestedAudioOutputMode = values[4] as AudioOutputMode
                SettingsUiUpdate.Group2(
                    keepPlayingInBackground = values[0] as Boolean,
                    resumeOnHeadsetReconnect = values[1] as Boolean,
                    showQueueHistory = values[2] as Boolean,
                    isCrossfadeEnabled = values[3] as Boolean,
                    audioOutputMode = supportedOrDefault(requestedAudioOutputMode),
                    crossfadeDuration = values[5] as Int,
                    persistentShuffleEnabled = values[6] as Boolean,
                    folderBackGestureNavigation = values[7] as Boolean,
                    lyricsSourcePreference = values[8] as LyricsSourcePreference,
                    autoScanLrcFiles = values[9] as Boolean,
                    blockedDirectories = @Suppress("UNCHECKED_CAST") (values[10] as Set<String>),
                    hapticsEnabled = values[11] as Boolean,
                    immersiveLyricsEnabled = values[12] as Boolean,
                    immersiveLyricsTimeout = values[13] as Long,
                    animatedLyricsBlurEnabled = values[14] as Boolean,
                    animatedLyricsBlurStrength = values[15] as Float
                )
            }.collect { update ->
                _uiState.update { state ->
                    state.copy(
                        keepPlayingInBackground = update.keepPlayingInBackground,
                        resumeOnHeadsetReconnect = update.resumeOnHeadsetReconnect,
                        showQueueHistory = update.showQueueHistory,
                        isCrossfadeEnabled = update.isCrossfadeEnabled,
                        audioOutputMode = update.audioOutputMode,
                        crossfadeDuration = update.crossfadeDuration,
                        persistentShuffleEnabled = update.persistentShuffleEnabled,
                        folderBackGestureNavigation = update.folderBackGestureNavigation,
                        lyricsSourcePreference = update.lyricsSourcePreference,
                        autoScanLrcFiles = update.autoScanLrcFiles,
                        blockedDirectories = update.blockedDirectories,
                        hapticsEnabled = update.hapticsEnabled,
                        immersiveLyricsEnabled = update.immersiveLyricsEnabled,
                        immersiveLyricsTimeout = update.immersiveLyricsTimeout,
                        animatedLyricsBlurEnabled = update.animatedLyricsBlurEnabled,
                        animatedLyricsBlurStrength = update.animatedLyricsBlurStrength
                    )
                }
            }
        }
        
        viewModelScope.launch {
            userPreferencesRepository.smartCrossfadeEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(smartCrossfadeEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.keepScreenAwakeWhilePlayingFlow.collect { enabled ->
                _uiState.update { it.copy(keepScreenAwakeWhilePlaying = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exclusiveUsbAudioEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(usbDacExclusiveAccess = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.fullPlayerLoadingTweaksFlow.collect { tweaks ->
                _uiState.update { it.copy(fullPlayerLoadingTweaks = tweaks) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.useAnimatedLyricsFlow.collect { enabled ->
                _uiState.update { it.copy(useAnimatedLyrics = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsFontSizeFlow.collect { fontSizeSp ->
                _uiState.update { it.copy(lyricsFontSizeSp = fontSizeSp) }
            }
        }

        viewModelScope.launch {
            combine(
                userPreferencesRepository.supplementaryLyricsScaleFlow,
                userPreferencesRepository.autoDownloadLikedEnabledFlow,
                userPreferencesRepository.autoDownloadWifiOnlyFlow
            ) { supplementaryScale, autoDownloadLiked, autoDownloadWifiOnly ->
                Triple(supplementaryScale, autoDownloadLiked, autoDownloadWifiOnly)
            }.collect { (supplementaryScale, autoDownloadLiked, autoDownloadWifiOnly) ->
                _uiState.update {
                    it.copy(
                        supplementaryLyricsScale = supplementaryScale,
                        autoDownloadLikedEnabled = autoDownloadLiked,
                        autoDownloadWifiOnly = autoDownloadWifiOnly
                    )
                }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsProviderOrderFlow.collect { order ->
                _uiState.update { it.copy(lyricsProviderOrder = order) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsEnabledProvidersFlow.collect { enabled ->
                _uiState.update { it.copy(lyricsEnabledProviders = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsPreferWordSyncedFlow.collect { prefer ->
                _uiState.update { it.copy(lyricsPreferWordSynced = prefer) }
            }
        }

        viewModelScope.launch {
            combine(
                userPreferencesRepository.autoTranslateLyricsEnabledFlow,
                userPreferencesRepository.lyricsTranslationTargetLanguageFlow,
                userPreferencesRepository.telegramLiveProfileMusicEnabledFlow
            ) { autoTranslate, targetLang, tgLiveProfileMusic ->
                Triple(autoTranslate, targetLang, tgLiveProfileMusic)
            }
                .collect { (autoTranslate, targetLang, tgLiveProfileMusic) ->
                    _uiState.update {
                        it.copy(
                            autoTranslateLyricsEnabled = autoTranslate,
                            lyricsTranslationTargetLanguage = targetLang,
                            telegramLiveProfileMusicEnabled = tgLiveProfileMusic
                        )
                    }
                }
        }

        viewModelScope.launch {
            combine(
                userPreferencesRepository.lyricsWordHighlightStyleFlow,
                userPreferencesRepository.lyricsDuetLayoutEnabledFlow,
                userPreferencesRepository.showLyricsBackgroundVocalsFlow
            ) { highlightStyle, duetLayoutEnabled, showBackgroundVocals ->
                Triple(highlightStyle, duetLayoutEnabled, showBackgroundVocals)
            }.collect { (highlightStyle, duetLayoutEnabled, showBackgroundVocals) ->
                _uiState.update {
                    it.copy(
                        lyricsWordHighlightStyle = highlightStyle,
                        lyricsDuetLayoutEnabled = duetLayoutEnabled,
                        showLyricsBackgroundVocals = showBackgroundVocals
                    )
                }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.externalLyricsEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(externalLyricsEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.backupInfoDismissedFlow.collect { dismissed ->
                _uiState.update { it.copy(backupInfoDismissed = dismissed) }
            }
        }

        viewModelScope.launch {
            directoriesLoadingFlow.collect { loading ->
                _uiState.update { it.copy(isLoadingDirectories = loading) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.albumArtQualityFlow.collect { quality ->
                _uiState.update { it.copy(albumArtQuality = quality) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.albumArtCacheLimitMbFlow.collect { limitMb ->
                _uiState.update { it.copy(albumArtCacheLimitMb = limitMb) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.tapBackgroundClosesPlayerFlow.collect { enabled ->
                _uiState.update { it.copy(tapBackgroundClosesPlayer = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.miniPlayerSwipeToSkipFlow.collect { enabled ->
                _uiState.update { it.copy(miniPlayerSwipeToSkip = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.autoplayOnSkipFlow.collect { enabled ->
                _uiState.update { it.copy(autoplayOnSkip = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.previousButtonBehaviorFlow.collect { behavior ->
                _uiState.update { it.copy(previousButtonBehavior = behavior) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.swipeToQueueActionFlow.collect { action ->
                _uiState.update { it.copy(swipeToQueueAction = action) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.minSongDurationFlow.collect { duration ->
                _uiState.update { it.copy(minSongDuration = duration) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.minTracksPerAlbumFlow.collect { minTracks ->
                _uiState.update { it.copy(minTracksPerAlbum = minTracks) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.groupLocalAlbumsByTitleFlow.collect { enabled ->
                _uiState.update { it.copy(groupLocalAlbumsByTitle = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.minTracksPerArtistFlow.collect { minTracks ->
                _uiState.update { it.copy(minTracksPerArtist = minTracks) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.replayGainEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(replayGainEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.replayGainUseAlbumGainFlow.collect { useAlbum ->
                _uiState.update { it.copy(replayGainUseAlbumGain = useAlbum) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.showScrollbarFlow.collect { enabled ->
                _uiState.update { it.copy(showScrollbar = enabled) }
            }
        }
    }

    fun setAppRebrandDialogShown(wasShown: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAppRebrandDialogShown(wasShown)
        }
    }

    protected fun setDirectoriesLoading(loading: Boolean) {
        _uiState.update { it.copy(isLoadingDirectories = loading) }
    }

    fun trackPendingDirectoryRuleChange(job: Job) {
        hasPendingDirectoryRuleChanges = true
        latestDirectoryRuleUpdateJob = job
    }

    fun applyPendingDirectoryRuleChanges() {
        if (!hasPendingDirectoryRuleChanges) return
        hasPendingDirectoryRuleChanges = false
        val pendingUpdate = latestDirectoryRuleUpdateJob
        appScope.launch {
            pendingUpdate?.join()
            librarySyncGateway.forceRefresh()
        }
    }

    override fun onCleared() {
        applyPendingDirectoryRuleChanges()
        super.onCleared()
    }

    fun setPlayerThemePreference(preference: String) {
        viewModelScope.launch {
            themePreferencesRepository.setPlayerThemePreference(preference)
        }
    }

    fun setGlobalNowPlayingThemeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themePreferencesRepository.setGlobalNowPlayingThemeEnabled(enabled)
        }
    }

    fun setThemePreset(preset: String) {
        viewModelScope.launch {
            themePreferencesRepository.setThemePreset(preset)
        }
    }

    fun setUseSystemFont(enabled: Boolean) {
        viewModelScope.launch { themePreferencesRepository.setUseSystemFont(enabled) }
    }

    fun setInterfaceScale(scalePercent: Int) {
        viewModelScope.launch { themePreferencesRepository.setInterfaceScale(scalePercent) }
    }

    fun setAlbumArtPaletteStyle(style: AlbumArtPaletteStyle) {
        viewModelScope.launch {
            themePreferencesRepository.setAlbumArtPaletteStyle(style)
        }
    }

    fun setAlbumArtPaletteSettings(
        style: AlbumArtPaletteStyle,
        accuracyLevel: Int
    ) {
        viewModelScope.launch {
            themePreferencesRepository.setAlbumArtPaletteSettings(style, accuracyLevel)
        }
    }

    suspend fun getAlbumArtPalettePreview(
        uriString: String,
        style: AlbumArtPaletteStyle,
        accuracyLevel: Int
    ): ColorSchemePair? {
        return platformGateway.getPreviewColorScheme(
            albumArtUri = uriString,
            paletteStyle = style,
            colorAccuracyLevel = accuracyLevel
        )
    }

    fun setCollagePattern(pattern: CollagePattern) {
        viewModelScope.launch {
            userPreferencesRepository.setCollagePattern(pattern)
        }
    }

    fun setCollageAutoRotate(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setCollageAutoRotate(enabled)
        }
    }

    fun setAppLanguage(languageTag: String) {
        val normalized = AppLanguage.normalize(languageTag)
        platformGateway.applyLanguage(normalized)
        _uiState.update { it.copy(appLanguageTag = normalized) }
    }

    fun setAppThemeMode(mode: String) {
        viewModelScope.launch {
            themePreferencesRepository.setAppThemeMode(mode)
        }
    }

    fun setNavBarStyle(style: String) {
        viewModelScope.launch {
            userPreferencesRepository.setNavBarStyle(style)
        }
    }

    fun setNavBarCompactMode(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setNavBarCompactMode(enabled)
        }
    }

    fun setShowScrollbar(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowScrollbar(enabled)
        }
    }

    fun setLibraryNavigationMode(mode: String) {
        viewModelScope.launch {
            userPreferencesRepository.setLibraryNavigationMode(mode)
        }
    }

    fun setCarouselStyle(style: String) {
        viewModelScope.launch {
            userPreferencesRepository.setCarouselStyle(style)
        }
    }

    fun setShowPlayerFileInfo(show: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowPlayerFileInfo(show)
        }
    }

    fun setLaunchTab(tab: String) {
        viewModelScope.launch {
            userPreferencesRepository.setLaunchTab(tab)
        }
    }

    val activeExperience = userPreferencesRepository.activeExperienceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.hitarashi.multibox.data.preferences.AppExperience.MUSIC)

    fun setActiveExperience(experience: com.hitarashi.multibox.data.preferences.AppExperience) {
        viewModelScope.launch {
            userPreferencesRepository.setActiveExperience(experience)
        }
    }

    val videoAutoplayNext = userPreferencesRepository.videoAutoplayNextFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setVideoAutoplayNext(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setVideoAutoplayNext(enabled)
        }
    }

    val videoDefaultQuality = userPreferencesRepository.videoDefaultQualityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "Auto")

    fun setVideoDefaultQuality(quality: String) {
        viewModelScope.launch {
            userPreferencesRepository.setVideoDefaultQuality(quality)
        }
    }

    val videoPreferredAudioLang = userPreferencesRepository.videoPreferredAudioLangFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "Auto")

    fun setVideoPreferredAudioLang(lang: String) {
        viewModelScope.launch {
            userPreferencesRepository.setVideoPreferredAudioLang(lang)
        }
    }

    val videoPreferredSubLang = userPreferencesRepository.videoPreferredSubLangFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "Auto")

    fun setVideoPreferredSubLang(lang: String) {
        viewModelScope.launch {
            userPreferencesRepository.setVideoPreferredSubLang(lang)
        }
    }

    fun setKeepPlayingInBackground(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setKeepPlayingInBackground(enabled)
        }
    }

    fun setKeepScreenAwakeWhilePlaying(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setKeepScreenAwakeWhilePlaying(enabled)
        }
    }

    fun setResumeOnHeadsetReconnect(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setResumeOnHeadsetReconnect(enabled)
        }
    }

    fun setAudioOutputMode(mode: AudioOutputMode) {
        viewModelScope.launch {
            userPreferencesRepository.setAudioOutputMode(supportedOrDefault(mode))
        }
    }

    fun setUsbDacExclusiveAccess(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExclusiveUsbAudioEnabled(enabled)
        }
    }

    private fun supportedOrDefault(mode: AudioOutputMode): AudioOutputMode = when {
        mode == AudioOutputMode.PCM_FLOAT && !pcmFloatOutputSupported -> AudioOutputMode.SYSTEM_DEFAULT
        mode == AudioOutputMode.BIT_PERFECT_USB && !bitPerfectUsbOutputSupported -> AudioOutputMode.SYSTEM_DEFAULT
        else -> mode
    }

    fun setShowQueueHistory(show: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowQueueHistory(show)
        }
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setCrossfadeEnabled(enabled)
        }
    }

    fun setCrossfadeDuration(duration: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setCrossfadeDuration(duration)
        }
    }

    fun setSmartCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setSmartCrossfadeEnabled(enabled)
        }
    }

    val playbackSpeed: StateFlow<Float> = userPreferencesRepository.playbackSpeedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1.0f)

    fun setPlaybackSpeed(speed: Float) {
        viewModelScope.launch {
            userPreferencesRepository.setPlaybackSpeed(speed)
        }
    }

    fun setPersistentShuffleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setPersistentShuffleEnabled(enabled)
        }
    }

    fun setFolderBackGestureNavigation(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFolderBackGestureNavigation(enabled)
        }
    }

    fun setLyricsSourcePreference(preference: LyricsSourcePreference) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsSourcePreference(preference)
        }
    }

    fun setAutoScanLrcFiles(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoScanLrcFiles(enabled)
        }
    }

    fun setExternalLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExternalLyricsEnabled(enabled)
        }
    }

    fun setLyricsPreferWordSynced(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsPreferWordSynced(enabled)
        }
    }

    fun toggleLyricsProvider(
        providerId: com.hitarashi.multibox.core.lyrics.LyricsProviderId,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            val current = _uiState.value.lyricsEnabledProviders
            val updated = if (enabled) current + providerId else current - providerId
            userPreferencesRepository.setLyricsEnabledProviders(updated)
        }
    }

    fun moveLyricsProvider(
        providerId: com.hitarashi.multibox.core.lyrics.LyricsProviderId,
        delta: Int
    ) {
        viewModelScope.launch {
            val order = _uiState.value.lyricsProviderOrder.toMutableList()
            val index = order.indexOf(providerId)
            if (index < 0) return@launch
            val target = (index + delta).coerceIn(0, order.lastIndex)
            if (target == index) return@launch
            order.removeAt(index)
            order.add(target, providerId)
            userPreferencesRepository.setLyricsProviderOrder(order)
        }
    }

    fun setDelayAllFullPlayerContent(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelayAllFullPlayerContent(enabled)
        }
    }

    fun setDelayAlbumCarousel(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelayAlbumCarousel(enabled)
        }
    }

    fun setDelaySongMetadata(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelaySongMetadata(enabled)
        }
    }

    fun setDelayProgressBar(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelayProgressBar(enabled)
        }
    }

    fun setDelayControls(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelayControls(enabled)
        }
    }

    fun setFullPlayerPlaceholders(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerPlaceholders(enabled)
            if (!enabled) {
                userPreferencesRepository.setTransparentPlaceholders(false)
            }
        }
    }

    fun setTransparentPlaceholders(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setTransparentPlaceholders(enabled)
        }
    }

    fun setFullPlayerPlaceholdersOnClose(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerPlaceholdersOnClose(enabled)
        }
    }

    fun setFullPlayerSwitchOnDragRelease(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerSwitchOnDragRelease(enabled)
        }
    }

    fun setFullPlayerAppearThreshold(thresholdPercent: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerAppearThreshold(thresholdPercent)
        }
    }

    fun setFullPlayerCloseThreshold(thresholdPercent: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerCloseThreshold(thresholdPercent)
        }
    }

    fun setUseAnimatedLyrics(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setUseAnimatedLyrics(enabled)
        }
    }

    fun setAnimatedLyricsBlurEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAnimatedLyricsBlurEnabled(enabled)
        }
    }

    fun setLyricsFontSize(fontSizeSp: Float) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsFontSize(fontSizeSp)
        }
    }

    fun setSupplementaryLyricsScale(scale: SupplementaryLyricsScale) {
        viewModelScope.launch {
            userPreferencesRepository.setSupplementaryLyricsScale(scale)
        }
    }

    fun setAnimatedLyricsBlurStrength(strength: Float) {
        viewModelScope.launch {
            userPreferencesRepository.setAnimatedLyricsBlurStrength(strength)
        }
    }

    fun setLyricsWordHighlightStyle(style: LyricsWordHighlightStyle) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsWordHighlightStyle(style)
        }
    }

    fun setLyricsDuetLayoutEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsDuetLayoutEnabled(enabled)
        }
    }

    fun setShowLyricsBackgroundVocals(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowLyricsBackgroundVocals(enabled)
        }
    }

    fun setAutoTranslateLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoTranslateLyricsEnabled(enabled)
        }
    }

    fun setLyricsTranslationTargetLanguage(languageCode: String) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsTranslationTargetLanguage(languageCode)
        }
    }

    fun setTelegramLiveProfileMusicEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setTelegramLiveProfileMusicEnabled(enabled)
        }
    }

    fun setAutoDownloadLikedEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoDownloadLikedEnabled(enabled)
            if (enabled) {
                telegramAutoDownloadCoordinator.syncAllLikedIfEnabled()
            }
        }
    }

    fun setAutoDownloadWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoDownloadWifiOnly(wifiOnly)
            if (!wifiOnly && _uiState.value.autoDownloadLikedEnabled) {
                telegramAutoDownloadCoordinator.syncAllLikedIfEnabled()
            }
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            if (isSyncing.value) return@launch
            librarySyncGateway.forceRefresh()
        }
    }

    /**
     * Performs a full library rescan - rescans all files from scratch.
     * Use when songs are missing or metadata is incorrect.
     */
    fun fullSyncLibrary() {
        viewModelScope.launch {
            if (isSyncing.value) return@launch
            librarySyncGateway.fullSync()
        }
    }

    fun setMinSongDuration(durationMs: Int) {
        viewModelScope.launch {
            if (durationMs == _uiState.value.minSongDuration) return@launch
            userPreferencesRepository.setMinSongDuration(durationMs)
            librarySyncGateway.fullSync(deepScan = false)
        }
    }

    fun setMinTracksPerAlbum(minTracks: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setMinTracksPerAlbum(minTracks)
        }
    }

    fun setGroupLocalAlbumsByTitle(enabled: Boolean) {
        appScope.launch(Dispatchers.Main.immediate) {
            userPreferencesRepository.setGroupLocalAlbumsByTitle(enabled)
            librarySyncGateway.forceRefresh()
        }
    }

    fun setMinTracksPerArtist(minTracks: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setMinTracksPerArtist(minTracks)
        }
    }

    fun setReplayGainEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setReplayGainEnabled(enabled)
        }
    }

    fun setReplayGainUseAlbumGain(useAlbumGain: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setReplayGainUseAlbumGain(useAlbumGain)
        }
    }

    fun setImmersiveLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setImmersiveLyricsEnabled(enabled)
        }
    }

    fun setImmersiveLyricsTimeout(timeout: Long) {
        viewModelScope.launch {
            userPreferencesRepository.setImmersiveLyricsTimeout(timeout)
        }
    }

    /**
     * Rebuilds local MediaStore-backed songs from scratch while preserving cloud sources.
     * Local imported lyrics, favorites, and user metadata edits are removed for rebuilt songs.
     * Use when local library data is corrupted or as a last resort.
     */
    fun rebuildDatabase() {
        viewModelScope.launch {
            if (isSyncing.value) return@launch
            librarySyncGateway.rebuildDatabase()
        }
    }

    fun setNavBarCornerRadius(radius: Int) {
        viewModelScope.launch { userPreferencesRepository.setNavBarCornerRadius(radius) }
    }
    /**
     * Triggers a test crash to verify the crash handler is working correctly.
     * This should only be used for testing in Developer Options.
     */
    fun triggerTestCrash() {
        throw RuntimeException(platformGateway.testCrashMessage())
    }

    fun resetSetupFlow() {
        viewModelScope.launch {
            userPreferencesRepository.setInitialSetupDone(false)
        }
    }

    val albumArtQuality: StateFlow<AlbumArtQuality> = userPreferencesRepository.albumArtQualityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AlbumArtQuality.MEDIUM)

    val useSmoothCorners: StateFlow<Boolean> = userPreferencesRepository.useSmoothCornersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val tapBackgroundClosesPlayer: StateFlow<Boolean> = userPreferencesRepository.tapBackgroundClosesPlayerFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val useFolderAlbumArt: StateFlow<Boolean> = userPreferencesRepository.useFolderAlbumArtFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setAlbumArtQuality(quality: AlbumArtQuality) {
        viewModelScope.launch {
            userPreferencesRepository.setAlbumArtQuality(quality)
        }
    }

    fun setAlbumArtCacheLimitMb(limitMb: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setAlbumArtCacheLimitMb(limitMb)
            platformGateway.updateAlbumArtCacheLimitMb(limitMb)
        }
    }

    /**
     * Folder covers outrank embedded artwork, so flipping this in either direction invalidates
     * every cached cover and every "no art" marker: they were all resolved under the old
     * precedence. The rescan then rebuilds each song's stored artwork URI.
     */
    fun setUseFolderAlbumArt(enabled: Boolean) {
        viewModelScope.launch {
            platformGateway.setFolderArtworkEnabled(enabled)
        }
    }

    fun setUseSmoothCorners(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setUseSmoothCorners(enabled)
        }
    }

    fun setMiniPlayerSwipeToSkip(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setMiniPlayerSwipeToSkip(enabled)
        }
    }

    fun setAutoplayOnSkip(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoplayOnSkip(enabled)
        }
    }

    fun setPreviousButtonBehavior(behavior: PreviousButtonBehavior) {
        viewModelScope.launch {
            userPreferencesRepository.setPreviousButtonBehavior(behavior)
        }
    }

    fun setSwipeToQueueAction(action: SwipeToQueueAction) {
        viewModelScope.launch {
            userPreferencesRepository.setSwipeToQueueAction(action)
        }
    }

    fun setTapBackgroundClosesPlayer(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setTapBackgroundClosesPlayer(enabled)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setHapticsEnabled(enabled)
        }
    }

    fun setBackupInfoDismissed(dismissed: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setBackupInfoDismissed(dismissed)
        }
    }

    fun exportAppData(uri: String, sections: Set<BackupSection>, passphrase: String? = null) {
        if (sections.isEmpty() || _uiState.value.isDataTransferInProgress) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDataTransferInProgress = true) }
            _dataTransferProgress.value = BackupTransferProgressUpdate(
                operation = BackupOperationType.EXPORT,
                step = 0,
                totalSteps = 1,
                title = textProvider.preparingBackupTitle(),
                detail = textProvider.startingBackupTaskDetail(),
            )
            val result = backupGateway.export(uri, sections, passphrase) { progress ->
                _dataTransferProgress.value = progress
            }
            result.fold(
                onSuccess = { _dataTransferEvents.send(textProvider.dataExportedSuccess()) },
                onFailure = {
                    _dataTransferEvents.send(
                        textProvider.exportFailed(it.message)
                    )
                },
            )
            delay(300)
            _uiState.update { it.copy(isDataTransferInProgress = false) }
            _dataTransferProgress.value = null
        }
    }

    fun inspectBackupFile(uri: String, passphrase: String? = null) {
        if (_uiState.value.isInspectingBackup) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspectingBackup = true,
                    backupValidationErrors = emptyList(),
                    restorePlan = null,
                    wrongBackupPassword = false
                )
            }
            val result = backupGateway.inspectBackup(uri, passphrase)
            result.fold(
                onSuccess = { plan ->
                    _uiState.update {
                        it.copy(
                            restorePlan = plan,
                            isInspectingBackup = false,
                            pendingEncryptedBackupUri = null,
                            wrongBackupPassword = false
                        )
                    }
                },
                onFailure = { error ->
                    when (error) {
                        is BackupEncryptedException -> _uiState.update {
                            it.copy(isInspectingBackup = false, pendingEncryptedBackupUri = uri)
                        }
                        is BackupWrongPassphraseException -> _uiState.update {
                            it.copy(
                                isInspectingBackup = false,
                                pendingEncryptedBackupUri = uri,
                                wrongBackupPassword = true
                            )
                        }
                        else -> {
                            _dataTransferEvents.send(
                                textProvider.invalidBackupFormat(error.message)
                            )
                            _uiState.update { it.copy(isInspectingBackup = false) }
                        }
                    }
                }
            )
        }
    }

    /** Called when the user dismisses the encrypted-backup password prompt. */
    fun dismissEncryptedBackupPrompt() {
        _uiState.update {
            it.copy(
                pendingEncryptedBackupUri = null,
                wrongBackupPassword = false
            )
        }
    }

    fun updateRestorePlanSelection(selectedModules: Set<BackupSection>) {
        _uiState.update { state ->
            state.restorePlan?.let { plan ->
                state.copy(restorePlan = plan.copy(selectedModules = selectedModules))
            } ?: state
        }
    }

    fun restoreFromPlan(uri: String) {
        val plan = _uiState.value.restorePlan ?: return
        if (plan.selectedModules.isEmpty() || _uiState.value.isDataTransferInProgress) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDataTransferInProgress = true) }
            _dataTransferProgress.value = BackupTransferProgressUpdate(
                operation = BackupOperationType.IMPORT,
                step = 0,
                totalSteps = 1,
                title = textProvider.preparingRestoreTitle(),
                detail = textProvider.startingTaskDetail(),
            )
            val result = backupGateway.restore(uri, plan) { progress ->
                _dataTransferProgress.value = progress
            }.getOrElse { error ->
                RestoreResult.TotalFailure(error.message ?: textProvider.unknownError())
            }
            when (result) {
                is RestoreResult.Success -> {
                    _dataTransferEvents.send(textProvider.dataRestoredSuccess())
                    librarySyncGateway.sync()
                }
                is RestoreResult.PartialFailure -> {
                    val failedNames = result.failed.entries.joinToString { "${it.key.label}: ${it.value}" }
                    _dataTransferEvents.send(
                        textProvider.restorePartialUnresolved(failedNames)
                    )
                    if (result.succeeded.isNotEmpty() || !result.rolledBack) {
                        librarySyncGateway.sync()
                    }
                }
                is RestoreResult.TotalFailure -> {
                    _dataTransferEvents.send(textProvider.restoreFailed(result.error))
                }
            }
            delay(300)
            _uiState.update { it.copy(isDataTransferInProgress = false, restorePlan = null) }
            _dataTransferProgress.value = null
        }
    }

    fun clearRestorePlan() {
        _uiState.value.restorePlan?.backupUri?.let { planUri ->
            runCatching { backupGateway.discardDecryptedBackup(planUri) }
        }
        _uiState.update {
            it.copy(
                restorePlan = null,
                backupValidationErrors = emptyList(),
                pendingEncryptedBackupUri = null,
                wrongBackupPassword = false
            )
        }
    }

    fun removeBackupHistoryEntry(entry: BackupHistoryEntry) {
        viewModelScope.launch {
            backupGateway.removeBackupHistoryEntry(entry.uri)
        }
    }

    // --- KMP File Explorer State for ExcludedDirectoriesScreen ---

    private val _availableStorages = MutableStateFlow<ImmutableList<StorageInfo>>(persistentListOf())
    val availableStorages: StateFlow<ImmutableList<StorageInfo>> = _availableStorages.asStateFlow()

    private val _selectedStorageIndex = MutableStateFlow(0)
    val selectedStorageIndex: StateFlow<Int> = _selectedStorageIndex.asStateFlow()

    private val _currentPath = MutableStateFlow("")
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _currentDirectoryChildren = MutableStateFlow<ImmutableList<DirectoryEntry>>(persistentListOf())
    val currentDirectoryChildren: StateFlow<ImmutableList<DirectoryEntry>> = _currentDirectoryChildren.asStateFlow()

    private val _isExplorerPriming = MutableStateFlow(false)
    val isExplorerPriming: StateFlow<Boolean> = _isExplorerPriming.asStateFlow()

    private val _isExplorerReady = MutableStateFlow(false)
    val isExplorerReady: StateFlow<Boolean> = _isExplorerReady.asStateFlow()

    private val _isCurrentDirectoryResolved = MutableStateFlow(true)
    val isCurrentDirectoryResolved: StateFlow<Boolean> = _isCurrentDirectoryResolved.asStateFlow()

    private val _allAudioFolders = MutableStateFlow<ImmutableList<DirectoryEntry>>(persistentListOf())
    val allAudioFolders: StateFlow<ImmutableList<DirectoryEntry>> = _allAudioFolders.asStateFlow()

    private val _isLoadingAllAudioFolders = MutableStateFlow(false)
    val isLoadingAllAudioFolders: StateFlow<Boolean> = _isLoadingAllAudioFolders.asStateFlow()

    private var cachedBridge: PlatformAppBridge? = null

    fun explorerRoot(): String {
        val storages = _availableStorages.value
        val idx = _selectedStorageIndex.value.coerceIn(0, (storages.size - 1).coerceAtLeast(0))
        return storages.getOrNull(idx)?.path ?: "/"
    }

    fun isAtRoot(): Boolean {
        val current = _currentPath.value.trimEnd('/')
        val root = explorerRoot().trimEnd('/')
        return current.isEmpty() || current == root
    }

    fun openExplorer(bridge: PlatformAppBridge) {
        cachedBridge = bridge
        val roots = bridge.defaultStorageRoots().map { StorageInfo(path = it.path, displayName = it.displayName) }
        _availableStorages.value = roots.toImmutableList()
        val root = explorerRoot()
        if (_currentPath.value.isBlank() || _isExplorerReady.value.not()) {
            _currentPath.value = root
        }
        loadDirectory(_currentPath.value.ifBlank { root }, bridge)
    }

    fun refreshExplorer(bridge: PlatformAppBridge? = cachedBridge) {
        val activeBridge = bridge ?: return
        loadDirectory(_currentPath.value.ifBlank { explorerRoot() }, activeBridge)
    }

    fun selectStorage(index: Int, bridge: PlatformAppBridge? = cachedBridge) {
        val activeBridge = bridge ?: return
        val storages = _availableStorages.value
        if (index !in storages.indices) return
        _selectedStorageIndex.value = index
        loadDirectory(storages[index].path, activeBridge)
    }

    fun navigateUp(bridge: PlatformAppBridge? = cachedBridge) {
        val activeBridge = bridge ?: return
        val root = explorerRoot().trimEnd('/')
        val current = _currentPath.value.trimEnd('/')
        if (current == root || !current.contains('/')) return
        val parent = current.substringBeforeLast('/').ifBlank { "/" }
        loadDirectory(parent, activeBridge)
    }

    fun loadDirectory(path: String, bridge: PlatformAppBridge? = cachedBridge) {
        val activeBridge = bridge ?: return
        cachedBridge = activeBridge
        _currentPath.value = path
        viewModelScope.launch(Dispatchers.IO) {
            _isExplorerPriming.value = !_isExplorerReady.value
            _isCurrentDirectoryResolved.value = false
            val children = activeBridge.listChildDirectories(path)
            val songs = musicRepository.getAllSongsOnce()
            val allowed = userPreferencesRepository.allowedDirectoriesFlow.first()
            val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
            val resolver = DirectoryRuleResolver(allowed = allowed, blocked = blocked)
            val mapped = children.map { child ->
                val directCount = songs.count { parentDirOf(it.path) == child.canonicalPath || parentDirOf(it.path) == child.path }
                val prefix = child.path.trimEnd('/') + "/"
                val totalCount = songs.count { it.path.startsWith(prefix) || parentDirOf(it.path) == child.path }
                DirectoryEntry(
                    path = child.path,
                    name = child.name,
                    directAudioCount = directCount,
                    totalAudioCount = totalCount,
                    canonicalPath = child.canonicalPath,
                    displayName = child.name,
                    isBlocked = resolver.isBlocked(child.canonicalPath)
                )
            }
            _currentDirectoryChildren.value = mapped.toImmutableList()
            _isExplorerPriming.value = false
            _isExplorerReady.value = true
            _isCurrentDirectoryResolved.value = true
        }
    }

    fun toggleDirectoryAllowed(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val currentBlocked = userPreferencesRepository.blockedDirectoriesFlow.first()
            val currentAllowed = userPreferencesRepository.allowedDirectoriesFlow.first()
            val resolver = DirectoryRuleResolver(allowed = currentAllowed, blocked = currentBlocked)
            val isCurrentlyBlocked = resolver.isBlocked(path)
            val nextBlocked = if (isCurrentlyBlocked) currentBlocked - path else currentBlocked + path
            userPreferencesRepository.updateDirectorySelections(currentAllowed, nextBlocked)
            hasPendingDirectoryRuleChanges = true
            cachedBridge?.let { loadDirectory(_currentPath.value.ifBlank { explorerRoot() }, it) }
            loadAllAudioFolders()
        }
    }

    fun loadAllAudioFolders(@Suppress("UNUSED_PARAMETER") forceRefresh: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingAllAudioFolders.value = true
            val songs = musicRepository.getAllSongsOnce()
            val allowed = userPreferencesRepository.allowedDirectoriesFlow.first()
            val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
            val resolver = DirectoryRuleResolver(allowed = allowed, blocked = blocked)
            val grouped = songs.groupBy { parentDirOf(it.path) }
                .filterKeys { it.isNotBlank() }
                .entries
                .sortedBy { it.key.lowercase() }
                .map { (folderPath, folderSongs) ->
                    val folderName = folderPath.substringAfterLast('/').ifBlank { folderPath }
                    DirectoryEntry(
                        path = folderPath,
                        name = folderName,
                        directAudioCount = folderSongs.size,
                        totalAudioCount = folderSongs.size,
                        canonicalPath = folderPath,
                        displayName = folderName,
                        isBlocked = resolver.isBlocked(folderPath)
                    )
                }
            _allAudioFolders.value = grouped.toImmutableList()
            _isLoadingAllAudioFolders.value = false
        }
    }

    private fun parentDirOf(path: String): String {
        val idx = path.lastIndexOf('/')
        return if (idx > 0) path.substring(0, idx) else "/"
    }

}

@Immutable
data class StorageInfo(
    val path: String,
    val displayName: String
)

@Immutable
data class DirectoryEntry(
    val path: String,
    val name: String,
    val directAudioCount: Int,
    val totalAudioCount: Int,
    val canonicalPath: String,
    val displayName: String? = null,
    val isBlocked: Boolean = false
)
