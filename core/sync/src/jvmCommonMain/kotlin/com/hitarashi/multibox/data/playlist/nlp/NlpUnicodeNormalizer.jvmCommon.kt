package com.hitarashi.multibox.data.playlist.nlp

import java.text.Normalizer

internal actual fun normalizeUnicodeNfd(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
