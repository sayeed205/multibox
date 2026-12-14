package com.hitarashi.multibox.shared.ui.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.LaunchTab
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

@Serializable
sealed interface MultiboxNavKey : NavKey {
    @Serializable data object Setup : MultiboxNavKey

    // Music root & sub-destinations
    @Serializable data object Home : MultiboxNavKey
    @Serializable data object Search : MultiboxNavKey
    @Serializable data object Library : MultiboxNavKey
    @Serializable data class AlbumDetail(
        val albumId: String,
        val highlightTrackId: String? = null
    ) : MultiboxNavKey
    @Serializable data class ArtistDetail(val artistId: String) : MultiboxNavKey
    @Serializable data class GenreDetail(val genreId: String) : MultiboxNavKey
    @Serializable data class PlaylistDetail(val playlistId: String) : MultiboxNavKey
    @Serializable data object DailyMix : MultiboxNavKey
    @Serializable data object RecentlyPlayed : MultiboxNavKey
    @Serializable data object Stats : MultiboxNavKey
    @Serializable data class Recap(val year: Int) : MultiboxNavKey
    @Serializable data class Duplicates(val highlightKey: String? = null) : MultiboxNavKey
    @Serializable data object DjSpace : MultiboxNavKey
    @Serializable data class EditTransition(val playlistId: String? = null) : MultiboxNavKey
    @Serializable data object AudioBookmarks : MultiboxNavKey
    @Serializable data class AudioBookmarkFolder(val songId: String) : MultiboxNavKey

    // Apple Music Cloud Catalog
    @Serializable data class ApplePlaylistDetail(val playlistId: String, val storefront: String? = null) : MultiboxNavKey
    @Serializable data class AppleCuratorDetail(val curatorId: String, val storefront: String? = null) : MultiboxNavKey
    @Serializable data class AppleStationDetail(val stationId: String, val storefront: String? = null) : MultiboxNavKey
    @Serializable data class AppleCharts(
        val genreId: String? = null,
        val classical: Boolean = false,
        val storefront: String? = null
    ) : MultiboxNavKey
    @Serializable data class AppleLinkFallback(val url: String, val reason: String) : MultiboxNavKey

    // Video / Movies / Shows / Anime
    @Serializable data object WatchHome : MultiboxNavKey
    @Serializable data object WatchSearch : MultiboxNavKey
    @Serializable data object WatchLibrary : MultiboxNavKey
    @Serializable data class WatchCollection(
        val collectionKind: String,
        val collectionValue: String,
        val collectionTitle: String
    ) : MultiboxNavKey
    @Serializable data class VideoDetail(
        val titleKey: String,
        val highlightEpisodeKey: String? = null
    ) : MultiboxNavKey
    @Serializable data class VideoSeasonDetail(
        val titleKey: String,
        val seasonNumber: Int,
        val highlightEpisodeKey: String? = null
    ) : MultiboxNavKey
    @Serializable data class VideoEpisodeDetail(
        val titleKey: String,
        val episodeKey: String
    ) : MultiboxNavKey
    @Serializable data class PersonDetail(
        val personKey: String,
        val name: String? = null,
        val headshotUrl: String? = null
    ) : MultiboxNavKey
    @Serializable data class VideoPlayer(
        val titleKey: String,
        val episodeKey: String
    ) : MultiboxNavKey

    // Readings (Books / Manga / Comics)
    @Serializable data object ReadingsHome : MultiboxNavKey
    @Serializable data class ReadingsSearch(val tag: String? = null) : MultiboxNavKey
    @Serializable data object ReadingsLibrary : MultiboxNavKey
    @Serializable data class ReadingDetail(val seriesKey: String) : MultiboxNavKey
    @Serializable data class ReadingReader(
        val seriesKey: String,
        val chapterKey: String
    ) : MultiboxNavKey

    // Telegram, Settings, Equalizer, Accounts & Utility
    @Serializable data object TelegramCatalog : MultiboxNavKey
    @Serializable data object Settings : MultiboxNavKey
    @Serializable data class Accounts(val highlightKey: String? = null) : MultiboxNavKey
    @Serializable data class SettingsCategory(
        val categoryId: String,
        val highlightKey: String? = null
    ) : MultiboxNavKey
    @Serializable data class PaletteStyle(val highlightKey: String? = null) : MultiboxNavKey
    @Serializable data class Experimental(val highlightKey: String? = null) : MultiboxNavKey
    @Serializable data class LyricsSettings(val highlightKey: String? = null) : MultiboxNavKey
    @Serializable data class NavBarCornerRadius(val highlightKey: String? = null) : MultiboxNavKey
    @Serializable data class ArtistSettings(val highlightKey: String? = null) : MultiboxNavKey
    @Serializable data object DelimiterConfig : MultiboxNavKey
    @Serializable data object WordDelimiterConfig : MultiboxNavKey
    @Serializable data object ExcludedDirectories : MultiboxNavKey
    @Serializable data class Equalizer(val highlightKey: String? = null) : MultiboxNavKey
    @Serializable data class DeviceCapabilities(val highlightKey: String? = null) : MultiboxNavKey
    @Serializable data object Updates : MultiboxNavKey
    @Serializable data object About : MultiboxNavKey
    @Serializable data object Licenses : MultiboxNavKey
    @Serializable data object EasterEgg : MultiboxNavKey
}

val MultiboxNavSavedStateConfig = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(MultiboxNavKey.Setup::class)
            subclass(MultiboxNavKey.Home::class)
            subclass(MultiboxNavKey.Search::class)
            subclass(MultiboxNavKey.Library::class)
            subclass(MultiboxNavKey.AlbumDetail::class)
            subclass(MultiboxNavKey.ArtistDetail::class)
            subclass(MultiboxNavKey.GenreDetail::class)
            subclass(MultiboxNavKey.PlaylistDetail::class)
            subclass(MultiboxNavKey.DailyMix::class)
            subclass(MultiboxNavKey.RecentlyPlayed::class)
            subclass(MultiboxNavKey.Stats::class)
            subclass(MultiboxNavKey.Recap::class)
            subclass(MultiboxNavKey.Duplicates::class)
            subclass(MultiboxNavKey.DjSpace::class)
            subclass(MultiboxNavKey.EditTransition::class)
            subclass(MultiboxNavKey.AudioBookmarks::class)
            subclass(MultiboxNavKey.AudioBookmarkFolder::class)
            subclass(MultiboxNavKey.ApplePlaylistDetail::class)
            subclass(MultiboxNavKey.AppleCuratorDetail::class)
            subclass(MultiboxNavKey.AppleStationDetail::class)
            subclass(MultiboxNavKey.AppleCharts::class)
            subclass(MultiboxNavKey.AppleLinkFallback::class)
            subclass(MultiboxNavKey.WatchHome::class)
            subclass(MultiboxNavKey.WatchSearch::class)
            subclass(MultiboxNavKey.WatchLibrary::class)
            subclass(MultiboxNavKey.WatchCollection::class)
            subclass(MultiboxNavKey.VideoDetail::class)
            subclass(MultiboxNavKey.VideoSeasonDetail::class)
            subclass(MultiboxNavKey.VideoEpisodeDetail::class)
            subclass(MultiboxNavKey.PersonDetail::class)
            subclass(MultiboxNavKey.VideoPlayer::class)
            subclass(MultiboxNavKey.ReadingsHome::class)
            subclass(MultiboxNavKey.ReadingsSearch::class)
            subclass(MultiboxNavKey.ReadingsLibrary::class)
            subclass(MultiboxNavKey.ReadingDetail::class)
            subclass(MultiboxNavKey.ReadingReader::class)
            subclass(MultiboxNavKey.TelegramCatalog::class)
            subclass(MultiboxNavKey.Settings::class)
            subclass(MultiboxNavKey.Accounts::class)
            subclass(MultiboxNavKey.SettingsCategory::class)
            subclass(MultiboxNavKey.PaletteStyle::class)
            subclass(MultiboxNavKey.Experimental::class)
            subclass(MultiboxNavKey.LyricsSettings::class)
            subclass(MultiboxNavKey.NavBarCornerRadius::class)
            subclass(MultiboxNavKey.ArtistSettings::class)
            subclass(MultiboxNavKey.DelimiterConfig::class)
            subclass(MultiboxNavKey.WordDelimiterConfig::class)
            subclass(MultiboxNavKey.ExcludedDirectories::class)
            subclass(MultiboxNavKey.Equalizer::class)
            subclass(MultiboxNavKey.DeviceCapabilities::class)
            subclass(MultiboxNavKey.Updates::class)
            subclass(MultiboxNavKey.About::class)
            subclass(MultiboxNavKey.Licenses::class)
            subclass(MultiboxNavKey.EasterEgg::class)
        }
    }
}

fun AppExperience.rootNavKey(): MultiboxNavKey = when (this) {
    AppExperience.MUSIC -> MultiboxNavKey.Home
    AppExperience.MOVIES,
    AppExperience.SHOWS,
    AppExperience.ANIME -> MultiboxNavKey.WatchHome
    AppExperience.READINGS -> MultiboxNavKey.ReadingsHome
}

fun String.launchTabToNavKey(): MultiboxNavKey = when (this) {
    LaunchTab.SEARCH -> MultiboxNavKey.Search
    LaunchTab.LIBRARY -> MultiboxNavKey.Library
    else -> MultiboxNavKey.Home
}

class MultiboxNavigator(
    private val backStack: NavBackStack<NavKey>
) {
    val current: NavKey? get() = backStack.lastOrNull()

    fun navigate(key: MultiboxNavKey) {
        if (backStack.lastOrNull() != key) {
            backStack.add(key)
        }
    }

    fun switchRoot(rootKey: MultiboxNavKey) {
        backStack.clear()
        backStack.add(rootKey)
    }

    fun switchExperience(experience: AppExperience) {
        switchRoot(experience.rootNavKey())
    }

    fun popBack(): Boolean {
        return if (backStack.size > 1) {
            backStack.removeLastOrNull()
            true
        } else {
            false
        }
    }
}
