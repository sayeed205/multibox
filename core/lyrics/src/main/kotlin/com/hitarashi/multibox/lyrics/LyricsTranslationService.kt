package com.hitarashi.multibox.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.UUID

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

    private val byCode = SUPPORTED.associateBy { it.code.lowercase(Locale.ROOT) }

    fun findByCode(code: String?): TranslationLanguage? =
        code?.trim()?.lowercase(Locale.ROOT)?.let { normalized ->
            byCode[normalized] ?: SUPPORTED.firstOrNull {
                it.code.substringBefore('-').equals(normalized.substringBefore('-'), ignoreCase = true)
            }
        }

    fun displayNameFor(code: String?): String =
        findByCode(code)?.name ?: code?.takeIf { it.isNotBlank() } ?: "English"

    fun defaultTargetCode(locale: Locale = Locale.getDefault()): String {
        val tag = locale.toLanguageTag()
        return findByCode(tag)?.code
            ?: findByCode(locale.language)?.code
            ?: "en"
    }
}

/**
 * Translates lyric lines via Google Translate (`translate_a/single`), mirroring ArchiveTune's
 * batching strategy while gracefully falling back to newline splits when needed.
 */
class GoogleLyricsTranslator(
    private val httpClient: OkHttpClient,
    private val endpointUrl: String = DEFAULT_ENDPOINT
) {

    suspend fun translateLines(
        lines: List<String>,
        targetLanguageCode: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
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

    private fun translateBatch(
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

    private fun executeTranslateRequest(text: String, targetLanguageCode: String): String {
        val body = FormBody.Builder()
            .add("client", "at")
            .add("dt", "t")
            .add("ie", "UTF-8")
            .add("oe", "UTF-8")
            .add("sl", "auto")
            .add("tl", targetLanguageCode)
            .add("q", text)
            .build()

        val request = Request.Builder()
            .url(endpointUrl)
            .post(body)
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body.string()
            if (!response.isSuccessful) {
                throw IOException("Translation service returned HTTP ${response.code}")
            }
            return parseTranslateResponse(raw)
        }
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

    private fun generateSeparator(texts: List<String>): String {
        var token: String
        do {
            val suffix = UUID.randomUUID().toString().replace("-", "").take(10)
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
