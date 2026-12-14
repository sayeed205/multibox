package com.hitarashi.multibox.presentation.viewmodel

import androidx.compose.runtime.Immutable
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.preferences.AlbumArtQuality
import com.hitarashi.multibox.data.preferences.CarouselStyle
import com.hitarashi.multibox.data.preferences.FullPlayerLoadingTweaks
import com.hitarashi.multibox.data.preferences.NavBarStyle
import com.hitarashi.multibox.data.preferences.ThemePreference
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class PlaybackAudioMetadata(
    val mediaId: String? = null,
    val mimeType: String? = null,
    val bitrate: Int? = null,
    val sampleRate: Int? = null,
    val channelCount: Int? = null,
    val bitDepth: Int? = null
)

@Immutable
data class FullPlayerSlice(
    val currentSongArtists: ImmutableList<Artist> = persistentListOf(),
    val lyricsSyncOffset: Int = 0,
    val albumArtQuality: AlbumArtQuality = AlbumArtQuality.MEDIUM,
    val audioMetadata: PlaybackAudioMetadata = PlaybackAudioMetadata(),
    val showPlayerFileInfo: Boolean = true,
    val immersiveLyricsEnabled: Boolean = false,
    val immersiveLyricsTimeout: Long = 4000L,
    val isImmersiveTemporarilyDisabled: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val bluetoothName: String? = null
)

@Immutable
data class PlayerConfigSlice(
    val navBarCornerRadius: Int = 32,
    val navBarStyle: String = NavBarStyle.DEFAULT,
    val carouselStyle: String = CarouselStyle.NO_PEEK,
    val fullPlayerLoadingTweaks: FullPlayerLoadingTweaks = FullPlayerLoadingTweaks(),
    val tapBackgroundClosesPlayer: Boolean = false,
    val useSmoothCorners: Boolean = true,
    val playerThemePreference: String = ThemePreference.ALBUM_ART,
    val miniPlayerSwipeToSkip: Boolean = false
)
