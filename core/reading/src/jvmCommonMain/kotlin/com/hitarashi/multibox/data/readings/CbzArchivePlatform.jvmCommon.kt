package com.hitarashi.multibox.data.readings

import java.io.File
import java.util.zip.ZipFile

val ExtractedChapterPages.pageFiles: List<File>
    get() = pagePaths.map(::File)

internal actual fun inspectCbzEntries(archivePath: String): List<CbzArchiveEntry> {
    ZipFile(File(archivePath)).use { zip ->
        return zip.entries().asSequence()
            .map { CbzArchiveEntry(name = it.name, isDirectory = it.isDirectory) }
            .toList()
    }
}

internal actual fun readCbzEntryText(archivePath: String, entryName: String): String? {
    ZipFile(File(archivePath)).use { zip ->
        val entry = zip.getEntry(entryName) ?: return null
        return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}

internal actual fun extractCbzEntries(
    archivePath: String,
    entryNamesToOutPaths: List<Pair<String, String>>
) {
    ZipFile(File(archivePath)).use { zip ->
        entryNamesToOutPaths.forEach { (entryName, outPath) ->
            val entry = zip.getEntry(entryName) ?: error("Missing archive entry: $entryName")
            val outFile = File(outPath)
            outFile.parentFile?.mkdirs()
            zip.getInputStream(entry).use { input ->
                outFile.outputStream().buffered(64 * 1024).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
        }
    }
}
