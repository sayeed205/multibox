package com.hitarashi.multibox.shared.ui.screens.settings.search

import androidx.compose.runtime.Composable
import kotlin.math.max
import kotlin.math.min
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.settings_search_section_related
import multibox.shared.generated.resources.settings_search_section_top_matches
import org.jetbrains.compose.resources.stringResource

@Composable
fun rememberResolvedSettingsRegistry(
    registry: List<SettingSpec> = SettingsRegistry.allSettings
): List<ResolvedSettingSpec> {
    return registry.map { spec ->
        val title = spec.titleStatic ?: spec.titleRes?.let { stringResource(it) } ?: ""
        val subtitle = spec.subtitleStatic ?: spec.subtitleRes?.let { stringResource(it) }
        val categoryTitle = stringResource(spec.category.titleRes)
        val keywords = spec.keywordsRes.map { stringResource(it) } + spec.keywordsStatic
        ResolvedSettingSpec(
            spec = spec,
            title = title,
            subtitle = subtitle,
            categoryTitle = categoryTitle,
            keywords = keywords
        )
    }
}

object SettingsFuzzySearchEngine {

    fun search(
        query: String,
        resolvedRegistry: List<ResolvedSettingSpec>
    ): List<SearchResultSection> {
        val rawQuery = query.trim()
        if (rawQuery.isBlank()) return emptyList()

        val normalizedQuery = normalize(rawQuery)
        val queryTokens = normalizedQuery.split("\\s+".toRegex()).filter { it.isNotBlank() }

        val scoredResults = resolvedRegistry.mapNotNull { entry ->
            val score = calculateScore(
                query = normalizedQuery,
                queryTokens = queryTokens,
                title = entry.title,
                subtitle = entry.subtitle ?: "",
                categoryTitle = entry.categoryTitle,
                keywords = entry.keywords
            )

            if (score >= 0.35f) {
                SearchResultItem(
                    spec = entry.spec,
                    score = score,
                    matchedTitle = entry.title,
                    matchedSubtitle = entry.subtitle?.takeIf { it.isNotBlank() }
                )
            } else {
                null
            }
        }.sortedByDescending { it.score }

        if (scoredResults.isEmpty()) return emptyList()

        val topMatches = scoredResults.filter { it.score >= 0.70f }
        val relatedMatches = scoredResults.filter { it.score in 0.35f..<0.70f }

        val sections = mutableListOf<SearchResultSection>()
        if (topMatches.isNotEmpty()) {
            sections.add(
                SearchResultSection(
                    titleRes = Res.string.settings_search_section_top_matches,
                    items = topMatches
                )
            )
        }
        if (relatedMatches.isNotEmpty()) {
            sections.add(
                SearchResultSection(
                    titleRes = Res.string.settings_search_section_related,
                    items = relatedMatches
                )
            )
        }
        return sections
    }

    private fun calculateScore(
        query: String,
        queryTokens: List<String>,
        title: String,
        subtitle: String,
        categoryTitle: String,
        keywords: List<String>
    ): Float {
        val normTitle = normalize(title)
        val normSubtitle = normalize(subtitle)
        val normCategory = normalize(categoryTitle)
        val normKeywords = keywords.map { normalize(it) }

        if (normTitle == query) return 1.0f
        if (normTitle.startsWith(query)) return 0.95f

        for (kw in normKeywords) {
            if (kw == query) return 0.92f
            if (kw.startsWith(query)) return 0.88f
        }

        if (normTitle.contains(query)) return 0.85f

        for (kw in normKeywords) {
            if (kw.contains(query)) return 0.82f
        }

        if (normSubtitle.contains(query)) return 0.75f
        if (normCategory.contains(query)) return 0.65f

        var totalTokenScore = 0f
        for (token in queryTokens) {
            var bestTokenMatch = 0f

            val titleTokens = normTitle.split("\\s+".toRegex())
            for (tt in titleTokens) {
                if (tt.startsWith(token)) {
                    bestTokenMatch = max(bestTokenMatch, 0.8f)
                } else if (tt.contains(token)) {
                    bestTokenMatch = max(bestTokenMatch, 0.7f)
                } else {
                    val sim = similarity(token, tt)
                    if (sim >= 0.7f) bestTokenMatch = max(bestTokenMatch, sim * 0.75f)
                }
            }

            for (kw in normKeywords) {
                val kwTokens = kw.split("\\s+".toRegex())
                for (kwt in kwTokens) {
                    if (kwt.startsWith(token)) {
                        bestTokenMatch = max(bestTokenMatch, 0.75f)
                    } else {
                        val sim = similarity(token, kwt)
                        if (sim >= 0.7f) bestTokenMatch = max(bestTokenMatch, sim * 0.7f)
                    }
                }
            }

            if (bestTokenMatch < 0.6f && normSubtitle.isNotBlank()) {
                val subTokens = normSubtitle.split("\\s+".toRegex())
                for (st in subTokens) {
                    if (st.startsWith(token)) {
                        bestTokenMatch = max(bestTokenMatch, 0.6f)
                    }
                }
            }

            totalTokenScore += bestTokenMatch
        }

        val averageTokenScore = if (queryTokens.isNotEmpty()) totalTokenScore / queryTokens.size else 0f
        return averageTokenScore.coerceIn(0f, 1f)
    }

    private fun normalize(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text.lowercase()) {
            sb.append(
                when (ch) {
                    'á', 'à', 'â', 'ä', 'ã', 'å' -> 'a'
                    'é', 'è', 'ê', 'ë' -> 'e'
                    'í', 'ì', 'î', 'ï' -> 'i'
                    'ó', 'ò', 'ô', 'ö', 'õ', 'ø' -> 'o'
                    'ú', 'ù', 'û', 'ü' -> 'u'
                    'ñ' -> 'n'
                    'ç', 'č', 'ć' -> 'c'
                    'š' -> 's'
                    'ž' -> 'z'
                    else -> ch
                }
            )
        }
        return sb.toString().trim()
    }

    private fun similarity(s1: String, s2: String): Float {
        if (s1.isBlank() || s2.isBlank()) return 0f
        if (s1 == s2) return 1.0f
        val distance = levenshteinDistance(s1, s2)
        val maxLength = max(s1.length, s2.length)
        return 1.0f - (distance.toFloat() / maxLength.toFloat())
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }

        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j

        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = min(
                    dp[i - 1][j] + 1,
                    min(
                        dp[i][j - 1] + 1,
                        dp[i - 1][j - 1] + cost
                    )
                )
            }
        }
        return dp[s1.length][s2.length]
    }
}
