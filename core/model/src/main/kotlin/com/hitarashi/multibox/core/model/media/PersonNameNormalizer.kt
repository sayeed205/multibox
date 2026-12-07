package com.hitarashi.multibox.core.model.media

import java.util.Locale

object PersonNameNormalizer {
    private val whitespaceRegex = Regex("\\s+")

    fun dedupe(names: List<String>): List<String> {
        if (names.isEmpty()) return emptyList()
        val chosenByKey = LinkedHashMap<String, String>()
        for (raw in names) {
            val cleaned = raw.replace(whitespaceRegex, " ").trim()
            if (cleaned.isBlank()) continue
            val tokens = cleaned
                .lowercase(Locale.ROOT)
                .replace(",", " ")
                .replace(".", " ")
                .split(whitespaceRegex)
                .filter { it.isNotBlank() }
                .sorted()
            if (tokens.isEmpty()) continue
            val key = tokens.joinToString(" ")
            val current = chosenByKey[key]
            if (current == null || preferenceScore(cleaned) > preferenceScore(current)) {
                chosenByKey[key] = cleaned
            }
        }
        return chosenByKey.values.toList()
    }

    private fun preferenceScore(name: String): Int {
        val hasLower = name.any { it.isLowerCase() }
        val hasUpper = name.any { it.isUpperCase() }
        val mixedCase = if (hasLower && hasUpper) 2 else 0
        val noComma = if (!name.contains(',')) 1 else 0
        return mixedCase + noComma
    }
}
