package com.hitarashi.multibox.data.backup.model

import androidx.annotation.DrawableRes
import com.hitarashi.multibox.R

val BackupSection.iconRes: Int
    @DrawableRes
    get() = when (this) {
        BackupSection.PLAYLISTS -> R.drawable.rounded_playlist_play_24
        BackupSection.GLOBAL_SETTINGS -> R.drawable.rounded_settings_24
        BackupSection.FAVORITES -> R.drawable.rounded_favorite_24
        BackupSection.LYRICS -> R.drawable.rounded_lyrics_24
        BackupSection.SEARCH_HISTORY -> R.drawable.rounded_search_24
        BackupSection.TRANSITIONS -> R.drawable.rounded_align_justify_space_even_24
        BackupSection.ENGAGEMENT_STATS -> R.drawable.rounded_monitoring_24
        BackupSection.PLAYBACK_HISTORY -> R.drawable.rounded_schedule_24
        BackupSection.QUICK_FILL -> R.drawable.rounded_instant_mix_24
        BackupSection.ARTIST_IMAGES -> R.drawable.rounded_person_24
        BackupSection.EQUALIZER -> R.drawable.rounded_surround_sound_24
        BackupSection.AUDIO_BOOKMARKS -> R.drawable.round_bookmark_24
    }
