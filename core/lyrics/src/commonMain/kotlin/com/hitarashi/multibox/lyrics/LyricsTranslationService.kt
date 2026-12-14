package com.hitarashi.multibox.lyrics

import com.hitarashi.multibox.core.lyrics.postFormText
import com.hitarashi.multibox.utils.platformIoDispatcher
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal expect fun currentDefaultLanguageTag(): String

data class TranslationLanguage(
    val code: String,
    val name: String
)

object LyricsTranslationLanguages {
    val SUPPORTED: List<TranslationLanguage> = listOf(
        TranslationLanguage("af", "Afrikaans"),
        TranslationLanguage("sq", "Albanian"),
        TranslationLanguage("am", "Amharic"),
        TranslationLanguage("ar", "Arabic"),
        TranslationLanguage("hy", "Armenian"),
        TranslationLanguage("as", "Assamese"),
        TranslationLanguage("az", "Azerbaijani"),
        TranslationLanguage("eu", "Basque"),
        TranslationLanguage("be", "Belarusian"),
        TranslationLanguage("bn", "Bengali"),
        TranslationLanguage("bs", "Bosnian"),
        TranslationLanguage("bg", "Bulgarian"),
        TranslationLanguage("my", "Burmese"),
        TranslationLanguage("ca", "Catalan"),
        TranslationLanguage("ceb", "Cebuano"),
        TranslationLanguage("zh-CN", "Chinese (Simplified)"),
        TranslationLanguage("zh-TW", "Chinese (Traditional)"),
        TranslationLanguage("hr", "Croatian"),
        TranslationLanguage("cs", "Czech"),
        TranslationLanguage("da", "Danish"),
        TranslationLanguage("nl", "Dutch"),
        TranslationLanguage("en", "English"),
        TranslationLanguage("et", "Estonian"),
        TranslationLanguage("tl", "Filipino"),
        TranslationLanguage("fi", "Finnish"),
        TranslationLanguage("fr", "French"),
        TranslationLanguage("gl", "Galician"),
        TranslationLanguage("ka", "Georgian"),
        TranslationLanguage("de", "German"),
        TranslationLanguage("el", "Greek"),
        TranslationLanguage("gu", "Gujarati"),
        TranslationLanguage("ha", "Hausa"),
        TranslationLanguage("he", "Hebrew"),
        TranslationLanguage("hi", "Hindi"),
        TranslationLanguage("hu", "Hungarian"),
        TranslationLanguage("is", "Icelandic"),
        TranslationLanguage("id", "Indonesian"),
        TranslationLanguage("ga", "Irish"),
        TranslationLanguage("it", "Italian"),
        TranslationLanguage("ja", "Japanese"),
        TranslationLanguage("jv", "Javanese"),
        TranslationLanguage("kn", "Kannada"),
        TranslationLanguage("kk", "Kazakh"),
        TranslationLanguage("km", "Khmer"),
        TranslationLanguage("ko", "Korean"),
        TranslationLanguage("lo", "Lao"),
        TranslationLanguage("lv", "Latvian"),
        TranslationLanguage("lt", "Lithuanian"),
        TranslationLanguage("mk", "Macedonian"),
        TranslationLanguage("ms", "Malay"),
        TranslationLanguage("ml", "Malayalam"),
        TranslationLanguage("mr", "Marathi"),
        TranslationLanguage("mn", "Mongolian"),
        TranslationLanguage("ne", "Nepali"),
        TranslationLanguage("no", "Norwegian"),
        TranslationLanguage("or", "Odia"),
        TranslationLanguage("ps", "Pashto"),
        TranslationLanguage("fa", "Persian"),
        TranslationLanguage("pl", "Polish"),
        TranslationLanguage("pt", "Portuguese"),
        TranslationLanguage("pa", "Punjabi"),
        TranslationLanguage("ro", "Romanian"),
        TranslationLanguage("ru", "Russian"),
        TranslationLanguage("sr", "Serbian"),
        TranslationLanguage("sd", "Sindhi"),
        TranslationLanguage("si", "Sinhala"),
        TranslationLanguage("sk", "Slovak"),
        TranslationLanguage("sl", "Slovenian"),
        TranslationLanguage("so", "Somali"),
        TranslationLanguage("es", "Spanish"),
        TranslationLanguage("su", "Sundanese"),
        TranslationLanguage("sw", "Swahili"),
        TranslationLanguage("sv", "Swedish"),
        TranslationLanguage("ta", "Tamil"),
        TranslationLanguage("te", "Telugu"),
        TranslationLanguage("th", "Thai"),
        TranslationLanguage("tr", "Turkish"),
        TranslationLanguage("uk", "Ukrainian"),
        TranslationLanguage("ur", "Urdu"),
        TranslationLanguage("uz", "Uzbek"),
        TranslationLanguage("vi", "Vietnamese"),
        TranslationLanguage("cy", "Welsh"),
        TranslationLanguage("yo", "Yoruba"),
        TranslationLanguage("zu", "Zulu")
    )

    private val byCode = SUPPORTED.associateBy { it.code.lowercase() }

    fun findByCode(code: String?): TranslationLanguage? =
        code?.trim()?.lowercase()?.let { normalized ->
            byCode[normalized] ?: SUPPORTED.firstOrNull {
                it.code.substringBefore('-').equals(normalized.substringBefore('-'), ignoreCase = true)
            }
        }

    fun displayNameFor(code: String?): String =
        findByCode(code)?.name ?: code?.takeIf { it.isNotBlank() } ?: "English"

    fun defaultTargetCode(languageTag: String = currentDefaultLanguageTag()): String {
        val baseLang = languageTag.substringBefore('-').substringBefore('_')
        return findByCode(languageTag.replace('_', '-'))?.code
            ?: findByCode(baseLang)?.code
            ?: "en"
    }
}

/**
 * Lightweight offline heuristic to decide whether [lines] are already written in [targetLanguageCode]
 * before hitting the translation endpoint when auto-translate is enabled.
 */
object LyricsAutoTranslationHeuristics {
    private enum class UnicodeScriptKind {
        LATIN,
        DEVANAGARI,
        BENGALI,
        GURMUKHI,
        GUJARATI,
        ORIYA,
        TAMIL,
        TELUGU,
        KANNADA,
        MALAYALAM,
        SINHALA,
        ARABIC,
        HEBREW,
        CYRILLIC,
        GREEK,
        ARMENIAN,
        GEORGIAN,
        THAI,
        LAO,
        KHMER,
        MYANMAR,
        ETHIOPIC,
        HAN,
        HANGUL,
        HIRAGANA,
        KATAKANA,
        OTHER
    }

    private val NON_LATIN_SCRIPTS_BY_BASE_LANG: Map<String, Set<UnicodeScriptKind>> = mapOf(
        "hi" to setOf(UnicodeScriptKind.DEVANAGARI),
        "mr" to setOf(UnicodeScriptKind.DEVANAGARI),
        "ne" to setOf(UnicodeScriptKind.DEVANAGARI),
        "bn" to setOf(UnicodeScriptKind.BENGALI),
        "as" to setOf(UnicodeScriptKind.BENGALI),
        "pa" to setOf(UnicodeScriptKind.GURMUKHI),
        "gu" to setOf(UnicodeScriptKind.GUJARATI),
        "or" to setOf(UnicodeScriptKind.ORIYA),
        "ta" to setOf(UnicodeScriptKind.TAMIL),
        "te" to setOf(UnicodeScriptKind.TELUGU),
        "kn" to setOf(UnicodeScriptKind.KANNADA),
        "ml" to setOf(UnicodeScriptKind.MALAYALAM),
        "si" to setOf(UnicodeScriptKind.SINHALA),
        "ar" to setOf(UnicodeScriptKind.ARABIC),
        "fa" to setOf(UnicodeScriptKind.ARABIC),
        "ur" to setOf(UnicodeScriptKind.ARABIC),
        "ps" to setOf(UnicodeScriptKind.ARABIC),
        "sd" to setOf(UnicodeScriptKind.ARABIC),
        "he" to setOf(UnicodeScriptKind.HEBREW),
        "ru" to setOf(UnicodeScriptKind.CYRILLIC),
        "uk" to setOf(UnicodeScriptKind.CYRILLIC),
        "bg" to setOf(UnicodeScriptKind.CYRILLIC),
        "be" to setOf(UnicodeScriptKind.CYRILLIC),
        "mk" to setOf(UnicodeScriptKind.CYRILLIC),
        "sr" to setOf(UnicodeScriptKind.CYRILLIC),
        "kk" to setOf(UnicodeScriptKind.CYRILLIC),
        "el" to setOf(UnicodeScriptKind.GREEK),
        "hy" to setOf(UnicodeScriptKind.ARMENIAN),
        "ka" to setOf(UnicodeScriptKind.GEORGIAN),
        "th" to setOf(UnicodeScriptKind.THAI),
        "lo" to setOf(UnicodeScriptKind.LAO),
        "km" to setOf(UnicodeScriptKind.KHMER),
        "my" to setOf(UnicodeScriptKind.MYANMAR),
        "am" to setOf(UnicodeScriptKind.ETHIOPIC),
        "zh" to setOf(UnicodeScriptKind.HAN),
        "ko" to setOf(UnicodeScriptKind.HANGUL),
        "ja" to setOf(
            UnicodeScriptKind.HIRAGANA,
            UnicodeScriptKind.KATAKANA,
            UnicodeScriptKind.HAN
        )
    )

    private val LATIN_STOPWORDS_BY_BASE_LANG: Map<String, Set<String>> = mapOf(
        "en" to setOf(
            "the", "and", "you", "i", "i'm", "im", "my", "me", "to", "in", "of", "is", "it",
            "it's", "we", "your", "that", "this", "for", "with", "on", "be", "can", "are", "all",
            "not", "but", "just", "so", "what", "when", "like", "have", "know", "don't", "can't",
            "you're", "love", "she", "her", "him", "his", "they", "from", "one", "do"
        ),
        "es" to setOf(
            "que", "de", "la", "el", "en", "y", "tu", "tú", "te", "me", "mi", "por", "con", "no",
            "es", "un", "una", "los", "las", "como", "para", "sin", "yo", "soy", "eres"
        ),
        "fr" to setOf(
            "je", "tu", "il", "elle", "nous", "vous", "le", "la", "les", "de", "du", "des", "et",
            "est", "que", "qui", "pas", "dans", "pour", "sur", "mon", "ma", "ce", "avec", "toi"
        ),
        "de" to setOf(
            "ich", "du", "wir", "ihr", "und", "der", "die", "das", "ist", "nicht", "ein", "eine",
            "mit", "zu", "auf", "für", "den", "dem", "mir", "mich", "dich", "mein"
        ),
        "pt" to setOf(
            "eu", "tu", "você", "voce", "não", "nao", "de", "do", "da", "que", "em", "um", "uma",
            "para", "com", "meu", "minha", "se", "por", "mais", "sem"
        ),
        "it" to setOf(
            "io", "tu", "non", "che", "di", "la", "il", "le", "un", "una", "per", "con", "mi",
            "ti", "sei", "sono", "come", "più", "piu", "nel", "della"
        )
    )

    private val WORD_REGEX = Regex("[\\p{L}'][\\p{L}'’]*")

    fun shouldAutoTranslate(lines: List<String>, targetLanguageCode: String): Boolean {
        val sampleLines = lines.asSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("[") }
            .take(24)
            .toList()
        if (sampleLines.isEmpty()) return false

        var letterCount = 0
        var nonLatinCount = 0
        var targetScriptCount = 0
        val baseLang = targetLanguageCode.trim().lowercase().substringBefore('-')
        val targetScripts = NON_LATIN_SCRIPTS_BY_BASE_LANG[baseLang]

        for (line in sampleLines) {
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                val cp: Int
                val isLetter: Boolean
                if (ch.isHighSurrogate() && i + 1 < line.length && line[i + 1].isLowSurrogate()) {
                    cp = 0x10000 + ((ch.code - 0xD800) shl 10) + (line[i + 1].code - 0xDC00)
                    i += 2
                    isLetter = cp in 0x20000..0x2CEAF || cp in 0x30000..0x323AF
                } else {
                    cp = ch.code
                    i += 1
                    isLetter = ch.isLetter()
                }
                if (!isLetter) continue
                letterCount++
                val script = unicodeScriptFor(cp)
                if (script != UnicodeScriptKind.LATIN) {
                    nonLatinCount++
                }
                if (targetScripts != null && script in targetScripts) {
                    targetScriptCount++
                }
            }
        }
        if (letterCount == 0) return false

        if (targetScripts != null) {
            return (targetScriptCount.toFloat() / letterCount.toFloat()) < 0.45f
        }

        // Target uses Latin script: any substantial non-Latin script needs translation.
        if ((nonLatinCount.toFloat() / letterCount.toFloat()) >= 0.20f) {
            return true
        }

        val stopwords = LATIN_STOPWORDS_BY_BASE_LANG[baseLang] ?: return true
        val words = sampleLines.flatMap { line ->
            WORD_REGEX.findAll(line.lowercase()).map { it.value.replace('’', '\'') }
        }
        if (words.isEmpty()) return false
        val matches = words.count { it in stopwords }
        return (matches.toFloat() / words.size.toFloat()) < 0.18f
    }

    private fun unicodeScriptFor(cp: Int): UnicodeScriptKind = when (cp) {
        in 0x0041..0x005A, in 0x0061..0x007A, in 0x00C0..0x024F, in 0x1E00..0x1EFF, in 0x2C60..0x2C7F -> UnicodeScriptKind.LATIN
        in 0x0900..0x097F, in 0xA8E0..0xA8FF -> UnicodeScriptKind.DEVANAGARI
        in 0x0980..0x09FF -> UnicodeScriptKind.BENGALI
        in 0x0A00..0x0A7F -> UnicodeScriptKind.GURMUKHI
        in 0x0A80..0x0AFF -> UnicodeScriptKind.GUJARATI
        in 0x0B00..0x0B7F -> UnicodeScriptKind.ORIYA
        in 0x0B80..0x0BFF -> UnicodeScriptKind.TAMIL
        in 0x0C00..0x0C7F -> UnicodeScriptKind.TELUGU
        in 0x0C80..0x0CFF -> UnicodeScriptKind.KANNADA
        in 0x0D00..0x0D7F -> UnicodeScriptKind.MALAYALAM
        in 0x0D80..0x0DFF -> UnicodeScriptKind.SINHALA
        in 0x0600..0x06FF, in 0x0750..0x077F, in 0x08A0..0x08FF -> UnicodeScriptKind.ARABIC
        in 0x0590..0x05FF -> UnicodeScriptKind.HEBREW
        in 0x0400..0x052F, in 0x2DE0..0x2DFF, in 0xA640..0xA69F -> UnicodeScriptKind.CYRILLIC
        in 0x0370..0x03FF, in 0x1F00..0x1FFF -> UnicodeScriptKind.GREEK
        in 0x0530..0x058F -> UnicodeScriptKind.ARMENIAN
        in 0x10A0..0x10FF, in 0x1C90..0x1CBF, in 0x2D00..0x2D2F -> UnicodeScriptKind.GEORGIAN
        in 0x0E00..0x0E7F -> UnicodeScriptKind.THAI
        in 0x0E80..0x0EFF -> UnicodeScriptKind.LAO
        in 0x1780..0x17FF -> UnicodeScriptKind.KHMER
        in 0x1000..0x109F, in 0xAA60..0xAA7F -> UnicodeScriptKind.MYANMAR
        in 0x1200..0x137F -> UnicodeScriptKind.ETHIOPIC
        in 0x4E00..0x9FFF, in 0x3400..0x4DBF, in 0xF900..0xFAFF, in 0x20000..0x2CEAF, in 0x30000..0x323AF -> UnicodeScriptKind.HAN
        in 0xAC00..0xD7AF, in 0x1100..0x11FF, in 0x3130..0x318F -> UnicodeScriptKind.HANGUL
        in 0x3040..0x309F -> UnicodeScriptKind.HIRAGANA
        in 0x30A0..0x30FF -> UnicodeScriptKind.KATAKANA
        else -> UnicodeScriptKind.OTHER
    }
}

/**
 * Translates lyric lines via Google Translate (`translate_a/single`), mirroring ArchiveTune's
 * batching strategy while gracefully falling back to newline splits when needed.
 */
class GoogleLyricsTranslator(
    private val httpClient: HttpClient,
    private val endpointUrl: String = DEFAULT_ENDPOINT,
    private val ioDispatcher: CoroutineDispatcher = platformIoDispatcher
) {

    suspend fun translateLines(
        lines: List<String>,
        targetLanguageCode: String
    ): Result<List<String>> = withContext(ioDispatcher) {
        runCatching {
            if (lines.isEmpty()) return@runCatching emptyList()
            val resolvedCode = LyricsTranslationLanguages.findByCode(targetLanguageCode)?.code
                ?: targetLanguageCode.trim().takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("Unsupported target language")

            val result = MutableList(lines.size) { "" }
            val nonBlankIndices = lines.indices.filter { lines[it].isNotBlank() }
            if (nonBlankIndices.isEmpty()) return@runCatching result

            for (batch in chunkIndices(nonBlankIndices, lines)) {
                val batchTexts = batch.map { lines[it].trim() }
                val translatedBatch = translateBatch(batchTexts, resolvedCode)
                batch.forEachIndexed { idx, originalIndex ->
                    result[originalIndex] = translatedBatch.getOrElse(idx) { "" }.trim()
                }
            }
            result
        }
    }

    private fun chunkIndices(
        indices: List<Int>,
        lines: List<String>
    ): List<List<Int>> {
        val batches = ArrayList<List<Int>>()
        var current = ArrayList<Int>()
        var currentChars = 0

        for (index in indices) {
            val len = lines[index].length
            val extra = if (current.isEmpty()) len else SEPARATOR_OVERHEAD + len
            if (current.isNotEmpty() && (current.size >= MAX_ITEMS_PER_BATCH || currentChars + extra > MAX_CHARS_PER_BATCH)) {
                batches += current
                current = ArrayList()
                currentChars = 0
            }
            current += index
            currentChars += if (current.size == 1) len else SEPARATOR_OVERHEAD + len
        }
        if (current.isNotEmpty()) batches += current
        return batches
    }

    private suspend fun translateBatch(
        texts: List<String>,
        targetLanguageCode: String
    ): List<String> {
        if (texts.size == 1) {
            return listOf(executeTranslateRequest(texts.first(), targetLanguageCode))
        }

        val separator = generateSeparator(texts)
        val joined = texts.joinToString(separator = "\n$separator\n")
        val translatedJoined = executeTranslateRequest(joined, targetLanguageCode)

        val splitBySeparator = Regex("\\s*${Regex.escape(separator)}\\s*")
            .split(translatedJoined.trim())
            .map { it.trim() }
        if (splitBySeparator.size == texts.size) {
            return splitBySeparator
        }

        // Fallback: if the endpoint alters the sentinel token, split newline-separated payload.
        val newlineQuery = texts.joinToString("\n")
        val translatedLines = executeTranslateRequest(newlineQuery, targetLanguageCode)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (translatedLines.size == texts.size) {
            return translatedLines
        }

        // Final safeguard: translate individually in this batch.
        return texts.map { line -> executeTranslateRequest(line, targetLanguageCode).trim() }
    }

    private suspend fun executeTranslateRequest(text: String, targetLanguageCode: String): String {
        val response = httpClient.postFormText(
            url = endpointUrl,
            formParams = listOf(
                "client" to "at",
                "dt" to "t",
                "ie" to "UTF-8",
                "oe" to "UTF-8",
                "sl" to "auto",
                "tl" to targetLanguageCode,
                "q" to text
            ),
            headers = mapOf("User-Agent" to USER_AGENT)
        )
        if (!response.isSuccessful) {
            throw IOException("Translation service returned HTTP ${response.code}")
        }
        return parseTranslateResponse(response.body)
    }

    private fun parseTranslateResponse(raw: String): String {
        val root = Json.parseToJsonElement(raw).jsonArray
        val segments = root.getOrNull(0)?.jsonArray
            ?: throw IOException("Translation service returned malformed response")
        val builder = StringBuilder()
        for (segment in segments) {
            val part = segment.jsonArray.getOrNull(0)?.jsonPrimitive?.content ?: continue
            builder.append(part)
        }
        return builder.toString().also {
            if (it.isBlank()) throw IOException("Translation service returned empty result")
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun generateSeparator(texts: List<String>): String {
        var token: String
        do {
            val suffix = Uuid.random().toString().replace("-", "").take(10)
            token = "[[MBX_TR_$suffix]]"
        } while (texts.any { it.contains(token) })
        return token
    }

    companion object {
        const val DEFAULT_ENDPOINT = "https://translate.googleapis.com/translate_a/single"
        private const val USER_AGENT = "Multibox Android"
        private const val MAX_ITEMS_PER_BATCH = 40
        private const val MAX_CHARS_PER_BATCH = 3_400
        private const val SEPARATOR_OVERHEAD = 26
    }
}
