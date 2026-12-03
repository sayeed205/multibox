package com.hitarashi.multibox.presentation.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.R
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.presentation.model.SettingsCategory
import com.hitarashi.multibox.presentation.navigation.Screen

/**
 * The accent family a settings row is tinted with. Rows name a role of the active [ColorScheme]
 * instead of a fixed colour, so they follow the now-playing, wallpaper, preset and AMOLED schemes.
 */
internal enum class SettingsIconTone { PRIMARY, SECONDARY, TERTIARY }

/** Icon circle background paired with the icon tint for a row of the given [tone]. */
internal fun ColorScheme.settingsIconColors(tone: SettingsIconTone): Pair<Color, Color> = when (tone) {
    SettingsIconTone.PRIMARY -> primaryContainer to onPrimaryContainer
    SettingsIconTone.SECONDARY -> secondaryContainer to onSecondaryContainer
    SettingsIconTone.TERTIARY -> tertiaryContainer to onTertiaryContainer
}

/**
 * Accent for thin markers such as the settings search result bars. Container colours sit too
 * close to the card surface to read at that width, so markers use the accent role itself.
 */
internal fun ColorScheme.settingsAccentColor(tone: SettingsIconTone): Color = when (tone) {
    SettingsIconTone.PRIMARY -> primary
    SettingsIconTone.SECONDARY -> secondary
    SettingsIconTone.TERTIARY -> tertiary
}

/** Fixed per category, so a category keeps its tone in the main list and in search results. */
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

/** A row of the main Settings list. */
internal sealed interface MainSettingsEntry {
    val iconTone: SettingsIconTone
    val route: String

    /** A row drawn from the category's own title, subtitle and icon. */
    data class Category(val category: SettingsCategory) : MainSettingsEntry {
        override val iconTone: SettingsIconTone
            get() = category.iconTone

        override val route: String
            get() = when (category) {
                SettingsCategory.EQUALIZER -> Screen.Equalizer.createRoute()
                SettingsCategory.DEVICE_CAPABILITIES -> Screen.DeviceCapabilities.createRoute()
                SettingsCategory.ABOUT -> Screen.About.route
                else -> Screen.SettingsCategory.createRoute(category.id)
            }
    }

    /** A row for a settings screen that is not a [SettingsCategory]. */
    enum class Destination(
        @StringRes val titleRes: Int,
        @StringRes val subtitleRes: Int,
        val icon: ImageVector,
        override val iconTone: SettingsIconTone,
        override val route: String
    ) : MainSettingsEntry {
        LYRICS(
            titleRes = R.string.setcat_lyrics_title,
            subtitleRes = R.string.setcat_lyrics_subtitle,
            icon = Icons.Rounded.Lyrics,
            iconTone = SettingsIconTone.SECONDARY,
            route = Screen.LyricsSettings.createRoute()
        ),
        LISTENING_STATS(
            titleRes = R.string.presentation_batch_g_stats_title,
            subtitleRes = R.string.space_stats_subtitle,
            icon = Icons.Rounded.BarChart,
            iconTone = SettingsIconTone.PRIMARY,
            route = Screen.Stats.route
        ),
        AUDIO_BOOKMARKS(
            titleRes = R.string.audio_bookmarks_title,
            subtitleRes = R.string.space_bookmarks_subtitle,
            icon = Icons.Rounded.Bookmark,
            iconTone = SettingsIconTone.TERTIARY,
            route = Screen.AudioBookmarks.route
        ),
        ACCOUNTS(
            titleRes = R.string.settings_accounts_row_title,
            subtitleRes = R.string.settings_accounts_row_subtitle,
            icon = Icons.Rounded.AccountCircle,
            iconTone = SettingsIconTone.TERTIARY,
            route = Screen.Accounts.createRoute()
        ),
        UPDATES(
            titleRes = R.string.updates_title,
            subtitleRes = R.string.updates_settings_subtitle,
            icon = Icons.Rounded.SystemUpdate,
            iconTone = SettingsIconTone.PRIMARY,
            route = Screen.Updates.route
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

/**
 * Every row of the main Settings list, in display order. Row shapes and the gaps between rows
 * are derived from this list, so adding a row here cannot leave the group outline out of step.
 */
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

/** Shape of row [index] in a group of [count] rows: only the group's outer corners are fully rounded. */
internal fun settingsGroupItemShape(index: Int, count: Int): Shape = when {
    count == 1 -> SingleGroupItemShape
    index == 0 -> FirstGroupItemShape
    index == count - 1 -> LastGroupItemShape
    else -> MiddleGroupItemShape
}
