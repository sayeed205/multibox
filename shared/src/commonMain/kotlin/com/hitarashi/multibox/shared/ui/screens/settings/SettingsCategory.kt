package com.hitarashi.multibox.shared.ui.screens.settings

import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.settings_category_about_subtitle
import multibox.shared.generated.resources.settings_category_about_title
import multibox.shared.generated.resources.settings_category_appearance_subtitle
import multibox.shared.generated.resources.settings_category_appearance_title
import multibox.shared.generated.resources.settings_category_backup_subtitle
import multibox.shared.generated.resources.settings_category_backup_title
import multibox.shared.generated.resources.settings_category_behavior_subtitle
import multibox.shared.generated.resources.settings_category_behavior_title
import multibox.shared.generated.resources.settings_category_developer_subtitle
import multibox.shared.generated.resources.settings_category_developer_title
import multibox.shared.generated.resources.settings_category_device_capabilities_subtitle
import multibox.shared.generated.resources.settings_category_device_capabilities_title
import multibox.shared.generated.resources.settings_category_equalizer_subtitle
import multibox.shared.generated.resources.settings_category_equalizer_title
import multibox.shared.generated.resources.settings_category_library_subtitle
import multibox.shared.generated.resources.settings_category_library_title
import multibox.shared.generated.resources.settings_category_playback_subtitle
import multibox.shared.generated.resources.settings_category_playback_title
import multibox.shared.generated.resources.settings_category_readings_subtitle
import multibox.shared.generated.resources.settings_category_readings_title
import multibox.shared.generated.resources.settings_category_video_subtitle
import multibox.shared.generated.resources.settings_category_video_title
import org.jetbrains.compose.resources.StringResource

enum class SettingsCategory(
    val id: String,
    val titleRes: StringResource,
    val subtitleRes: StringResource,
    val symbol: MaterialSymbol
) {
    LIBRARY(
        id = "library",
        titleRes = Res.string.settings_category_library_title,
        subtitleRes = Res.string.settings_category_library_subtitle,
        symbol = MaterialSymbols.LibraryMusic
    ),
    APPEARANCE(
        id = "appearance",
        titleRes = Res.string.settings_category_appearance_title,
        subtitleRes = Res.string.settings_category_appearance_subtitle,
        symbol = MaterialSymbols.Palette
    ),
    PLAYBACK(
        id = "playback",
        titleRes = Res.string.settings_category_playback_title,
        subtitleRes = Res.string.settings_category_playback_subtitle,
        symbol = MaterialSymbols.MusicNote
    ),
    EQUALIZER(
        id = "equalizer",
        titleRes = Res.string.settings_category_equalizer_title,
        subtitleRes = Res.string.settings_category_equalizer_subtitle,
        symbol = MaterialSymbols.GraphicEq
    ),
    VIDEO_PLAYBACK(
        id = "video_playback",
        titleRes = Res.string.settings_category_video_title,
        subtitleRes = Res.string.settings_category_video_subtitle,
        symbol = MaterialSymbols.Movie
    ),
    READINGS_READER(
        id = "readings_reader",
        titleRes = Res.string.settings_category_readings_title,
        subtitleRes = Res.string.settings_category_readings_subtitle,
        symbol = MaterialSymbols.MenuBook
    ),
    BEHAVIOR(
        id = "behavior",
        titleRes = Res.string.settings_category_behavior_title,
        subtitleRes = Res.string.settings_category_behavior_subtitle,
        symbol = MaterialSymbols.Tune
    ),
    BACKUP_RESTORE(
        id = "backup_restore",
        titleRes = Res.string.settings_category_backup_title,
        subtitleRes = Res.string.settings_category_backup_subtitle,
        symbol = MaterialSymbols.UploadFile
    ),
    DEVELOPER(
        id = "developer",
        titleRes = Res.string.settings_category_developer_title,
        subtitleRes = Res.string.settings_category_developer_subtitle,
        symbol = MaterialSymbols.DeveloperMode
    ),
    DEVICE_CAPABILITIES(
        id = "device_capabilities",
        titleRes = Res.string.settings_category_device_capabilities_title,
        subtitleRes = Res.string.settings_category_device_capabilities_subtitle,
        symbol = MaterialSymbols.DeveloperBoard
    ),
    ABOUT(
        id = "about",
        titleRes = Res.string.settings_category_about_title,
        subtitleRes = Res.string.settings_category_about_subtitle,
        symbol = MaterialSymbols.Info
    );

    companion object {
        fun fromId(id: String): SettingsCategory? = entries.find { it.id == id }
    }
}
