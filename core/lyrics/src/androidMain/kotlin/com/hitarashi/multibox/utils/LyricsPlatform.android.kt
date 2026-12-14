package com.hitarashi.multibox.utils

import android.os.Build

internal actual fun platformKatakanaToLatin(katakanaText: String): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        android.icu.text.Transliterator
            .getInstance("Katakana-Latin; Lower")
            .transliterate(katakanaText)
    } else {
        fallbackKatakanaToRomaji(katakanaText)
    }
