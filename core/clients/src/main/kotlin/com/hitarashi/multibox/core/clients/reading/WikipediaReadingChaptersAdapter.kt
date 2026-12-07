package com.hitarashi.multibox.core.clients.reading

import com.hitarashi.multibox.core.clients.internal.arrOrNull
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.objOrNull
import com.hitarashi.multibox.core.clients.internal.strOrNull
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keyless Wikipedia MediaWiki chapter-list fallback (`en.wikipedia.org/w/api.php`) for licensed
 * manga/comics whose chapters are absent from MangaDex/Kitsu feeds.
 */
@Singleton
class WikipediaReadingChaptersAdapter internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val baseApiUrl: String
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json
    ) : this(okHttpClient = okHttpClient, json = json, baseApiUrl = DEFAULT_API_URL)

    fun fetchChapterTitles(titleCandidates: List<String>): Map<String, String> {
        val cleanCandidates = titleCandidates
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
        if (cleanCandidates.isEmpty()) return emptyMap()

        val pages = LinkedHashSet<String>()
        for (candidate in cleanCandidates.take(2)) {
            val found = searchChapterPages(candidate)
            pages.addAll(found)
            if (pages.isNotEmpty()) break
        }
        if (pages.isEmpty()) return emptyMap()

        val out = LinkedHashMap<String, String>()
        val extraSubPages = LinkedHashSet<String>()
        for (page in pages.take(4)) {
            val html = fetchParsedHtml(page) ?: continue
            extractChaptersFromHtml(html).forEach { (k, v) -> out.putIfAbsent(k, v) }
            // Split lists (e.g. "List of Bleach volumes" -> "List of Bleach chapters (1–187)")
            for (m in SUBPAGE_LINK_REGEX.findAll(html)) {
                val sub = m.groupValues[1].replace('_', ' ')
                if (sub !in pages) extraSubPages.add(sub)
            }
        }
        if (extraSubPages.isNotEmpty() && out.size < 40) {
            for (sub in extraSubPages.take(5)) {
                val html = fetchParsedHtml(sub) ?: continue
                extractChaptersFromHtml(html).forEach { (k, v) -> out.putIfAbsent(k, v) }
            }
        }
        return out
    }

    private fun searchChapterPages(seriesTitle: String): List<String> {
        val cleanSeries = seriesTitle
            .replace(Regex("\\s*\\([^)]*\\)\\s*"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val url = baseApiUrl.toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("list", "search")
            .addQueryParameter("srsearch", "List of $cleanSeries chapters")
            .addQueryParameter("srlimit", "6")
            .addQueryParameter("format", "json")
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(url)
                .header("User-Agent", WIKI_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return emptyList()

        val coreTokens = cleanSeries.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 }
            .ifEmpty { listOf(cleanSeries.lowercase(Locale.ROOT)) }

        return root.objOrNull("query")?.arrOrNull("search").orEmpty().mapNotNull { elem ->
            val title = (elem as? kotlinx.serialization.json.JsonObject)?.strOrNull("title")
                ?: return@mapNotNull null
            val lower = title.lowercase(Locale.ROOT)
            val isChapterList = lower.startsWith("list of ") &&
                (lower.contains("chapter") || lower.contains("volume"))
            val matchesSeries = coreTokens.all { lower.contains(it) } ||
                lower.contains(cleanSeries.lowercase(Locale.ROOT))
            if (isChapterList && matchesSeries) title else null
        }
    }

    private fun fetchParsedHtml(pageTitle: String): String? {
        val url = baseApiUrl.toHttpUrl().newBuilder()
            .addQueryParameter("action", "parse")
            .addQueryParameter("page", pageTitle)
            .addQueryParameter("prop", "text")
            .addQueryParameter("redirects", "1")
            .addQueryParameter("format", "json")
            .build()
        val root = okHttpClient.executeJsonObject(
            Request.Builder()
                .url(url)
                .header("User-Agent", WIKI_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build(),
            json
        ).getOrNull() ?: return null
        return root.objOrNull("parse")?.objOrNull("text")?.strOrNull("*")
    }

    internal fun extractChaptersFromHtml(html: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var cleanHtml = REFLIST_REGEX.replace(html, "")
        cleanHtml = REFERENCES_OL_REGEX.replace(cleanHtml, "")

        for (olMatch in OL_REGEX.findAll(cleanHtml)) {
            val attrs = olMatch.groupValues[1]
            val body = olMatch.groupValues[2]
            if (attrs.contains("references", ignoreCase = true) || attrs.contains("toc", ignoreCase = true)) {
                continue
            }
            val startAttr = START_ATTR_REGEX.find(attrs)?.groupValues?.get(1)?.toIntOrNull()
            val lis = LI_REGEX.findAll(body).map { it.groupValues[1] }.toList()
            if (startAttr == null && lis.size < 2) continue

            var idx = startAttr ?: 1
            for (li in lis) {
                val plain = stripTagsAndDecode(li)
                val explicitNum = LEADING_NUM_REGEX.find(plain)?.groupValues?.get(1)
                val key = normalizeChapterNum(explicitNum) ?: idx.toString()
                val title = extractCleanChapterTitle(li)
                if (!title.isNullOrBlank() && title.length < 150) {
                    out.putIfAbsent(key, title)
                }
                idx++
            }
        }

        for (ulMatch in UL_REGEX.findAll(cleanHtml)) {
            val attrs = ulMatch.groupValues[1]
            val body = ulMatch.groupValues[2]
            if (attrs.contains("gallery", ignoreCase = true) || attrs.contains("navbox", ignoreCase = true)) {
                continue
            }
            for (liMatch in LI_REGEX.findAll(body)) {
                val rawLi = liMatch.groupValues[1]
                val plain = stripTagsAndDecode(rawLi)
                val numMatch = STRICT_BULLET_NUM_REGEX.find(plain) ?: continue
                val key = normalizeChapterNum(numMatch.groupValues[1]) ?: continue
                val title = extractCleanChapterTitle(rawLi)
                if (!title.isNullOrBlank() && title.length < 150) {
                    out.putIfAbsent(key, title)
                }
            }
        }
        return out
    }

    private fun extractCleanChapterTitle(rawLi: String): String? {
        val withoutSup = SUP_REGEX.replace(rawLi, "")
        val plain = stripTagsAndDecode(withoutSup)
        QUOTED_START_REGEX.find(plain)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        NUM_QUOTED_REGEX.find(plain)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        val withoutLeadingNum = LEADING_NUM_REGEX.replaceFirst(plain, "").trim()
        val cleaned = TRAILING_CJK_PARENS_REGEX.replace(withoutLeadingNum, "")
            .trim()
            .trim('"', '“', '”', ' ')
        return cleaned.takeIf { it.isNotBlank() }
    }

    private fun stripTagsAndDecode(htmlFragment: String): String {
        val noTags = TAG_REGEX.replace(htmlFragment, "")
        return decodeHtmlEntities(noTags).replace(WHITESPACE_REGEX, " ").trim()
    }

    private fun decodeHtmlEntities(text: String): String {
        if (!text.contains('&')) return text
        var s = text
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#34;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&#039;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&#160;", " ")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&hellip;", "…")
        s = NUMERIC_ENTITY_REGEX.replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        return s
    }

    private fun normalizeChapterNum(raw: String?): String? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val num = clean.toFloatOrNull() ?: return clean.trimStart('0').ifEmpty { "0" }
        val i = num.toInt()
        return if (num == i.toFloat()) i.toString() else num.toString()
    }

    private companion object {
        const val DEFAULT_API_URL = "https://en.wikipedia.org/w/api.php"
        const val WIKI_USER_AGENT = "MultiboxAndroid/1.0 (https://github.com/hitarashi/multibox)"
        val REFLIST_REGEX = Regex("""<div class="reflist.*?</div>\s*</div>""", RegexOption.DOT_MATCHES_ALL)
        val REFERENCES_OL_REGEX = Regex("""<ol class="references">.*?</ol>""", RegexOption.DOT_MATCHES_ALL)
        val OL_REGEX = Regex("""<ol\b([^>]*)>(.*?)</ol>""", RegexOption.DOT_MATCHES_ALL)
        val UL_REGEX = Regex("""<ul\b([^>]*)>(.*?)</ul>""", RegexOption.DOT_MATCHES_ALL)
        val LI_REGEX = Regex("""<li\b[^>]*>(.*?)</li>""", RegexOption.DOT_MATCHES_ALL)
        val START_ATTR_REGEX = Regex("""start=["']?(\d+)""")
        val SUBPAGE_LINK_REGEX = Regex("""href="/wiki/(List_of_[^"#]*chapters[^"#]*)"""")
        val SUP_REGEX = Regex("""<sup\b[^>]*>.*?</sup>""", RegexOption.DOT_MATCHES_ALL)
        val TAG_REGEX = Regex("""<[^>]+>""")
        val WHITESPACE_REGEX = Regex("""\s+""")
        val LEADING_NUM_REGEX = Regex("""^(\d+(?:\.\d+)?)\.\s*""")
        val STRICT_BULLET_NUM_REGEX = Regex("""^(\d+(?:\.\d+)?)\.\s+.+$""")
        val QUOTED_START_REGEX = Regex("""^["“]([^"”]+)["”]""")
        val NUM_QUOTED_REGEX = Regex("""^\d+(?:\.\d+)?[.:]?\s*["“]([^"”]+)["”]""")
        val TRAILING_CJK_PARENS_REGEX = Regex("""\s*\([^)]*[\u3040-\u30ff\u4e00-\u9fff\uac00-\ud7af][^)]*\)\s*$""")
        val NUMERIC_ENTITY_REGEX = Regex("""&#(\d+);""")
    }
}
