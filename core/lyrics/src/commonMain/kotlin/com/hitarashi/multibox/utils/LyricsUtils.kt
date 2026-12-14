package com.hitarashi.multibox.utils

import com.hitarashi.multibox.data.model.BackgroundVocals
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.SyncedLine
import com.hitarashi.multibox.data.model.SyncedWord

object MultiLangRomanizer {

    private val HANGUL_ROMAJA_MAP = mapOf(
        "cho" to mapOf("ᄀ" to "g", "ᄁ" to "kk", "ᄂ" to "n", "ᄃ" to "d", "ᄄ" to "tt", "ᄅ" to "r", "ᄆ" to "m", "ᄇ" to "b", "ᄈ" to "pp", "ᄉ" to "s", "ᄊ" to "ss", "ᄋ" to "", "ᄌ" to "j", "ᄍ" to "jj", "ᄎ" to "ch", "ᄏ" to "k", "ᄐ" to "t", "ᄑ" to "p", "ᄒ" to "h"),
        "jung" to mapOf("ᅡ" to "a", "ᅢ" to "ae", "ᅣ" to "ya", "ᅤ" to "yae", "ᅥ" to "eo", "ᅦ" to "e", "ᅧ" to "yeo", "ᅨ" to "ye", "ᅩ" to "o", "ᅪ" to "wa", "ᅫ" to "wae", "ᅬ" to "oe", "ᅭ" to "yo", "ᅮ" to "u", "ᅯ" to "wo", "ᅰ" to "we", "ᅱ" to "wi", "ᅲ" to "yu", "ᅳ" to "eu", "ᅴ" to "eui", "ᅵ" to "i"),
        "jong" to mapOf("ᆨ" to "k", "ᆨᄋ" to "g", "ᆨᄂ" to "ngn", "ᆨᄅ" to "ngn", "ᆨᄆ" to "ngm", "ᆨᄒ" to "kh", "ᆩ" to "kk", "ᆩᄋ" to "kg", "ᆩᄂ" to "ngn", "ᆩᄅ" to "ngn", "ᆩᄆ" to "ngm", "ᆩᄒ" to "kh", "ᆪ" to "k", "ᆪᄋ" to "ks", "ᆪᄂ" to "ngn", "ᆪᄅ" to "ngn", "ᆪᄆ" to "ngm", "ᆪᄒ" to "kch", "ᆫ" to "n", "ᆫᄅ" to "ll", "ᆬ" to "n", "ᆬᄋ" to "nj", "ᆬᄂ" to "nn", "ᆬᄅ" to "nn", "ᆬᄆ" to "nm", "ᆬㅎ" to "nch", "ᆭ" to "n", "ᆭᄋ" to "nh", "ᆭᄅ" to "nn", "ᆮ" to "t", "ᆮᄋ" to "d", "ᆮᄂ" to "nn", "ᆮᄅ" to "nn", "ᆮᄆ" to "nm", "ᆮᄒ" to "th", "ᆯ" to "l", "ᆯᄋ" to "r", "ᆯᄂ" to "ll", "ᆯᄅ" to "ll", "ᆰ" to "k", "ᆰᄋ" to "lg", "ᆰᄂ" to "ngn", "ᆰᄅ" to "ngn", "ᆰᄆ" to "ngm", "ᆰᄒ" to "lkh", "ᆱ" to "m", "ᆱᄋ" to "lm", "ᆱᄂ" to "mn", "ᆱᄅ" to "mn", "ᆱᄆ" to "mm", "ᆱᄒ" to "lmh", "ᆲ" to "p", "ᆲᄋ" to "lb", "ᆲᄂ" to "mn", "ᆲᄅ" to "mn", "ᆲᄆ" to "mm", "ᆲᄒ" to "lph", "ᆳ" to "t", "ᆳᄋ" to "ls", "ᆳᄂ" to "nn", "ᆳᄅ" to "nn", "ᆳᄆ" to "nm", "ᆳᄒ" to "lsh", "ᆴ" to "t", "ᆴᄋ" to "lt", "ᆴᄂ" to "nn", "ᆴᄅ" to "nn", "ᆴᄆ" to "nm", "ᆴᄒ" to "lth", "ᆵ" to "p", "ᆵᄋ" to "lp", "ᆵᄂ" to "mn", "ᆵᄅ" to "mn", "ᆵᄆ" to "mm", "ᆵᄒ" to "lph", "ᆶ" to "l", "ᆶᄋ" to "lh", "ᆶᄂ" to "ll", "ᆶᄅ" to "ll", "ᆶᄆ" to "lm", "ᆶᄒ" to "lh", "ᆷ" to "m", "ᆷᄅ" to "mn", "ᆸ" to "p", "ᆸᄋ" to "b", "ᆸᄂ" to "mn", "ᆸᄅ" to "mn", "ᆸᄆ" to "mm", "ᆸᄒ" to "ph", "ᆹ" to "p", "ᆹᄋ" to "ps", "ᆹᄂ" to "mn", "ᆹᄅ" to "mn", "ᆹᄆ" to "mm", "ᆹᄒ" to "psh", "ᆺ" to "t", "ᆺᄋ" to "s", "ᆺᄂ" to "nn", "ᆺᄅ" to "nn", "ᆺᄆ" to "nm", "ᆺᄒ" to "sh", "ᆻ" to "t", "ᆻᄋ" to "ss", "ᆻᄂ" to "tn", "ᆻᄅ" to "tn", "ᆻᄆ" to "nm", "ᆻᄒ" to "th", "ᆼ" to "ng", "ᆽ" to "t", "ᆽᄋ" to "j", "ᆽᄂ" to "nn", "ᆽᄅ" to "nn", "ᆽᄆ" to "nm", "ᆽᄒ" to "ch", "ᆾ" to "t", "ᆾᄋ" to "ch", "ᆾᄂ" to "nn", "ᆾᄅ" to "nn", "ᆾᄆ" to "nm", "ᆾᄒ" to "ch", "ᆿ" to "k", "ᆿᄋ" to "k", "ᆿᄂ" to "ngn", "ᆿᄅ" to "ngn", "ᆿᄆ" to "ngm", "ᆿᄒ" to "kh", "ᇀ" to "t", "ᇀᄋ" to "t", "ᇀᄂ" to "nn", "ᇀᄅ" to "nn", "ᇀᄆ" to "nm", "ᇀᄒ" to "th", "ᇁ" to "p", "ᇁᄋ" to "p", "ᇁᄂ" to "mn", "ᇁᄅ" to "mn", "ᇁᄆ" to "mm", "ᇁᄒ" to "ph", "ᇂ" to "t", "ᇂᄋ" to "h", "ᇂᄂ" to "nn", "ᇂᄅ" to "nn", "ᇂᄆ" to "mm", "ᇂᄒ" to "t", "ᇂᄀ" to "k")
    )

    private val DEVANAGARI_ROMAJI_MAP = mapOf(
        "अ" to "a", "आ" to "aa", "इ" to "i", "ई" to "ee", "उ" to "u", "ऊ" to "oo", "ऋ" to "ri", "ए" to "e", "ऐ" to "ai", "ओ" to "o", "औ" to "au", "क" to "k", "ख" to "kh", "ग" to "g", "घ" to "gh", "ङ" to "ng", "च" to "ch", "छ" to "chh", "ज" to "j", "झ" to "jh", "ञ" to "ny", "ट" to "t", "ठ" to "th", "ड" to "d", "ढ" to "dh", "ण" to "n", "त" to "t", "थ" to "th", "द" to "d", "ध" to "dh", "न" to "n", "प" to "p", "फ" to "ph", "ब" to "b", "भ" to "bh", "म" to "m", "य" to "y", "र" to "r", "ल" to "l", "व" to "v", "श" to "sh", "ष" to "sh", "स" to "s", "ह" to "h", "क्ष" to "ksh", "त्र" to "tr", "ज्ञ" to "gy", "श्र" to "shr", "ा" to "aa", "ि" to "i", "ी" to "ee", "ु" to "u", "ू" to "oo", "ृ" to "ri", "े" to "e", "ै" to "ai", "ो" to "o", "ौ" to "au", "ं" to "n", "ः" to "h", "ँ" to "n", "़" to "", "्" to "", "०" to "0", "१" to "1", "२" to "2", "३" to "3", "४" to "4", "५" to "5", "६" to "6", "७" to "7", "८" to "8", "९" to "9", "ॐ" to "Om", "ऽ" to "", "क़" to "q", "ख़" to "kh", "ग़" to "g", "ज़" to "z", "ड़" to "r", "ढ़" to "rh", "फ़" to "f", "य़" to "y", "क\u093C" to "q", "ख\u093C" to "kh", "ग\u093C" to "g", "ज\u093C" to "z", "ड\u093C" to "r", "ढ\u093C" to "rh", "फ\u093C" to "f", "य\u093C" to "y"
    )

    private val GURMUKHI_ROMAJI_MAP = mapOf(
        "ੳ" to "o", "ਅ" to "a", "ੲ" to "e", "ਸ" to "s", "ਹ" to "h", "ਕ" to "k", "ਖ" to "kh", "ਗ" to "g", "ਘ" to "gh", "ਙ" to "ng", "ਚ" to "ch", "ਛ" to "chh", "ਜ" to "j", "ਝ" to "jh", "ਞ" to "ny", "ਟ" to "t", "ਠ" to "th", "ਡ" to "d", "ਢ" to "dh", "ਣ" to "n", "ਤ" to "t", "ਥ" to "th", "ਦ" to "d", "ਧ" to "dh", "ਨ" to "n", "ਪ" to "p", "ਫ" to "ph", "ਬ" to "b", "ਭ" to "bh", "ਮ" to "m", "ਯ" to "y", "ਰ" to "r", "ਲ" to "l", "ਵ" to "v", "ੜ" to "r", "ਸ਼" to "sh", "ਖ਼" to "kh", "ਗ਼" to "g", "ਜ਼" to "z", "ਫ਼" to "f", "ਲ਼" to "l", "ਾ" to "aa", "ਿ" to "i", "ੀ" to "ee", "ੁ" to "u", "ੂ" to "oo", "ੇ" to "e", "ੈ" to "ai", "ੋ" to "o", "ੌ" to "au", "ੰ" to "n", "ਂ" to "n", "ੱ" to "", "੍" to "", "਼" to "", "ੴ" to "Ek Onkar", "੦" to "0", "੧" to "1", "੨" to "2", "੩" to "3", "੪" to "4", "੫" to "5", "੬" to "6", "੭" to "7", "੮" to "8", "੯" to "9"
    )

    private val GENERAL_CYRILLIC_ROMAJI_MAP = mapOf(
        "А" to "A", "Б" to "B", "В" to "V", "Г" to "G", "Ґ" to "G", "Д" to "D", "Ѓ" to "Ǵ", "Ђ" to "Đ", "Е" to "E", "Ё" to "Yo", "Є" to "Ye", "Ж" to "Zh", "З" to "Z", "Ѕ" to "Dz", "И" to "I", "І" to "I", "Ї" to "Yi", "Й" to "Y", "Ј" to "Y", "К" to "K", "Л" to "L", "Љ" to "Ly", "М" to "M", "Н" to "N", "Њ" to "Ny", "О" to "O", "П" to "P", "Р" to "R", "С" to "S", "Т" to "T", "Ћ" to "Ć", "У" to "U", "Ў" to "Ŭ", "Ф" to "F", "Х" to "Kh", "Ц" to "Ts", "Ч" to "Ch", "Џ" to "Dž", "Ш" to "Sh", "Щ" to "Shch", "Ъ" to "ʺ", "Ы" to "Y", "Ь" to "ʹ", "Э" to "E", "Ю" to "Yu", "Я" to "Ya",
        "а" to "a", "б" to "b", "в" to "v", "г" to "g", "ґ" to "g", "д" to "d", "ѓ" to "ǵ", "ђ" to "đ", "е" to "e", "ё" to "yo", "є" to "ye", "ж" to "zh", "з" to "z", "ѕ" to "dz", "и" to "i", "і" to "i", "ї" to "yi", "й" to "y", "ј" to "y", "к" to "k", "л" to "l", "љ" to "ly", "м" to "m", "н" to "n", "њ" to "ny", "о" to "o", "п" to "p", "р" to "r", "с" to "s", "т" to "t", "ћ" to "ć", "у" to "u", "ў" to "ŭ", "ф" to "f", "х" to "kh", "ц" to "ts", "ч" to "ch", "џ" to "dž", "ш" to "sh", "щ" to "shch", "ъ" to "ʺ", "ы" to "y", "ь" to "ʹ", "э" to "e", "ю" to "yu", "я" to "ya"
    )

    private val RUSSIAN_ROMAJI_MAP = mapOf("ого" to "ovo", "Ого" to "Ovo", "его" to "evo", "Его" to "Evo")
    private val UKRAINIAN_ROMAJI_MAP = mapOf("Г" to "H", "г" to "h", "Ґ" to "G", "ґ" to "g", "Є" to "Ye", "є" to "ye", "І" to "I", "і" to "i", "Ї" to "Yi", "ї" to "yi")
    private val SERBIAN_ROMAJI_MAP = mapOf("Ж" to "Ž", "Љ" to "Lj", "Њ" to "Nj", "Ц" to "C", "Ч" to "Č", "Џ" to "Dž", "Ш" to "Š", "Х" to "H", "ж" to "ž", "љ" to "lj", "њ" to "nj", "ц" to "c", "ч" to "č", "џ" to "dž", "ш" to "š", "х" to "h")
    private val BULGARIAN_ROMAJI_MAP = mapOf("Ж" to "Zh", "Ц" to "Ts", "Ч" to "Ch", "Ш" to "Sh", "Щ" to "Sht", "Ъ" to "A", "Ь" to "Y", "Ю" to "Yu", "Я" to "Ya", "ж" to "zh", "ц" to "ts", "ч" to "ch", "ш" to "sh", "щ" to "sht", "ъ" to "a", "ь" to "y", "ю" to "yu", "я" to "ya")
    private val BELARUSIAN_ROMAJI_MAP = mapOf("Г" to "H", "г" to "h", "Ў" to "W", "ў" to "w")
    private val KYRGYZ_ROMAJI_MAP = mapOf("Ү" to "Ü", "ү" to "ü", "Ы" to "Y", "ы" to "y")
    private val MACEDONIAN_ROMAJI_MAP = mapOf("Ѓ" to "Gj", "Ѕ" to "Dz", "И" to "I", "Ј" to "J", "Љ" to "Lj", "Њ" to "Nj", "Ќ" to "Kj", "Џ" to "Dž", "Ч" to "Č", "Ш" to "Sh", "Ж" to "Zh", "Ц" to "C", "Х" to "H", "ѓ" to "gj", "ѕ" to "dz", "и" to "i", "ј" to "j", "љ" to "lj", "њ" to "nj", "ќ" to "kj", "џ" to "dž", "ч" to "č", "ш" to "sh", "ж" to "zh", "ц" to "c", "х" to "h")

    private val RUSSIAN_CYRILLIC_LETTERS = setOf("А", "Б", "В", "Г", "Д", "Е", "Ё", "Ж", "З", "И", "Й", "К", "Л", "М", "Н", "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч", "Ш", "Щ", "Ъ", "Ы", "Ь", "Э", "Ю", "Я", "а", "б", "в", "г", "д", "е", "ё", "ж", "з", "и", "й", "к", "л", "м", "н", "о", "п", "р", "с", "т", "у", "ф", "х", "ц", "ч", "ш", "щ", "ъ", "ы", "ь", "э", "ю", "я")
    private val UKRAINIAN_CYRILLIC_LETTERS = setOf("А", "Б", "В", "Г", "Ґ", "Д", "Е", "Є", "Ж", "З", "И", "І", "Ї", "Й", "К", "Л", "М", "Н", "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч", "Ш", "Щ", "Ь", "Ю", "Я", "а", "б", "в", "г", "ґ", "д", "е", "є", "ж", "з", "и", "і", "ї", "й", "к", "л", "м", "н", "о", "п", "р", "с", "т", "у", "ф", "х", "ц", "ч", "ш", "щ", "ь", "ю", "я")
    private val SERBIAN_CYRILLIC_LETTERS = setOf("А", "Б", "В", "Г", "Д", "Ђ", "Е", "Ж", "З", "И", "Ј", "К", "Л", "Љ", "М", "Н", "Њ", "О", "П", "Р", "С", "Т", "Ћ", "У", "Ф", "Х", "Ц", "Ч", "Џ", "Ш", "а", "б", "в", "г", "д", "ђ", "е", "ж", "з", "и", "ј", "к", "л", "љ", "м", "н", "њ", "о", "п", "р", "с", "т", "ћ", "у", "ф", "х", "ц", "ч", "џ", "ш")
    private val BULGARIAN_CYRILLIC_LETTERS = setOf("А", "Б", "В", "Г", "Д", "Е", "Ж", "З", "И", "Й", "К", "Л", "М", "Н", "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч", "Ш", "Щ", "Ъ", "Ь", "Ю", "Я", "а", "б", "в", "г", "д", "е", "ж", "з", "и", "й", "к", "л", "м", "н", "о", "п", "р", "с", "т", "у", "ф", "х", "ц", "ч", "ш", "щ", "ъ", "ь", "ю", "я")
    private val BELARUSIAN_CYRILLIC_LETTERS = setOf("А", "Б", "В", "Г", "Д", "Е", "Ё", "Ж", "З", "І", "Й", "К", "Л", "М", "Н", "О", "П", "Р", "С", "Т", "У", "Ў", "Ф", "Х", "Ц", "Ч", "Ш", "Ь", "Ю", "Я", "Ы", "Э", "а", "б", "в", "г", "д", "е", "ё", "ж", "з", "і", "й", "к", "л", "м", "н", "о", "п", "р", "с", "т", "у", "ў", "ф", "х", "ц", "ч", "ш", "ь", "ю", "я", "ы", "э")
    private val KYRGYZ_CYRILLIC_LETTERS = setOf("А", "Б", "В", "Г", "Д", "Е", "Ё", "Ж", "З", "И", "Й", "К", "Л", "М", "Н", "Ң", "О", "Ө", "П", "Р", "С", "Т", "У", "Ү", "Ф", "Х", "Ц", "Ч", "Ш", "Щ", "Ъ", "Ы", "Ь", "Э", "Ю", "Я", "а", "б", "в", "г", "д", "е", "ё", "ж", "з", "и", "й", "к", "л", "м", "н", "ң", "о", "ө", "п", "р", "с", "т", "у", "ү", "ф", "х", "ц", "ч", "ш", "щ", "ъ", "ы", "ь", "э", "ю", "я")
    private val MACEDONIAN_CYRILLIC_LETTERS = setOf("А", "Б", "В", "Г", "Д", "Ѓ", "Е", "Ж", "З", "Ѕ", "И", "Ј", "К", "Л", "Љ", "М", "Н", "Њ", "О", "П", "Р", "С", "Т", "Ќ", "У", "Ф", "Х", "Ц", "Ч", "Џ", "Ш", "а", "б", "в", "г", "д", "ѓ", "е", "ж", "з", "ѕ", "и", "ј", "к", "л", "љ", "м", "н", "њ", "о", "п", "р", "с", "т", "ќ", "у", "ф", "х", "ц", "ч", "џ", "ш")

    private val UKRAINIAN_SPECIFIC_CYRILLIC_LETTERS = setOf("Ґ", "ґ", "Є", "є", "І", "і", "Ї", "ї")
    private val SERBIAN_SPECIFIC_CYRILLIC_LETTERS = setOf("Ђ", "ђ", "Ј", "ј", "Љ", "љ", "Њ", "њ", "Ћ", "ћ", "Џ", "џ")
    private val BELARUSIAN_SPECIFIC_CYRILLIC_LETTERS = setOf("Ў", "ў", "І", "і")
    private val KYRGYZ_SPECIFIC_CYRILLIC_LETTERS = setOf("Ң", "ң", "Ө", "ө", "Ү", "ү")
    private val MACEDONIAN_SPECIFIC_CYRILLIC_LETTERS = setOf("Ѓ", "ѓ", "Ѕ", "ѕ", "Ќ", "ќ")

    fun isJapanese(text: String, entireLyricsHasKana: Boolean = false): Boolean {
        if (text.any { it in '\u3040'..'\u309F' || it in '\u30A0'..'\u30FF' }) return true
        
        return entireLyricsHasKana && text.any { it in '\u4E00'..'\u9FFF' }
    }
    fun isKorean(text: String) = text.any { it in '\uAC00'..'\uD7A3' }
    fun isHindi(text: String) = text.any { it in '\u0900'..'\u097F' }
    fun isPunjabi(text: String) = text.any { it in '\u0A00'..'\u0A7F' }
    fun isCyrillic(text: String) = text.any { it in '\u0400'..'\u04FF' }
    fun isChinese(text: String) = text.any { it in '\u4E00'..'\u9FFF' }

    fun isScriptThatNeedsRomanization(text: String): Boolean {
        return text.any { char ->
            val code = char.code
            code in 0x3040..0x309F ||
            code in 0x30A0..0x30FF ||
            code in 0x4E00..0x9FFF ||
            code in 0xAC00..0xD7A3 ||
            code in 0x0900..0x097F ||
            code in 0x0A00..0x0A7F ||
            code in 0x0400..0x04FF
        }
    }

    /**
     * Romanizes a single lyric line, or returns null when its script needs no romanization.
     * [entireLyricsHasKana] lets Han-only lines in Japanese lyrics use Japanese readings.
     */
    fun romanizeLine(line: String, entireLyricsHasKana: Boolean = false): String? {
        return when {
            isJapanese(line, entireLyricsHasKana) -> romanizeJapanese(line)
            isChinese(line) -> romanizeChinese(line)
            isKorean(line) -> romanizeKorean(line)
            isHindi(line) -> romanizeHindi(line)
            isPunjabi(line) -> romanizePunjabi(line)
            isCyrillic(line) -> romanizeCyrillic(line)
            else -> null
        }?.capitalizeFirstLetter()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun isRussian(text: String) = text.any { RUSSIAN_CYRILLIC_LETTERS.contains(it.toString()) } && text.all { RUSSIAN_CYRILLIC_LETTERS.contains(it.toString()) || !it.toString().matches("[\\u0400-\\u04FF]".toRegex()) }
    private fun isUkrainian(text: String) = text.any { UKRAINIAN_CYRILLIC_LETTERS.contains(it.toString()) || UKRAINIAN_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) } && text.all { UKRAINIAN_CYRILLIC_LETTERS.contains(it.toString()) || UKRAINIAN_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) || !it.toString().matches("[\\u0400-\\u04FF]".toRegex()) }
    private fun isSerbian(text: String) = text.any { SERBIAN_CYRILLIC_LETTERS.contains(it.toString()) || SERBIAN_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) } && text.all { SERBIAN_CYRILLIC_LETTERS.contains(it.toString()) || SERBIAN_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) || !it.toString().matches("[\\u0400-\\u04FF]".toRegex()) }
    private fun isBulgarian(text: String) = text.any { BULGARIAN_CYRILLIC_LETTERS.contains(it.toString()) } && text.all { BULGARIAN_CYRILLIC_LETTERS.contains(it.toString()) || !it.toString().matches("[\\u0400-\\u04FF]".toRegex()) }
    private fun isBelarusian(text: String) = text.any { BELARUSIAN_CYRILLIC_LETTERS.contains(it.toString()) || BELARUSIAN_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) } && text.all { BELARUSIAN_CYRILLIC_LETTERS.contains(it.toString()) || BELARUSIAN_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) || !it.toString().matches("[\\u0400-\\u04FF]".toRegex()) }
    private fun isKyrgyz(text: String) = text.any { KYRGYZ_CYRILLIC_LETTERS.contains(it.toString()) || KYRGYZ_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) } && text.all { KYRGYZ_CYRILLIC_LETTERS.contains(it.toString()) || KYRGYZ_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) || !it.toString().matches("[\\u0400-\\u04FF]".toRegex()) }
    private fun isMacedonian(text: String) = text.any { MACEDONIAN_CYRILLIC_LETTERS.contains(it.toString()) || MACEDONIAN_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) } && text.all { MACEDONIAN_CYRILLIC_LETTERS.contains(it.toString()) || MACEDONIAN_SPECIFIC_CYRILLIC_LETTERS.contains(it.toString()) || !it.toString().matches("[\\u0400-\\u04FF]".toRegex()) }

    fun romanizeJapanese(japaneseText: String): String? =
        platformRomanizeJapanese(japaneseText)

    fun romanizeChinese(text: String): String? =
        platformRomanizeChinese(text)

    fun romanizeKorean(text: String): String {
        val romajaBuilder = StringBuilder()
        var prevFinal: String? = null
        for (i in text.indices) {
            val char = text[i]
            if (char in '\uAC00'..'\uD7A3') {
                val syllableIndex = char.code - 0xAC00
                val choIndex = syllableIndex / (21 * 28)
                val jungIndex = (syllableIndex % (21 * 28)) / 28
                val jongIndex = syllableIndex % 28

                val choChar = (0x1100 + choIndex).toChar().toString()
                val jungChar = (0x1161 + jungIndex).toChar().toString()
                val jongChar = if (jongIndex == 0) null else (0x11A7 + jongIndex).toChar().toString()

                if (prevFinal != null) {
                    val contextKey = prevFinal + choChar
                    val jong = HANGUL_ROMAJA_MAP["jong"]?.get(contextKey) ?: HANGUL_ROMAJA_MAP["jong"]?.get(prevFinal) ?: prevFinal
                    romajaBuilder.append(jong)
                }

                val cho = HANGUL_ROMAJA_MAP["cho"]?.get(choChar) ?: choChar
                val jung = HANGUL_ROMAJA_MAP["jung"]?.get(jungChar) ?: jungChar
                romajaBuilder.append(cho).append(jung)
                prevFinal = jongChar
            } else {
                if (prevFinal != null) {
                    romajaBuilder.append(HANGUL_ROMAJA_MAP["jong"]?.get(prevFinal) ?: prevFinal)
                    prevFinal = null
                }
                romajaBuilder.append(char)
            }
        }
        if (prevFinal != null) romajaBuilder.append(HANGUL_ROMAJA_MAP["jong"]?.get(prevFinal) ?: prevFinal)
        return romajaBuilder.toString()
    }

    fun romanizeHindi(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            var consumed = false
            if (i + 1 < text.length) {
                val twoCharCandidate = text.substring(i, i + 2)
                val mappedTwoChar = DEVANAGARI_ROMAJI_MAP[twoCharCandidate]
                if (mappedTwoChar != null) {
                    sb.append(mappedTwoChar)
                    i += 2
                    consumed = true
                }
            }
            if (!consumed) {
                val charStr = text[i].toString()
                sb.append(DEVANAGARI_ROMAJI_MAP[charStr] ?: charStr)
                i += 1
            }
        }
        return sb.toString()
    }

    fun romanizePunjabi(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val char = text[i]
            var consumed = false
            if (char == '\u0A71') {
                if (i + 1 < text.length) {
                    val nextCharStr = text[i+1].toString()
                    val nextMapped = GURMUKHI_ROMAJI_MAP[nextCharStr]
                    if (nextMapped != null && nextMapped.isNotEmpty()) {
                        sb.append(nextMapped[0])
                    }
                }
                i++
                continue
            }
            if (i + 1 < text.length) {
                val twoCharCandidate = text.substring(i, i + 2)
                val mappedTwoChar = GURMUKHI_ROMAJI_MAP[twoCharCandidate]
                if (mappedTwoChar != null) {
                    sb.append(mappedTwoChar)
                    i += 2
                    consumed = true
                }
            }
            if (!consumed) {
                val str = char.toString()
                sb.append(GURMUKHI_ROMAJI_MAP[str] ?: str)
                i++
            }
        }
        return sb.toString()
    }

    fun romanizeCyrillic(text: String): String? {
        if (text.isEmpty()) return null
        val cyrillicChars = text.filter { it in '\u0400'..'\u04FF' }
        if (cyrillicChars.isEmpty() || (cyrillicChars.length == 1 && (cyrillicChars[0] == 'е' || cyrillicChars[0] == 'Е'))) return null

        return when {
            isRussian(text) -> processCyrillicWordByWord(text, RUSSIAN_ROMAJI_MAP, isRussian = true)
            isUkrainian(text) -> processUkrainian(text)
            isSerbian(text) -> processCyrillicWordByWord(text, SERBIAN_ROMAJI_MAP)
            isBulgarian(text) -> processCyrillicWordByWord(text, BULGARIAN_ROMAJI_MAP)
            isBelarusian(text) -> processBelarusian(text)
            isKyrgyz(text) -> processCyrillicWordByWord(text, KYRGYZ_ROMAJI_MAP)
            isMacedonian(text) -> processCyrillicWordByWord(text, MACEDONIAN_ROMAJI_MAP)
            else -> processCyrillicWordByWord(text, emptyMap())
        }
    }

    private fun processCyrillicWordByWord(text: String, specificMap: Map<String, String>, isRussian: Boolean = false): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex()).filter { it.isNotEmpty() }

        words.forEach { word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
                return@forEach
            }

            var charIndex = 0
            while (charIndex < word.length) {
                val char = word[charIndex]
                val charStr = char.toString()
                val nextChar = word.getOrNull(charIndex + 1)
                val prevChar = word.getOrNull(charIndex - 1)

                if (charStr == "ъ" || charStr == "Ъ") {
                    charIndex++; continue
                }

                if (charStr == "ь" || charStr == "Ь") {
                    val built = romajiBuilder.toString()
                    val palatalized = when {
                        built.endsWith("t")  -> built.dropLast(1) + "tʲ"
                        built.endsWith("d")  -> built.dropLast(1) + "dʲ"
                        built.endsWith("n")  -> built.dropLast(1) + "ny"
                        built.endsWith("l")  -> built.dropLast(1) + "ly"
                        built.endsWith("s")  -> built.dropLast(1) + "sy"
                        built.endsWith("z")  -> built.dropLast(1) + "zy"
                        built.endsWith("r")  -> built.dropLast(1) + "ry"
                        built.endsWith("p")  -> built.dropLast(1) + "py"
                        built.endsWith("b")  -> built.dropLast(1) + "by"
                        built.endsWith("m")  -> built.dropLast(1) + "my"
                        built.endsWith("v")  -> built.dropLast(1) + "vy"
                        built.endsWith("f")  -> built.dropLast(1) + "fy"
                        built.endsWith("k")  -> built.dropLast(1) + "ky"
                        built.endsWith("g")  -> built.dropLast(1) + "gy"
                        built.endsWith("kh") -> built.dropLast(2) + "khy"
                        else -> built
                    }
                    romajiBuilder.clear(); romajiBuilder.append(palatalized)
                    charIndex++; continue
                }

                if (isRussian && (charStr == "е" || charStr == "Е")) {
                    val afterVowelOrStart = charIndex == 0
                        || prevChar == null
                        || prevChar.isWhitespace()
                        || "аеёиоуыэюяАЕЁИОУЫЭЮЯ".contains(prevChar)
                        || prevChar == 'ь' || prevChar == 'ъ' || prevChar == 'Ь' || prevChar == 'Ъ'
                    romajiBuilder.append(if (afterVowelOrStart) {
                        if (char.isUpperCase()) "Ye" else "ye"
                    } else {
                        if (char.isUpperCase()) "E" else "e"
                    })
                    charIndex++; continue
                }

                if (charStr == "ё" || charStr == "Ё") {
                    romajiBuilder.append(if (char.isUpperCase()) "Yo" else "yo")
                    charIndex++; continue
                }

                if ((charStr == "и" || charStr == "И") && prevChar != null) {
                    val prevOut = romajiBuilder.toString()
                    romajiBuilder.append(specificMap[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr)
                    charIndex++; continue
                }

                var consumed = false
                if (charIndex + 2 < word.length) {
                    val three = word.substring(charIndex, charIndex + 3)
                    specificMap[three]?.let { romajiBuilder.append(it); charIndex += 3; consumed = true }
                }
                if (!consumed && charIndex + 1 < word.length) {
                    val two = word.substring(charIndex, charIndex + 2)
                    specificMap[two]?.let { romajiBuilder.append(it); charIndex += 2; consumed = true }
                }
                if (!consumed) {
                    romajiBuilder.append(specificMap[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr)
                    charIndex++
                }
            }
        }
        return romajiBuilder.toString()
    }

    private fun processUkrainian(text: String): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex()).filter { it.isNotEmpty() }

        words.forEach { word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
            } else {
                var charIndex = 0
                while (charIndex < word.length) {
                    val charStr = word[charIndex].toString()
                    var processed = false
                    if (charIndex > 0 && word[charIndex - 1].isLetter() && !"АаЕеЄєИиІіЇїОоУуЮюЯяЫыЭэ".contains(word[charIndex - 1])) {
                        if (charStr == "Ю") { romajiBuilder.append("Iu"); processed = true }
                        else if (charStr == "ю") { romajiBuilder.append("iu"); processed = true }
                        else if (charStr == "Я") { romajiBuilder.append("Ia"); processed = true }
                        else if (charStr == "я") { romajiBuilder.append("ia"); processed = true }
                    }
                    if (!processed) {
                        romajiBuilder.append(UKRAINIAN_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr)
                    }
                    charIndex++
                }
            }
        }
        return romajiBuilder.toString()
    }

    private fun processBelarusian(text: String): String {
        val romajiBuilder = StringBuilder(text.length)
        val words = text.split("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))".toRegex()).filter { it.isNotEmpty() }

        words.forEach { word ->
            if (word.matches("[.,!?;]".toRegex()) || word.isBlank()) {
                romajiBuilder.append(word)
            } else {
                var charIndex = 0
                while (charIndex < word.length) {
                    val charStr = word[charIndex].toString()
                    if ((charStr == "е" || charStr == "Е") && (charIndex == 0 || word[charIndex - 1].isWhitespace())) {
                        romajiBuilder.append(if (charStr == "е") "ye" else "Ye")
                    } else {
                        romajiBuilder.append(BELARUSIAN_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr)
                    }
                    charIndex += 1
                }
            }
        }
        return romajiBuilder.toString()
    }
}

private fun String.capitalizeFirstLetter(): String {
    if (this.isEmpty()) return this
    return this.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}

object LyricsUtils {

    private val LRC_LINE_REGEX = Regex("^\\[(\\d{2}):(\\d{2})[.:](\\d{2,3})](.*)$")
    private val LRC_WORD_REGEX = Regex("<(\\d{2}):(\\d{2})[.:](\\d{2,3})>([^<]*)")
    private val LRC_WORD_TAG_REGEX = Regex("<\\d{2}:\\d{2}[.:]\\d{2,3}>")
    private val LRC_WORD_SPLIT_REGEX = Regex("(?=<\\d{2}:\\d{2}[.:]\\d{2,3}>)")
    private val LRC_TIMESTAMP_TAG_REGEX = Regex("\\[\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?]")
    private val TRANSLATION_CREDIT_REGEX = Regex("^\\s*by\\s*[:：].+", RegexOption.IGNORE_CASE)
    private val LRC_METADATA_PATTERN = Regex("^\\[[a-zA-Z]+:.*]$")

    // Enhanced-LRC backing vocals for the line above: [bg: <00:12.00>(oh <00:12.40>yeah)]
    private val LRC_BACKGROUND_LINE_REGEX = Regex("^\\[bg:(.*)]$", RegexOption.IGNORE_CASE)

    // Translation of the line above, read only for a line with no main text: [tr: (Uh uh)]
    private val LRC_TRANSLATION_LINE_REGEX = Regex("^\\[tr:(.*)]$", RegexOption.IGNORE_CASE)

    // Enhanced-LRC singer prefix, before or right after the first word tag: "v1: Hi", "<00:01.00>v2:Hi".
    private val LRC_VOICE_PREFIX_REGEX = Regex(
        "^(<\\d{2}:\\d{2}[.:]\\d{2,3}>)?\\s*v(\\d{1,4})\\s*:\\s*",
        RegexOption.IGNORE_CASE
    )

    private val KUGOU_LINE_REGEX = Regex("^\\[(\\d+),(\\d+)](.*)$")
    private val KUGOU_WORD_PATTERN = Regex("<(\\d+),(\\d+),(\\d+)>([^<]*)")

    /**
     * Parses a String containing lyrics in LRC or plain-text format.
     * @param lyricsText The raw lyrics text to process.
     * @return A [Lyrics] object with either the 'plain' or 'synced' list populated.
     */
    fun parseLyrics(lyricsText: String?): Lyrics {
        if (lyricsText.isNullOrEmpty()) {
            return Lyrics(plain = emptyList(), synced = emptyList())
        }

        val entireLyricsHasKana = lyricsText.any { it in '\u3040'..'\u309F' || it in '\u30A0'..'\u30FF' }

        // Files written on macOS and iOS often store Vietnamese and other accented text
        // decomposed, with each tone mark as its own code point that a timed token can cut off.
        val normalizedInput = stripLeadingLyricsDocumentNoise(lyricsText).toNfc()
        if (looksLikeTtmlDocument(normalizedInput)) {
            val converted = parseTtmlToEnhancedLrc(normalizedInput)
                ?: return Lyrics(plain = emptyList(), synced = emptyList())
            return parseLyrics(converted)
        }

        if (looksLikeKugouFormat(normalizedInput)) {
            return parseKugouLyrics(normalizedInput)
        }

        val syncedLines = mutableListOf<SyncedLine>()
        val plainLines = mutableListOf<String>()
        var isSynced = false
        // True while the only synced line is the empty one made for backing vocals before any line.
        var holdsOpeningBackground = false

        normalizedInput.lines().forEach { rawLine ->
            val line = sanitizeLrcLine(rawLine)
            if (line.isEmpty()) return@forEach

            // Checked before the metadata pattern, which "[bg: …]" would otherwise match.
            val backgroundMatch = LRC_BACKGROUND_LINE_REGEX.matchEntire(line)
            if (backgroundMatch != null) {
                val previous = syncedLines.lastOrNull()
                val background = parseBackgroundVocals(
                    rawBody = backgroundMatch.groupValues[1],
                    anchorTimeMs = previous?.time?.toLong() ?: 0L
                ) ?: return@forEach
                if (previous != null) {
                    syncedLines[syncedLines.lastIndex] =
                        previous.copy(background = previous.background.mergedWith(background))
                } else {
                    val bgWords = background.words
                    if (!bgWords.isNullOrEmpty()) {
                        // Backing vocals before the first sung line get an empty main line of their
                        // own, like a TTML paragraph sung only in the background, so they still hide
                        // with the background vocals setting.
                        isSynced = true
                        holdsOpeningBackground = true
                        syncedLines.add(
                            SyncedLine(
                                time = bgWords.first().time,
                                line = "",
                                background = background
                            )
                        )
                    }
                }
                return@forEach
            }
            // Also checked before the metadata pattern. Only read under a line with no main text,
            // the one place translationLrcLine writes it; anywhere else it is skipped like a header
            // tag, since a line with text writes its translation at its own time and would not
            // read a `[tr: …]` translation back the same way.
            val translationMatch = LRC_TRANSLATION_LINE_REGEX.matchEntire(line)
            if (translationMatch != null) {
                val previous = syncedLines.lastOrNull()
                val translation = stripFormatCharacters(translationMatch.groupValues[1]).trim()
                if (previous != null && previous.line.isBlank() && translation.isNotEmpty()) {
                    syncedLines[syncedLines.lastIndex] = previous.copy(
                        translation = previous.translation?.let { "$it\n$translation" } ?: translation
                    )
                }
                return@forEach
            }
            if (LRC_METADATA_PATTERN.matches(line)) return@forEach

            val lineMatch = LRC_LINE_REGEX.matchEntire(line)
            if (lineMatch != null) {
                isSynced = true
                val minutes = lineMatch.groupValues[1].toLongOrNull() ?: 0L
                val seconds = lineMatch.groupValues[2].toLongOrNull() ?: 0L
                val fractionGroup = lineMatch.groupValues[3]
                val fraction = fractionGroup.toLongOrNull() ?: 0L
                val textWithTags = stripFormatCharacters(lineMatch.groupValues[4].trim())
                val (voice, text) = splitVoicePrefix(stripLrcTimestamps(textWithTags))

                val millis = if (fractionGroup.length == 2) fraction * 10 else fraction
                val lineTimestamp = minutes * 60 * 1000 + seconds * 1000 + millis

                val syncedLine = if (text.contains(LRC_WORD_TAG_REGEX)) {
                    val words = parseTimedWords(text, lineTimestamp)
                    val displayText = LRC_WORD_TAG_REGEX.replace(text, "")
                    SyncedLine(
                        time = lineTimestamp.toInt(),
                        line = displayText,
                        words = words.takeIf { it.isNotEmpty() },
                        voice = voice
                    )
                } else {
                    SyncedLine(time = lineTimestamp.toInt(), line = text, voice = voice)
                }
                // Backing vocals written just before a line at that line's own time are sung with
                // it, unless a `[tr: …]` line already gave them a translation of their own.
                val opening = syncedLines.singleOrNull()?.takeIf {
                    holdsOpeningBackground &&
                        it.line.isBlank() &&
                        it.translation == null &&
                        it.time == syncedLine.time
                }
                holdsOpeningBackground = false
                if (opening != null) {
                    syncedLines[0] = syncedLine.copy(background = opening.background)
                } else {
                    syncedLines.add(syncedLine)
                }
            } else {
                val stripped = stripLrcTimestamps(stripFormatCharacters(line))
                if (isSynced && syncedLines.isNotEmpty()) {
                    val last = syncedLines.removeAt(syncedLines.lastIndex)
                    val mergedLineText = if (last.line.isEmpty()) {
                        stripped
                    } else {
                        last.line + "\n" + stripped
                    }
                    syncedLines.add(last.copy(line = mergedLineText))
                } else {
                    plainLines.add(stripped)
                }
            }
        }

        return if (isSynced && syncedLines.isNotEmpty()) {
            val sortedSyncedLines = syncedLines.sortedBy { it.time }
            val pairedLines = pairTranslationLines(sortedSyncedLines).map { line ->
                line.copy(romanization = MultiLangRomanizer.romanizeLine(line.line, entireLyricsHasKana))
            }
            val plainVersion = pairedLines.map { line ->
                buildString {
                    // A line sung only in the background reads as its backing vocals.
                    append(line.line.ifBlank { line.background?.text.orEmpty() })
                    if (!line.romanization.isNullOrEmpty()) append("\n").append(line.romanization)
                    if (!line.translation.isNullOrEmpty()) append("\n").append(line.translation)
                }
            }
            Lyrics(synced = pairedLines, plain = plainVersion)
        } else {
            Lyrics(plain = plainLines)
        }
    }

    /** Splits a leading `vN:` singer prefix off a line body, keeping a word tag that came before it. */
    private fun splitVoicePrefix(text: String): Pair<Int?, String> {
        val match = LRC_VOICE_PREFIX_REGEX.find(text) ?: return null to text
        val voice = match.groupValues[2].toIntOrNull() ?: return null to text
        return voice to match.groupValues[1] + text.substring(match.range.last + 1)
    }

    /**
     * Splits an enhanced-LRC line body into timed syllables. A syllable starts a new visual word
     * only when whitespace separates it from the one before, so `<00:45.73>whis<00:46.29>per`
     * stays one word. A tag with no text after it marks when the previous syllable ends.
     */
    private fun parseTimedWords(text: String, lineTimestampMs: Long): List<SyncedWord> {
        val words = mutableListOf<SyncedWord>()
        var pendingWordBoundary = false

        for (part in text.split(LRC_WORD_SPLIT_REGEX)) {
            if (part.isEmpty()) continue
            val wordMatch = LRC_WORD_REGEX.find(part)
            if (wordMatch != null) {
                val wordMinutes = wordMatch.groupValues[1].toLongOrNull() ?: 0L
                val wordSeconds = wordMatch.groupValues[2].toLongOrNull() ?: 0L
                val wordFractionGroup = wordMatch.groupValues[3]
                val wordFraction = wordFractionGroup.toLongOrNull() ?: 0L
                val wordText = stripFormatCharacters(wordMatch.groupValues[4])
                val timedWordTextRaw = wordText
                    .substringBefore('\n')
                    .substringBefore('\r')
                    .substringBefore("\\n")
                    .substringBefore("\\r")
                val startsNewWord = words.isEmpty() ||
                    pendingWordBoundary ||
                    timedWordTextRaw.firstOrNull()?.isWhitespace() == true
                val timedWordText = timedWordTextRaw.trim()
                val endsWithWhitespace = timedWordTextRaw.lastOrNull()?.isWhitespace() == true
                // A bare closing tag ("bones<00:12.80>") neither starts nor cancels a word break.
                pendingWordBoundary = if (timedWordText.isEmpty()) {
                    pendingWordBoundary || endsWithWhitespace
                } else {
                    endsWithWhitespace
                }
                val wordMillis = if (wordFractionGroup.length == 2) wordFraction * 10 else wordFraction
                val wordTimestamp = (wordMinutes * 60 * 1000 + wordSeconds * 1000 + wordMillis).toInt()
                if (timedWordText.isEmpty()) {
                    words.endLastSyllableAt(wordTimestamp)
                } else {
                    words.addSyllable(
                        SyncedWord(
                            time = wordTimestamp,
                            word = timedWordText,
                            startsNewWord = startsNewWord
                        )
                    )
                }
            } else {
                if (words.isEmpty()) {
                    val leading = stripFormatCharacters(part)
                    val startsNewWord = pendingWordBoundary || leading.firstOrNull()?.isWhitespace() == true
                    val visibleLeading = leading.trim()
                    pendingWordBoundary = leading.lastOrNull()?.isWhitespace() == true
                    if (visibleLeading.isNotEmpty()) {
                        words.add(
                            SyncedWord(
                                time = lineTimestampMs.toInt(),
                                word = visibleLeading,
                                startsNewWord = words.isEmpty() || startsNewWord
                            )
                        )
                    }
                } else if (part.any { it.isWhitespace() }) {
                    pendingWordBoundary = true
                }
            }
        }
        return words
    }

    private fun MutableList<SyncedWord>.endLastSyllableAt(timeMs: Int) {
        val last = lastOrNull() ?: return
        if (last.endTime == null && timeMs > last.time) {
            this[lastIndex] = last.copy(endTime = timeMs)
        }
    }

    /**
     * Adds [syllable], or folds it into the previous one when it starts with a combining mark:
     * a tone mark cut off from its letter cannot be drawn on its own (it shows as a dotted circle).
     */
    private fun MutableList<SyncedWord>.addSyllable(syllable: SyncedWord) {
        val previous = lastOrNull()
        if (previous == null || !syllable.word.startsWithCombiningMark()) {
            add(syllable)
            return
        }
        this[lastIndex] = previous.copy(
            word = (previous.word + syllable.word).toNfc(),
            endTime = listOfNotNull(previous.endTime, syllable.endTime).maxOrNull()
        )
    }

    private fun String.startsWithCombiningMark(): Boolean {
        if (isEmpty()) return false
        return when (this[0].category) {
            CharCategory.NON_SPACING_MARK,
            CharCategory.ENCLOSING_MARK,
            CharCategory.COMBINING_SPACING_MARK -> true
            else -> false
        }
    }

    private fun parseBackgroundVocals(rawBody: String, anchorTimeMs: Long): BackgroundVocals? {
        val body = stripFormatCharacters(rawBody).trim()
        val text = LRC_WORD_TAG_REGEX.replace(body, "").trim()
        if (text.isEmpty()) return null
        val words = if (body.contains(LRC_WORD_TAG_REGEX)) parseTimedWords(body, anchorTimeMs) else emptyList()
        return BackgroundVocals(text = text, words = words.takeIf { it.isNotEmpty() })
    }

    /** Joins consecutive `[bg:]` lines for the same main line into one backing part. */
    private fun BackgroundVocals?.mergedWith(next: BackgroundVocals): BackgroundVocals {
        if (this == null) return next
        val prevWords = this.words
        val nextWords = next.words
        val mergedWords = if (prevWords != null && nextWords != null) {
            prevWords + nextWords.mapIndexed { index, word ->
                if (index == 0) word.copy(startsNewWord = true) else word
            }
        } else {
            // Timed and untimed parts cannot share one word list; show the joined text instead.
            null
        }
        return BackgroundVocals(text = "$text ${next.text}", words = mergedWords)
    }

    /**
     * Returns true when the raw text contains at least one line in Kugou format:
     *   [lineStartMs,lineDurationMs]…
     * where lineStartMs > 999 (milliseconds, not an LRC minute value).
     */
    private fun looksLikeKugouFormat(text: String): Boolean {
        return text.lines().any { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@any false
            if (LRC_METADATA_PATTERN.matches(line)) return@any false
            val m = KUGOU_LINE_REGEX.matchEntire(line) ?: return@any false
            (m.groupValues[1].toLongOrNull() ?: 0L) > 999L
        }
    }

    /**
     * Parses a Kugou / Paxsenix word-by-word LRC file into [Lyrics].
     *
     * Line format:
     *   [lineStartMs,lineDurationMs]<wordOffset1Ms,dur,0>word1<wordOffset2Ms,dur,0>word2…
     *
     * Word offsets are *relative* to the line start.
     * A word token with offset 0 and no preceding tokens means the token is the
     * line itself; subsequent 0-offset tokens are continuations (startsNewWord = false).
     *
     * An optional [offset:N] header (milliseconds) shifts all timestamps.
     */
    private fun parseKugouLyrics(text: String): Lyrics {
        val globalOffsetMs = text.lines()
            .firstOrNull { it.trim().startsWith("[offset:", ignoreCase = true) }
            ?.trim()
            ?.removePrefix("[offset:")
            ?.removeSuffix("]")
            ?.trim()
            ?.toLongOrNull() ?: 0L

        val syncedLines = mutableListOf<SyncedLine>()

        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || LRC_METADATA_PATTERN.matches(line)) continue

            val headerMatch = KUGOU_LINE_REGEX.matchEntire(line) ?: continue
            val lineStartMs = (headerMatch.groupValues[1].toLongOrNull() ?: continue) + globalOffsetMs
            if (lineStartMs <= 999L && globalOffsetMs == 0L) continue
            val body = headerMatch.groupValues[3]

            val words = mutableListOf<SyncedWord>()
            var previousEndsWithSpace = true

            for (wordMatch in KUGOU_WORD_PATTERN.findAll(body)) {
                val wordOffsetMs = wordMatch.groupValues[1].toLongOrNull() ?: 0L
                val wordDurationMs = wordMatch.groupValues[2].toLongOrNull() ?: 0L
                val rawText = wordMatch.groupValues[4]

                val wordText = rawText.trim()
                val startsNew = words.isEmpty() ||
                    previousEndsWithSpace ||
                    rawText.firstOrNull()?.isWhitespace() == true ||
                    (wordOffsetMs > 0L && shouldSeparateKugouTokens(words.lastOrNull()?.word, wordText))
                previousEndsWithSpace = rawText.lastOrNull()?.isWhitespace() == true

                if (wordText.isEmpty()) continue

                val wordStartMs = lineStartMs + wordOffsetMs
                words.addSyllable(
                    SyncedWord(
                        time = wordStartMs.toInt(),
                        word = wordText,
                        startsNewWord = startsNew,
                        endTime = (wordStartMs + wordDurationMs).toInt().takeIf { wordDurationMs > 0L }
                    )
                )
            }

            val plainText = KUGOU_WORD_PATTERN.replace(body) { it.groupValues[4] }.trim()
            if (plainText.isEmpty() && words.isEmpty()) continue

            syncedLines.add(
                SyncedLine(
                    time = lineStartMs.toInt(),
                    line = plainText,
                    words = words.takeIf { it.isNotEmpty() }
                )
            )
        }

        if (syncedLines.isEmpty()) return Lyrics(plain = emptyList(), synced = emptyList())

        val sorted = syncedLines.sortedBy { it.time }
        val paired = pairTranslationLines(sorted)
        val plainVersion = paired.map { it.line }
        return Lyrics(synced = paired, plain = plainVersion, areFromRemote = false)
    }

    /**
     * Some Kugou producers omit spaces between timed Latin-script tokens. Recover those
     * visual word boundaries without adding artificial gaps between writing systems that
     * normally do not place a space between every timed glyph.
     */
    private fun shouldSeparateKugouTokens(previous: String?, current: String): Boolean {
        val previousChar = previous?.lastOrNull { !it.isWhitespace() } ?: return false
        val currentChar = current.firstOrNull { !it.isWhitespace() } ?: return false

        if (currentChar.isLetterOrDigit()) {
            if (previousChar.isLetterOrDigit()) {
                return usesVisibleInterWordSpacing(previousChar) &&
                    usesVisibleInterWordSpacing(currentChar)
            }
            return previousChar !in KUGOU_JOINING_PUNCTUATION
        }
        return false
    }

    private fun usesVisibleInterWordSpacing(char: Char): Boolean {
        val code = char.code
        val isNoSpaceScript =
            code in 0x4E00..0x9FFF || // CJK Unified Ideographs
                code in 0x3400..0x4DBF || // CJK Extension A
                code in 0xF900..0xFAFF || // CJK Compatibility Ideographs
                code in 0x3040..0x309F || // Hiragana
                code in 0x30A0..0x30FF || // Katakana
                code in 0x31F0..0x31FF || // Katakana Phonetic Extensions
                code in 0xAC00..0xD7AF || // Hangul Syllables
                code in 0x1100..0x11FF || // Hangul Jamo
                code in 0x0E00..0x0E7F || // Thai
                code in 0x0E80..0x0EFF || // Lao
                code in 0x1780..0x17FF || // Khmer
                code in 0x1000..0x109F    // Myanmar
        return !isNoSpaceScript
    }

    private val KUGOU_JOINING_PUNCTUATION = setOf('\'', '\u2019', '-', '\u2010', '\u2011')

    /**
     * Pairs consecutive synced lines that share the same timestamp.
     * The second line is treated as a translation of the first.
     * Only pairs one translation per original — a third line at the same timestamp stays separate.
     * A line marked for another singer (`v2:` after `v1:`) is a duet part, not a translation.
     * An empty line (one sung only in the background) takes no line as its translation, since the
     * next line may be sung at the same time; its translation is read from a `[tr: …]` line instead.
     */
    fun pairTranslationLines(lines: List<SyncedLine>): List<SyncedLine> {
        if (lines.size < 2) return lines
        val result = mutableListOf<SyncedLine>()
        var i = 0
        while (i < lines.size) {
            val current = lines[i]
            val next = lines.getOrNull(i + 1)
            if (
                next != null &&
                next.time == current.time &&
                current.translation == null &&
                current.line.isNotBlank() &&
                next.line.isNotBlank() &&
                (next.voice == null || next.voice == current.voice)
            ) {
                val translationParts = mutableListOf(next.line)
                var consumed = 2
                while (true) {
                    val trailing = lines.getOrNull(i + consumed) ?: break
                    if (trailing.time != current.time || !isTranslationCreditLine(trailing.line)) break
                    translationParts.add(trailing.line)
                    consumed++
                }
                result.add(
                    current.copy(
                        translation = translationParts.joinToString("\n"),
                        background = current.background ?: next.background
                    )
                )
                i += consumed
            } else {
                result.add(current)
                i++
            }
        }
        return result
    }

    fun stripLrcTimestamps(value: String): String {
        if (value.isEmpty()) return value
        val withoutTags = LRC_TIMESTAMP_TAG_REGEX.replace(value, "")
        return withoutTags.trimStart()
    }

    fun isTranslationCreditLine(line: String): Boolean {
        val normalized = stripLrcTimestamps(line).trim()
        return normalized.isNotEmpty() && TRANSLATION_CREDIT_REGEX.matches(normalized)
    }

    /**
     * Converts synced lyrics to LRC format string.
     * Each line is formatted as [mm:ss.xx]text, keeping `vN:` singer prefixes, `[bg: …]`
     * backing vocals and translations so the file reads back the same way.
     * @param syncedLines The list of synced lines to convert.
     * @return A string in LRC format.
     */
    fun syncedToLrcString(syncedLines: List<SyncedLine>): String =
        toEnhancedLrc(syncedLines, includeWordTimings = false)

    /**
     * Writes synced lyrics as enhanced LRC that [parseLyrics] reads back into the same lines:
     * a `vN:` singer prefix, `<mm:ss.xx>` syllable tags (plus a closing tag where a syllable's
     * end is known), a `[bg: …]` line for backing vocals, then translations at the line's time
     * (as `[tr: …]` lines under a line with no main text, see [translationLrcLine]).
     * The backing line comes before the translations so it attaches to the sung line again.
     */
    fun toEnhancedLrc(lines: List<SyncedLine>, includeWordTimings: Boolean = true): String {
        return lines.sortedBy { it.time }.flatMap { line ->
            val timestamp = "[${formatLrcTimestamp(line.time)}]"
            buildList {
                val body = line.words
                    ?.takeIf { includeWordTimings && it.isNotEmpty() }
                    ?.let(::formatTimedWords)
                    ?: line.line
                add(timestamp + line.voice?.let { "v$it:" }.orEmpty() + body)

                line.background?.let { background ->
                    val backgroundBody = background.words
                        ?.takeIf { includeWordTimings && it.isNotEmpty() }
                        ?.let(::formatTimedWords)
                        ?: background.text
                    if (backgroundBody.isNotBlank()) add("[bg:$backgroundBody]")
                }

                line.translation
                    ?.lines()
                    ?.filter { it.isNotBlank() }
                    ?.forEach { translationLine -> add(translationLrcLine(timestamp, line.line, translationLine)) }
            }
        }.joinToString("\n")
    }

    /**
     * One line of [mainLine]'s translation. A line with main text takes the next line at its own
     * time as its translation, which other players read too. An empty main line (sung only in the
     * background) cannot: a line sung at that time would read back as its translation, so its
     * translation is written as `[tr: …]` instead.
     */
    fun translationLrcLine(timestamp: String, mainLine: String, translationLine: String): String =
        if (mainLine.isBlank()) "[tr:$translationLine]" else timestamp + translationLine

    private fun formatTimedWords(words: List<SyncedWord>): String = buildString {
        words.forEachIndexed { index, word ->
            if (index > 0 && word.startsNewWord) append(' ')
            append('<').append(formatLrcTimestamp(word.time)).append('>').append(word.word)
            word.endTime
                ?.takeIf { it > word.time }
                ?.let { append('<').append(formatLrcTimestamp(it)).append('>') }
        }
    }

    fun formatLrcTimestamp(timeMs: Int): String {
        val safeTimeMs = timeMs.coerceAtLeast(0)
        val totalSeconds = safeTimeMs / 1_000
        val hundredths = (safeTimeMs % 1_000) / 10
        return "${(totalSeconds / 60).toString().padStart(2, '0')}:${(totalSeconds % 60).toString().padStart(2, '0')}.${hundredths.toString().padStart(2, '0')}"
    }

    /**
     * Converts plain lyrics (list of lines) to a plain text string.
     * Strips any auto-generated romanization suffix (after '\n') before storage.
     * @param plainLines The list of plain text lines.
     * @return A string with each line separated by a newline.
     */
    fun plainToString(plainLines: List<String>): String {
        return plainLines.joinToString("\n") { it.substringBefore('\n') }
    }

    /**
     * Converts Lyrics object to LRC or plain text format based on available data.
     * Prefers synced lyrics if available.
     * @param lyrics The Lyrics object to convert.
     * @param preferSynced Whether to prefer synced lyrics over plain. Default true.
     * @return A string representation of the lyrics.
     */
    fun toLrcString(lyrics: Lyrics, preferSynced: Boolean = true): String {
        val synced = lyrics.synced
        val plain = lyrics.plain
        return if (preferSynced && !synced.isNullOrEmpty()) {
            syncedToLrcString(synced)
        } else if (!plain.isNullOrEmpty()) {
            plainToString(plain)
        } else if (!synced.isNullOrEmpty()) {
            syncedToLrcString(synced)
        } else {
            ""
        }
    }
}

private fun String.toNfc(): String = normalizeUnicodeNfc(this)

fun stripLeadingLyricsDocumentNoise(value: String): String {
    return value.trimStart { char ->
        char.isWhitespace() ||
            char == '\uFEFF' ||
            char.category == CharCategory.FORMAT
    }
}

fun looksLikeTtmlDocument(value: String): Boolean {
    // Match bare <tt>, namespaced <tt:tt>, and SMIL wrappers (<smil>) used
    // by some Apple Music and broadcast TTML variants.
    fun String.startsWithTtmlRoot(): Boolean =
        startsWith("<tt", ignoreCase = true) ||
            startsWith("<smil", ignoreCase = true)

    if (value.startsWithTtmlRoot()) return true

    if (!value.startsWith("<?xml", ignoreCase = true)) return false

    return value
        .substringAfter("?>", missingDelimiterValue = "")
        .trimStart()
        .startsWithTtmlRoot()
}

private fun sanitizeLrcLine(rawLine: String): String {
    if (rawLine.isEmpty()) return rawLine

    val withoutTerminators = rawLine
        .trimEnd('\r', '\n')
        .filterNot { char ->
            char.category == CharCategory.FORMAT ||
                (char.isISOControl() && char != '\t')
        }
        .trimEnd('\uFEFF')

    val trimmedPrefix = withoutTerminators.trimStart { it.isWhitespace() }
    val firstBracket = trimmedPrefix.indexOf('[')
    return if (firstBracket > 0) {
        trimmedPrefix.substring(firstBracket)
    } else {
        trimmedPrefix
    }
}

private fun stripFormatCharacters(value: String): String {
    val cleaned = value.filterNot { char ->
        char.category == CharCategory.FORMAT ||
            (char.isISOControl() && char != '\t')
    }

    return when (cleaned) {
        "\"", "'" -> ""
        else -> cleaned
    }
}
