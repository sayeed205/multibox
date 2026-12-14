package com.hitarashi.multibox.data.preferences

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

const val MIN_LYRICS_FONT_SIZE_SP = 16f
const val MAX_LYRICS_FONT_SIZE_SP = 42f
const val DEFAULT_LYRICS_FONT_SIZE_SP = 26f

/** Base lyrics text size in sp, shared by the settings repository and the lyrics sheet. */
val LYRICS_FONT_SIZE_SP_KEY = floatPreferencesKey("lyrics_font_size_sp")

/** Preferred ISO/BCP-47 target language code used by on-demand lyrics translation. */
val LYRICS_TRANSLATION_TARGET_LANG_KEY = stringPreferencesKey("lyrics_translation_target_lang")

/** Automatically translates loaded lyrics when they do not match the user's target language. */
val AUTO_TRANSLATE_LYRICS_KEY = booleanPreferencesKey("auto_translate_lyrics")

/** Relative scale multiplier applied to translation & romanization lines under/over main lyrics. */
val SUPPLEMENTARY_LYRICS_SCALE_KEY = stringPreferencesKey("supplementary_lyrics_scale")

enum class SupplementaryLyricsScale(
    val storageValue: String,
    val multiplier: Float
) {
    COMPACT("compact", 0.85f),
    STANDARD("standard", 1.0f),
    LARGE("large", 1.15f);

    companion object {
        fun fromStorage(raw: String?): SupplementaryLyricsScale =
            entries.firstOrNull { it.storageValue.equals(raw?.trim(), ignoreCase = true) } ?: STANDARD
    }
}

fun sanitizeLyricsFontSize(fontSizeSp: Float): Float =
    if (fontSizeSp.isNaN()) {
        DEFAULT_LYRICS_FONT_SIZE_SP
    } else {
        fontSizeSp.coerceIn(MIN_LYRICS_FONT_SIZE_SP, MAX_LYRICS_FONT_SIZE_SP)
    }
