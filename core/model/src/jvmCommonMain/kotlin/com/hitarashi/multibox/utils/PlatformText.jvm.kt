package com.hitarashi.multibox.utils

import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.Normalizer

private val WINDOWS_1252: Charset = Charset.forName("windows-1252")
private val MOJIBAKE_LEAD_CHARS = charArrayOf('Ã', 'Â', 'â', 'Å', 'Æ', 'Ð', 'ð')

actual fun normalizeNfc(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

actual fun normalizeNfkd(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKD)

actual fun repairUtf8MojibakePlatform(text: String): String? {
    if (text.none { it in MOJIBAKE_LEAD_CHARS }) return null
    return runCatching {
        val bytes = WINDOWS_1252.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .encode(CharBuffer.wrap(text))
        val decoded = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(bytes)
            .toString()
            .trim()
        decoded.takeIf { it.isNotEmpty() && it != text }
    }.getOrNull()
}

actual fun isCombiningMarkAt(text: String, index: Int): Boolean {
    if (index !in text.indices) return false
    return when (Character.getType(text.codePointAt(index))) {
        Character.NON_SPACING_MARK.toInt(),
        Character.COMBINING_SPACING_MARK.toInt(),
        Character.ENCLOSING_MARK.toInt() -> true
        else -> false
    }
}
