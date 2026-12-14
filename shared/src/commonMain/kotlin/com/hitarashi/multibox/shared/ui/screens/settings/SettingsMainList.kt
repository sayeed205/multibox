package com.hitarashi.multibox.shared.ui.screens.settings

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.audio_bookmarks_title
import multibox.shared.generated.resources.presentation_batch_g_stats_title
import multibox.shared.generated.resources.setcat_lyrics_subtitle
import multibox.shared.generated.resources.setcat_lyrics_title
import multibox.shared.generated.resources.settings_accounts_row_subtitle
import multibox.shared.generated.resources.settings_accounts_row_title
import multibox.shared.generated.resources.space_bookmarks_subtitle
import multibox.shared.generated.resources.space_stats_subtitle
import multibox.shared.generated.resources.updates_settings_subtitle
import multibox.shared.generated.resources.updates_title
import org.jetbrains.compose.resources.StringResource

internal enum class SettingsIconTone { PRIMARY, SECONDARY, TERTIARY }

internal fun ColorScheme.settingsIconColors(tone: SettingsIconTone): Pair<Color, Color> = when (tone) {
    SettingsIconTone.PRIMARY -> primaryContainer to onPrimaryContainer
    SettingsIconTone.SECONDARY -> secondaryContainer to onSecondaryContainer
    SettingsIconTone.TERTIARY -> tertiaryContainer to onTertiaryContainer
}

internal fun ColorScheme.settingsAccentColor(tone: SettingsIconTone): Color = when (tone) {
    SettingsIconTone.PRIMARY -> primary
    SettingsIconTone.SECONDARY -> secondary
    SettingsIconTone.TERTIARY -> tertiary
}

internal val SettingsCategory.iconTone: SettingsIconTone
    get() = when (this) {
        SettingsCategory.LIBRARY -> SettingsIconTone.PRIMARY
        SettingsCategory.APPEARANCE -> SettingsIconTone.TERTIARY
        SettingsCategory.PLAYBACK -> SettingsIconTone.SECONDARY
        SettingsCategory.VIDEO_PLAYBACK -> SettingsIconTone.PRIMARY
        SettingsCategory.READINGS_READER -> SettingsIconTone.PRIMARY
        SettingsCategory.BEHAVIOR -> SettingsIconTone.PRIMARY
        SettingsCategory.BACKUP_RESTORE -> SettingsIconTone.TERTIARY
        SettingsCategory.DEVELOPER -> SettingsIconTone.SECONDARY
        SettingsCategory.EQUALIZER -> SettingsIconTone.TERTIARY
        SettingsCategory.DEVICE_CAPABILITIES -> SettingsIconTone.SECONDARY
        SettingsCategory.ABOUT -> SettingsIconTone.SECONDARY
    }

internal sealed interface MainSettingsEntry {
    val iconTone: SettingsIconTone
    val navKey: MultiboxNavKey

    data class Category(val category: SettingsCategory) : MainSettingsEntry {
        override val iconTone: SettingsIconTone
            get() = category.iconTone

        override val navKey: MultiboxNavKey
            get() = when (category) {
                SettingsCategory.EQUALIZER -> MultiboxNavKey.Equalizer()
                SettingsCategory.DEVICE_CAPABILITIES -> MultiboxNavKey.DeviceCapabilities()
                SettingsCategory.ABOUT -> MultiboxNavKey.About
                else -> MultiboxNavKey.SettingsCategory(categoryId = category.id)
            }
    }

    enum class Destination(
        val titleRes: StringResource,
        val subtitleRes: StringResource,
        val symbol: MaterialSymbol,
        override val iconTone: SettingsIconTone,
        override val navKey: MultiboxNavKey
    ) : MainSettingsEntry {
        LYRICS(
            titleRes = Res.string.setcat_lyrics_title,
            subtitleRes = Res.string.setcat_lyrics_subtitle,
            symbol = MaterialSymbols.Lyrics,
            iconTone = SettingsIconTone.SECONDARY,
            navKey = MultiboxNavKey.LyricsSettings()
        ),
        LISTENING_STATS(
            titleRes = Res.string.presentation_batch_g_stats_title,
            subtitleRes = Res.string.space_stats_subtitle,
            symbol = MaterialSymbols.BarChart,
            iconTone = SettingsIconTone.PRIMARY,
            navKey = MultiboxNavKey.Stats
        ),
        AUDIO_BOOKMARKS(
            titleRes = Res.string.audio_bookmarks_title,
            subtitleRes = Res.string.space_bookmarks_subtitle,
            symbol = MaterialSymbols.Bookmark,
            iconTone = SettingsIconTone.TERTIARY,
            navKey = MultiboxNavKey.AudioBookmarks
        ),
        ACCOUNTS(
            titleRes = Res.string.settings_accounts_row_title,
            subtitleRes = Res.string.settings_accounts_row_subtitle,
            symbol = MaterialSymbols.AccountCircle,
            iconTone = SettingsIconTone.TERTIARY,
            navKey = MultiboxNavKey.Accounts()
        ),
        UPDATES(
            titleRes = Res.string.updates_title,
            subtitleRes = Res.string.updates_settings_subtitle,
            symbol = MaterialSymbols.SystemUpdate,
            iconTone = SettingsIconTone.PRIMARY,
            navKey = MultiboxNavKey.Updates
        )
    }
}

internal fun settingsEntriesFor(
    experience: AppExperience,
    showAll: Boolean
): List<MainSettingsEntry> {
    if (showAll) return mainSettingsEntries

    val shared = listOf(
        MainSettingsEntry.Category(SettingsCategory.APPEARANCE),
        MainSettingsEntry.Category(SettingsCategory.BEHAVIOR),
        MainSettingsEntry.Destination.ACCOUNTS,
        MainSettingsEntry.Category(SettingsCategory.BACKUP_RESTORE),
        MainSettingsEntry.Destination.UPDATES,
        MainSettingsEntry.Category(SettingsCategory.DEVICE_CAPABILITIES),
        MainSettingsEntry.Category(SettingsCategory.DEVELOPER),
        MainSettingsEntry.Category(SettingsCategory.ABOUT)
    )

    return when (experience) {
        AppExperience.MUSIC -> listOf(
            MainSettingsEntry.Category(SettingsCategory.LIBRARY),
            MainSettingsEntry.Category(SettingsCategory.PLAYBACK),
            MainSettingsEntry.Destination.LYRICS,
            MainSettingsEntry.Category(SettingsCategory.EQUALIZER),
            MainSettingsEntry.Destination.LISTENING_STATS,
            MainSettingsEntry.Destination.AUDIO_BOOKMARKS
        ) + shared

        AppExperience.MOVIES,
        AppExperience.SHOWS,
        AppExperience.ANIME -> listOf(
            MainSettingsEntry.Category(SettingsCategory.VIDEO_PLAYBACK)
        ) + shared

        AppExperience.READINGS -> listOf(
            MainSettingsEntry.Category(SettingsCategory.READINGS_READER)
        ) + shared
    }
}

internal val mainSettingsEntries: List<MainSettingsEntry> = buildList {
    SettingsCategory.entries
        .filter { it != SettingsCategory.DEVICE_CAPABILITIES && it != SettingsCategory.ABOUT }
        .forEach { category ->
            add(MainSettingsEntry.Category(category))
            if (category == SettingsCategory.PLAYBACK) {
                add(MainSettingsEntry.Destination.LYRICS)
            }
            if (category == SettingsCategory.EQUALIZER) {
                add(MainSettingsEntry.Destination.LISTENING_STATS)
                add(MainSettingsEntry.Destination.AUDIO_BOOKMARKS)
            }
        }
    add(MainSettingsEntry.Category(SettingsCategory.DEVICE_CAPABILITIES))
    add(MainSettingsEntry.Destination.ACCOUNTS)
    add(MainSettingsEntry.Destination.UPDATES)
    add(MainSettingsEntry.Category(SettingsCategory.ABOUT))
}

private val SingleGroupItemShape = RoundedCornerShape(24.dp)
private val FirstGroupItemShape =
    RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
private val MiddleGroupItemShape = RoundedCornerShape(4.dp)
private val LastGroupItemShape =
    RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 24.dp, bottomEnd = 24.dp)

internal fun settingsGroupItemShape(index: Int, count: Int): Shape = when {
    count == 1 -> SingleGroupItemShape
    index == 0 -> FirstGroupItemShape
    index == count - 1 -> LastGroupItemShape
    else -> MiddleGroupItemShape
}
