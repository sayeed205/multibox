package com.hitarashi.multibox.utils

expect fun Throwable.isPlatformRetryableIoException(): Boolean

expect fun normalizeUnicodeNfc(text: String): String

expect fun normalizeUnicodeNfd(text: String): String

internal expect fun parseTtmlToEnhancedLrc(ttmlText: String): String?

internal expect fun platformRomanizeJapanese(text: String): String?

internal expect fun platformRomanizeChinese(text: String): String?

internal expect fun platformKatakanaToLatin(katakanaText: String): String
