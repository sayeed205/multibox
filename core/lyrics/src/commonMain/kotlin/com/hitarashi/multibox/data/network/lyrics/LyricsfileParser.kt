package com.hitarashi.multibox.data.network.lyrics

import net.mamoe.yamlkt.Yaml
import net.mamoe.yamlkt.YamlElement
import net.mamoe.yamlkt.YamlList
import net.mamoe.yamlkt.YamlLiteral
import net.mamoe.yamlkt.YamlMap
import net.mamoe.yamlkt.YamlNull

/** Converts LRCLIB's open Lyricsfile YAML payload into the enhanced-LRC format we persist. */
object LyricsfileParser {
    private const val MAX_LYRICSFILE_CODE_POINTS = 1_000_000
    private const val MAX_LINES = 10_000
    private const val MAX_WORDS_PER_LINE = 2_000
    private const val MAX_NESTING_DEPTH = 20

    private val yaml = Yaml()

    fun toEnhancedLrc(rawLyricsfile: String?): String? {
        val source = rawLyricsfile?.takeIf { it.isNotBlank() } ?: return null
        if (source.length > MAX_LYRICSFILE_CODE_POINTS) return null

        val root = runCatching { yaml.decodeYamlFromString(source) }.getOrNull() as? YamlMap
            ?: return null
        if (exceedsDepth(root, 0)) return null

        // Lyricsfile is still a draft. Refuse unknown versions instead of silently
        // interpreting a future, potentially incompatible schema as version 1.0.
        if (root.scalar("version") != "1.0") return null
        val lines = (root.entry("lines") as? YamlList)
            ?.take(MAX_LINES)
            .orEmpty()

        return lines.mapNotNull(::parseLine)
            .takeIf { it.isNotEmpty() }
            ?.joinToString("\n")
    }

    private fun parseLine(rawLine: YamlElement?): String? {
        val line = rawLine as? YamlMap ?: return null
        val text = line.scalar("text")?.sanitizeLineText().orEmpty()
        val rawWords = (line.entry("words") as? YamlList)
            ?.take(MAX_WORDS_PER_LINE)
            .orEmpty()
        val words = rawWords.mapNotNull(::parseWord)
        val startMs = line.entry("start_ms").asMilliseconds()
            ?: words.firstOrNull()?.startMs
            ?: return null

        val content = if (words.isNotEmpty()) {
            buildWordSyncedContent(text, words)
        } else {
            text
        }
        if (content.isBlank()) return null
        return "[${formatTimestamp(startMs)}]$content"
    }

    /**
     * Lyricsfile's line text is canonical; word entries from some providers omit punctuation or
     * surrounding spaces. Place timing tags at the matching word positions in that canonical text
     * so enhanced-LRC playback keeps both timing and the exact visible lyric.
     */
    private fun buildWordSyncedContent(text: String, words: List<TimedWord>): String {
        if (text.isNotBlank()) {
            val aligned = StringBuilder()
            var cursor = 0
            var allWordsAligned = true
            for (word in words) {
                val token = word.text.sanitizeLineText().trim()
                if (token.isEmpty()) continue
                val position = text.indexOf(token, startIndex = cursor)
                if (position < cursor) {
                    allWordsAligned = false
                    break
                }
                aligned.append(text, cursor, position)
                aligned.append('<').append(formatTimestamp(word.startMs)).append('>')
                aligned.append(token)
                cursor = position + token.length
            }
            if (allWordsAligned && aligned.isNotEmpty()) {
                aligned.append(text, cursor, text.length)
                return aligned.toString()
            }
        }

        return words.joinToString(separator = "") { word ->
            "<${formatTimestamp(word.startMs)}>${word.text.sanitizeLineText()}"
        }
    }

    private fun parseWord(rawWord: YamlElement?): TimedWord? {
        val word = rawWord as? YamlMap ?: return null
        val text = word.scalar("text")?.takeIf { it.isNotEmpty() } ?: return null
        val startMs = word.entry("start_ms").asMilliseconds() ?: return null
        return TimedWord(startMs = startMs, text = text)
    }

    private fun YamlMap.entry(key: String): YamlElement? =
        entries.firstOrNull { (k, _) ->
            (k as? YamlLiteral)?.content == key
        }?.value

    private fun YamlMap.scalar(key: String): String? =
        entry(key)?.takeIf { it !is YamlNull }?.let { el ->
            (el as? YamlLiteral)?.content
        }

    private fun YamlElement?.asMilliseconds(): Int? {
        val raw = (this as? YamlLiteral)?.content?.trim() ?: return null
        val value = raw.toLongOrNull() ?: return null
        return value.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt()
    }

    private fun exceedsDepth(element: YamlElement?, depth: Int): Boolean {
        if (depth > MAX_NESTING_DEPTH) return true
        return when (element) {
            is YamlMap -> element.values.any { exceedsDepth(it, depth + 1) }
            is YamlList -> element.content.any { exceedsDepth(it, depth + 1) }
            else -> false
        }
    }

    private fun String.sanitizeLineText(): String =
        replace('\r', ' ').replace('\n', ' ')

    private fun formatTimestamp(timeMs: Int): String {
        val totalSeconds = timeMs / 1_000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val hundredths = (timeMs % 1_000) / 10
        return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}.${hundredths.toString().padStart(2, '0')}"
    }

    private data class TimedWord(
        val startMs: Int,
        val text: String,
    )
}
