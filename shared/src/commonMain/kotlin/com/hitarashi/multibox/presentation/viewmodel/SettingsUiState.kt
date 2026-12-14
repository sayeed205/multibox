package com.hitarashi.multibox.presentation.viewmodel

import com.hitarashi.multibox.data.backup.model.BackupHistoryEntry
import com.hitarashi.multibox.data.backup.model.RestorePlan
import com.hitarashi.multibox.data.backup.model.ValidationError
import com.hitarashi.multibox.data.model.AudioOutputMode
import com.hitarashi.multibox.data.model.LyricsSourcePreference
import com.hitarashi.multibox.data.preferences.AlbumArtColorAccuracy
import com.hitarashi.multibox.data.preferences.AlbumArtPaletteStyle
import com.hitarashi.multibox.data.preferences.AlbumArtQuality
import com.hitarashi.multibox.data.preferences.AppLanguage
import com.hitarashi.multibox.data.preferences.AppThemeMode
import com.hitarashi.multibox.data.preferences.CarouselStyle
import com.hitarashi.multibox.data.preferences.CollagePattern
import com.hitarashi.multibox.data.preferences.DEFAULT_LYRICS_DUET_LAYOUT_ENABLED
import com.hitarashi.multibox.data.preferences.DEFAULT_LYRICS_FONT_SIZE_SP
import com.hitarashi.multibox.data.preferences.DEFAULT_SHOW_LYRICS_BACKGROUND_VOCALS
import com.hitarashi.multibox.data.preferences.FullPlayerLoadingTweaks
import com.hitarashi.multibox.data.preferences.InterfaceAppearance
import com.hitarashi.multibox.data.preferences.LaunchTab
import com.hitarashi.multibox.data.preferences.LibraryNavigationMode
import com.hitarashi.multibox.data.preferences.LyricsWordHighlightStyle
import com.hitarashi.multibox.data.preferences.NavBarStyle
import com.hitarashi.multibox.data.preferences.PreviousButtonBehavior
import com.hitarashi.multibox.data.preferences.SupplementaryLyricsScale
import com.hitarashi.multibox.data.preferences.SwipeToQueueAction
import com.hitarashi.multibox.data.preferences.ThemePreference
import com.hitarashi.multibox.data.preferences.ThemePreset
import com.hitarashi.multibox.lyrics.LyricsTranslationLanguages
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

data class SettingsUiState(
    val isLoadingDirectories: Boolean = false,
    val appLanguageTag: String = AppLanguage.SYSTEM.tag,
    val appThemeMode: String = AppThemeMode.FOLLOW_SYSTEM,
    val globalNowPlayingThemeEnabled: Boolean = false,
    val themePreset: String = ThemePreset.DEFAULT,
    val interfaceAppearance: InterfaceAppearance = InterfaceAppearance(),
    val playerThemePreference: String = ThemePreference.ALBUM_ART,
    val albumArtPaletteStyle: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default,
    val albumArtColorAccuracy: Int = AlbumArtColorAccuracy.DEFAULT,
    val mockGenresEnabled: Boolean = false,
    val navBarCornerRadius: Int = 32,
    val navBarStyle: String = NavBarStyle.DEFAULT,
    val navBarCompactMode: Boolean = false,
    val carouselStyle: String = CarouselStyle.NO_PEEK,
    val libraryNavigationMode: String = LibraryNavigationMode.TAB_ROW,
    val launchTab: String = LaunchTab.HOME,
    val keepPlayingInBackground: Boolean = true,
    val keepScreenAwakeWhilePlaying: Boolean = false,
    val resumeOnHeadsetReconnect: Boolean = false,
    val showQueueHistory: Boolean = true,
    val isCrossfadeEnabled: Boolean = false,
    val smartCrossfadeEnabled: Boolean = false,
    val audioOutputMode: AudioOutputMode = AudioOutputMode.SYSTEM_DEFAULT,
    val pcmFloatOutputSupported: Boolean = true,
    val bitPerfectUsbOutputSupported: Boolean = false,
    val crossfadeDuration: Int = 2000,
    val persistentShuffleEnabled: Boolean = false,
    val folderBackGestureNavigation: Boolean = true,
    val lyricsSourcePreference: LyricsSourcePreference = LyricsSourcePreference.API_FIRST,
    val autoScanLrcFiles: Boolean = false,
    val externalLyricsEnabled: Boolean = true,
    val lyricsProviderOrder: List<com.hitarashi.multibox.core.lyrics.LyricsProviderId> =
        com.hitarashi.multibox.core.lyrics.LyricsProviderId.defaultPriorityOrder(),
    val lyricsEnabledProviders: Set<com.hitarashi.multibox.core.lyrics.LyricsProviderId> =
        com.hitarashi.multibox.core.lyrics.LyricsProviderId.defaultEnabledSet(),
    val lyricsPreferWordSynced: Boolean = true,
    val blockedDirectories: Set<String> = emptySet(),
    val appRebrandDialogShown: Boolean = false,
    val fullPlayerLoadingTweaks: FullPlayerLoadingTweaks = FullPlayerLoadingTweaks(),
    val showPlayerFileInfo: Boolean = true,
    val showScrollbar: Boolean = true,
    val albumArtQuality: AlbumArtQuality = AlbumArtQuality.MEDIUM,
    val albumArtCacheLimitMb: Int = 200,
    val tapBackgroundClosesPlayer: Boolean = false,
    val miniPlayerSwipeToSkip: Boolean = false,
    val autoplayOnSkip: Boolean = true,
    val previousButtonBehavior: PreviousButtonBehavior = PreviousButtonBehavior.DEFAULT,
    val swipeToQueueAction: SwipeToQueueAction = SwipeToQueueAction.DEFAULT,
    val hapticsEnabled: Boolean = true,
    val immersiveLyricsEnabled: Boolean = false,
    val immersiveLyricsTimeout: Long = 4000L,
    val useAnimatedLyrics: Boolean = false,
    val animatedLyricsBlurEnabled: Boolean = true,
    val animatedLyricsBlurStrength: Float = 2.5f,
    val lyricsFontSizeSp: Float = DEFAULT_LYRICS_FONT_SIZE_SP,
    val supplementaryLyricsScale: SupplementaryLyricsScale = SupplementaryLyricsScale.STANDARD,
    val lyricsWordHighlightStyle: LyricsWordHighlightStyle = LyricsWordHighlightStyle.DEFAULT,
    val lyricsDuetLayoutEnabled: Boolean = DEFAULT_LYRICS_DUET_LAYOUT_ENABLED,
    val showLyricsBackgroundVocals: Boolean = DEFAULT_SHOW_LYRICS_BACKGROUND_VOCALS,
    val autoTranslateLyricsEnabled: Boolean = false,
    val lyricsTranslationTargetLanguage: String = LyricsTranslationLanguages.defaultTargetCode(),
    val telegramLiveProfileMusicEnabled: Boolean = false,
    val autoDownloadLikedEnabled: Boolean = false,
    val autoDownloadWifiOnly: Boolean = true,
    val backupInfoDismissed: Boolean = false,
    val isDataTransferInProgress: Boolean = false,
    val restorePlan: RestorePlan? = null,
    val backupHistory: ImmutableList<BackupHistoryEntry> = persistentListOf(),
    val backupValidationErrors: List<ValidationError> = emptyList(),
    val isInspectingBackup: Boolean = false,
    // Encrypted backup password prompt state
    val pendingEncryptedBackupUri: String? = null,
    val wrongBackupPassword: Boolean = false,
    val collagePattern: CollagePattern = CollagePattern.default,
    val collageAutoRotate: Boolean = false,
    val minSongDuration: Int = 10000,
    val minTracksPerAlbum: Int = 1,
    val groupLocalAlbumsByTitle: Boolean = false,
    val minTracksPerArtist: Int = 1,
    val replayGainEnabled: Boolean = false,
    val replayGainUseAlbumGain: Boolean = false,
    val usbDacExclusiveAccess: Boolean = false
)

data class FailedSongInfo(
    val id: String,
    val title: String,
    val artist: String
)

data class LyricsRefreshProgress(
    val totalSongs: Int = 0,
    val currentCount: Int = 0,
    val savedCount: Int = 0,
    val notFoundCount: Int = 0,
    val skippedCount: Int = 0,
    val isComplete: Boolean = false,
    val failedSongs: List<FailedSongInfo> = emptyList()
) {
    val hasProgress: Boolean get() = totalSongs > 0
    val progress: Float get() = if (totalSongs > 0) currentCount.toFloat() / totalSongs else 0f
    val hasFailedSongs: Boolean get() = failedSongs.isNotEmpty()
}
