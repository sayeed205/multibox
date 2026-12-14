package com.hitarashi.multibox.lyrics

import java.util.Locale

internal actual fun currentDefaultLanguageTag(): String = Locale.getDefault().toLanguageTag()

fun LyricsTranslationLanguages.defaultTargetCode(locale: Locale): String =
    defaultTargetCode(locale.toLanguageTag())
