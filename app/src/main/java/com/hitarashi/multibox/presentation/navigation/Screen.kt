package com.hitarashi.multibox.presentation.navigation

import android.net.Uri
import androidx.compose.runtime.Immutable


@Immutable
sealed class Screen(val route: String) {
    open val rootRoute: String get() = route
    object Home : Screen("home")
    object Search : Screen("search")
    object Library : Screen("library")
    object WatchHome : Screen("watch_home")
    object WatchSearch : Screen("watch_search")
    object WatchLibrary : Screen("watch_library")
    object WatchCollection : Screen("watch_collection/{collectionKind}/{collectionValue}/{collectionTitle}") {
        fun createRoute(collectionKind: String, collectionValue: String, collectionTitle: String): String =
            "watch_collection/${Uri.encode(collectionKind)}/${Uri.encode(collectionValue)}/${Uri.encode(collectionTitle)}"
    }
    object MoviesHome : Screen("movies_home")
    object ReadingsHome : Screen("readings_home")
    object ReadingsSearch : Screen("readings_search?tag={tag}") {
        override val rootRoute: String = "readings_search"
        fun createRoute(tag: String? = null): String =
            if (tag.isNullOrBlank()) rootRoute else "$rootRoute?tag=${Uri.encode(tag.trim())}"
    }
    object ReadingsLibrary : Screen("readings_library")
    object ReadingDetail : Screen("reading_detail/{seriesKey}") {
        fun createRoute(seriesKey: String) = "reading_detail/${Uri.encode(seriesKey)}"
    }
    object ReadingReader : Screen("reading_reader/{seriesKey}/{chapterKey}") {
        fun createRoute(seriesKey: String, chapterKey: String) =
            "reading_reader/${Uri.encode(seriesKey)}/${Uri.encode(chapterKey)}"
    }
    object Settings : Screen("settings")
    object Accounts : Screen("settings_accounts?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "settings_accounts?highlightKey=$highlightKey" else "settings_accounts"
    }
    object SettingsCategory : Screen("settings_category/{categoryId}?highlightKey={highlightKey}") {
        fun createRoute(categoryId: String, highlightKey: String? = null) =
            if (highlightKey != null) "settings_category/$categoryId?highlightKey=$highlightKey" else "settings_category/$categoryId"
    }
    object PaletteStyle : Screen("palette_style_settings?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "palette_style_settings?highlightKey=$highlightKey" else "palette_style_settings"
    }
    object Experimental : Screen("experimental_settings?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "experimental_settings?highlightKey=$highlightKey" else "experimental_settings"
    }
    object LyricsSettings : Screen("lyrics_settings?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "lyrics_settings?highlightKey=$highlightKey" else "lyrics_settings"
    }
    object NavBarCrRad : Screen("nav_bar_corner_radius?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "nav_bar_corner_radius?highlightKey=$highlightKey" else "nav_bar_corner_radius"
    }
    object PlaylistDetail : Screen("playlist_detail/{playlistId}") {
        fun createRoute(playlistId: String) = "playlist_detail/$playlistId"
    }

    object  DailyMixScreen : Screen("daily_mix")
    object RecentlyPlayed : Screen("recently_played")
    object Stats : Screen("stats")
    object Recap : Screen("recap/{year}") {
        fun createRoute(year: Int) = "recap/$year"
    }
    object Duplicates : Screen("duplicates?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "duplicates?highlightKey=$highlightKey" else "duplicates"
    }
    object GenreDetail : Screen("genre_detail/{genreId}") {
        fun createRoute(genreId: String) = "genre_detail/$genreId"
    }
    object DJSpace : Screen("dj_space")
    object AlbumDetail : Screen("album_detail/{albumId}?highlightTrackId={highlightTrackId}") {
        fun createRoute(albumId: Long) = "album_detail/$albumId"
        fun createAppleRoute(appleAlbumId: String, highlightTrackId: String? = null): String {
            val encodedAlbum = android.net.Uri.encode("apple:$appleAlbumId")
            return if (!highlightTrackId.isNullOrBlank()) {
                "album_detail/$encodedAlbum?highlightTrackId=${android.net.Uri.encode(highlightTrackId)}"
            } else {
                "album_detail/$encodedAlbum"
            }
        }
    }

    object ArtistDetail : Screen("artist_detail/{artistId}") {
        fun createRoute(artistId: Long) = "artist_detail/$artistId"
        fun createAppleRoute(appleArtistId: String) =
            "artist_detail/${android.net.Uri.encode("apple:$appleArtistId")}"
    }

    object ApplePlaylistDetail : Screen("apple_playlist_detail/{playlistId}?storefront={storefront}") {
        fun createRoute(playlistId: String, storefront: String? = null): String {
            val base = "apple_playlist_detail/${Uri.encode(playlistId)}"
            return if (!storefront.isNullOrBlank()) "$base?storefront=${Uri.encode(storefront)}" else base
        }
    }

    object AppleCuratorDetail : Screen("apple_curator_detail/{curatorId}?storefront={storefront}") {
        fun createRoute(curatorId: String, storefront: String? = null): String {
            val base = "apple_curator_detail/${Uri.encode(curatorId)}"
            return if (!storefront.isNullOrBlank()) "$base?storefront=${Uri.encode(storefront)}" else base
        }
    }

    object AppleStationDetail : Screen("apple_station_detail/{stationId}?storefront={storefront}") {
        fun createRoute(stationId: String, storefront: String? = null): String {
            val base = "apple_station_detail/${Uri.encode(stationId)}"
            return if (!storefront.isNullOrBlank()) "$base?storefront=${Uri.encode(storefront)}" else base
        }
    }

    object AppleCharts : Screen("apple_charts?genreId={genreId}&classical={classical}&storefront={storefront}") {
        fun createRoute(
            genreId: String? = null,
            classical: Boolean = false,
            storefront: String? = null
        ): String {
            val params = buildList {
                if (!genreId.isNullOrBlank()) add("genreId=${Uri.encode(genreId)}")
                if (classical) add("classical=true")
                if (!storefront.isNullOrBlank()) add("storefront=${Uri.encode(storefront)}")
            }
            return if (params.isEmpty()) "apple_charts" else "apple_charts?${params.joinToString("&")}"
        }
    }

    object AppleLinkFallback : Screen("apple_link_fallback?url={url}&reason={reason}") {
        fun createRoute(url: String, reason: String): String =
            "apple_link_fallback?url=${Uri.encode(url)}&reason=${Uri.encode(reason)}"
    }

    object EditTransition : Screen("edit_transition?playlistId={playlistId}") {
        fun createRoute(playlistId: String?) =
            if (playlistId != null) "edit_transition?playlistId=$playlistId" else "edit_transition"
    }

    object About : Screen("about")
    object Licenses : Screen("licenses")
    object EasterEgg : Screen("easter_egg")

    object ArtistSettings : Screen("artist_settings?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "artist_settings?highlightKey=$highlightKey" else "artist_settings"
    }
    object DelimiterConfig : Screen("delimiter_config")
    object WordDelimiterConfig : Screen("word_delimiter_config")
    object ExcludedDirectories : Screen("excluded_directories")
    object Equalizer : Screen("equalizer?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "equalizer?highlightKey=$highlightKey" else "equalizer"
    }
    object DeviceCapabilities : Screen("device_capabilities?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "device_capabilities?highlightKey=$highlightKey" else "device_capabilities"
    }
    object Updates : Screen("updates")

    object AudioBookmarks : Screen("audio_bookmarks")
    object AudioBookmarkFolder : Screen("audio_bookmarks/{songId}") {
        fun createRoute(songId: String) = "audio_bookmarks/${Uri.encode(songId)}"
    }
    object TelegramCatalog : Screen("telegram_catalog")
    object VideoDetail : Screen("video_detail/{titleKey}?highlightKey={highlightKey}") {
        fun createRoute(titleKey: String, highlightEpisodeKey: String? = null): String =
            if (!highlightEpisodeKey.isNullOrBlank()) {
                "video_detail/${Uri.encode(titleKey)}?highlightKey=${Uri.encode(highlightEpisodeKey)}"
            } else {
                "video_detail/${Uri.encode(titleKey)}"
            }
    }
    object VideoSeasonDetail : Screen("video_season/{titleKey}/{seasonNumber}?highlightKey={highlightKey}") {
        fun createRoute(titleKey: String, seasonNumber: Int, highlightEpisodeKey: String? = null): String =
            if (!highlightEpisodeKey.isNullOrBlank()) {
                "video_season/${Uri.encode(titleKey)}/$seasonNumber?highlightKey=${Uri.encode(highlightEpisodeKey)}"
            } else {
                "video_season/${Uri.encode(titleKey)}/$seasonNumber"
            }
    }
    object VideoEpisodeDetail : Screen("video_episode/{titleKey}/{episodeKey}") {
        fun createRoute(titleKey: String, episodeKey: String) =
            "video_episode/${Uri.encode(titleKey)}/${Uri.encode(episodeKey)}"
    }
    object PersonDetail : Screen("video_person/{personKey}?name={name}&headshot={headshot}") {
        fun createRoute(
            personKey: String,
            name: String? = null,
            headshotUrl: String? = null
        ): String {
            val base = "video_person/${Uri.encode(personKey)}"
            val queryParts = buildList {
                if (!name.isNullOrBlank()) add("name=${Uri.encode(name)}")
                if (!headshotUrl.isNullOrBlank()) add("headshot=${Uri.encode(headshotUrl)}")
            }
            return if (queryParts.isEmpty()) base else "$base?${queryParts.joinToString("&")}"
        }
    }
    object VideoPlayer : Screen("video_player/{titleKey}/{episodeKey}") {
        fun createRoute(titleKey: String, episodeKey: String) =
            "video_player/${Uri.encode(titleKey)}/${Uri.encode(episodeKey)}"
    }

}
