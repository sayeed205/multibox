package com.hitarashi.multibox.utils

import co.touchlab.kermit.Logger
import com.atilika.kuromoji.ipadic.Tokenizer
import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import java.io.IOException
import java.text.Normalizer

private val romanizerLog = Logger.withTag("MultiLangRomanizer")

private val kuromojiTokenizer: Tokenizer? by lazy {
    try {
        Thread.currentThread().contextClassLoader = TtmlLyricsParser::class.java.classLoader
        Tokenizer()
    } catch (e: Throwable) {
        romanizerLog.e(e) { "Failed to initialize Kuromoji tokenizer" }
        null
    }
}

private val POLYPHONE_OVERRIDE = mapOf(
    '中' to "zhong", '行' to "xing", '长' to "chang", '重' to "zhong", '好' to "hao",
    '觉' to "jue", '得' to "de", '地' to "di", '的' to "de", '了' to "le",
    '还' to "hai", '只' to "zhi", '着' to "zhe", '没' to "mei", '为' to "wei",
    '难' to "nan", '空' to "kong", '间' to "jian", '数' to "shu", '差' to "cha",
    '调' to "diao", '传' to "chuan", '弹' to "tan", '发' to "fa", '分' to "fen",
    '过' to "guo", '和' to "he", '会' to "hui", '看' to "kan", '男' to "nan",
    '女' to "nu", '儿' to "er", '那' to "na", '哪' to "na", '啊' to "a",
    '吗' to "ma", '呢' to "ne", '吧' to "ba", '嗯' to "en", '哦' to "o",
    '喔' to "o", '哇' to "wa", '咦' to "yi", '呀' to "ya", '嘛' to "ma"
)

private val CONTEXT_PINYIN = mapOf(
    '音' to mapOf('乐' to "yue"),
    '快' to mapOf('乐' to "le"),
    '欢' to mapOf('乐' to "le"),
    '娱' to mapOf('乐' to "le"),
    '生' to mapOf('长' to "zhang"),
    '成' to mapOf('长' to "zhang"),
    '长' to mapOf('大' to "da"),
    '重' to mapOf('复' to "fu"),
    '再' to mapOf('重' to "chong"),
    '严' to mapOf('重' to "zhong"),
    '地' to mapOf('方' to "di"),
    '大' to mapOf('地' to "di"),
    '土' to mapOf('地' to "di")
)

actual fun Throwable.isPlatformRetryableIoException(): Boolean = this is IOException

actual fun normalizeUnicodeNfc(text: String): String =
    if (Normalizer.isNormalized(text, Normalizer.Form.NFC)) text else Normalizer.normalize(text, Normalizer.Form.NFC)

actual fun normalizeUnicodeNfd(text: String): String =
    if (Normalizer.isNormalized(text, Normalizer.Form.NFD)) text else Normalizer.normalize(text, Normalizer.Form.NFD)

internal actual fun parseTtmlToEnhancedLrc(ttmlText: String): String? =
    TtmlLyricsParser.parseToEnhancedLrc(ttmlText)

internal actual fun platformRomanizeJapanese(text: String): String? {
    val tokenizer = kuromojiTokenizer ?: return null

    return try {
        val tokens = tokenizer.tokenize(text)
        val readings = mutableListOf<Triple<String, String, String>>()
        var i = 0
        while (i < tokens.size) {
            val token = tokens[i]
            val next = tokens.getOrNull(i + 1)

            when {
                token.surface == "一" && next?.surface == "人" -> {
                    readings += Triple("ヒトリ", "名詞", "一般"); i += 2; continue
                }
                token.surface == "二" && next?.surface == "人" -> {
                    readings += Triple("フタリ", "名詞", "一般"); i += 2; continue
                }
                token.surface == "今日" -> {
                    readings += Triple("キョウ", "名詞", "一般"); i++; continue
                }
                token.surface == "明日" -> {
                    readings += Triple("アシタ", "名詞", "一般"); i++; continue
                }
                token.surface == "昨日" -> {
                    readings += Triple("キノウ", "名詞", "一般"); i++; continue
                }
            }

            val pos1 = token.partOfSpeechLevel1 ?: ""
            val pos2 = token.partOfSpeechLevel2 ?: ""
            val surface = token.surface ?: ""
            val reading = token.reading?.takeIf { it.isNotBlank() && it != "*" }

            val kata = when {
                pos1 == "助詞" -> when (surface) {
                    "は" -> "ワ"
                    "へ" -> "エ"
                    "を" -> "オ"
                    else -> reading ?: surface
                }
                else -> reading ?: surface
            }
            readings += Triple(kata, pos1, pos2)
            i++
        }

        val kataBuf = StringBuilder()
        readings.forEachIndexed { idx, (kata, pos1, pos2) ->
            val prevKata = readings.getOrNull(idx - 1)?.first ?: ""
            val prevEndsWithSokuon = prevKata.endsWith("ッ") || prevKata.endsWith("っ")
            val noSpace = idx == 0 ||
                prevEndsWithSokuon ||
                pos1 == "助動詞" ||
                pos2 == "接尾" ||
                pos1 == "記号" ||
                pos2 == "非自立"
            if (!noSpace) kataBuf.append(" ")
            kataBuf.append(kata)
        }

        val katakanaText = kataBuf.toString().replace("\\s+".toRegex(), " ").trim()
        val latin = platformKatakanaToLatin(katakanaText)

        latin
            .replace(Regex("n(?=[bp])"), "m")
            .replace(Regex("\\s+"), " ")
            .trim()
    } catch (e: Throwable) {
        romanizerLog.e(e) { "Japanese romanization failed" }
        null
    }
}

internal actual fun platformRomanizeChinese(text: String): String? {
    return try {
        val format = HanyuPinyinOutputFormat().apply {
            caseType = HanyuPinyinCaseType.LOWERCASE
            toneType = HanyuPinyinToneType.WITHOUT_TONE
        }

        val chars = text.toList()
        val sb = StringBuilder()
        var idx = 0

        while (idx < chars.size) {
            val c = chars[idx]
            val next = chars.getOrNull(idx + 1)

            when {
                next == '儿' && idx + 1 < chars.size &&
                    c in '\u4E00'..'\u9FA5' &&
                    c != '儿' -> {
                    val base = getPinyin(c, format, prevChar = chars.getOrNull(idx - 1))
                    val erhua = base
                        .replace(Regex("ng$"), "r")
                        .replace(Regex("n$"), "r")
                        .let { if (!it.endsWith("r")) it + "r" else it }
                    sb.append(erhua).append(" ")
                    idx += 2
                    continue
                }
                c in '\u4E00'..'\u9FA5' -> {
                    sb.append(getPinyin(c, format, prevChar = chars.getOrNull(idx - 1))).append(" ")
                    idx++
                    continue
                }
                else -> {
                    sb.append(c)
                    idx++
                    continue
                }
            }
        }

        sb.toString().replace(Regex("""\s+"""), " ").trim()
    } catch (e: Throwable) {
        romanizerLog.e(e) { "Chinese romanization failed" }
        null
    }
}

private fun getPinyin(
    c: Char,
    format: HanyuPinyinOutputFormat,
    prevChar: Char? = null
): String {
    prevChar?.let { prev ->
        CONTEXT_PINYIN[prev]?.get(c)?.let { return it }
    }
    POLYPHONE_OVERRIDE[c]?.let { return it }
    return try {
        PinyinHelper.toHanyuPinyinStringArray(c, format)
            ?.firstOrNull()
            ?.trimEnd('0', '1', '2', '3', '4', '5')
            ?: c.toString()
    } catch (_: Exception) {
        c.toString()
    }
}

private val KANA_ROMAJI_MAP = mapOf(
    "キャ" to "kya", "キュ" to "kyu", "キョ" to "kyo",
    "シャ" to "sha", "シュ" to "shu", "ショ" to "sho",
    "チャ" to "cha", "チュ" to "chu", "チョ" to "cho",
    "ニャ" to "nya", "ニュ" to "nyu", "ニョ" to "nyo",
    "ヒャ" to "hya", "ヒュ" to "hyu", "ヒョ" to "hyo",
    "ミャ" to "mya", "ミュ" to "myu", "ミョ" to "myo",
    "リャ" to "rya", "リュ" to "ryu", "リョ" to "ryo",
    "ギャ" to "gya", "ギュ" to "gyu", "ギョ" to "gyo",
    "ジャ" to "ja", "ジュ" to "ju", "ジョ" to "jo",
    "ビャ" to "bya", "ビュ" to "byu", "ビョ" to "byo",
    "ピャ" to "pya", "ピュ" to "pyu", "ピョ" to "pyo",
    "ティ" to "ti", "ディ" to "di", "ファ" to "fa", "フィ" to "fi",
    "フェ" to "fe", "フォ" to "fo", "ウィ" to "wi", "ウェ" to "we", "ウォ" to "wo",
    "ア" to "a", "イ" to "i", "ウ" to "u", "エ" to "e", "オ" to "o",
    "カ" to "ka", "キ" to "ki", "ク" to "ku", "ケ" to "ke", "コ" to "ko",
    "サ" to "sa", "シ" to "shi", "ス" to "su", "セ" to "se", "ソ" to "so",
    "タ" to "ta", "チ" to "chi", "ツ" to "tsu", "テ" to "te", "ト" to "to",
    "ナ" to "na", "ニ" to "ni", "ヌ" to "nu", "ネ" to "ne", "ノ" to "no",
    "ハ" to "ha", "ヒ" to "hi", "フ" to "fu", "ヘ" to "he", "ホ" to "ho",
    "マ" to "ma", "ミ" to "mi", "ム" to "mu", "メ" to "me", "モ" to "mo",
    "ヤ" to "ya", "ユ" to "yu", "ヨ" to "yo",
    "ラ" to "ra", "リ" to "ri", "ル" to "ru", "レ" to "re", "ロ" to "ro",
    "ワ" to "wa", "ヲ" to "o", "ン" to "n",
    "ガ" to "ga", "ギ" to "gi", "グ" to "gu", "ゲ" to "ge", "ゴ" to "go",
    "ザ" to "za", "ジ" to "ji", "ズ" to "zu", "ゼ" to "ze", "ゾ" to "zo",
    "ダ" to "da", "ヂ" to "ji", "ヅ" to "zu", "デ" to "de", "ド" to "do",
    "バ" to "ba", "ビ" to "bi", "ブ" to "bu", "ベ" to "be", "ボ" to "bo",
    "パ" to "pa", "ピ" to "pi", "プ" to "pu", "ペ" to "pe", "ポ" to "po"
)

internal fun fallbackKatakanaToRomaji(katakana: String): String {
    val result = StringBuilder()
    var i = 0
    while (i < katakana.length) {
        if (i + 1 < katakana.length) {
            val twoChar = katakana.substring(i, i + 2)
            val mapped = KANA_ROMAJI_MAP[twoChar]
            if (mapped != null) {
                result.append(mapped)
                i += 2
                continue
            }
        }
        val char = katakana[i]
        when (char) {
            'ッ', 'っ' -> {
                if (i + 1 < katakana.length) {
                    val nextRomaji = KANA_ROMAJI_MAP[katakana[i + 1].toString()]
                    if (!nextRomaji.isNullOrEmpty()) result.append(nextRomaji[0])
                }
            }
            'ー' -> {
                if (result.isNotEmpty() && result.last() in "aeiou") {
                    result.append(result.last())
                }
            }
            else -> result.append(KANA_ROMAJI_MAP[char.toString()] ?: char)
        }
        i++
    }
    return result.toString()
}
