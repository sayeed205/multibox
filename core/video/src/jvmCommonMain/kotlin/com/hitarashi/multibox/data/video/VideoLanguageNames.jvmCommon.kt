package com.hitarashi.multibox.data.video

import java.util.Locale

internal actual fun platformLanguageDisplayName(normalizedCode: String): String? =
    Locale.forLanguageTag(normalizedCode).getDisplayLanguage(Locale.ENGLISH)
        .takeIf { it.isNotBlank() && !it.equals(normalizedCode, ignoreCase = true) }
