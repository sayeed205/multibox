package com.hitarashi.multibox.core.model.media

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Locale

@Serializable
enum class ReadingMediaType(
    val wireValue: String,
    val displayLabel: String,
    val defaultDirection: ReadingDirection,
    val isNovel: Boolean = false
) {
    MANGA("manga", "Manga", ReadingDirection.RTL),
    MANHWA("manhwa", "Manhwa", ReadingDirection.WEBTOON),
    MANHUA("manhua", "Manhua", ReadingDirection.WEBTOON),
    WEBTOON("webtoon", "Webtoon", ReadingDirection.WEBTOON),
    COMIC("comic", "Comic", ReadingDirection.LTR),
    DOUJINSHI("doujinshi", "Doujinshi", ReadingDirection.RTL),
    LIGHT_NOVEL("light_novel", "Light Novel", ReadingDirection.LTR, isNovel = true),
    NOVEL("novel", "Novel", ReadingDirection.LTR, isNovel = true),
    ONESHOT("oneshot", "One-shot", ReadingDirection.RTL);

    companion object {
        fun fromWire(raw: String?): ReadingMediaType? =
            when (raw?.trim()?.lowercase(Locale.ROOT)?.replace('-', '_')?.replace(' ', '_')) {
                "manga" -> MANGA
                "manhwa", "korean" -> MANHWA
                "manhua", "chinese" -> MANHUA
                "webtoon", "webcomic", "strip" -> WEBTOON
                "comic", "comics", "graphic_novel", "bd", "bande_dessinee" -> COMIC
                "doujin", "doujinshi" -> DOUJINSHI
                "light_novel", "lightnovel", "ln", "ranobe", "web_novel", "wn" -> LIGHT_NOVEL
                "novel", "book", "ebook" -> NOVEL
                "oneshot", "one_shot" -> ONESHOT
                "artbook", "magazine", "anthology" -> COMIC
                else -> null
            }
    }
}

@Serializable
enum class ReadingDirection(val wireValue: String, val displayLabel: String) {
    RTL("rtl", "Right to Left"),
    LTR("ltr", "Left to Right"),
    VERTICAL("vertical", "Vertical Paged"),
    WEBTOON("webtoon", "Continuous Webtoon");

    companion object {
        fun fromWire(raw: String?): ReadingDirection? =
            when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "rtl", "right_to_left" -> RTL
                "ltr", "left_to_right" -> LTR
                "vertical", "ttb" -> VERTICAL
                "webtoon", "continuous", "continuous_vertical" -> WEBTOON
                else -> null
            }
    }
}

@Serializable
enum class ReadingColorMode(val wireValue: String, val displayLabel: String) {
    COLORED("colored", "Full Color"),
    BNW("bnw", "Black & White");

    companion object {
        fun fromWire(raw: String?): ReadingColorMode? =
            when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "colored", "color", "full_color", "true" -> COLORED
                "bnw", "bw", "b&w", "black_and_white", "monochrome", "grayscale", "false" -> BNW
                else -> null
            }
    }
}

@Serializable
enum class ReadingPageLayout(val wireValue: String, val displayLabel: String) {
    SINGLE("single", "Single Page"),
    DOUBLE("double", "Double Page Spread");

    companion object {
        fun fromWire(raw: String?): ReadingPageLayout? =
            when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "single" -> SINGLE
                "double", "spread" -> DOUBLE
                else -> null
            }
    }
}

data class ParsedReadingCaption(
    val type: ReadingMediaType,
    val ids: MediaExternalIds,
    val volume: Float? = null,
    val chapter: Float? = null,
    val chapterRangeStart: Float? = null,
    val chapterRangeEnd: Float? = null,
    val direction: ReadingDirection = type.defaultDirection,
    val colorMode: ReadingColorMode? = null,
    val lang: String? = null,
    val group: String? = null,
    val edition: String? = null,
    val pageLayout: ReadingPageLayout = ReadingPageLayout.SINGLE,
    val pages: Int? = null,
    val title: String? = null,
    val extraCategory: String? = null,
    val extraName: String? = null,
    val extraId: String? = null
) {
    val isBundledVolume: Boolean
        get() = chapterRangeStart != null && chapterRangeEnd != null

    val effectiveSortChapter: Float
        get() = chapter ?: chapterRangeStart ?: volume ?: 0f

    val effectiveTrackerChapter: Float
        get() = chapterRangeEnd ?: chapter ?: 1f

    fun chapterKey(seriesKey: String): String {
        val base = when {
            extraId != null -> "$seriesKey|extra|${normalizeSlug(extraId, "extra")}"
            chapterRangeStart != null && chapterRangeEnd != null ->
                "$seriesKey|vol|${formatNum(volume ?: 0f)}|chs|${formatNum(chapterRangeStart)}-${formatNum(chapterRangeEnd)}"
            chapter != null -> "$seriesKey|ch|${formatNum(chapter)}"
            volume != null -> "$seriesKey|vol|${formatNum(volume)}"
            else -> "$seriesKey|single"
        }
        val variantParts = buildList {
            colorMode?.let { add(it.wireValue) }
            lang?.takeIf { it.isNotBlank() }?.let { add(it.lowercase(Locale.ROOT)) }
            edition?.takeIf { it.isNotBlank() }?.let { add(normalizeSlug(it, "ed")) }
            group?.takeIf { it.isNotBlank() }?.let { add(normalizeSlug(it, "grp")) }
        }
        return if (variantParts.isEmpty()) base else "$base|${variantParts.joinToString(":")}"
    }

    private fun formatNum(value: Float): String {
        val intPart = value.toInt()
        return if (value == intPart.toFloat()) intPart.toString() else value.toString()
    }
}

/**
 * Parses JSON captions attached to Telegram Readings uploads per `CAPTIONS.md`:
 * e.g. `{"type":"manga","ids":{"anilist":30436,"mal":436,"mu":1531},"ch":1,"color":"bnw","lang":"en","dir":"rtl","pages":48}`
 */
object ReadingCaptionParser {
    private val lenientJson = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    fun parse(caption: String?): ParsedReadingCaption? {
        val obj = parseJsonObject(caption) ?: return null
        if (obj.containsKey("kind")) return null // Split video/audio/subtitle caption, not a reading

        val type = ReadingMediaType.fromWire((obj["type"] as? JsonPrimitive)?.contentOrNull)
            ?: return null

        val idsObj = obj["ids"] as? JsonObject ?: obj
        val ids = MediaExternalIds(
            anilist = readId(idsObj, "anilist"),
            mal = readId(idsObj, "mal"),
            kitsu = readId(idsObj, "kitsu"),
            mu = readId(idsObj, "mu"),
            md = readId(idsObj, "md"),
            cv = readId(idsObj, "cv"),
            metron = readId(idsObj, "metron"),
            nu = readId(idsObj, "nu"),
            shikimori = readId(idsObj, "shikimori"),
            bangumi = readId(idsObj, "bangumi"),
            isbn = readId(idsObj, "isbn"),
            ol = readId(idsObj, "ol")
        )
        if (!ids.hasAnyId) return null

        val vol = readFloat(obj["vol"] ?: obj["volume"])
        val ch = readFloat(obj["ch"] ?: obj["chapter"] ?: obj["issue"])
        val chsArr = obj["chs"] as? JsonArray
        val chStart = chsArr?.getOrNull(0)?.let(::readFloat)
        val chEnd = chsArr?.getOrNull(1)?.let(::readFloat)

        val dir = ReadingDirection.fromWire(readString(obj, "dir")) ?: type.defaultDirection
        val colorPrim = obj["color"] as? JsonPrimitive
        val color = when {
            colorPrim?.booleanOrNull == true -> ReadingColorMode.COLORED
            colorPrim?.booleanOrNull == false -> ReadingColorMode.BNW
            else -> ReadingColorMode.fromWire(colorPrim?.contentOrNull)
        }
        val lang = readString(obj, "lang")?.lowercase(Locale.ROOT)
        val group = readString(obj, "group")
        val edition = readString(obj, "edition")
        val layout = ReadingPageLayout.fromWire(readString(obj, "layout")) ?: ReadingPageLayout.SINGLE
        val pages = (obj["pages"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
        val title = readString(obj, "title")

        val extraObj = obj["extra"] as? JsonObject
        val extraName = extraObj?.let { readString(it, "name") }
        val extraCat = extraObj?.let { readString(it, "cat") }
        val extraId = if (extraName != null) {
            extraObj.let { readString(it, "id") } ?: normalizeSlug(extraName, "extra")
        } else {
            null
        }

        return ParsedReadingCaption(
            type = type,
            ids = ids,
            volume = vol,
            chapter = ch,
            chapterRangeStart = chStart,
            chapterRangeEnd = chEnd,
            direction = dir,
            colorMode = color,
            lang = lang,
            group = group,
            edition = edition,
            pageLayout = layout,
            pages = pages,
            title = title,
            extraCategory = extraCat,
            extraName = extraName,
            extraId = extraId
        )
    }

    private fun parseJsonObject(caption: String?): JsonObject? {
        if (caption.isNullOrBlank()) return null
        val start = caption.indexOf('{')
        val end = caption.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching {
            lenientJson.parseToJsonElement(caption.substring(start, end + 1)) as? JsonObject
        }.getOrNull()
    }

    private fun readId(obj: JsonObject, key: String): String? =
        (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
        }

    private fun readString(obj: JsonObject, key: String): String? =
        (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
        }

    private fun readFloat(elem: kotlinx.serialization.json.JsonElement?): Float? =
        (elem as? JsonPrimitive)?.let { prim ->
            prim.floatOrNull ?: prim.contentOrNull?.trim()?.toFloatOrNull()
        }?.takeIf { it.isFinite() }
}

/**
 * Produces a canonical catalog key for any reading series across Telegram, local CBZ/EPUB,
 * metadata resolution, and reading tracker scrobbling.
 */
fun MediaExternalIds.canonicalReadingKey(type: ReadingMediaType): String {
    val cleanAnilist = anilist?.trim()?.takeIf { it.isNotEmpty() }
    val cleanMal = mal?.trim()?.takeIf { it.isNotEmpty() }
    val cleanMd = md?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
    val cleanMu = mu?.trim()?.takeIf { it.isNotEmpty() }
    val cleanKitsu = kitsu?.trim()?.takeIf { it.isNotEmpty() }
    val cleanCv = cv?.trim()?.takeIf { it.isNotEmpty() }
    val cleanMetron = metron?.trim()?.takeIf { it.isNotEmpty() }
    val cleanNu = nu?.trim()?.takeIf { it.isNotEmpty() }
    val cleanIsbn = isbn?.trim()?.replace("-", "")?.takeIf { it.isNotEmpty() }
    val cleanOl = ol?.trim()?.takeIf { it.isNotEmpty() }

    return when {
        cleanAnilist != null -> "reading:anilist:$cleanAnilist"
        cleanMal != null -> "reading:mal:$cleanMal"
        cleanMd != null -> "reading:md:$cleanMd"
        cleanMu != null -> "reading:mu:$cleanMu"
        cleanKitsu != null -> "reading:kitsu:$cleanKitsu"
        type == ReadingMediaType.COMIC && cleanCv != null -> "reading:cv:$cleanCv"
        type == ReadingMediaType.COMIC && cleanMetron != null -> "reading:metron:$cleanMetron"
        cleanCv != null -> "reading:cv:$cleanCv"
        cleanMetron != null -> "reading:metron:$cleanMetron"
        cleanNu != null -> "reading:nu:$cleanNu"
        cleanOl != null -> "reading:ol:$cleanOl"
        cleanIsbn != null -> "reading:isbn:$cleanIsbn"
        else -> error("Cannot build canonical reading key without at least one external ID")
    }
}

fun MediaExternalIds.readingLookupTokens(): List<String> = buildList {
    anilist?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:anilist:$it") }
    mal?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:mal:$it") }
    md?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }?.let { add("reading:md:$it") }
    mu?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:mu:$it") }
    kitsu?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:kitsu:$it") }
    cv?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:cv:$it") }
    metron?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:metron:$it") }
    nu?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:nu:$it") }
    shikimori?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:shikimori:$it") }
    bangumi?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:bangumi:$it") }
    ol?.trim()?.takeIf { it.isNotEmpty() }?.let { add("reading:ol:$it") }
    isbn?.trim()?.replace("-", "")?.takeIf { it.isNotEmpty() }?.let { add("reading:isbn:$it") }
}
