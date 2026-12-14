package com.hitarashi.multibox.shared.ui.screens.settings.search

import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import com.hitarashi.multibox.shared.ui.screens.settings.SettingsCategory
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.about_licenses_subtitle
import multibox.shared.generated.resources.about_licenses_title
import multibox.shared.generated.resources.accounts_listenbrainz_title
import multibox.shared.generated.resources.artist_page_albums_collapsed_by_default
import multibox.shared.generated.resources.artist_page_albums_collapsed_by_default_sub
import multibox.shared.generated.resources.audio_bookmarks_title
import multibox.shared.generated.resources.device_capabilities_advanced_diagnostics_description
import multibox.shared.generated.resources.device_capabilities_advanced_diagnostics_title
import multibox.shared.generated.resources.lyrics_background_vocals_subtitle
import multibox.shared.generated.resources.lyrics_background_vocals_title
import multibox.shared.generated.resources.lyrics_duet_layout_subtitle
import multibox.shared.generated.resources.lyrics_duet_layout_title
import multibox.shared.generated.resources.lyrics_highlight_style_subtitle
import multibox.shared.generated.resources.lyrics_highlight_style_title
import multibox.shared.generated.resources.playback_speed_description
import multibox.shared.generated.resources.presentation_batch_f_exp_lyric_blur_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_lyric_blur_title
import multibox.shared.generated.resources.presentation_batch_f_refresh_library_subtitle
import multibox.shared.generated.resources.presentation_batch_f_refresh_library_title
import multibox.shared.generated.resources.presentation_batch_g_artist_extract_from_title
import multibox.shared.generated.resources.presentation_batch_g_artist_extract_from_title_sub
import multibox.shared.generated.resources.presentation_batch_g_artist_group_by_album_artist
import multibox.shared.generated.resources.presentation_batch_g_artist_group_by_album_artist_sub
import multibox.shared.generated.resources.presentation_batch_g_artist_item_char_delimiters
import multibox.shared.generated.resources.presentation_batch_g_artist_item_word_delimiters
import multibox.shared.generated.resources.presentation_batch_g_stats_title
import multibox.shared.generated.resources.setcat_about_multibox_subtitle
import multibox.shared.generated.resources.setcat_about_multibox_title
import multibox.shared.generated.resources.setcat_album_art_cache_limit
import multibox.shared.generated.resources.setcat_album_art_palette_title
import multibox.shared.generated.resources.setcat_app_language_desc
import multibox.shared.generated.resources.setcat_app_language_label
import multibox.shared.generated.resources.setcat_app_theme_desc
import multibox.shared.generated.resources.setcat_app_theme_label
import multibox.shared.generated.resources.setcat_artists_subtitle
import multibox.shared.generated.resources.setcat_artists_title
import multibox.shared.generated.resources.setcat_audio_output_mode_description
import multibox.shared.generated.resources.setcat_audio_output_mode_title
import multibox.shared.generated.resources.setcat_auto_hide_delay_desc
import multibox.shared.generated.resources.setcat_auto_hide_delay_label
import multibox.shared.generated.resources.setcat_auto_rotate_patterns_subtitle
import multibox.shared.generated.resources.setcat_auto_rotate_patterns_title
import multibox.shared.generated.resources.setcat_autoplay_on_skip_subtitle
import multibox.shared.generated.resources.setcat_autoplay_on_skip_title
import multibox.shared.generated.resources.setcat_battery_optimization_subtitle
import multibox.shared.generated.resources.setcat_battery_optimization_title
import multibox.shared.generated.resources.setcat_carousel_style_desc
import multibox.shared.generated.resources.setcat_carousel_style_label
import multibox.shared.generated.resources.setcat_collage_pattern_desc
import multibox.shared.generated.resources.setcat_collage_pattern_label
import multibox.shared.generated.resources.setcat_compact_mode_subtitle
import multibox.shared.generated.resources.setcat_compact_mode_title
import multibox.shared.generated.resources.setcat_crossfade_desc
import multibox.shared.generated.resources.setcat_crossfade_duration
import multibox.shared.generated.resources.setcat_crossfade_label
import multibox.shared.generated.resources.setcat_default_tab_desc
import multibox.shared.generated.resources.setcat_default_tab_label
import multibox.shared.generated.resources.setcat_excluded_directories_subtitle
import multibox.shared.generated.resources.setcat_excluded_directories_title
import multibox.shared.generated.resources.setcat_experimental_subtitle
import multibox.shared.generated.resources.setcat_experimental_title
import multibox.shared.generated.resources.setcat_export_backup_title
import multibox.shared.generated.resources.setcat_external_lyrics_subtitle
import multibox.shared.generated.resources.setcat_external_lyrics_title
import multibox.shared.generated.resources.setcat_find_duplicates_subtitle
import multibox.shared.generated.resources.setcat_find_duplicates_title
import multibox.shared.generated.resources.setcat_folder_album_art_subtitle
import multibox.shared.generated.resources.setcat_folder_album_art_title
import multibox.shared.generated.resources.setcat_folder_back_gesture_subtitle
import multibox.shared.generated.resources.setcat_folder_back_gesture_title
import multibox.shared.generated.resources.setcat_force_daily_mix_subtitle
import multibox.shared.generated.resources.setcat_force_daily_mix_title
import multibox.shared.generated.resources.setcat_force_palette_subtitle
import multibox.shared.generated.resources.setcat_force_palette_title
import multibox.shared.generated.resources.setcat_force_stats_subtitle
import multibox.shared.generated.resources.setcat_force_stats_title
import multibox.shared.generated.resources.setcat_gain_mode_desc
import multibox.shared.generated.resources.setcat_gain_mode_label
import multibox.shared.generated.resources.setcat_global_now_playing_theme_subtitle
import multibox.shared.generated.resources.setcat_global_now_playing_theme_title
import multibox.shared.generated.resources.setcat_group_local_albums_by_title
import multibox.shared.generated.resources.setcat_group_local_albums_by_title_subtitle
import multibox.shared.generated.resources.setcat_haptic_feedback_subtitle
import multibox.shared.generated.resources.setcat_haptic_feedback_title
import multibox.shared.generated.resources.setcat_headphones_resume_subtitle
import multibox.shared.generated.resources.setcat_headphones_resume_title
import multibox.shared.generated.resources.setcat_immersive_lyrics_subtitle
import multibox.shared.generated.resources.setcat_immersive_lyrics_title
import multibox.shared.generated.resources.setcat_import_backup_subtitle
import multibox.shared.generated.resources.setcat_import_backup_title
import multibox.shared.generated.resources.setcat_interface_scale_subtitle
import multibox.shared.generated.resources.setcat_interface_scale_title
import multibox.shared.generated.resources.setcat_keep_playing_desc
import multibox.shared.generated.resources.setcat_keep_playing_label
import multibox.shared.generated.resources.setcat_keep_screen_awake_subtitle
import multibox.shared.generated.resources.setcat_keep_screen_awake_title
import multibox.shared.generated.resources.setcat_library_navigation_desc
import multibox.shared.generated.resources.setcat_library_navigation_label
import multibox.shared.generated.resources.setcat_lyrics_auto_translate_subtitle
import multibox.shared.generated.resources.setcat_lyrics_auto_translate_title
import multibox.shared.generated.resources.setcat_lyrics_font_size_subtitle
import multibox.shared.generated.resources.setcat_lyrics_font_size_title
import multibox.shared.generated.resources.setcat_lyrics_source_priority_desc
import multibox.shared.generated.resources.setcat_lyrics_source_priority_label
import multibox.shared.generated.resources.setcat_lyrics_subtitle
import multibox.shared.generated.resources.setcat_lyrics_title
import multibox.shared.generated.resources.setcat_lyrics_translation_lang_subtitle
import multibox.shared.generated.resources.setcat_lyrics_translation_lang_title
import multibox.shared.generated.resources.setcat_m3u_sync_disabled_subtitle
import multibox.shared.generated.resources.setcat_m3u_sync_now_subtitle
import multibox.shared.generated.resources.setcat_m3u_sync_now_title
import multibox.shared.generated.resources.setcat_m3u_sync_title
import multibox.shared.generated.resources.setcat_min_song_duration
import multibox.shared.generated.resources.setcat_min_tracks_per_album
import multibox.shared.generated.resources.setcat_min_tracks_per_artist
import multibox.shared.generated.resources.setcat_mini_player_swipe_to_skip_subtitle
import multibox.shared.generated.resources.setcat_mini_player_swipe_to_skip_title
import multibox.shared.generated.resources.setcat_navbar_corner_subtitle
import multibox.shared.generated.resources.setcat_navbar_corner_title
import multibox.shared.generated.resources.setcat_navbar_style_desc
import multibox.shared.generated.resources.setcat_navbar_style_label
import multibox.shared.generated.resources.setcat_persistent_shuffle_subtitle
import multibox.shared.generated.resources.setcat_persistent_shuffle_title
import multibox.shared.generated.resources.setcat_playback_speed
import multibox.shared.generated.resources.setcat_player_theme_desc
import multibox.shared.generated.resources.setcat_player_theme_label
import multibox.shared.generated.resources.setcat_previous_button_description
import multibox.shared.generated.resources.setcat_previous_button_title
import multibox.shared.generated.resources.setcat_replaygain_enable_subtitle
import multibox.shared.generated.resources.setcat_replaygain_enable_title
import multibox.shared.generated.resources.setcat_reset_imported_lyrics_subtitle
import multibox.shared.generated.resources.setcat_reset_imported_lyrics_title
import multibox.shared.generated.resources.setcat_show_player_file_info_subtitle
import multibox.shared.generated.resources.setcat_show_player_file_info_title
import multibox.shared.generated.resources.setcat_show_queue_history_subtitle
import multibox.shared.generated.resources.setcat_show_queue_history_title
import multibox.shared.generated.resources.setcat_show_scrollbar_subtitle
import multibox.shared.generated.resources.setcat_show_scrollbar_title
import multibox.shared.generated.resources.setcat_smart_crossfade_subtitle
import multibox.shared.generated.resources.setcat_smart_crossfade_title
import multibox.shared.generated.resources.setcat_smart_mix_history_subtitle
import multibox.shared.generated.resources.setcat_smart_mix_history_title
import multibox.shared.generated.resources.setcat_smooth_corners_subtitle
import multibox.shared.generated.resources.setcat_smooth_corners_title
import multibox.shared.generated.resources.setcat_supplementary_lyrics_scale_subtitle
import multibox.shared.generated.resources.setcat_supplementary_lyrics_scale_title
import multibox.shared.generated.resources.setcat_swipe_to_queue_description
import multibox.shared.generated.resources.setcat_swipe_to_queue_title
import multibox.shared.generated.resources.setcat_system_font_subtitle
import multibox.shared.generated.resources.setcat_system_font_title
import multibox.shared.generated.resources.setcat_tap_bg_closes_subtitle
import multibox.shared.generated.resources.setcat_tap_bg_closes_title
import multibox.shared.generated.resources.setcat_test_setup_subtitle
import multibox.shared.generated.resources.setcat_test_setup_title
import multibox.shared.generated.resources.setcat_theme_preset_desc
import multibox.shared.generated.resources.setcat_theme_preset_label
import multibox.shared.generated.resources.setcat_trigger_crash_subtitle
import multibox.shared.generated.resources.setcat_trigger_crash_title
import multibox.shared.generated.resources.settings_accounts_row_subtitle
import multibox.shared.generated.resources.settings_accounts_row_title
import multibox.shared.generated.resources.settings_category_device_capabilities_subtitle
import multibox.shared.generated.resources.settings_category_device_capabilities_title
import multibox.shared.generated.resources.settings_category_equalizer_subtitle
import multibox.shared.generated.resources.settings_category_equalizer_title
import multibox.shared.generated.resources.settings_category_readings_subtitle
import multibox.shared.generated.resources.settings_category_readings_title
import multibox.shared.generated.resources.settings_category_video_subtitle
import multibox.shared.generated.resources.settings_category_video_title
import multibox.shared.generated.resources.space_bookmarks_subtitle
import multibox.shared.generated.resources.updates_settings_subtitle
import multibox.shared.generated.resources.updates_title

object SettingsRegistry {

    val allSettings: List<SettingSpec> by lazy {
        listOf(
            SettingSpec(
                id = "library_excluded_directories",
                itemKey = "item_library_excluded_directories",
                titleRes = Res.string.setcat_excluded_directories_title,
                subtitleRes = Res.string.setcat_excluded_directories_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.ExcludedDirectories },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("folder", "ignore", "exclude", "blacklist", "directories", "hidden")
            ),
            SettingSpec(
                id = "library_artists",
                itemKey = "item_library_artists",
                titleRes = Res.string.setcat_artists_title,
                subtitleRes = Res.string.setcat_artists_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.ArtistSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("artist", "delimiters", "split", "multi artist", "parsing", "separator")
            ),
            SettingSpec(
                id = "library_group_local_albums_by_title",
                itemKey = "item_library_group_local_albums_by_title",
                titleRes = Res.string.setcat_group_local_albums_by_title,
                subtitleRes = Res.string.setcat_group_local_albums_by_title_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("album artist", "album title", "merge albums", "split albums", "compilation"),
                getValue = { it.groupLocalAlbumsByTitle },
                onToggle = { viewModel, checked -> viewModel.setGroupLocalAlbumsByTitle(checked) }
            ),
            // Rows of the artist settings page. createRoute(), not .route: the raw route
            // already ends in "?highlightKey={highlightKey}".
            SettingSpec(
                id = "artist_char_delimiters",
                itemKey = "item_artist_char_delimiters",
                titleRes = Res.string.presentation_batch_g_artist_item_char_delimiters,
                subtitleRes = Res.string.setcat_artists_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.ArtistSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "delimiter", "separator", "split artists", "multiple artists", "slash", "semicolon", "comma"
                )
            ),
            SettingSpec(
                id = "artist_word_delimiters",
                itemKey = "item_artist_word_delimiters",
                titleRes = Res.string.presentation_batch_g_artist_item_word_delimiters,
                subtitleRes = Res.string.setcat_artists_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.ArtistSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("word delimiter", "feat", "featuring", "ft", "split artists")
            ),
            // Navigable rather than SWITCH: these toggles live in ArtistSettingsViewModel,
            // not in SettingsUiState.
            SettingSpec(
                id = "artist_extract_from_title",
                itemKey = "item_artist_extract_from_title",
                titleRes = Res.string.presentation_batch_g_artist_extract_from_title,
                subtitleRes = Res.string.presentation_batch_g_artist_extract_from_title_sub,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.ArtistSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("feat in title", "featured artists", "extract artists", "song title")
            ),
            SettingSpec(
                id = "artist_group_by_album_artist",
                itemKey = "item_artist_group_by_album_artist",
                titleRes = Res.string.presentation_batch_g_artist_group_by_album_artist,
                subtitleRes = Res.string.presentation_batch_g_artist_group_by_album_artist_sub,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.ArtistSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("album artist", "group albums", "collaborations", "compilation", "organize")
            ),
            SettingSpec(
                id = "artist_albums_collapsed_by_default",
                itemKey = "item_artist_albums_collapsed_by_default",
                titleRes = Res.string.artist_page_albums_collapsed_by_default,
                subtitleRes = Res.string.artist_page_albums_collapsed_by_default_sub,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.ArtistSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("collapse", "collapsed", "expand", "fold", "artist page", "album list")
            ),
            // An action because the stats route declares no highlightKey argument to append.
            SettingSpec(
                id = "listening_stats",
                itemKey = "item_listening_stats",
                titleRes = Res.string.presentation_batch_g_stats_title,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.Stats },
                type = SettingType.ACTION,
                keywordsStatic = listOf(
                    "stats", "statistics", "listening", "history", "habits", "top songs", "most played", "heavy rotation"
                ),
                onAction = { navigate -> navigate(MultiboxNavKey.Stats) }
            ),
            SettingSpec(
                id = "library_min_duration",
                itemKey = "item_library_min_duration",
                titleRes = Res.string.setcat_min_song_duration,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("duration", "short songs", "filter", "seconds", "length")
            ),
            SettingSpec(
                id = "library_min_tracks",
                itemKey = "item_library_min_tracks",
                titleRes = Res.string.setcat_min_tracks_per_album,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("tracks", "album", "filter", "singles")
            ),
            SettingSpec(
                id = "library_min_artist_tracks",
                itemKey = "item_library_min_artist_tracks",
                titleRes = Res.string.setcat_min_tracks_per_artist,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("tracks", "artist", "filter", "songs")
            ),
            SettingSpec(
                id = "library_album_art_cache",
                itemKey = "item_library_album_art_cache",
                titleRes = Res.string.setcat_album_art_cache_limit,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("cache", "storage", "album art", "artwork", "size", "space")
            ),
            SettingSpec(
                id = "library_refresh",
                itemKey = "item_library_refresh",
                titleRes = Res.string.presentation_batch_f_refresh_library_title,
                subtitleRes = Res.string.presentation_batch_f_refresh_library_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.ACTION,
                keywordsStatic = listOf("scan", "rescan", "sync", "refresh", "rebuild", "database")
            ),
            SettingSpec(
                id = "library_m3u_sync",
                itemKey = "item_library_m3u_sync",
                titleRes = Res.string.setcat_m3u_sync_title,
                subtitleRes = Res.string.setcat_m3u_sync_disabled_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("m3u", "m3u8", "playlist", "sync", "folder", "import", "export")
            ),
            SettingSpec(
                id = "library_m3u_sync_now",
                itemKey = "item_library_m3u_sync_now",
                titleRes = Res.string.setcat_m3u_sync_now_title,
                subtitleRes = Res.string.setcat_m3u_sync_now_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.ACTION,
                keywordsStatic = listOf("m3u", "playlist", "sync now", "reconcile")
            ),
            SettingSpec(
                id = "library_smart_mix_history",
                itemKey = "item_library_smart_mix_history",
                titleRes = Res.string.setcat_smart_mix_history_title,
                subtitleRes = Res.string.setcat_smart_mix_history_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.ACTION,
                keywordsStatic = listOf("smart mix", "mix", "history", "clear", "recent requests", "historial", "borrar")
            ),
            SettingSpec(
                id = "library_folder_album_art",
                itemKey = "item_library_folder_album_art",
                titleRes = Res.string.setcat_folder_album_art_title,
                subtitleRes = Res.string.setcat_folder_album_art_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                // Navigates instead of toggling in place: enabling needs a READ_MEDIA_IMAGES
                // prompt, which only the settings screen can launch.
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "cover", "cover.jpg", "folder.jpg", "album art", "artwork", "image", "folder",
                    "artist", "artist.jpg", "artist.png", "band.jpg", "band.png", "artist photo"
                )
            ),
            SettingSpec(
                id = "library_find_duplicates",
                itemKey = "item_library_find_duplicates",
                titleRes = Res.string.setcat_find_duplicates_title,
                subtitleRes = Res.string.setcat_find_duplicates_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.Duplicates(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("duplicate", "cleanup", "copies", "same song")
            ),
            SettingSpec(
                id = "library_external_lyrics",
                itemKey = "item_library_external_lyrics",
                titleRes = Res.string.setcat_external_lyrics_title,
                subtitleRes = Res.string.setcat_external_lyrics_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("library", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("betterlyrics", "youlyplus", "binimum", "lrcred", "lrclib", "kugou", "online lyrics", "fetch", "internet", "download lyrics"),
                getValue = { it.externalLyricsEnabled },
                onToggle = { viewModel, checked -> viewModel.setExternalLyricsEnabled(checked) }
            ),

            SettingSpec(
                id = "playback_lyrics_subscreen",
                itemKey = "item_playback_lyrics_subscreen",
                titleRes = Res.string.setcat_lyrics_title,
                subtitleRes = Res.string.setcat_lyrics_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("lyrics", "words", "text", "font", "lrc", "synced lyrics")
            ),
            SettingSpec(
                id = "lyrics_font_size",
                itemKey = "item_lyrics_font_size",
                titleRes = Res.string.setcat_lyrics_font_size_title,
                subtitleRes = Res.string.setcat_lyrics_font_size_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("lyrics size", "text size", "font size", "bigger lyrics", "accessibility")
            ),
            SettingSpec(
                id = "supplementary_lyrics_scale",
                itemKey = "item_supplementary_lyrics_scale",
                titleRes = Res.string.setcat_supplementary_lyrics_scale_title,
                subtitleRes = Res.string.setcat_supplementary_lyrics_scale_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("translation size", "romanization size", "secondary lyrics", "compact", "large")
            ),
            SettingSpec(
                id = "lyrics_word_highlight",
                itemKey = "item_lyrics_word_highlight",
                titleRes = Res.string.lyrics_highlight_style_title,
                subtitleRes = Res.string.lyrics_highlight_style_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("karaoke", "word highlight", "gradient", "sweep", "fade", "word by word")
            ),
            SettingSpec(
                id = "lyrics_duet_layout",
                itemKey = "item_lyrics_duet_layout",
                titleRes = Res.string.lyrics_duet_layout_title,
                subtitleRes = Res.string.lyrics_duet_layout_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("duet", "singer", "voices", "v1", "v2", "alignment"),
                getValue = { it.lyricsDuetLayoutEnabled },
                onToggle = { viewModel, checked -> viewModel.setLyricsDuetLayoutEnabled(checked) }
            ),
            SettingSpec(
                id = "lyrics_background_vocals",
                itemKey = "item_lyrics_background_vocals",
                titleRes = Res.string.lyrics_background_vocals_title,
                subtitleRes = Res.string.lyrics_background_vocals_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("background vocals", "backing vocals", "bg", "adlib", "harmony"),
                getValue = { it.showLyricsBackgroundVocals },
                onToggle = { viewModel, checked -> viewModel.setShowLyricsBackgroundVocals(checked) }
            ),
            SettingSpec(
                id = "lyrics_auto_translate",
                itemKey = "item_lyrics_auto_translate",
                titleRes = Res.string.setcat_lyrics_auto_translate_title,
                subtitleRes = Res.string.setcat_lyrics_auto_translate_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("auto translate", "lyrics translation", "language", "cache"),
                getValue = { it.autoTranslateLyricsEnabled },
                onToggle = { viewModel, checked -> viewModel.setAutoTranslateLyricsEnabled(checked) }
            ),
            SettingSpec(
                id = "lyrics_translation_lang",
                itemKey = "item_lyrics_translation_lang",
                titleRes = Res.string.setcat_lyrics_translation_lang_title,
                subtitleRes = Res.string.setcat_lyrics_translation_lang_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("translation language", "target language", "translate lyrics")
            ),
            SettingSpec(
                id = "lyrics_animated_blur",
                itemKey = "item_lyrics_animated_blur",
                titleRes = Res.string.presentation_batch_f_exp_lyric_blur_title,
                subtitleRes = Res.string.presentation_batch_f_exp_lyric_blur_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("lyrics blur", "animated blur", "depth of field", "blur strength"),
                getValue = { it.animatedLyricsBlurEnabled },
                onToggle = { viewModel, checked -> viewModel.setAnimatedLyricsBlurEnabled(checked) }
            ),
            SettingSpec(
                id = "lyrics_source_priority",
                itemKey = "item_lyrics_source_priority",
                titleRes = Res.string.setcat_lyrics_source_priority_label,
                subtitleRes = Res.string.setcat_lyrics_source_priority_desc,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("lyrics source", "word synced", "karaoke", "betterlyrics", "youlyplus", "lrcred", "lrclib", "kugou", "priority")
            ),
            SettingSpec(
                id = "lyrics_reset_imported",
                itemKey = "item_lyrics_reset_imported",
                titleRes = Res.string.setcat_reset_imported_lyrics_title,
                subtitleRes = Res.string.setcat_reset_imported_lyrics_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.LyricsSettings(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("reset lyrics", "imported lyrics", "clear", "remove", "delete lyrics")
            ),

            SettingSpec(
                id = "accounts_hub",
                itemKey = "item_accounts_hub",
                titleRes = Res.string.settings_accounts_row_title,
                subtitleRes = Res.string.settings_accounts_row_subtitle,
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.Accounts(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("accounts", "listenbrainz", "scrobble")
            ),
            SettingSpec(
                id = "accounts_listenbrainz",
                itemKey = "item_accounts_listenbrainz",
                titleRes = Res.string.accounts_listenbrainz_title,
                subtitleStatic = "Scrobble your listens to ListenBrainz",
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.Accounts(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("scrobble", "scrobbling", "listens", "maloja", "last.fm", "history")
            ),
            SettingSpec(
                id = "telegram_live_profile_music",
                itemKey = "item_telegram_live_profile_music",
                titleStatic = "Show playing song on Telegram profile",
                subtitleStatic = "Automatically display active Telegram tracks while playing",
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.Accounts(highlightKey = it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("telegram", "profile music", "listening", "status", "now playing"),
                getValue = { it.telegramLiveProfileMusicEnabled },
                onToggle = { viewModel, checked -> viewModel.setTelegramLiveProfileMusicEnabled(checked) }
            ),
            SettingSpec(
                id = "auto_download_liked",
                itemKey = "item_auto_download_liked",
                titleStatic = "Auto-download Liked Telegram tracks",
                subtitleStatic = "Automatically save Liked Telegram songs for offline listening",
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.Accounts(highlightKey = it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("auto download", "liked", "favorite", "offline", "telegram"),
                getValue = { it.autoDownloadLikedEnabled },
                onToggle = { viewModel, checked -> viewModel.setAutoDownloadLikedEnabled(checked) }
            ),
            SettingSpec(
                id = "auto_download_wifi_only",
                itemKey = "item_auto_download_wifi_only",
                titleStatic = "Auto-download on Wi-Fi only",
                subtitleStatic = "Wait for unmetered Wi-Fi before downloading Liked tracks",
                category = SettingsCategory.LIBRARY,
                createNavigationKey = { MultiboxNavKey.Accounts(highlightKey = it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("wifi", "cellular", "mobile data", "metered", "offline", "download"),
                getValue = { it.autoDownloadWifiOnly },
                onToggle = { viewModel, checked -> viewModel.setAutoDownloadWifiOnly(checked) }
            ),

            SettingSpec(
                id = "appearance_app_language",
                itemKey = "item_appearance_app_language",
                titleRes = Res.string.setcat_app_language_label,
                subtitleRes = Res.string.setcat_app_language_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("language", "locale", "translation", "english", "region")
            ),
            SettingSpec(
                id = "appearance_app_theme",
                itemKey = "item_appearance_app_theme",
                titleRes = Res.string.setcat_app_theme_label,
                subtitleRes = Res.string.setcat_app_theme_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("dark mode", "light mode", "theme", "system", "night")
            ),
            SettingSpec(
                id = "appearance_theme_preset",
                itemKey = "item_appearance_theme_preset",
                titleRes = Res.string.setcat_theme_preset_label,
                subtitleRes = Res.string.setcat_theme_preset_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("amoled", "black", "oled", "true black", "dark", "theme", "preset")
            ),
            SettingSpec(
                id = "appearance_system_font",
                itemKey = "item_appearance_system_font",
                titleRes = Res.string.setcat_system_font_title,
                subtitleRes = Res.string.setcat_system_font_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("font", "typeface", "text", "system"),
                getValue = { it.interfaceAppearance.useSystemFont },
                onToggle = { viewModel, checked -> viewModel.setUseSystemFont(checked) }
            ),
            SettingSpec(
                id = "appearance_interface_scale",
                itemKey = "item_appearance_interface_scale",
                titleRes = Res.string.setcat_interface_scale_title,
                subtitleRes = Res.string.setcat_interface_scale_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("scale", "size", "display", "zoom")
            ),
            SettingSpec(
                id = "appearance_global_now_playing_theme",
                itemKey = "item_appearance_global_now_playing_theme",
                titleRes = Res.string.setcat_global_now_playing_theme_title,
                subtitleRes = Res.string.setcat_global_now_playing_theme_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "now playing", "album art", "dynamic colors", "app theme", "palette"
                ),
                getValue = { it.globalNowPlayingThemeEnabled },
                onToggle = { viewModel, checked ->
                    viewModel.setGlobalNowPlayingThemeEnabled(checked)
                }
            ),
            SettingSpec(
                id = "appearance_smooth_corners",
                itemKey = "item_appearance_smooth_corners",
                titleRes = Res.string.setcat_smooth_corners_title,
                subtitleRes = Res.string.setcat_smooth_corners_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("corners", "shape", "rounded", "squircle", "performance")
            ),
            SettingSpec(
                id = "appearance_show_scrollbar",
                itemKey = "item_appearance_show_scrollbar",
                titleRes = Res.string.setcat_show_scrollbar_title,
                subtitleRes = Res.string.setcat_show_scrollbar_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("scrollbar", "scroll", "fast scroll", "bar"),
                getValue = { it.showScrollbar },
                onToggle = { viewModel, checked -> viewModel.setShowScrollbar(checked) }
            ),
            SettingSpec(
                id = "appearance_player_theme",
                itemKey = "item_appearance_player_theme",
                titleRes = Res.string.setcat_player_theme_label,
                subtitleRes = Res.string.setcat_player_theme_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("player theme", "album art", "dynamic colors", "now playing")
            ),
            SettingSpec(
                id = "appearance_show_player_file_info",
                itemKey = "item_appearance_show_player_file_info",
                titleRes = Res.string.setcat_show_player_file_info_title,
                subtitleRes = Res.string.setcat_show_player_file_info_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("codec", "bitrate", "sample rate", "file info", "format"),
                getValue = { it.showPlayerFileInfo },
                onToggle = { viewModel, checked -> viewModel.setShowPlayerFileInfo(checked) }
            ),
            SettingSpec(
                id = "appearance_palette_style",
                itemKey = "item_appearance_palette_style",
                titleRes = Res.string.setcat_album_art_palette_title,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.PaletteStyle(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("palette", "color", "monet", "material you", "accent", "album colors")
            ),
            SettingSpec(
                id = "appearance_carousel_style",
                itemKey = "item_appearance_carousel_style",
                titleRes = Res.string.setcat_carousel_style_label,
                subtitleRes = Res.string.setcat_carousel_style_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("carousel", "peek", "album covers", "swipe")
            ),
            SettingSpec(
                id = "appearance_collage_pattern",
                itemKey = "item_appearance_collage_pattern",
                titleRes = Res.string.setcat_collage_pattern_label,
                subtitleRes = Res.string.setcat_collage_pattern_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("collage", "home", "your mix", "pattern", "grid")
            ),
            SettingSpec(
                id = "appearance_collage_auto_rotate",
                itemKey = "item_appearance_collage_auto_rotate",
                titleRes = Res.string.setcat_auto_rotate_patterns_title,
                subtitleRes = Res.string.setcat_auto_rotate_patterns_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("rotate", "collage", "cycle", "shuffle patterns"),
                getValue = { it.collageAutoRotate },
                onToggle = { viewModel, checked -> viewModel.setCollageAutoRotate(checked) }
            ),
            SettingSpec(
                id = "appearance_navbar_style",
                itemKey = "item_appearance_navbar_style",
                titleRes = Res.string.setcat_navbar_style_label,
                subtitleRes = Res.string.setcat_navbar_style_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("navbar", "navigation bar", "full width", "bottom bar")
            ),
            SettingSpec(
                id = "appearance_navbar_compact",
                itemKey = "item_appearance_navbar_compact",
                titleRes = Res.string.setcat_compact_mode_title,
                subtitleRes = Res.string.setcat_compact_mode_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("compact", "navbar", "icons", "height", "small"),
                getValue = { it.navBarCompactMode },
                onToggle = { viewModel, checked -> viewModel.setNavBarCompactMode(checked) }
            ),
            SettingSpec(
                id = "appearance_navbar_corner",
                itemKey = "item_appearance_navbar_corner",
                titleRes = Res.string.setcat_navbar_corner_title,
                subtitleRes = Res.string.setcat_navbar_corner_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.NavBarCornerRadius(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("corner radius", "rounded", "navbar", "roundness")
            ),
            SettingSpec(
                id = "appearance_immersive_lyrics",
                itemKey = "item_appearance_immersive_lyrics",
                titleRes = Res.string.setcat_immersive_lyrics_title,
                subtitleRes = Res.string.setcat_immersive_lyrics_subtitle,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("immersive", "lyrics", "fullscreen", "auto hide", "controls"),
                getValue = { it.immersiveLyricsEnabled },
                onToggle = { viewModel, checked -> viewModel.setImmersiveLyricsEnabled(checked) }
            ),
            // Shown only while immersive lyrics is on.
            SettingSpec(
                id = "appearance_lyrics_auto_hide_delay",
                itemKey = "item_appearance_lyrics_auto_hide_delay",
                titleRes = Res.string.setcat_auto_hide_delay_label,
                subtitleRes = Res.string.setcat_auto_hide_delay_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("auto hide", "delay", "timeout", "lyrics", "controls")
            ),
            SettingSpec(
                id = "appearance_default_tab",
                itemKey = "item_appearance_default_tab",
                titleRes = Res.string.setcat_default_tab_label,
                subtitleRes = Res.string.setcat_default_tab_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("launch", "start screen", "default tab", "startup")
            ),
            SettingSpec(
                id = "appearance_library_navigation",
                itemKey = "item_appearance_library_navigation",
                titleRes = Res.string.setcat_library_navigation_label,
                subtitleRes = Res.string.setcat_library_navigation_desc,
                category = SettingsCategory.APPEARANCE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("appearance", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("library tabs", "pill", "navigation mode", "tab row")
            ),

            SettingSpec(
                id = "playback_keep_playing",
                itemKey = "item_playback_keep_playing",
                titleRes = Res.string.setcat_keep_playing_label,
                subtitleRes = Res.string.setcat_keep_playing_desc,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("background", "close app", "swipe away", "recents", "keep playing"),
                getValue = { it.keepPlayingInBackground },
                onToggle = { viewModel, checked -> viewModel.setKeepPlayingInBackground(checked) }
            ),
            SettingSpec(
                id = "playback_battery_optimization",
                itemKey = "item_playback_battery_optimization",
                titleRes = Res.string.setcat_battery_optimization_title,
                subtitleRes = Res.string.setcat_battery_optimization_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.ACTION,
                keywordsStatic = listOf("battery", "optimization", "doze", "background", "killed", "interrupted")
            ),
            SettingSpec(
                id = "playback_keep_screen_awake",
                itemKey = "item_playback_keep_screen_awake",
                titleRes = Res.string.setcat_keep_screen_awake_title,
                subtitleRes = Res.string.setcat_keep_screen_awake_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "screen", "awake", "display", "driving", "sleep", "lock"
                ),
                getValue = { it.keepScreenAwakeWhilePlaying },
                onToggle = { viewModel, checked ->
                    viewModel.setKeepScreenAwakeWhilePlaying(checked)
                }
            ),
            SettingSpec(
                id = "playback_replaygain",
                itemKey = "item_playback_replaygain",
                titleRes = Res.string.setcat_replaygain_enable_title,
                subtitleRes = Res.string.setcat_replaygain_enable_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("replaygain", "volume", "normalization", "gain", "loudness"),
                getValue = { it.replayGainEnabled },
                onToggle = { viewModel, checked -> viewModel.setReplayGainEnabled(checked) }
            ),
            // Shown only while ReplayGain is on.
            SettingSpec(
                id = "playback_gain_mode",
                itemKey = "item_playback_gain_mode",
                titleRes = Res.string.setcat_gain_mode_label,
                subtitleRes = Res.string.setcat_gain_mode_desc,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("gain mode", "replaygain", "album gain", "track gain", "normalization")
            ),
            SettingSpec(
                id = "playback_headset_resume",
                itemKey = "item_playback_headset_resume",
                titleRes = Res.string.setcat_headphones_resume_title,
                subtitleRes = Res.string.setcat_headphones_resume_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("headphones", "bluetooth", "resume", "reconnect", "earbuds"),
                getValue = { it.resumeOnHeadsetReconnect },
                onToggle = { viewModel, checked -> viewModel.setResumeOnHeadsetReconnect(checked) }
            ),
            SettingSpec(
                id = "playback_crossfade",
                itemKey = "item_playback_crossfade",
                titleRes = Res.string.setcat_crossfade_label,
                subtitleRes = Res.string.setcat_crossfade_desc,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("crossfade", "fade", "transition", "smooth", "blend"),
                getValue = { it.isCrossfadeEnabled },
                onToggle = { viewModel, checked -> viewModel.setCrossfadeEnabled(checked) }
            ),
            // Shown only while crossfade is on.
            SettingSpec(
                id = "playback_crossfade_duration",
                itemKey = "item_playback_crossfade_duration",
                titleRes = Res.string.setcat_crossfade_duration,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("crossfade", "duration", "seconds", "fade length", "transition time")
            ),
            SettingSpec(
                id = "playback_smart_crossfade",
                itemKey = "item_playback_smart_crossfade",
                titleRes = Res.string.setcat_smart_crossfade_title,
                subtitleRes = Res.string.setcat_smart_crossfade_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("smart", "crossfade", "bpm", "tempo", "beat", "dj", "blend"),
                getValue = { it.smartCrossfadeEnabled },
                onToggle = { viewModel, checked -> viewModel.setSmartCrossfadeEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_speed",
                itemKey = "item_playback_speed",
                titleRes = Res.string.setcat_playback_speed,
                subtitleRes = Res.string.playback_speed_description,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "speed", "tempo", "rate", "faster", "slower",
                    "podcast", "audiobook", "custom", "exact"
                )
            ),
            SettingSpec(
                id = "playback_audio_output_mode",
                itemKey = "item_playback_audio_output_mode",
                titleRes = Res.string.setcat_audio_output_mode_title,
                subtitleRes = Res.string.setcat_audio_output_mode_description,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "audio", "output", "direct", "hifi", "high fidelity",
                    "pcm", "float", "quality", "lossless", "bit-perfect",
                    "bitperfect", "usb", "dac"
                )
            ),
            SettingSpec(
                id = "playback_persistent_shuffle",
                itemKey = "item_playback_persistent_shuffle",
                titleRes = Res.string.setcat_persistent_shuffle_title,
                subtitleRes = Res.string.setcat_persistent_shuffle_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("shuffle", "remember", "persist", "random"),
                getValue = { it.persistentShuffleEnabled },
                onToggle = { viewModel, checked -> viewModel.setPersistentShuffleEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_show_queue_history",
                itemKey = "item_playback_show_queue_history",
                titleRes = Res.string.setcat_show_queue_history_title,
                subtitleRes = Res.string.setcat_show_queue_history_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("playback", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("queue", "history", "previous songs", "played"),
                getValue = { it.showQueueHistory },
                onToggle = { viewModel, checked -> viewModel.setShowQueueHistory(checked) }
            ),

            SettingSpec(
                id = "behavior_folder_back_gesture",
                itemKey = "item_behavior_folder_back_gesture",
                titleRes = Res.string.setcat_folder_back_gesture_title,
                subtitleRes = Res.string.setcat_folder_back_gesture_subtitle,
                category = SettingsCategory.BEHAVIOR,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("behavior", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("back gesture", "folders", "navigation", "system back"),
                getValue = { it.folderBackGestureNavigation },
                onToggle = { viewModel, checked -> viewModel.setFolderBackGestureNavigation(checked) }
            ),
            SettingSpec(
                id = "behavior_tap_bg_closes",
                itemKey = "item_behavior_tap_bg_closes",
                titleRes = Res.string.setcat_tap_bg_closes_title,
                subtitleRes = Res.string.setcat_tap_bg_closes_subtitle,
                category = SettingsCategory.BEHAVIOR,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("behavior", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("tap", "background", "close player", "gesture", "dismiss"),
                getValue = { it.tapBackgroundClosesPlayer },
                onToggle = { viewModel, checked -> viewModel.setTapBackgroundClosesPlayer(checked) }
            ),
            SettingSpec(
                id = "behavior_mini_swipe_skip",
                itemKey = "item_behavior_mini_swipe_skip",
                titleRes = Res.string.setcat_mini_player_swipe_to_skip_title,
                subtitleRes = Res.string.setcat_mini_player_swipe_to_skip_subtitle,
                category = SettingsCategory.BEHAVIOR,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("behavior", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "mini player", "miniplayer", "swipe", "skip", "next song", "previous song",
                    "swipe down", "dismiss", "gesture"
                ),
                getValue = { it.miniPlayerSwipeToSkip },
                onToggle = { viewModel, checked -> viewModel.setMiniPlayerSwipeToSkip(checked) }
            ),
            SettingSpec(
                id = "behavior_autoplay_skip",
                itemKey = "item_behavior_autoplay_skip",
                titleRes = Res.string.setcat_autoplay_on_skip_title,
                subtitleRes = Res.string.setcat_autoplay_on_skip_subtitle,
                category = SettingsCategory.BEHAVIOR,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("behavior", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "autoplay", "auto play", "skip", "next song", "previous song", "paused", "resume"
                ),
                getValue = { it.autoplayOnSkip },
                onToggle = { viewModel, checked -> viewModel.setAutoplayOnSkip(checked) }
            ),
            SettingSpec(
                id = "behavior_previous_button",
                itemKey = "item_behavior_previous_button",
                titleRes = Res.string.setcat_previous_button_title,
                subtitleRes = Res.string.setcat_previous_button_description,
                category = SettingsCategory.BEHAVIOR,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("behavior", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "previous", "previous song", "previous track", "rewind", "back", "skip back",
                    "restart", "replay", "button"
                )
            ),
            SettingSpec(
                id = "behavior_swipe_to_queue",
                itemKey = "item_behavior_swipe_to_queue",
                titleRes = Res.string.setcat_swipe_to_queue_title,
                subtitleRes = Res.string.setcat_swipe_to_queue_description,
                category = SettingsCategory.BEHAVIOR,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("behavior", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "swipe", "gesture", "queue", "add to queue", "play next", "song list", "playlist"
                )
            ),
            SettingSpec(
                id = "behavior_haptics",
                itemKey = "item_behavior_haptics",
                titleRes = Res.string.setcat_haptic_feedback_title,
                subtitleRes = Res.string.setcat_haptic_feedback_subtitle,
                category = SettingsCategory.BEHAVIOR,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("behavior", it) },
                type = SettingType.SWITCH,
                keywordsStatic = listOf("vibration", "haptic", "feedback", "buzz"),
                getValue = { it.hapticsEnabled },
                onToggle = { viewModel, checked -> viewModel.setHapticsEnabled(checked) }
            ),

            SettingSpec(
                id = "backup_export",
                itemKey = "item_backup_export",
                titleRes = Res.string.setcat_export_backup_title,
                category = SettingsCategory.BACKUP_RESTORE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("backup_restore", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("backup", "export", "save", "pxpl", "transfer")
            ),
            SettingSpec(
                id = "backup_import",
                itemKey = "item_backup_import",
                titleRes = Res.string.setcat_import_backup_title,
                subtitleRes = Res.string.setcat_import_backup_subtitle,
                category = SettingsCategory.BACKUP_RESTORE,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("backup_restore", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("restore", "import", "backup", "recover")
            ),

            SettingSpec(
                id = "developer_experimental",
                itemKey = "item_developer_experimental",
                titleRes = Res.string.setcat_experimental_title,
                subtitleRes = Res.string.setcat_experimental_subtitle,
                category = SettingsCategory.DEVELOPER,
                createNavigationKey = { MultiboxNavKey.Experimental(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("experimental", "labs", "tweaks", "beta")
            ),
            SettingSpec(
                id = "developer_daily_mix",
                itemKey = "item_developer_daily_mix",
                titleRes = Res.string.setcat_force_daily_mix_title,
                subtitleRes = Res.string.setcat_force_daily_mix_subtitle,
                category = SettingsCategory.DEVELOPER,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("developer", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("daily mix", "regenerate", "playlist")
            ),
            SettingSpec(
                id = "developer_stats_regen",
                itemKey = "item_developer_stats_regen",
                titleRes = Res.string.setcat_force_stats_title,
                subtitleRes = Res.string.setcat_force_stats_subtitle,
                category = SettingsCategory.DEVELOPER,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("developer", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("statistics", "stats", "recalculate", "listening")
            ),
            SettingSpec(
                id = "developer_palette_regen",
                itemKey = "item_developer_palette_regen",
                titleRes = Res.string.setcat_force_palette_title,
                subtitleRes = Res.string.setcat_force_palette_subtitle,
                category = SettingsCategory.DEVELOPER,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("developer", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("palette", "regenerate", "colors", "album art")
            ),
            SettingSpec(
                id = "developer_test_setup",
                itemKey = "item_developer_test_setup",
                titleRes = Res.string.setcat_test_setup_title,
                subtitleRes = Res.string.setcat_test_setup_subtitle,
                category = SettingsCategory.DEVELOPER,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("developer", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("onboarding", "setup", "first run", "welcome")
            ),
            SettingSpec(
                id = "developer_test_crash",
                itemKey = "item_developer_test_crash",
                titleRes = Res.string.setcat_trigger_crash_title,
                subtitleRes = Res.string.setcat_trigger_crash_subtitle,
                category = SettingsCategory.DEVELOPER,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("developer", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("crash", "test", "diagnostics", "debug")
            ),

            SettingSpec(
                id = "video_playback_main",
                itemKey = "item_video_playback",
                titleRes = Res.string.settings_category_video_title,
                subtitleRes = Res.string.settings_category_video_subtitle,
                category = SettingsCategory.VIDEO_PLAYBACK,
                createNavigationKey = { MultiboxNavKey.SettingsCategory(SettingsCategory.VIDEO_PLAYBACK.id, it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("video", "movies", "shows", "anime", "subtitles", "quality", "trakt", "jellyfin")
            ),
            SettingSpec(
                id = "readings_reader_main",
                itemKey = "item_readings_reader",
                titleRes = Res.string.settings_category_readings_title,
                subtitleRes = Res.string.settings_category_readings_subtitle,
                category = SettingsCategory.READINGS_READER,
                createNavigationKey = { MultiboxNavKey.SettingsCategory(SettingsCategory.READINGS_READER.id, it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("readings", "comics", "manga", "manhwa", "light novel", "reader", "cbz", "epub", "pdf")
            ),
            SettingSpec(
                id = "audio_bookmarks",
                itemKey = "item_audio_bookmarks",
                titleRes = Res.string.audio_bookmarks_title,
                subtitleRes = Res.string.space_bookmarks_subtitle,
                category = SettingsCategory.PLAYBACK,
                createNavigationKey = { MultiboxNavKey.AudioBookmarks },
                type = SettingType.ACTION,
                keywordsStatic = listOf("bookmarks", "timestamps", "markers", "audio"),
                onAction = { navigate -> navigate(MultiboxNavKey.AudioBookmarks) }
            ),

            SettingSpec(
                id = "equalizer_main",
                itemKey = "item_equalizer_main",
                titleRes = Res.string.settings_category_equalizer_title,
                subtitleRes = Res.string.settings_category_equalizer_subtitle,
                category = SettingsCategory.EQUALIZER,
                createNavigationKey = { MultiboxNavKey.Equalizer(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("equalizer", "eq", "bass", "treble", "bands", "frequencies")
            ),
            SettingSpec(
                id = "device_capabilities",
                itemKey = "item_device_capabilities",
                titleRes = Res.string.settings_category_device_capabilities_title,
                subtitleRes = Res.string.settings_category_device_capabilities_subtitle,
                category = SettingsCategory.DEVICE_CAPABILITIES,
                createNavigationKey = { MultiboxNavKey.DeviceCapabilities(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("device", "audio output", "capabilities", "formats", "hardware")
            ),
            SettingSpec(
                id = "device_capabilities_performance_diagnostics",
                itemKey = "item_device_capabilities_performance_diagnostics",
                titleRes = Res.string.device_capabilities_advanced_diagnostics_title,
                subtitleRes = Res.string.device_capabilities_advanced_diagnostics_description,
                category = SettingsCategory.DEVICE_CAPABILITIES,
                createNavigationKey = { MultiboxNavKey.DeviceCapabilities(highlightKey = it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("performance", "diagnostics", "lag", "stall", "report", "beta", "debug")
            ),

            SettingSpec(
                id = "about_app",
                itemKey = "item_about_app",
                titleRes = Res.string.setcat_about_multibox_title,
                subtitleRes = Res.string.setcat_about_multibox_subtitle,
                category = SettingsCategory.ABOUT,
                createNavigationKey = { MultiboxNavKey.SettingsCategory("about", it) },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("version", "credits", "about", "info", "app")
            ),
            SettingSpec(
                id = "updates",
                itemKey = "item_updates",
                titleRes = Res.string.updates_title,
                subtitleRes = Res.string.updates_settings_subtitle,
                category = SettingsCategory.ABOUT,
                createNavigationKey = { MultiboxNavKey.Updates },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("update", "upgrade", "version", "alpha", "stable", "f-droid", "github", "channel")
            ),
            SettingSpec(
                id = "about_licenses",
                itemKey = "item_about_licenses",
                titleRes = Res.string.about_licenses_title,
                subtitleRes = Res.string.about_licenses_subtitle,
                category = SettingsCategory.ABOUT,
                createNavigationKey = { MultiboxNavKey.Licenses },
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("licenses", "open source", "third party", "notices", "attribution", "fonts")
            )
        )
    }
}
