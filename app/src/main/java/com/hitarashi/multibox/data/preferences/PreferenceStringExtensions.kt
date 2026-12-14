package com.hitarashi.multibox.data.preferences

import android.content.Context
import androidx.annotation.StringRes
import com.hitarashi.multibox.R

@get:StringRes
val AppLanguage.labelRes: Int
    get() = when (this) {
        AppLanguage.SYSTEM -> R.string.setcat_language_system
        AppLanguage.ENGLISH -> R.string.setcat_language_english
        AppLanguage.ARABIC -> R.string.setcat_language_arabic
        AppLanguage.CZECH -> R.string.setcat_language_czech
        AppLanguage.GERMAN -> R.string.setcat_language_german
        AppLanguage.SPANISH -> R.string.setcat_language_spanish
        AppLanguage.FRENCH -> R.string.setcat_language_french
        AppLanguage.INDONESIAN -> R.string.setcat_language_indonesian
        AppLanguage.ITALIAN -> R.string.setcat_language_italian
        AppLanguage.KOREAN -> R.string.setcat_language_korean
        AppLanguage.NORWEGIAN_BOKMAL -> R.string.setcat_language_norwegian_bokmal
        AppLanguage.RUSSIAN -> R.string.setcat_language_russian
        AppLanguage.SLOVAK -> R.string.setcat_language_slovak
        AppLanguage.TURKISH -> R.string.setcat_language_turkish
        AppLanguage.ZH_RCN -> R.string.language_zh_rCN
        AppLanguage.VIETNAMESE -> R.string.setcat_language_vietnamese
        AppLanguage.PORTUGUESE_BR -> R.string.setcat_language_portuguese_br
    }

fun AppLanguage.Companion.getLanguageOptions(context: Context): Map<String, String> {
    val systemOption = AppLanguage.SYSTEM.tag to context.getString(AppLanguage.SYSTEM.labelRes)
    val otherOptions = AppLanguage.entries
        .filter { it != AppLanguage.SYSTEM }
        .map { it.tag to context.getString(it.labelRes) }
        .sortedBy { it.second.lowercase() }

    val result = LinkedHashMap<String, String>()
    result[systemOption.first] = systemOption.second
    for (option in otherOptions) {
        result[option.first] = option.second
    }
    return result
}

@get:StringRes
val CollagePattern.labelRes: Int
    get() = when (this) {
        CollagePattern.COSMIC_SWIRL -> R.string.collage_pattern_cosmic_swirl
        CollagePattern.HONEYCOMB_GROOVE -> R.string.collage_pattern_honeycomb_groove
        CollagePattern.VINYL_STACK -> R.string.collage_pattern_vinyl_stack
        CollagePattern.PIXEL_MOSAIC -> R.string.collage_pattern_pixel_mosaic
        CollagePattern.STARDUST_SCATTER -> R.string.collage_pattern_stardust_scatter
        CollagePattern.SOFT_ORBIT -> R.string.collage_pattern_soft_orbit
        CollagePattern.ARROW_FANFARE -> R.string.collage_pattern_arrow_fanfare
        CollagePattern.SUNNY_BLOOM -> R.string.collage_pattern_sunny_bloom
        CollagePattern.PIXEL_COOKIE -> R.string.collage_pattern_pixel_cookie
        CollagePattern.HEART_GARDEN -> R.string.collage_pattern_heart_garden
    }
