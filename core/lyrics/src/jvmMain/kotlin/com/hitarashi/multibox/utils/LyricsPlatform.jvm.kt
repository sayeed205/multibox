package com.hitarashi.multibox.utils

internal actual fun platformKatakanaToLatin(katakanaText: String): String =
    fallbackKatakanaToRomaji(katakanaText)
