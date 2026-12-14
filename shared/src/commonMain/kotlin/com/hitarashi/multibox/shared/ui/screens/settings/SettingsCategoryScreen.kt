@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.settings

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hitarashi.multibox.shared.presentation.viewmodel.*
import com.hitarashi.multibox.shared.ui.components.*
import com.hitarashi.multibox.shared.ui.components.player.MasterOutputGainSheet
import com.hitarashi.multibox.shared.ui.components.player.PlaybackSpeedControls
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.platform.materialSymbol
import com.hitarashi.multibox.shared.ui.platform.rememberLanguageOptionsMap
import com.hitarashi.multibox.shared.ui.platform.rememberPlatformAppBridge
import com.hitarashi.multibox.shared.ui.screens.settings.search.LocalSettingsHighlightTarget
import com.hitarashi.multibox.shared.ui.screens.settings.search.ProvideSettingsHighlight
import com.hitarashi.multibox.shared.ui.screens.settings.search.settingHighlight
import com.hitarashi.multibox.shared.ui.screens.setup.BackupModuleSelectionDialog
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

import multibox.shared.generated.resources.*
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.action_open
import multibox.shared.generated.resources.backup_confirm_export_pxpl
import multibox.shared.generated.resources.backup_dialog_creating
import multibox.shared.generated.resources.backup_dialog_restoring
import multibox.shared.generated.resources.backup_dialog_supporting_export
import multibox.shared.generated.resources.backup_encrypt_subtitle
import multibox.shared.generated.resources.backup_encrypt_title
import multibox.shared.generated.resources.backup_encrypted_prompt_body
import multibox.shared.generated.resources.backup_encrypted_prompt_title
import multibox.shared.generated.resources.backup_entries_will_replace
import multibox.shared.generated.resources.backup_exporting
import multibox.shared.generated.resources.backup_history_modules_line
import multibox.shared.generated.resources.backup_how_body
import multibox.shared.generated.resources.backup_how_title
import multibox.shared.generated.resources.backup_importing
import multibox.shared.generated.resources.backup_password_confirm_hint
import multibox.shared.generated.resources.backup_password_hint
import multibox.shared.generated.resources.backup_password_mismatch
import multibox.shared.generated.resources.backup_password_too_short
import multibox.shared.generated.resources.backup_sections_selected_format
import multibox.shared.generated.resources.backup_step_format
import multibox.shared.generated.resources.backup_summary_all
import multibox.shared.generated.resources.backup_summary_none
import multibox.shared.generated.resources.backup_summary_partial
import multibox.shared.generated.resources.backup_transfer_in_progress
import multibox.shared.generated.resources.backup_unlock
import multibox.shared.generated.resources.backup_wrong_password
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.cd_clear_search
import multibox.shared.generated.resources.cd_clear_selection
import multibox.shared.generated.resources.cd_close
import multibox.shared.generated.resources.cd_close_notice
import multibox.shared.generated.resources.cd_open
import multibox.shared.generated.resources.cd_remove_from_history
import multibox.shared.generated.resources.cd_select_all
import multibox.shared.generated.resources.dac_master_gain_subtitle
import multibox.shared.generated.resources.dac_master_gain_title
import multibox.shared.generated.resources.dialog_palette_progress_format
import multibox.shared.generated.resources.dialog_palette_regenerate_failed
import multibox.shared.generated.resources.dialog_palette_regenerated
import multibox.shared.generated.resources.dialog_rebuild_database_message
import multibox.shared.generated.resources.dialog_rebuild_database_title
import multibox.shared.generated.resources.dialog_regenerate
import multibox.shared.generated.resources.dialog_regenerate_daily_mix_body
import multibox.shared.generated.resources.dialog_regenerate_daily_mix_title
import multibox.shared.generated.resources.dialog_regenerate_palettes_confirm_body
import multibox.shared.generated.resources.dialog_regenerate_palettes_progress_body
import multibox.shared.generated.resources.dialog_regenerate_palettes_title
import multibox.shared.generated.resources.dialog_regenerate_stats_body
import multibox.shared.generated.resources.dialog_regenerate_stats_title
import multibox.shared.generated.resources.dialog_regenerating_palettes_title
import multibox.shared.generated.resources.import_backup_hint
import multibox.shared.generated.resources.import_backup_toolbar_title
import multibox.shared.generated.resources.import_browse_file
import multibox.shared.generated.resources.import_inspecting
import multibox.shared.generated.resources.import_no_recent_subtitle
import multibox.shared.generated.resources.import_no_recent_title
import multibox.shared.generated.resources.import_recent_backups
import multibox.shared.generated.resources.label_disabled
import multibox.shared.generated.resources.label_enabled
import multibox.shared.generated.resources.label_off
import multibox.shared.generated.resources.label_on
import multibox.shared.generated.resources.mix_title
import multibox.shared.generated.resources.palette_force_regenerate_subtitle
import multibox.shared.generated.resources.palette_force_regenerate_title
import multibox.shared.generated.resources.palette_regenerating_progress
import multibox.shared.generated.resources.presentation_batch_f_dot_space_suffix
import multibox.shared.generated.resources.presentation_batch_f_percent
import multibox.shared.generated.resources.presentation_batch_f_status_bullet_step
import multibox.shared.generated.resources.presentation_batch_f_unknown_short
import multibox.shared.generated.resources.rebuild
import multibox.shared.generated.resources.search
import multibox.shared.generated.resources.search_no_songs_match
import multibox.shared.generated.resources.search_songs_by_title_artist_album
import multibox.shared.generated.resources.setcat_about_multibox_subtitle
import multibox.shared.generated.resources.setcat_about_multibox_title
import multibox.shared.generated.resources.setcat_album_art_cache_limit
import multibox.shared.generated.resources.setcat_album_art_palette_subtitle
import multibox.shared.generated.resources.setcat_album_art_palette_title
import multibox.shared.generated.resources.setcat_app_language_desc
import multibox.shared.generated.resources.setcat_app_language_label
import multibox.shared.generated.resources.setcat_app_navigation_section
import multibox.shared.generated.resources.setcat_app_theme_desc
import multibox.shared.generated.resources.setcat_app_theme_label
import multibox.shared.generated.resources.setcat_application
import multibox.shared.generated.resources.setcat_artists_subtitle
import multibox.shared.generated.resources.setcat_artists_title
import multibox.shared.generated.resources.setcat_audio_output_mode_bit_perfect_usb
import multibox.shared.generated.resources.setcat_audio_output_mode_bit_perfect_usb_description
import multibox.shared.generated.resources.setcat_audio_output_mode_bit_perfect_usb_unsupported
import multibox.shared.generated.resources.setcat_audio_output_mode_description
import multibox.shared.generated.resources.setcat_audio_output_mode_direct
import multibox.shared.generated.resources.setcat_audio_output_mode_direct_description
import multibox.shared.generated.resources.setcat_audio_output_mode_pcm_float
import multibox.shared.generated.resources.setcat_audio_output_mode_pcm_float_description
import multibox.shared.generated.resources.setcat_audio_output_mode_pcm_float_unsupported
import multibox.shared.generated.resources.setcat_audio_output_mode_system_default
import multibox.shared.generated.resources.setcat_audio_output_mode_system_default_description
import multibox.shared.generated.resources.setcat_audio_output_mode_title
import multibox.shared.generated.resources.setcat_auto_hide_delay_desc
import multibox.shared.generated.resources.setcat_auto_hide_delay_label
import multibox.shared.generated.resources.setcat_auto_rotate_patterns_subtitle
import multibox.shared.generated.resources.setcat_auto_rotate_patterns_title
import multibox.shared.generated.resources.setcat_autoplay_on_skip_subtitle
import multibox.shared.generated.resources.setcat_autoplay_on_skip_title
import multibox.shared.generated.resources.setcat_background_playback
import multibox.shared.generated.resources.setcat_battery_optimization_subtitle
import multibox.shared.generated.resources.setcat_battery_optimization_title
import multibox.shared.generated.resources.setcat_carousel_no_peek
import multibox.shared.generated.resources.setcat_carousel_one_peek
import multibox.shared.generated.resources.setcat_carousel_style_desc
import multibox.shared.generated.resources.setcat_carousel_style_label
import multibox.shared.generated.resources.setcat_choose_song
import multibox.shared.generated.resources.setcat_collage_pattern_desc
import multibox.shared.generated.resources.setcat_collage_pattern_label
import multibox.shared.generated.resources.setcat_compact_mode_subtitle
import multibox.shared.generated.resources.setcat_compact_mode_title
import multibox.shared.generated.resources.setcat_create_backup
import multibox.shared.generated.resources.setcat_crossfade_desc
import multibox.shared.generated.resources.setcat_crossfade_duration
import multibox.shared.generated.resources.setcat_crossfade_label
import multibox.shared.generated.resources.setcat_default_tab_desc
import multibox.shared.generated.resources.setcat_default_tab_label
import multibox.shared.generated.resources.setcat_diagnostics
import multibox.shared.generated.resources.setcat_experimental_subtitle
import multibox.shared.generated.resources.setcat_experimental_title
import multibox.shared.generated.resources.setcat_experiments
import multibox.shared.generated.resources.setcat_export_backup_subtitle
import multibox.shared.generated.resources.setcat_export_backup_title
import multibox.shared.generated.resources.setcat_external_lyrics_subtitle
import multibox.shared.generated.resources.setcat_external_lyrics_title
import multibox.shared.generated.resources.setcat_filtering
import multibox.shared.generated.resources.setcat_find_duplicates_subtitle
import multibox.shared.generated.resources.setcat_find_duplicates_title
import multibox.shared.generated.resources.setcat_folder_album_art_permission_required
import multibox.shared.generated.resources.setcat_folder_album_art_refreshing
import multibox.shared.generated.resources.setcat_folder_back_gesture_subtitle
import multibox.shared.generated.resources.setcat_folder_back_gesture_title
import multibox.shared.generated.resources.setcat_folders
import multibox.shared.generated.resources.setcat_force_daily_mix_subtitle
import multibox.shared.generated.resources.setcat_force_daily_mix_title
import multibox.shared.generated.resources.setcat_force_palette_empty
import multibox.shared.generated.resources.setcat_force_palette_subtitle
import multibox.shared.generated.resources.setcat_force_palette_title
import multibox.shared.generated.resources.setcat_force_stats_subtitle
import multibox.shared.generated.resources.setcat_force_stats_title
import multibox.shared.generated.resources.setcat_gain_mode_album
import multibox.shared.generated.resources.setcat_gain_mode_desc
import multibox.shared.generated.resources.setcat_gain_mode_label
import multibox.shared.generated.resources.setcat_gain_mode_track
import multibox.shared.generated.resources.setcat_global_now_playing_theme_subtitle
import multibox.shared.generated.resources.setcat_global_now_playing_theme_title
import multibox.shared.generated.resources.setcat_global_theme
import multibox.shared.generated.resources.setcat_haptic_feedback_subtitle
import multibox.shared.generated.resources.setcat_haptic_feedback_title
import multibox.shared.generated.resources.setcat_haptics
import multibox.shared.generated.resources.setcat_headphones
import multibox.shared.generated.resources.setcat_headphones_resume_subtitle
import multibox.shared.generated.resources.setcat_headphones_resume_title
import multibox.shared.generated.resources.setcat_home_collage
import multibox.shared.generated.resources.setcat_immersive_lyrics_subtitle
import multibox.shared.generated.resources.setcat_immersive_lyrics_title
import multibox.shared.generated.resources.setcat_import_backup_subtitle
import multibox.shared.generated.resources.setcat_import_backup_title
import multibox.shared.generated.resources.setcat_interface_scale_percent
import multibox.shared.generated.resources.setcat_interface_scale_subtitle
import multibox.shared.generated.resources.setcat_interface_scale_title
import multibox.shared.generated.resources.setcat_keep_playing_desc
import multibox.shared.generated.resources.setcat_keep_playing_label
import multibox.shared.generated.resources.setcat_keep_screen_awake_subtitle
import multibox.shared.generated.resources.setcat_keep_screen_awake_title
import multibox.shared.generated.resources.setcat_library_nav_compact_pill
import multibox.shared.generated.resources.setcat_library_nav_tab_row
import multibox.shared.generated.resources.setcat_library_navigation_desc
import multibox.shared.generated.resources.setcat_library_navigation_label
import multibox.shared.generated.resources.setcat_library_structure
import multibox.shared.generated.resources.setcat_lyrics_delay_3s
import multibox.shared.generated.resources.setcat_lyrics_delay_4s
import multibox.shared.generated.resources.setcat_lyrics_delay_5s
import multibox.shared.generated.resources.setcat_lyrics_delay_6s
import multibox.shared.generated.resources.setcat_lyrics_screen
import multibox.shared.generated.resources.setcat_m3u_sync_disabled_subtitle
import multibox.shared.generated.resources.setcat_m3u_sync_enabled_subtitle
import multibox.shared.generated.resources.setcat_m3u_sync_now_subtitle
import multibox.shared.generated.resources.setcat_m3u_sync_now_title
import multibox.shared.generated.resources.setcat_m3u_sync_result
import multibox.shared.generated.resources.setcat_m3u_sync_section
import multibox.shared.generated.resources.setcat_m3u_sync_selected_folder
import multibox.shared.generated.resources.setcat_m3u_sync_title
import multibox.shared.generated.resources.setcat_maintenance
import multibox.shared.generated.resources.setcat_min_song_duration
import multibox.shared.generated.resources.setcat_min_tracks_per_album
import multibox.shared.generated.resources.setcat_min_tracks_per_artist
import multibox.shared.generated.resources.setcat_mini_player_swipe_to_skip_subtitle
import multibox.shared.generated.resources.setcat_mini_player_swipe_to_skip_title
import multibox.shared.generated.resources.setcat_navbar_corner_subtitle
import multibox.shared.generated.resources.setcat_navbar_corner_title
import multibox.shared.generated.resources.setcat_navbar_style_default
import multibox.shared.generated.resources.setcat_navbar_style_desc
import multibox.shared.generated.resources.setcat_navbar_style_full_width
import multibox.shared.generated.resources.setcat_navbar_style_label
import multibox.shared.generated.resources.setcat_navigation_bar
import multibox.shared.generated.resources.setcat_now_playing
import multibox.shared.generated.resources.setcat_online_services
import multibox.shared.generated.resources.setcat_persistent_shuffle_subtitle
import multibox.shared.generated.resources.setcat_persistent_shuffle_title
import multibox.shared.generated.resources.setcat_playback_behavior
import multibox.shared.generated.resources.setcat_player_gestures
import multibox.shared.generated.resources.setcat_player_theme_album_art
import multibox.shared.generated.resources.setcat_player_theme_desc
import multibox.shared.generated.resources.setcat_player_theme_dynamic
import multibox.shared.generated.resources.setcat_player_theme_label
import multibox.shared.generated.resources.setcat_previous_button_description
import multibox.shared.generated.resources.setcat_previous_button_previous_track
import multibox.shared.generated.resources.setcat_previous_button_previous_track_description
import multibox.shared.generated.resources.setcat_previous_button_restart_track
import multibox.shared.generated.resources.setcat_previous_button_restart_track_description
import multibox.shared.generated.resources.setcat_previous_button_title
import multibox.shared.generated.resources.setcat_queue_transitions
import multibox.shared.generated.resources.setcat_regenerate_all
import multibox.shared.generated.resources.setcat_regenerate_daily_mix_action
import multibox.shared.generated.resources.setcat_regenerate_stats_action
import multibox.shared.generated.resources.setcat_regenerating
import multibox.shared.generated.resources.setcat_replaygain_enable_subtitle
import multibox.shared.generated.resources.setcat_replaygain_enable_title
import multibox.shared.generated.resources.setcat_replaygain_section
import multibox.shared.generated.resources.setcat_restore_backup_section
import multibox.shared.generated.resources.setcat_select_export
import multibox.shared.generated.resources.setcat_select_restore
import multibox.shared.generated.resources.setcat_show_player_file_info_subtitle
import multibox.shared.generated.resources.setcat_show_player_file_info_title
import multibox.shared.generated.resources.setcat_show_queue_history_subtitle
import multibox.shared.generated.resources.setcat_show_queue_history_title
import multibox.shared.generated.resources.setcat_show_scrollbar_subtitle
import multibox.shared.generated.resources.setcat_show_scrollbar_title
import multibox.shared.generated.resources.setcat_smart_crossfade_subtitle
import multibox.shared.generated.resources.setcat_smart_crossfade_title
import multibox.shared.generated.resources.setcat_smart_mix_history_action
import multibox.shared.generated.resources.setcat_smart_mix_history_cleared
import multibox.shared.generated.resources.setcat_smart_mix_history_subtitle
import multibox.shared.generated.resources.setcat_smart_mix_history_title
import multibox.shared.generated.resources.setcat_smooth_corners_subtitle
import multibox.shared.generated.resources.setcat_smooth_corners_title
import multibox.shared.generated.resources.setcat_song_lists
import multibox.shared.generated.resources.setcat_swipe_to_queue_add
import multibox.shared.generated.resources.setcat_swipe_to_queue_add_description
import multibox.shared.generated.resources.setcat_swipe_to_queue_description
import multibox.shared.generated.resources.setcat_swipe_to_queue_next
import multibox.shared.generated.resources.setcat_swipe_to_queue_next_description
import multibox.shared.generated.resources.setcat_swipe_to_queue_off
import multibox.shared.generated.resources.setcat_swipe_to_queue_off_description
import multibox.shared.generated.resources.setcat_swipe_to_queue_title
import multibox.shared.generated.resources.setcat_sync_scanning
import multibox.shared.generated.resources.setcat_system_font_subtitle
import multibox.shared.generated.resources.setcat_system_font_title
import multibox.shared.generated.resources.setcat_tap_bg_closes_subtitle
import multibox.shared.generated.resources.setcat_tap_bg_closes_title
import multibox.shared.generated.resources.setcat_test_setup_subtitle
import multibox.shared.generated.resources.setcat_test_setup_title
import multibox.shared.generated.resources.setcat_theme_dark
import multibox.shared.generated.resources.setcat_theme_follow_system
import multibox.shared.generated.resources.setcat_theme_light
import multibox.shared.generated.resources.setcat_theme_preset_amoled
import multibox.shared.generated.resources.setcat_theme_preset_default
import multibox.shared.generated.resources.setcat_theme_preset_desc
import multibox.shared.generated.resources.setcat_theme_preset_label
import multibox.shared.generated.resources.setcat_toast_battery_already_disabled
import multibox.shared.generated.resources.setcat_toast_battery_settings_unavailable
import multibox.shared.generated.resources.setcat_trigger_crash_subtitle
import multibox.shared.generated.resources.setcat_trigger_crash_title
import multibox.shared.generated.resources.sync_indicator_rebuilding
import multibox.shared.generated.resources.tab_home
import multibox.shared.generated.resources.tab_library
import multibox.shared.generated.resources.toast_daily_mix_regeneration_started
import multibox.shared.generated.resources.toast_library_sync_finished
import multibox.shared.generated.resources.toast_rebuilding_database
import multibox.shared.generated.resources.toast_regenerated_palettes_all
import multibox.shared.generated.resources.toast_regenerated_palettes_partial
import multibox.shared.generated.resources.toast_stats_regeneration_started
import multibox.shared.generated.resources.updates_check_row_title
import multibox.shared.generated.resources.updates_settings_subtitle
import multibox.shared.generated.resources.usb_dac_exclusive_subtitle
import multibox.shared.generated.resources.usb_dac_exclusive_title
import multibox.shared.generated.resources.working_ellipsis


import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.rotate

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import com.hitarashi.multibox.data.backup.model.BackupHistoryEntry
import com.hitarashi.multibox.data.backup.model.BackupOperationType
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.BackupTransferProgressUpdate
import com.hitarashi.multibox.data.backup.model.ModuleRestoreDetail
import com.hitarashi.multibox.data.backup.model.RestorePlan
import com.hitarashi.multibox.data.model.AudioOutputMode
import com.hitarashi.multibox.data.preferences.AppLanguage
import com.hitarashi.multibox.data.preferences.AppThemeMode
import com.hitarashi.multibox.data.preferences.CollagePattern
import com.hitarashi.multibox.data.preferences.CarouselStyle
import com.hitarashi.multibox.data.preferences.LaunchTab
import com.hitarashi.multibox.data.preferences.LibraryNavigationMode
import com.hitarashi.multibox.data.preferences.NavBarStyle
import com.hitarashi.multibox.data.preferences.PreviousButtonBehavior
import com.hitarashi.multibox.data.preferences.SwipeToQueueAction
import com.hitarashi.multibox.data.preferences.ThemePreference
import com.hitarashi.multibox.data.preferences.ThemePreset
import com.hitarashi.multibox.data.preferences.InterfaceAppearance
import com.hitarashi.multibox.data.model.Song
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun SettingsCategoryScreen(
    categoryId: String,
    highlightKey: String? = null,
    playerViewModel: SharedPlayerViewModel,
    onBack: () -> Unit,
    onNavigate: (MultiboxNavKey) -> Unit,
    settingsViewModel: SettingsViewModel = koinViewModel(),
    m3uSyncViewModel: M3uSyncViewModel = koinViewModel(),
    statsViewModel: StatsViewModel = koinViewModel(),
    smartMixViewModel: SmartMixViewModel = koinViewModel()
) {
    val category = SettingsCategory.fromId(categoryId) ?: return
    val bridge = rememberPlatformAppBridge()
    val coroutineScope = rememberCoroutineScope()
    val syncFinishedMessage = stringResource(Res.string.toast_library_sync_finished)
    val batteryAlreadyDisabledMessage = stringResource(Res.string.setcat_toast_battery_already_disabled)
    val batterySettingsUnavailableMessage = stringResource(Res.string.setcat_toast_battery_settings_unavailable)
    val syncIndicatorRebuildingLabel = stringResource(Res.string.sync_indicator_rebuilding)
    val rebuildingDatabaseMessage = stringResource(Res.string.toast_rebuilding_database)
    val dailyMixRegenStartedMessage = stringResource(Res.string.toast_daily_mix_regeneration_started)
    val statsRegenStartedMessage = stringResource(Res.string.toast_stats_regeneration_started)
    
    val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val playbackSpeed by settingsViewModel.playbackSpeed.collectAsStateWithLifecycle()
    val isSyncing by settingsViewModel.isSyncing.collectAsStateWithLifecycle()
    val syncProgress by settingsViewModel.syncProgress.collectAsStateWithLifecycle()
    val dataTransferProgress by settingsViewModel.dataTransferProgress.collectAsStateWithLifecycle()
    val m3uSyncState by m3uSyncViewModel.state.collectAsStateWithLifecycle()
    val paletteRegenerateTargets by playerViewModel.paletteRegenerationTargets.collectAsStateWithLifecycle()
    var refreshRequested by remember { mutableStateOf(false) }
    var syncRequestObservedRunning by remember { mutableStateOf(false) }
    var syncIndicatorLabel by remember { mutableStateOf<String?>(null) }
    var showRebuildDatabaseWarning by remember { mutableStateOf(false) }
    var showRegenerateDailyMixDialog by remember { mutableStateOf(false) }
    var showRegenerateStatsDialog by remember { mutableStateOf(false) }
    var showRegenerateAllPalettesDialog by remember { mutableStateOf(false) }
    var showExportDataDialog by remember { mutableStateOf(false) }
    var showImportFlow by remember { mutableStateOf(false) }
    var exportSections by remember { mutableStateOf(BackupSection.defaultSelection) }
    var importFileUri by remember { mutableStateOf<String?>(null) }
    var showExportEncryptionDialog by remember { mutableStateOf(false) }
    var showMasterOutputGainSheet by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf<String?>(null) }
    var minSongDurationDraft by remember(uiState.minSongDuration) {
        mutableStateOf(uiState.minSongDuration.toFloat())
    }
    var minTracksPerAlbumDraft by remember(uiState.minTracksPerAlbum) {
        mutableStateOf(uiState.minTracksPerAlbum.toFloat())
    }
    var minTracksPerArtistDraft by remember(uiState.minTracksPerArtist) {
        mutableStateOf(uiState.minTracksPerArtist.toFloat())
    }
    var albumArtCacheLimitDraft by remember(uiState.albumArtCacheLimitMb) {
        mutableStateOf(uiState.albumArtCacheLimitMb.toFloat())
    }

    val useFolderAlbumArt by settingsViewModel.useFolderAlbumArt.collectAsStateWithLifecycle()

    // Reading a cover image next to an audio file needs READ_MEDIA_IMAGES on API 33+;
    // READ_MEDIA_AUDIO covers audio files only. Older Android versions use the storage
    // permission also requested during setup; it may have been revoked since then.
    //
    // Request selected-photo access alongside full access on Android 14+. Without it Android's
    // compatibility mode reports a temporary full grant even when only selected photos are
    // readable. Folder discovery needs full access, so a partial grant leaves the setting off.
    val folderArtRefreshingMessage = stringResource(Res.string.setcat_folder_album_art_refreshing)
    val onFolderAlbumArtToggled: (Boolean) -> Unit = { enabled ->
        settingsViewModel.setUseFolderAlbumArt(enabled)
        if (enabled) bridge.showToast(folderArtRefreshingMessage)
    }

    val exportLauncher = rememberCreateFilePickerLauncher(
        mimeType = "application/octet-stream",
        suggestedName = "multibox_backup.mbx"
    ) { uri ->
        if (uri != null) {
            settingsViewModel.exportAppData(uri, exportSections, exportPassphrase)
        }
        exportPassphrase = null
    }

    val importFilePicker = rememberOpenFilePickerLauncher(
        mimeTypes = listOf("*/*")
    ) { uri ->
        if (uri != null) {
            importFileUri = uri
            settingsViewModel.inspectBackupFile(uri)
        }
    }

    val m3uFolderPicker = rememberDirectoryPickerLauncher { uri ->
        if (uri != null) m3uSyncViewModel.selectFolder(uri)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(settingsViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            settingsViewModel.dataTransferEvents.collectLatest { message ->
                bridge.showToast(message)
            }
        }
    }

    LaunchedEffect(m3uSyncViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            m3uSyncViewModel.messages.collectLatest { message ->
                bridge.showToast(message)
            }
        }
    }

    LaunchedEffect(isSyncing, refreshRequested) {
        if (!refreshRequested) return@LaunchedEffect

        if (isSyncing) {
            syncRequestObservedRunning = true
        } else if (syncRequestObservedRunning) {
            bridge.showToast(syncFinishedMessage)
            refreshRequested = false
            syncRequestObservedRunning = false
            syncIndicatorLabel = null
        }
    }

    var showPaletteRegenerateSheet by remember { mutableStateOf(false) }
    var isPaletteRegenerateRunning by remember { mutableStateOf(false) }
    var isPaletteBulkRegenerateRunning by remember { mutableStateOf(false) }
    var paletteBulkCompletedCount by remember { mutableStateOf(0) }
    var paletteBulkTotalCount by remember { mutableStateOf(0) }
    var paletteSongSearchQuery by remember { mutableStateOf("") }
    val paletteRegenerateSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isAnyPaletteRegenerateRunning = isPaletteRegenerateRunning || isPaletteBulkRegenerateRunning
    val filteredPaletteSongs = remember(paletteRegenerateTargets, paletteSongSearchQuery) {
        val query = paletteSongSearchQuery.trim()
        if (query.isBlank()) {
            paletteRegenerateTargets
        } else {
            paletteRegenerateTargets.filter { song ->
                song.title.contains(query, ignoreCase = true) ||
                    song.displayArtist.contains(query, ignoreCase = true) ||
                    song.album.contains(query, ignoreCase = true)
            }
        }.toImmutableList()
    }

    val density = LocalDensity.current
    val lazyListState = rememberLazyListState()
    
    val categoryTitle = stringResource(category.titleRes)
    val isLongTitle = categoryTitle.length > 13
    
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = if (isLongTitle) 200.dp else 180.dp

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    
    val titleMaxLines = if (isLongTitle) 2 else 1

    val topBarHeight = remember(maxTopBarHeightPx) { Animatable(maxTopBarHeightPx) }
    var collapseFraction by remember { mutableStateOf(0f) }

    LaunchedEffect(topBarHeight.value, maxTopBarHeightPx) {
        collapseFraction =
                1f -
                        ((topBarHeight.value - minTopBarHeightPx) /
                                        (maxTopBarHeightPx - minTopBarHeightPx))
                                .coerceIn(0f, 1f)
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0

                if (!isScrollingDown &&
                                (lazyListState.firstVisibleItemIndex > 0 ||
                                        lazyListState.firstVisibleItemScrollOffset > 0)
                ) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight =
                        (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight

                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }

                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand =
                    lazyListState.firstVisibleItemIndex == 0 &&
                            lazyListState.firstVisibleItemScrollOffset == 0

            val targetValue =
                    if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx

            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    Box(
        modifier =
            Modifier.nestedScroll(nestedScrollConnection).fillMaxSize()
    ) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }
        
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = currentTopBarHeightDp + 8.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
            )
        ) {
            item {
               Column(
                    modifier = Modifier.background(Color.Transparent)
               ) {
                    when (category) {
                        SettingsCategory.LIBRARY -> {
                            SettingsSubsection(title = stringResource(Res.string.setcat_library_structure)) {
                                SettingsItem(
                                    title = stringResource(Res.string.setcat_artists_title),
                                    subtitle = stringResource(Res.string.setcat_artists_subtitle),
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Person, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, stringResource(Res.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_library_artists", highlightKey),
                                    onClick = { onNavigate(MultiboxNavKey.ArtistSettings()) }
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_filtering)) {
                                SliderSettingsItem(
                                    label = stringResource(Res.string.setcat_min_song_duration),
                                    value = minSongDurationDraft,
                                    valueRange = 0f..120000f,
                                    steps = 23,
                                    onValueChange = { minSongDurationDraft = it },
                                    onValueChangeFinished = {
                                        val selectedDuration = minSongDurationDraft.toInt()
                                        if (selectedDuration != uiState.minSongDuration) {
                                            settingsViewModel.setMinSongDuration(selectedDuration)
                                        }
                                    },
                                    valueText = { value -> "${(value / 1000).toInt()}s" },
                                    modifier = Modifier.settingHighlight("item_library_min_duration", highlightKey)
                                )
                                SliderSettingsItem(
                                    label = stringResource(Res.string.setcat_min_tracks_per_album),
                                    value = minTracksPerAlbumDraft,
                                    valueRange = 1f..5f,
                                    steps = 3,
                                    onValueChange = { minTracksPerAlbumDraft = it },
                                    onValueChangeFinished = {
                                        val selectedTracks = minTracksPerAlbumDraft.toInt()
                                        if (selectedTracks != uiState.minTracksPerAlbum) {
                                            settingsViewModel.setMinTracksPerAlbum(selectedTracks)
                                        }
                                    },
                                    valueText = { value -> "${value.toInt()}" },
                                    modifier = Modifier.settingHighlight("item_library_min_tracks", highlightKey)
                                )
                                SliderSettingsItem(
                                    label = stringResource(Res.string.setcat_min_tracks_per_artist),
                                    value = minTracksPerArtistDraft,
                                    valueRange = 1f..5f,
                                    steps = 3,
                                    onValueChange = { minTracksPerArtistDraft = it },
                                    onValueChangeFinished = {
                                        val selectedTracks = minTracksPerArtistDraft.roundToInt()
                                        if (selectedTracks != uiState.minTracksPerArtist) {
                                            settingsViewModel.setMinTracksPerArtist(selectedTracks)
                                        }
                                    },
                                    valueText = { value -> "${value.roundToInt()}" },
                                    modifier = Modifier.settingHighlight("item_library_min_artist_tracks", highlightKey)
                                )
                                SliderSettingsItem(
                                    label = stringResource(Res.string.setcat_album_art_cache_limit),
                                    value = albumArtCacheLimitDraft,
                                    valueRange = 50f..1500f,
                                    steps = 28,
                                    onValueChange = { albumArtCacheLimitDraft = it },
                                    onValueChangeFinished = {
                                        val selectedLimit = albumArtCacheLimitDraft.toInt()
                                        if (selectedLimit != uiState.albumArtCacheLimitMb) {
                                            settingsViewModel.setAlbumArtCacheLimitMb(selectedLimit)
                                        }
                                    },
                                    valueText = { value -> "${value.toInt()} MB" },
                                    modifier = Modifier.settingHighlight("item_library_album_art_cache", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_sync_scanning)) {
                                SettingsItem(
                                    title = stringResource(Res.string.setcat_find_duplicates_title),
                                    subtitle = stringResource(Res.string.setcat_find_duplicates_subtitle),
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Folder, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, stringResource(Res.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_library_find_duplicates", highlightKey),
                                    onClick = { onNavigate(MultiboxNavKey.Duplicates()) }
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_m3u_sync_section)) {
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_m3u_sync_title),
                                    subtitle = if (m3uSyncState.isEnabled) {
                                        val folder = remember(m3uSyncState.treeDisplayName) {
                                            m3uSyncState.treeDisplayName
                                                ?.substringAfterLast(':')
                                                ?.substringAfterLast('/')
                                                .orEmpty()
                                        }
                                        stringResource(
                                            Res.string.setcat_m3u_sync_enabled_subtitle,
                                            folder.ifBlank { stringResource(Res.string.setcat_m3u_sync_selected_folder) },
                                        )
                                    } else {
                                        stringResource(Res.string.setcat_m3u_sync_disabled_subtitle)
                                    },
                                    checked = m3uSyncState.isEnabled,
                                    onCheckedChange = { enabled ->
                                        if (enabled) m3uFolderPicker() else m3uSyncViewModel.disable()
                                    },
                                    leadingIcon = {
                                        SymbolIcon(symbol = MaterialSymbols.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_library_m3u_sync", highlightKey),
                                )
                                if (m3uSyncState.isEnabled) {
                                    SettingsItem(
                                        title = stringResource(Res.string.setcat_m3u_sync_now_title),
                                        subtitle = when {
                                            m3uSyncState.lastError != null -> m3uSyncState.lastError.orEmpty()
                                            m3uSyncState.lastReportChanged != null -> {
                                                stringResource(
                                                    Res.string.setcat_m3u_sync_result,
                                                    m3uSyncState.lastReportChanged ?: 0,
                                                    m3uSyncState.lastReportConflicts,
                                                    m3uSyncState.lastReportUnresolved,
                                                )
                                            }
                                            else -> stringResource(Res.string.setcat_m3u_sync_now_subtitle)
                                        },
                                        leadingIcon = {
                                            SymbolIcon(symbol = MaterialSymbols.Restore,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                            )
                                        },
                                        trailingIcon = {
                                            if (m3uSyncState.isSyncing) {
                                                LoadingIndicator(modifier = Modifier.size(20.dp))
                                            }
                                        },
                                        modifier = Modifier.settingHighlight(
                                            "item_library_m3u_sync_now",
                                            highlightKey,
                                        ),
                                        onClick = {
                                            if (!m3uSyncState.isSyncing) m3uSyncViewModel.syncNow()
                                        },
                                    )
                                }
                            }

                            SettingsSubsection(title = stringResource(Res.string.mix_title)) {
                                val smartMixHistoryCleared = stringResource(Res.string.setcat_smart_mix_history_cleared)
                                ActionSettingsItem(
                                    title = stringResource(Res.string.setcat_smart_mix_history_title),
                                    subtitle = stringResource(Res.string.setcat_smart_mix_history_subtitle),
                                    icon = { SymbolIcon(symbol = MaterialSymbols.History, null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = stringResource(Res.string.setcat_smart_mix_history_action),
                                    onPrimaryAction = {
                                        smartMixViewModel.clearHistory {
                                            bridge.showToast(smartMixHistoryCleared)
                                        }
                                    },
                                    modifier = Modifier.settingHighlight("item_library_smart_mix_history", highlightKey)
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_online_services),
                                addBottomSpace = false
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_external_lyrics_title),
                                    subtitle = stringResource(Res.string.setcat_external_lyrics_subtitle),
                                    checked = uiState.externalLyricsEnabled,
                                    onCheckedChange = { settingsViewModel.setExternalLyricsEnabled(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Lyrics, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_external_lyrics", highlightKey)
                                )
                            }

                        }
                        SettingsCategory.APPEARANCE -> {
                            val useSmoothCorners by settingsViewModel.useSmoothCorners.collectAsStateWithLifecycle()

                            SettingsSubsection(title = stringResource(Res.string.setcat_global_theme)) {
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_app_language_label),
                                    description = stringResource(Res.string.setcat_app_language_desc),
                                    options = rememberLanguageOptionsMap(),
                                    selectedKey = uiState.appLanguageTag,
                                    onSelectionChanged = {
                                        settingsViewModel.setAppLanguage(it)
                                    },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Language, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_app_language", highlightKey)
                                )
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_app_theme_label),
                                    description = stringResource(Res.string.setcat_app_theme_desc),
                                    options = mapOf(
                                        AppThemeMode.LIGHT to stringResource(Res.string.setcat_theme_light),
                                        AppThemeMode.DARK to stringResource(Res.string.setcat_theme_dark),
                                        AppThemeMode.FOLLOW_SYSTEM to stringResource(Res.string.setcat_theme_follow_system)
                                    ),
                                    selectedKey = uiState.appThemeMode,
                                    onSelectionChanged = { settingsViewModel.setAppThemeMode(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.LightMode, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_app_theme", highlightKey)
                                )
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_theme_preset_label),
                                    description = stringResource(Res.string.setcat_theme_preset_desc),
                                    options = mapOf(
                                        ThemePreset.DEFAULT to stringResource(Res.string.setcat_theme_preset_default),
                                        ThemePreset.AMOLED to stringResource(Res.string.setcat_theme_preset_amoled)
                                    ),
                                    selectedKey = uiState.themePreset,
                                    onSelectionChanged = { settingsViewModel.setThemePreset(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Contrast, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_theme_preset", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_system_font_title),
                                    subtitle = stringResource(Res.string.setcat_system_font_subtitle),
                                    checked = uiState.interfaceAppearance.useSystemFont,
                                    onCheckedChange = settingsViewModel::setUseSystemFont,
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_system_font", highlightKey)
                                )
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_interface_scale_title),
                                    description = stringResource(Res.string.setcat_interface_scale_subtitle),
                                    options = InterfaceAppearance.scaleOptions.associate {
                                        it.toString() to stringResource(Res.string.setcat_interface_scale_percent, it)
                                    },
                                    selectedKey = uiState.interfaceAppearance.scalePercent.toString(),
                                    onSelectionChanged = { it.toIntOrNull()?.let(settingsViewModel::setInterfaceScale) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.UnfoldMore, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_interface_scale", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_global_now_playing_theme_title),
                                    subtitle = stringResource(Res.string.setcat_global_now_playing_theme_subtitle),
                                    checked = uiState.globalNowPlayingThemeEnabled,
                                    onCheckedChange = settingsViewModel::setGlobalNowPlayingThemeEnabled,
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.PlayCircle, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_global_now_playing_theme", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_smooth_corners_title),
                                    subtitle = stringResource(Res.string.setcat_smooth_corners_subtitle),
                                    checked = useSmoothCorners,
                                    onCheckedChange = settingsViewModel::setUseSmoothCorners,
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.RoundedCorner, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_smooth_corners", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_show_scrollbar_title),
                                    subtitle = stringResource(Res.string.setcat_show_scrollbar_subtitle),
                                    checked = uiState.showScrollbar,
                                    onCheckedChange = { settingsViewModel.setShowScrollbar(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.UnfoldMore, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_show_scrollbar", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_now_playing)) {
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_player_theme_label),
                                    description = stringResource(Res.string.setcat_player_theme_desc),
                                    options = mapOf(
                                        ThemePreference.ALBUM_ART to stringResource(Res.string.setcat_player_theme_album_art),
                                        ThemePreference.DYNAMIC to stringResource(Res.string.setcat_player_theme_dynamic)
                                    ),
                                    selectedKey = uiState.playerThemePreference,
                                    onSelectionChanged = { settingsViewModel.setPlayerThemePreference(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.PlayCircle, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_player_theme", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_show_player_file_info_title),
                                    subtitle = stringResource(Res.string.setcat_show_player_file_info_subtitle),
                                    checked = uiState.showPlayerFileInfo,
                                    onCheckedChange = { settingsViewModel.setShowPlayerFileInfo(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.AttachFile, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_show_player_file_info", highlightKey)
                                )
                                SettingsItem(
                                    title = stringResource(Res.string.setcat_album_art_palette_title),
                                    subtitle = stringResource(Res.string.setcat_album_art_palette_subtitle, uiState.albumArtPaletteStyle.label),
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { onNavigate(MultiboxNavKey.PaletteStyle()) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_carousel_style_label),
                                    description = stringResource(Res.string.setcat_carousel_style_desc),
                                    options = mapOf(
                                        CarouselStyle.NO_PEEK to stringResource(Res.string.setcat_carousel_no_peek),
                                        CarouselStyle.ONE_PEEK to stringResource(Res.string.setcat_carousel_one_peek)
                                    ),
                                    selectedKey = uiState.carouselStyle,
                                    onSelectionChanged = { settingsViewModel.setCarouselStyle(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.ViewCarousel, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_carousel_style", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_home_collage)) {
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_collage_pattern_label),
                                    description = stringResource(Res.string.setcat_collage_pattern_desc),
                                    options = CollagePattern.entries.associate { it.storageKey to stringResource(collagePatternLabelRes(it)) },
                                    selectedKey = uiState.collagePattern.storageKey,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setCollagePattern(CollagePattern.fromStorageKey(key))
                                    },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.ViewCarousel, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_collage_pattern", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_auto_rotate_patterns_title),
                                    subtitle = stringResource(Res.string.setcat_auto_rotate_patterns_subtitle),
                                    checked = uiState.collageAutoRotate,
                                    onCheckedChange = { settingsViewModel.setCollageAutoRotate(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Shuffle, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_collage_auto_rotate", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_navigation_bar)) {
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_navbar_style_label),
                                    description = stringResource(Res.string.setcat_navbar_style_desc),
                                    options = mapOf(
                                        NavBarStyle.DEFAULT to stringResource(Res.string.setcat_navbar_style_default),
                                        NavBarStyle.FULL_WIDTH to stringResource(Res.string.setcat_navbar_style_full_width)
                                    ),
                                    selectedKey = uiState.navBarStyle,
                                    onSelectionChanged = { settingsViewModel.setNavBarStyle(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_navbar_style", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_compact_mode_title),
                                    subtitle = stringResource(Res.string.setcat_compact_mode_subtitle),
                                    checked = uiState.navBarCompactMode,
                                    onCheckedChange = { settingsViewModel.setNavBarCompactMode(it) },
                                    leadingIcon = {
                                        SymbolIcon(symbol = MaterialSymbols.ViewQuilt,
                                            null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_appearance_navbar_compact", highlightKey)
                                )
                                SettingsItem(
                                    title = stringResource(Res.string.setcat_navbar_corner_title),
                                    subtitle = stringResource(Res.string.setcat_navbar_corner_subtitle),
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.RoundedCorner, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { onNavigate(MultiboxNavKey.NavBarCornerRadius()) }
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_lyrics_screen)) {
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_immersive_lyrics_title),
                                    subtitle = stringResource(Res.string.setcat_immersive_lyrics_subtitle),
                                    checked = uiState.immersiveLyricsEnabled,
                                    onCheckedChange = { settingsViewModel.setImmersiveLyricsEnabled(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Lyrics, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_immersive_lyrics", highlightKey)
                                )

                                if (uiState.immersiveLyricsEnabled) {
                                    ThemeSelectorItem(
                                        label = stringResource(Res.string.setcat_auto_hide_delay_label),
                                        description = stringResource(Res.string.setcat_auto_hide_delay_desc),
                                        options = mapOf(
                                            "3000" to stringResource(Res.string.setcat_lyrics_delay_3s),
                                            "4000" to stringResource(Res.string.setcat_lyrics_delay_4s),
                                            "5000" to stringResource(Res.string.setcat_lyrics_delay_5s),
                                            "6000" to stringResource(Res.string.setcat_lyrics_delay_6s)
                                        ),
                                        selectedKey = uiState.immersiveLyricsTimeout.toString(),
                                        onSelectionChanged = { settingsViewModel.setImmersiveLyricsTimeout(it.toLong()) },
                                        leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Timer, null, tint = MaterialTheme.colorScheme.secondary) },
                                        modifier = Modifier.settingHighlight("item_appearance_lyrics_auto_hide_delay", highlightKey)
                                    )
                                }
                            }

                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_app_navigation_section),
                                addBottomSpace = false
                            ) {
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_default_tab_label),
                                    description = stringResource(Res.string.setcat_default_tab_desc),
                                    options = mapOf(
                                        LaunchTab.HOME to stringResource(Res.string.tab_home),
                                        LaunchTab.SEARCH to stringResource(Res.string.search),
                                        LaunchTab.LIBRARY to stringResource(Res.string.tab_library),
                                    ),
                                    selectedKey = uiState.launchTab,
                                    onSelectionChanged = { settingsViewModel.setLaunchTab(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.ViewAgenda, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_default_tab", highlightKey)
                                )
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_library_navigation_label),
                                    description = stringResource(Res.string.setcat_library_navigation_desc),
                                    options = mapOf(
                                        LibraryNavigationMode.TAB_ROW to stringResource(Res.string.setcat_library_nav_tab_row),
                                        LibraryNavigationMode.COMPACT_PILL to stringResource(Res.string.setcat_library_nav_compact_pill)
                                    ),
                                    selectedKey = uiState.libraryNavigationMode,
                                    onSelectionChanged = { settingsViewModel.setLibraryNavigationMode(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.LibraryMusic, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_library_navigation", highlightKey)
                                )
                            }
                        }
                        SettingsCategory.PLAYBACK -> {
                            SettingsSubsection(title = stringResource(Res.string.setcat_background_playback)) {
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_keep_playing_label),
                                    description = stringResource(Res.string.setcat_keep_playing_desc),
                                    options = mapOf("true" to stringResource(Res.string.label_on), "false" to stringResource(Res.string.label_off)),
                                    selectedKey = if (uiState.keepPlayingInBackground) "true" else "false",
                                    onSelectionChanged = { settingsViewModel.setKeepPlayingInBackground(it.toBoolean()) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.MusicNote, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_keep_playing", highlightKey)
                                )
                                SettingsItem(
                                    title = stringResource(Res.string.setcat_battery_optimization_title),
                                    subtitle = stringResource(Res.string.setcat_battery_optimization_subtitle),
                                    onClick = {
                                        when {
                                            bridge.isIgnoringBatteryOptimizations() -> bridge.showToast(batteryAlreadyDisabledMessage)
                                            !bridge.openBatteryOptimizationSettings() -> bridge.showToast(batterySettingsUnavailableMessage)
                                        }
                                    },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Sync, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_battery_optimization", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_keep_screen_awake_title),
                                    subtitle = stringResource(Res.string.setcat_keep_screen_awake_subtitle),
                                    checked = uiState.keepScreenAwakeWhilePlaying,
                                    onCheckedChange = {
                                        settingsViewModel.setKeepScreenAwakeWhilePlaying(it)
                                    },
                                    leadingIcon = {
                                        SymbolIcon(symbol = MaterialSymbols.LightMode,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_keep_screen_awake",
                                        highlightKey,
                                    ),
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_replaygain_section)) {
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_replaygain_enable_title),
                                    subtitle = stringResource(Res.string.setcat_replaygain_enable_subtitle),
                                    checked = uiState.replayGainEnabled,
                                    onCheckedChange = { settingsViewModel.setReplayGainEnabled(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.VolumeDown, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_replaygain", highlightKey)
                                )
                                AnimatedVisibility(
                                    visible = uiState.replayGainEnabled,
                                    enter = expandVertically(animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)) + fadeIn(animationSpec = spring(stiffness = 400f)),
                                    exit = shrinkVertically(animationSpec = spring(stiffness = 500f)) + fadeOut(animationSpec = spring(stiffness = 500f))
                                ) {
                                    ThemeSelectorItem(
                                        label = stringResource(Res.string.setcat_gain_mode_label),
                                        description = stringResource(Res.string.setcat_gain_mode_desc),
                                        options = mapOf("track" to stringResource(Res.string.setcat_gain_mode_track), "album" to stringResource(Res.string.setcat_gain_mode_album)),
                                        selectedKey = if (uiState.replayGainUseAlbumGain) "album" else "track",
                                        onSelectionChanged = { settingsViewModel.setReplayGainUseAlbumGain(it == "album") },
                                        leadingIcon = { SymbolIcon(symbol = MaterialSymbols.VolumeDown, null, tint = MaterialTheme.colorScheme.secondary) },
                                        modifier = Modifier.settingHighlight("item_playback_gain_mode", highlightKey)
                                    )
                                }
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_headphones)) {
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_headphones_resume_title),
                                    subtitle = stringResource(Res.string.setcat_headphones_resume_subtitle),
                                    checked = uiState.resumeOnHeadsetReconnect,
                                    onCheckedChange = { settingsViewModel.setResumeOnHeadsetReconnect(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Headphones, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_headset_resume", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_queue_transitions)) {
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_crossfade_label),
                                    description = stringResource(Res.string.setcat_crossfade_desc),
                                    options = mapOf("true" to stringResource(Res.string.label_enabled), "false" to stringResource(Res.string.label_disabled)),
                                    selectedKey = if (uiState.isCrossfadeEnabled) "true" else "false",
                                    onSelectionChanged = { settingsViewModel.setCrossfadeEnabled(it.toBoolean()) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.FormatAlignCenter, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_crossfade", highlightKey)
                                )
                                if (uiState.isCrossfadeEnabled) {
                                    SliderSettingsItem(
                                        label = stringResource(Res.string.setcat_crossfade_duration),
                                        value = uiState.crossfadeDuration.toFloat(),
                                        valueRange = 1000f..12000f,
                                        steps= 10,
                                        onValueChange = { settingsViewModel.setCrossfadeDuration(it.toInt()) },
                                        valueText = { value -> "${(value / 1000).toInt()}s" },
                                        modifier = Modifier.settingHighlight("item_playback_crossfade_duration", highlightKey)
                                    )
                                    SwitchSettingItem(
                                        title = stringResource(Res.string.setcat_smart_crossfade_title),
                                        subtitle = stringResource(Res.string.setcat_smart_crossfade_subtitle),
                                        checked = uiState.smartCrossfadeEnabled,
                                        onCheckedChange = { settingsViewModel.setSmartCrossfadeEnabled(it) },
                                        leadingIcon = { SymbolIcon(symbol = MaterialSymbols.FormatAlignCenter, null, tint = MaterialTheme.colorScheme.secondary) },
                                        modifier = Modifier.settingHighlight("item_playback_smart_crossfade", highlightKey)
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .settingHighlight("item_playback_speed", highlightKey)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                ) {
                                    PlaybackSpeedControls(
                                        speed = playbackSpeed,
                                        onSpeedChange = settingsViewModel::setPlaybackSpeed,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_audio_output_mode_title),
                                    description = stringResource(Res.string.setcat_audio_output_mode_description),
                                    options = linkedMapOf(
                                        AudioOutputMode.SYSTEM_DEFAULT.storageKey to
                                            stringResource(Res.string.setcat_audio_output_mode_system_default),
                                        AudioOutputMode.DIRECT.storageKey to
                                            stringResource(Res.string.setcat_audio_output_mode_direct),
                                        AudioOutputMode.PCM_FLOAT.storageKey to
                                            stringResource(Res.string.setcat_audio_output_mode_pcm_float),
                                        AudioOutputMode.BIT_PERFECT_USB.storageKey to
                                            stringResource(Res.string.setcat_audio_output_mode_bit_perfect_usb)
                                    ),
                                    optionDescriptions = mapOf(
                                        AudioOutputMode.SYSTEM_DEFAULT.storageKey to
                                            stringResource(Res.string.setcat_audio_output_mode_system_default_description),
                                        AudioOutputMode.DIRECT.storageKey to
                                            stringResource(Res.string.setcat_audio_output_mode_direct_description),
                                        AudioOutputMode.PCM_FLOAT.storageKey to if (uiState.pcmFloatOutputSupported) {
                                            stringResource(Res.string.setcat_audio_output_mode_pcm_float_description)
                                        } else {
                                            stringResource(Res.string.setcat_audio_output_mode_pcm_float_unsupported)
                                        },
                                        AudioOutputMode.BIT_PERFECT_USB.storageKey to if (uiState.bitPerfectUsbOutputSupported) {
                                            stringResource(Res.string.setcat_audio_output_mode_bit_perfect_usb_description)
                                        } else {
                                            stringResource(Res.string.setcat_audio_output_mode_bit_perfect_usb_unsupported)
                                        }
                                    ),
                                    disabledOptionKeys = buildSet {
                                        if (!uiState.pcmFloatOutputSupported) add(AudioOutputMode.PCM_FLOAT.storageKey)
                                        if (!uiState.bitPerfectUsbOutputSupported) {
                                            add(AudioOutputMode.BIT_PERFECT_USB.storageKey)
                                        }
                                    },
                                    selectedKey = uiState.audioOutputMode.storageKey,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setAudioOutputMode(
                                            AudioOutputMode.fromStorageKey(key)
                                        )
                                    },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.HighQuality, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_audio_output_mode", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.usb_dac_exclusive_title),
                                    subtitle = stringResource(Res.string.usb_dac_exclusive_subtitle),
                                    checked = uiState.usbDacExclusiveAccess,
                                    onCheckedChange = {
                                        settingsViewModel.setUsbDacExclusiveAccess(it)
                                    },
                                    leadingIcon = {
                                        SymbolIcon(symbol = MaterialSymbols.HighQuality,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_playback_usb_dac_exclusive", highlightKey)
                                )
                                ActionSettingsItem(
                                    title = stringResource(Res.string.dac_master_gain_title),
                                    subtitle = stringResource(Res.string.dac_master_gain_subtitle),
                                    icon = {
                                        SymbolIcon(symbol = MaterialSymbols.AutoFixHigh,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(Res.string.action_open),
                                    onPrimaryAction = { showMasterOutputGainSheet = true }
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_persistent_shuffle_title),
                                    subtitle = stringResource(Res.string.setcat_persistent_shuffle_subtitle),
                                    checked = uiState.persistentShuffleEnabled,
                                    onCheckedChange = { settingsViewModel.setPersistentShuffleEnabled(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Shuffle, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_persistent_shuffle", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_show_queue_history_title),
                                    subtitle = stringResource(Res.string.setcat_show_queue_history_subtitle),
                                    checked = uiState.showQueueHistory,
                                    onCheckedChange = { settingsViewModel.setShowQueueHistory(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.QueueMusic, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_show_queue_history", highlightKey)
                                )
                            }

                        }
                        SettingsCategory.BEHAVIOR -> {
                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_folders)
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_folder_back_gesture_title),
                                    subtitle = stringResource(Res.string.setcat_folder_back_gesture_subtitle),
                                    checked = uiState.folderBackGestureNavigation,
                                    onCheckedChange = { settingsViewModel.setFolderBackGestureNavigation(it) },
                                    leadingIcon = {
                                        SymbolIcon(symbol = MaterialSymbols.Tune,
                                            null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_behavior_folder_back_gesture", highlightKey)
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_player_gestures)
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_tap_bg_closes_title),
                                    subtitle = stringResource(Res.string.setcat_tap_bg_closes_subtitle),
                                    checked = uiState.tapBackgroundClosesPlayer,
                                    onCheckedChange = { settingsViewModel.setTapBackgroundClosesPlayer(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Tune, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_tap_bg_closes", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_mini_player_swipe_to_skip_title),
                                    subtitle = stringResource(Res.string.setcat_mini_player_swipe_to_skip_subtitle),
                                    checked = uiState.miniPlayerSwipeToSkip,
                                    onCheckedChange = { settingsViewModel.setMiniPlayerSwipeToSkip(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.SkipNext, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_mini_swipe_skip", highlightKey)
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_song_lists)
                            ) {
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_swipe_to_queue_title),
                                    description = stringResource(Res.string.setcat_swipe_to_queue_description),
                                    options = linkedMapOf(
                                        SwipeToQueueAction.ADD_TO_QUEUE.storageKey to
                                            stringResource(Res.string.setcat_swipe_to_queue_add),
                                        SwipeToQueueAction.PLAY_NEXT.storageKey to
                                            stringResource(Res.string.setcat_swipe_to_queue_next),
                                        SwipeToQueueAction.OFF.storageKey to
                                            stringResource(Res.string.setcat_swipe_to_queue_off)
                                    ),
                                    optionDescriptions = mapOf(
                                        SwipeToQueueAction.ADD_TO_QUEUE.storageKey to
                                            stringResource(Res.string.setcat_swipe_to_queue_add_description),
                                        SwipeToQueueAction.PLAY_NEXT.storageKey to
                                            stringResource(Res.string.setcat_swipe_to_queue_next_description),
                                        SwipeToQueueAction.OFF.storageKey to
                                            stringResource(Res.string.setcat_swipe_to_queue_off_description)
                                    ),
                                    selectedKey = uiState.swipeToQueueAction.storageKey,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setSwipeToQueueAction(
                                            SwipeToQueueAction.fromStorageKey(key)
                                        )
                                    },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.QueueMusic, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_swipe_to_queue", highlightKey)
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_playback_behavior)
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_autoplay_on_skip_title),
                                    subtitle = stringResource(Res.string.setcat_autoplay_on_skip_subtitle),
                                    checked = uiState.autoplayOnSkip,
                                    onCheckedChange = { settingsViewModel.setAutoplayOnSkip(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.PlayArrow, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_autoplay_skip", highlightKey)
                                )
                                ThemeSelectorItem(
                                    label = stringResource(Res.string.setcat_previous_button_title),
                                    description = stringResource(Res.string.setcat_previous_button_description),
                                    options = linkedMapOf(
                                        PreviousButtonBehavior.RESTART_TRACK.storageKey to
                                            stringResource(Res.string.setcat_previous_button_restart_track),
                                        PreviousButtonBehavior.PREVIOUS_TRACK.storageKey to
                                            stringResource(Res.string.setcat_previous_button_previous_track)
                                    ),
                                    optionDescriptions = mapOf(
                                        PreviousButtonBehavior.RESTART_TRACK.storageKey to
                                            stringResource(Res.string.setcat_previous_button_restart_track_description),
                                        PreviousButtonBehavior.PREVIOUS_TRACK.storageKey to
                                            stringResource(Res.string.setcat_previous_button_previous_track_description)
                                    ),
                                    selectedKey = uiState.previousButtonBehavior.storageKey,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setPreviousButtonBehavior(
                                            PreviousButtonBehavior.fromStorageKey(key)
                                        )
                                    },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.SkipPrevious, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_previous_button", highlightKey)
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_haptics),
                                addBottomSpace = false
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(Res.string.setcat_haptic_feedback_title),
                                    subtitle = stringResource(Res.string.setcat_haptic_feedback_subtitle),
                                    checked = uiState.hapticsEnabled,
                                    onCheckedChange = { settingsViewModel.setHapticsEnabled(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Tune, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_haptics", highlightKey)
                                )
                            }
                        }
                        SettingsCategory.BACKUP_RESTORE -> {
                            if (!uiState.backupInfoDismissed) {
                                BackupInfoNoticeCard(
                                    onDismiss = { settingsViewModel.setBackupInfoDismissed(true) }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_create_backup)) {
                                ActionSettingsItem(
                                    title = stringResource(Res.string.setcat_export_backup_title),
                                    subtitle = stringResource(
                                        Res.string.setcat_export_backup_subtitle,
                                        buildBackupSelectionSummary(exportSections)
                                    ),
                                    icon = {
                                        SymbolIcon(symbol = MaterialSymbols.Save,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(Res.string.setcat_select_export),
                                    onPrimaryAction = { showExportDataDialog = true },
                                    enabled = !uiState.isDataTransferInProgress,
                                    modifier = Modifier.settingHighlight("item_backup_export", highlightKey)
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_restore_backup_section),
                                addBottomSpace = false
                            ) {
                                ActionSettingsItem(
                                    title = stringResource(Res.string.setcat_import_backup_title),
                                    subtitle = stringResource(Res.string.setcat_import_backup_subtitle),
                                    icon = {
                                        SymbolIcon(symbol = MaterialSymbols.Restore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(Res.string.setcat_select_restore),
                                    onPrimaryAction = { showImportFlow = true },
                                    enabled = !uiState.isDataTransferInProgress,
                                    modifier = Modifier.settingHighlight("item_backup_import", highlightKey)
                                )
                            }
                        }
                        SettingsCategory.DEVELOPER -> {
                            SettingsSubsection(title = stringResource(Res.string.setcat_experiments)) {
                                SettingsItem(
                                    title = stringResource(Res.string.setcat_experimental_title),
                                    subtitle = stringResource(Res.string.setcat_experimental_subtitle),
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Science, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, stringResource(Res.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { onNavigate(MultiboxNavKey.Experimental()) }
                                )
                                SettingsItem(
                                    title = stringResource(Res.string.setcat_test_setup_title),
                                    subtitle = stringResource(Res.string.setcat_test_setup_subtitle),
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Science, null, tint = MaterialTheme.colorScheme.tertiary) },
                                    modifier = Modifier.settingHighlight("item_developer_test_setup", highlightKey),
                                    onClick = {
                                        settingsViewModel.resetSetupFlow()
                                    }
                                )
                            }

                            SettingsSubsection(title = stringResource(Res.string.setcat_maintenance)) {
                                ActionSettingsItem(
                                    title = stringResource(Res.string.setcat_force_daily_mix_title),
                                    subtitle = stringResource(Res.string.setcat_force_daily_mix_subtitle),
                                    icon = { SymbolIcon(symbol = MaterialSymbols.AutoFixHigh, null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = stringResource(Res.string.setcat_regenerate_daily_mix_action),
                                    onPrimaryAction = { showRegenerateDailyMixDialog = true },
                                    modifier = Modifier.settingHighlight("item_developer_daily_mix", highlightKey)
                                )
                                ActionSettingsItem(
                                    title = stringResource(Res.string.setcat_force_stats_title),
                                    subtitle = stringResource(Res.string.setcat_force_stats_subtitle),
                                    icon = { SymbolIcon(symbol = MaterialSymbols.ShowChart, null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = stringResource(Res.string.setcat_regenerate_stats_action),
                                    onPrimaryAction = { showRegenerateStatsDialog = true },
                                    modifier = Modifier.settingHighlight("item_developer_stats_regen", highlightKey)
                                )
                                ActionSettingsItem(
                                    title = stringResource(Res.string.setcat_force_palette_title),
                                    subtitle = if (paletteRegenerateTargets.isEmpty()) {
                                        stringResource(Res.string.setcat_force_palette_empty)
                                    } else {
                                        stringResource(Res.string.setcat_force_palette_subtitle)
                                    },
                                    icon = { SymbolIcon(symbol = MaterialSymbols.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = if (isPaletteBulkRegenerateRunning) stringResource(Res.string.setcat_regenerating) else stringResource(Res.string.setcat_regenerate_all),
                                    onPrimaryAction = { showRegenerateAllPalettesDialog = true },
                                    secondaryActionLabel = stringResource(Res.string.setcat_choose_song),
                                    onSecondaryAction = { showPaletteRegenerateSheet = true },
                                    enabled = paletteRegenerateTargets.isNotEmpty() && !isAnyPaletteRegenerateRunning,
                                    modifier = Modifier.settingHighlight("item_developer_palette_regen", highlightKey)
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_diagnostics),
                                addBottomSpace = false
                            ) {
                                SettingsItem(
                                    title = stringResource(Res.string.setcat_trigger_crash_title),
                                    subtitle = stringResource(Res.string.setcat_trigger_crash_subtitle),
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Warning, null, tint = MaterialTheme.colorScheme.error) },
                                    modifier = Modifier.settingHighlight("item_developer_test_crash", highlightKey),
                                    onClick = { settingsViewModel.triggerTestCrash() }
                                )
                            }
                        }
                        SettingsCategory.ABOUT -> {
                            SettingsSubsection(
                                title = stringResource(Res.string.setcat_application),
                                addBottomSpace = false
                            ) {
                                SettingsItem(
                                    title = stringResource(Res.string.setcat_about_multibox_title),
                                    subtitle = stringResource(Res.string.setcat_about_multibox_subtitle),
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Info, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_about_app", highlightKey),
                                    onClick = { onNavigate(MultiboxNavKey.About) }
                                )
                                SettingsItem(
                                    title = stringResource(Res.string.updates_check_row_title),
                                    subtitle = stringResource(Res.string.updates_settings_subtitle),
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.SystemUpdate, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_updates", highlightKey),
                                    onClick = { onNavigate(MultiboxNavKey.Updates) }
                                )
                            }
                        }
                        SettingsCategory.VIDEO_PLAYBACK -> {
                            val autoplayNext by settingsViewModel.videoAutoplayNext.collectAsStateWithLifecycle()
                            val defaultQuality by settingsViewModel.videoDefaultQuality.collectAsStateWithLifecycle()
                            val preferredAudio by settingsViewModel.videoPreferredAudioLang.collectAsStateWithLifecycle()
                            val preferredSub by settingsViewModel.videoPreferredSubLang.collectAsStateWithLifecycle()

                            SettingsSubsection(title = "Playback & Streams") {
                                SwitchSettingItem(
                                    title = "Auto-play next episode",
                                    subtitle = "Automatically queue and play the next episode in series and anime",
                                    checked = autoplayNext,
                                    onCheckedChange = { settingsViewModel.setVideoAutoplayNext(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.PlayCircle, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = "Default stream quality",
                                    description = "Preferred video variant resolution when multiple sources exist",
                                    options = mapOf(
                                        "Auto" to "Auto",
                                        "2160p" to "4K (2160p)",
                                        "1080p" to "Full HD (1080p)",
                                        "720p" to "HD (720p)"
                                    ),
                                    selectedKey = defaultQuality,
                                    onSelectionChanged = { settingsViewModel.setVideoDefaultQuality(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Search, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = "Preferred audio language",
                                    description = "Default audio track matched by language tag",
                                    options = mapOf(
                                        "Auto" to "Auto",
                                        "en" to "English",
                                        "ja" to "Japanese",
                                        "und" to "Original"
                                    ),
                                    selectedKey = preferredAudio,
                                    onSelectionChanged = { settingsViewModel.setVideoPreferredAudioLang(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.MusicNote, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = "Preferred subtitles",
                                    description = "Default subtitle track or off",
                                    options = mapOf(
                                        "Auto" to "Auto",
                                        "off" to "Off",
                                        "en" to "English"
                                    ),
                                    selectedKey = preferredSub,
                                    onSelectionChanged = { settingsViewModel.setVideoPreferredSubLang(it) },
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Language, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }

                            SettingsSubsection(title = "Sources & Trackers", addBottomSpace = false) {
                                SettingsItem(
                                    title = "Accounts, Trakt & Servers",
                                    subtitle = "Configure Trakt sync, Jellyfin, Radarr, Sonarr and Telegram",
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Person, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { onNavigate(MultiboxNavKey.Accounts()) }
                                )
                                SettingsItem(
                                    title = "Telegram Video Channels",
                                    subtitle = "Assign channels for Movies, Series and Anime indexing",
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Folder, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { onNavigate(MultiboxNavKey.TelegramCatalog) }
                                )
                            }
                        }
                        SettingsCategory.READINGS_READER -> {
                            SettingsSubsection(title = "Reader & Library", addBottomSpace = false) {
                                SettingsItem(
                                    title = "Accounts & Sources",
                                    subtitle = "Connect Telegram channels or reading sources",
                                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Folder, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { SymbolIcon(symbol = MaterialSymbols.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { onNavigate(MultiboxNavKey.Accounts()) }
                                )
                            }
                        }
                        SettingsCategory.EQUALIZER -> {
                        }
                        SettingsCategory.DEVICE_CAPABILITIES -> {
                        }

                    }
               }
            }

            item {
                Spacer(Modifier.height(1.dp))
            }
        }

        CollapsibleCommonTopBar(
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = onBack,
            title = categoryTitle,
            maxLines = titleMaxLines
        )

        var isTransitioning by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(300L)
            isTransitioning = false
        }
        
        if (isTransitioning) {
            Box(modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                   awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                }
            )
        }
    }

    BackupTransferProgressDialogHost(progress = dataTransferProgress)

    if (showPaletteRegenerateSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                if (!isAnyPaletteRegenerateRunning) {
                    showPaletteRegenerateSheet = false
                    paletteSongSearchQuery = ""
                }
            },
            sheetState = paletteRegenerateSheetState
        ) {
            PaletteRegenerateSongSheetContent(
                songs = filteredPaletteSongs,
                isRunning = isPaletteRegenerateRunning,
                searchQuery = paletteSongSearchQuery,
                onSearchQueryChange = { paletteSongSearchQuery = it },
                onClearSearch = { paletteSongSearchQuery = "" },
                onSongClick = { song ->
                    if (isAnyPaletteRegenerateRunning) return@PaletteRegenerateSongSheetContent
                    isPaletteRegenerateRunning = true
                    coroutineScope.launch {
                        val success = playerViewModel.forceRegenerateAlbumPaletteForSong(song)
                        isPaletteRegenerateRunning = false
                        if (success) {
                            showPaletteRegenerateSheet = false
                            paletteSongSearchQuery = ""
                            bridge.showToast(getString(Res.string.dialog_palette_regenerated, song.title))
                        } else {
                            bridge.showToast(getString(Res.string.dialog_palette_regenerate_failed, song.title))
                        }
                    }
                }
            )
        }
    }

    if (showRegenerateAllPalettesDialog) {
        AlertDialog(
            icon = {
                SymbolIcon(symbol = MaterialSymbols.Style,
                    null,
                    tint = if (isPaletteBulkRegenerateRunning) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            },
            title = {
                Text(
                    if (isPaletteBulkRegenerateRunning) {
                        stringResource(Res.string.dialog_regenerating_palettes_title)
                    } else {
                        stringResource(Res.string.dialog_regenerate_palettes_title)
                    }
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isPaletteBulkRegenerateRunning) {
                            stringResource(Res.string.dialog_regenerate_palettes_progress_body, paletteBulkTotalCount)
                        } else {
                            stringResource(Res.string.dialog_regenerate_palettes_confirm_body, paletteRegenerateTargets.size)
                        }
                    )

                    if (isPaletteBulkRegenerateRunning) {
                        val progress = if (paletteBulkTotalCount > 0) {
                            paletteBulkCompletedCount.toFloat() / paletteBulkTotalCount.toFloat()
                        } else {
                            0f
                        }

                        LinearWavyProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )

                        Text(
                            text = stringResource(Res.string.dialog_palette_progress_format, paletteBulkCompletedCount, paletteBulkTotalCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            onDismissRequest = {
                if (!isPaletteBulkRegenerateRunning) {
                    showRegenerateAllPalettesDialog = false
                }
            },
            confirmButton = {
                if (isPaletteBulkRegenerateRunning) {
                    TextButton(
                        onClick = {},
                        enabled = false
                    ) {
                        Text(stringResource(Res.string.working_ellipsis), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    TextButton(
                        onClick = {
                            isPaletteBulkRegenerateRunning = true
                            paletteBulkCompletedCount = 0
                            paletteBulkTotalCount = paletteRegenerateTargets.size

                            coroutineScope.launch {
                                var successCount = 0
                                paletteRegenerateTargets.forEachIndexed { index, song ->
                                    if (playerViewModel.forceRegenerateAlbumPaletteForSong(song)) {
                                        successCount++
                                    }
                                    paletteBulkCompletedCount = index + 1
                                }

                                isPaletteBulkRegenerateRunning = false
                                showRegenerateAllPalettesDialog = false

                                val totalCount = paletteRegenerateTargets.size
                                val toastText = if (successCount == totalCount) {
                                    getString(Res.string.toast_regenerated_palettes_all, successCount)
                                } else {
                                    getString(Res.string.toast_regenerated_palettes_partial, successCount, totalCount)
                                }
                                bridge.showToast(toastText)
                            }
                        }
                    ) {
                        Text(stringResource(Res.string.dialog_regenerate))
                    }
                }
            },
            dismissButton = {
                if (!isPaletteBulkRegenerateRunning) {
                    TextButton(
                        onClick = { showRegenerateAllPalettesDialog = false }
                    ) {
                        Text(stringResource(Res.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        )
    }

    
    if (showRebuildDatabaseWarning) {
        AlertDialog(
            icon = { SymbolIcon(symbol = MaterialSymbols.Warning, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(Res.string.dialog_rebuild_database_title)) },
            text = { Text(stringResource(Res.string.dialog_rebuild_database_message)) },
            onDismissRequest = { showRebuildDatabaseWarning = false },
            confirmButton = { 
                TextButton(
                    onClick = { 
                        showRebuildDatabaseWarning = false
                        refreshRequested = true
                        syncRequestObservedRunning = false
                        syncIndicatorLabel = syncIndicatorRebuildingLabel
                        bridge.showToast(rebuildingDatabaseMessage)
                        settingsViewModel.rebuildDatabase() 
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { 
                    Text(stringResource(Res.string.rebuild)) 
                } 
            },
            dismissButton = { TextButton(onClick = { showRebuildDatabaseWarning = false }) { Text(stringResource(Res.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showRegenerateDailyMixDialog) {
        AlertDialog(
            icon = { SymbolIcon(symbol = MaterialSymbols.AutoFixHigh, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(Res.string.dialog_regenerate_daily_mix_title)) },
            text = { Text(stringResource(Res.string.dialog_regenerate_daily_mix_body)) },
            onDismissRequest = { showRegenerateDailyMixDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRegenerateDailyMixDialog = false
                        playerViewModel.forceUpdateDailyMix()
                        bridge.showToast(dailyMixRegenStartedMessage)
                    }
                ) {
                    Text(stringResource(Res.string.dialog_regenerate), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = { TextButton(onClick = { showRegenerateDailyMixDialog = false }) { Text(stringResource(Res.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showRegenerateStatsDialog) {
        AlertDialog(
            icon = { SymbolIcon(symbol = MaterialSymbols.ShowChart, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(Res.string.dialog_regenerate_stats_title)) },
            text = { Text(stringResource(Res.string.dialog_regenerate_stats_body)) },
            onDismissRequest = { showRegenerateStatsDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRegenerateStatsDialog = false
                        statsViewModel.forceRegenerateStats()
                        bridge.showToast(statsRegenStartedMessage)
                    }
                ) {
                    Text(stringResource(Res.string.dialog_regenerate), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = { TextButton(onClick = { showRegenerateStatsDialog = false }) { Text(stringResource(Res.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showExportDataDialog) {
        BackupSectionSelectionDialog(
            operation = BackupOperationType.EXPORT,
            title = stringResource(Res.string.setcat_export_backup_title),
            supportingText = stringResource(Res.string.backup_dialog_supporting_export),
            selectedSections = exportSections,
            confirmLabel = stringResource(Res.string.backup_confirm_export_pxpl),
            inProgress = uiState.isDataTransferInProgress,
            onDismiss = { showExportDataDialog = false },
            onSelectionChanged = { exportSections = it },
            onConfirm = {
                showExportDataDialog = false
                showExportEncryptionDialog = true
            }
        )
    }

    if (showExportEncryptionDialog) {
        BackupEncryptionDialog(
            onDismiss = { showExportEncryptionDialog = false },
            onConfirm = { passphrase ->
                showExportEncryptionDialog = false
                exportPassphrase = passphrase
                
                exportLauncher()
            }
        )
    }

    val pendingEncryptedUri = uiState.pendingEncryptedBackupUri
    if (pendingEncryptedUri != null) {
        BackupPasswordPromptDialog(
            wrongPassword = uiState.wrongBackupPassword,
            isInspecting = uiState.isInspectingBackup,
            onDismiss = { settingsViewModel.dismissEncryptedBackupPrompt() },
            onConfirm = { password ->
                settingsViewModel.inspectBackupFile(pendingEncryptedUri, password)
            }
        )
    }

    if (showImportFlow) {
        val restorePlan = uiState.restorePlan
        if (restorePlan != null && importFileUri != null) {
            ImportModuleSelectionDialog(
                plan = restorePlan,
                inProgress = uiState.isDataTransferInProgress,
                onDismiss = {
                    showImportFlow = false
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onBack = {
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onSelectionChanged = { settingsViewModel.updateRestorePlanSelection(it) },
                onConfirm = {
                    settingsViewModel.restoreFromPlan(importFileUri!!)
                    showImportFlow = false
                    importFileUri = null
                }
            )
        } else {
            ImportFileSelectionDialog(
                backupHistory = uiState.backupHistory,
                isInspecting = uiState.isInspectingBackup,
                onDismiss = {
                    showImportFlow = false
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onBrowseFile = { importFilePicker() },
                onHistoryItemSelected = { entry ->
                    val uri = entry.uri
                    importFileUri = uri
                    settingsViewModel.inspectBackupFile(uri)
                },
                onRemoveHistoryEntry = { settingsViewModel.removeBackupHistoryEntry(it) }
            )
        }
    }

    if (showMasterOutputGainSheet) {
        MasterOutputGainSheet(
            usbDacGateway = playerViewModel.usbDacGateway,
            onDismiss = { showMasterOutputGainSheet = false }
        )
    }
}

@Composable
private fun SettingsSubsectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun SettingsSubsection(
    title: String,
    addBottomSpace: Boolean = true,
    content: @Composable () -> Unit
) {
    SettingsSubsectionHeader(title)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Transparent),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        content()
    }
    if (addBottomSpace) {
        Spacer(modifier = Modifier.height(10.dp))
    }
}

private fun collagePatternLabelRes(pattern: CollagePattern): StringResource = when (pattern) {
    CollagePattern.COSMIC_SWIRL -> Res.string.collage_pattern_cosmic_swirl
    CollagePattern.HONEYCOMB_GROOVE -> Res.string.collage_pattern_honeycomb_groove
    CollagePattern.VINYL_STACK -> Res.string.collage_pattern_vinyl_stack
    CollagePattern.PIXEL_MOSAIC -> Res.string.collage_pattern_pixel_mosaic
    CollagePattern.STARDUST_SCATTER -> Res.string.collage_pattern_stardust_scatter
    CollagePattern.SOFT_ORBIT -> Res.string.collage_pattern_soft_orbit
    CollagePattern.ARROW_FANFARE -> Res.string.collage_pattern_arrow_fanfare
    CollagePattern.SUNNY_BLOOM -> Res.string.collage_pattern_sunny_bloom
    CollagePattern.PIXEL_COOKIE -> Res.string.collage_pattern_pixel_cookie
    CollagePattern.HEART_GARDEN -> Res.string.collage_pattern_heart_garden
}
