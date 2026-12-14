package com.hitarashi.multibox.shared.ui.screens.settings

import androidx.compose.runtime.Immutable

enum class LicenseCategory { CONTRIBUTORS, LIBRARIES, FONTS, DATA }

@Immutable
data class LicenseNotice(
    val id: String,
    val name: String,
    val source: String,
    val licenseName: String,
    val section: String,
    val category: LicenseCategory,
)

internal const val ContributorsNoticeAssetPath = "licenses/PIXELPLAYER_CONTRIBUTORS.txt"

private val TableSeparatorCell = Regex("^:?-{3,}:?$")

internal fun parseThirdPartyNotices(markdown: String): List<LicenseNotice> {
    val notices = mutableListOf<LicenseNotice>()
    var section = ""
    var inTable = false

    for (rawLine in markdown.lineSequence()) {
        val line = rawLine.trim()
        if (!line.startsWith("|")) {
            inTable = false
            when {
                line.startsWith("##") -> section = line.trimStart('#').trim()
                line.endsWith(":") && !line.startsWith("#") && line.length <= 60 ->
                    section = line.removeSuffix(":").trim()
            }
            continue
        }

        val cells = line.trim('|').split('|').map { it.replace("`", "").trim() }
        if (cells.all { TableSeparatorCell.matches(it) }) continue
        if (!inTable) {
            inTable = true
            continue
        }
        if (cells.size < 2 || cells.first().isBlank()) continue

        val licenseCell = cells.last()
        val licenseName = licenseCell.substringBefore(", ").trim()
        val licenseEvidence = licenseCell.substringAfter(", ", "").trim()
        val source = (cells.subList(1, cells.lastIndex) + licenseEvidence)
            .filter { it.isNotBlank() }
            .joinToString(" · ")

        notices += LicenseNotice(
            id = "notice_${notices.size}",
            name = cells.first(),
            source = source,
            licenseName = licenseName,
            section = section,
            category = categoryForSection(section),
        )
    }
    return notices
}

private fun categoryForSection(section: String): LicenseCategory {
    val normalized = section.lowercase()
    return when {
        "contributor" in normalized -> LicenseCategory.CONTRIBUTORS
        "font" in normalized -> LicenseCategory.FONTS
        "data" in normalized -> LicenseCategory.DATA
        else -> LicenseCategory.LIBRARIES
    }
}

internal fun LicenseNotice.matchesQuery(query: String): Boolean {
    if (query.isBlank()) return true
    val needle = query.trim()
    return name.contains(needle, ignoreCase = true) ||
        source.contains(needle, ignoreCase = true) ||
        licenseName.contains(needle, ignoreCase = true)
}

internal fun LicenseNotice.usesOpenFontLicense(): Boolean =
    licenseName.contains("Open Font License", ignoreCase = true) ||
        licenseName.contains("OFL", ignoreCase = true)

internal fun LicenseNotice.licenseTextAssetPath(): String? {
    val license = licenseName.lowercase()
    if (category == LicenseCategory.CONTRIBUTORS && "mit" in license) return ContributorsNoticeAssetPath
    val fileName = when {
        "lgpl" in license -> "LGPL-2.1.txt"
        "gpl" in license -> "GPL-3.0.txt"
        "apache" in license -> "Apache-2.0.txt"
        "mit" in license -> "MIT.txt"
        "bsd" in license -> "BSD-3-Clause.txt"
        "cc0" in license -> "CC0-1.0.txt"
        "jdom" in license -> "JDOM.txt"
        usesOpenFontLicense() -> "OFL-1.1.txt"
        else -> null
    }
    return fileName?.let { "licenses/texts/$it" }
}

private val BlankLines = Regex("\\n\\s*\\n")
private val LineBreakWithIndent = Regex("\\s*\\n\\s*")

internal fun reflowLicenseText(text: String): String =
    text.trim()
        .split(BlankLines)
        .map { paragraph -> paragraph.trim().replace(LineBreakWithIndent, " ") }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")
