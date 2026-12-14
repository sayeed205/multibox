package com.hitarashi.multibox.data.readings

internal data class CbzArchiveEntry(
    val name: String,
    val isDirectory: Boolean
)

internal expect fun inspectCbzEntries(archivePath: String): List<CbzArchiveEntry>

internal expect fun readCbzEntryText(archivePath: String, entryName: String): String?

internal expect fun extractCbzEntries(
    archivePath: String,
    entryNamesToOutPaths: List<Pair<String, String>>
)
