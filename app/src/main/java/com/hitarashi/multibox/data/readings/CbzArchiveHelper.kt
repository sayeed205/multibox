package com.hitarashi.multibox.data.readings

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

data class ParsedReadingXmlInfo(
    val title: String? = null,
    val series: String? = null,
    val summary: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val publisher: String? = null,
    val genre: String? = null,
    val number: Float? = null,
    val volume: Float? = null,
    val pageCount: Int? = null,
    val languageIso: String? = null,
    val colorMode: String? = null,
    val direction: String? = null
)

data class ExtractedChapterPages(
    val pageFiles: List<File>,
    val infoXml: ParsedReadingXmlInfo?
)

/**
 * High-speed reader helper for uncompressed/compressed `.cbz` / `.zip` reading archives:
 * - Natural alphanumeric page sorting (`2.jpg` before `10.jpg`)
 * - Optional `Info.xml` parsing
 * - Idempotent extraction to `cacheDir/readings_pages/<hash>/` for smooth Coil & pager rendering
 */
object CbzArchiveHelper {
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif")

    suspend fun extractChapterPages(
        context: Context,
        archivePath: String,
        chapterKey: String
    ): Result<ExtractedChapterPages> = withContext(Dispatchers.IO) {
        runCatching {
            val archiveFile = File(archivePath)
            require(archiveFile.exists() && archiveFile.isFile) {
                "Archive file not found: $archivePath"
            }
            val keyHash = sha256Short("${chapterKey}|${archiveFile.length()}|${archiveFile.lastModified()}")
            val targetDir = File(File(context.cacheDir, "readings_pages"), keyHash)
            val marker = File(targetDir, ".complete")

            var parsedXml: ParsedReadingXmlInfo? = null
            ZipFile(archiveFile).use { zip ->
                val entries = zip.entries().asSequence().toList()
                val xmlEntry = entries.firstOrNull { entry ->
                    !entry.isDirectory &&
                        (entry.name.equals("Info.xml", ignoreCase = true) ||
                            entry.name.endsWith("/Info.xml", ignoreCase = true) ||
                            entry.name.equals("ComicInfo.xml", ignoreCase = true))
                }
                if (xmlEntry != null) {
                    parsedXml = zip.getInputStream(xmlEntry).use(::parseInfoXml)
                }

                if (marker.exists()) {
                    val cachedImages = targetDir.listFiles()
                        ?.filter { it.isFile && isImageName(it.name) }
                        ?.sortedWith { a, b -> naturalCompare(a.name, b.name) }
                        .orEmpty()
                    if (cachedImages.isNotEmpty()) {
                        return@runCatching ExtractedChapterPages(cachedImages, parsedXml)
                    }
                }

                targetDir.mkdirs()
                val imageEntries = entries
                    .filter { !it.isDirectory && !it.name.startsWith("__MACOSX/") && isImageName(it.name) }
                    .sortedWith { a, b -> naturalCompare(a.name, b.name) }

                require(imageEntries.isNotEmpty()) {
                    "No image pages found inside ${archiveFile.name}"
                }

                val outFiles = ArrayList<File>(imageEntries.size)
                imageEntries.forEachIndexed { idx, entry ->
                    val ext = entry.name.substringAfterLast('.', "jpg").lowercase(Locale.ROOT)
                    val outFile = File(targetDir, String.format(Locale.US, "%04d.%s", idx + 1, ext))
                    zip.getInputStream(entry).use { input ->
                        outFile.outputStream().buffered(64 * 1024).use { output ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    }
                    outFiles += outFile
                }
                marker.writeText("ok:${outFiles.size}")
                ExtractedChapterPages(outFiles, parsedXml)
            }
        }
    }

    fun inspectPageCountAndInfo(archivePath: String): Pair<Int, ParsedReadingXmlInfo?>? =
        runCatching {
            val archiveFile = File(archivePath)
            if (!archiveFile.exists() || !archiveFile.isFile) return null
            ZipFile(archiveFile).use { zip ->
                val entries = zip.entries().asSequence().toList()
                val count = entries.count { !it.isDirectory && !it.name.startsWith("__MACOSX/") && isImageName(it.name) }
                val xmlEntry = entries.firstOrNull { entry ->
                    !entry.isDirectory &&
                        (entry.name.equals("Info.xml", ignoreCase = true) ||
                            entry.name.equals("ComicInfo.xml", ignoreCase = true))
                }
                val info = xmlEntry?.let { zip.getInputStream(it).use(::parseInfoXml) }
                count to info
            }
        }.getOrNull()

    fun pruneCache(context: Context, keepMaxDirs: Int = 12) {
        runCatching {
            val root = File(context.cacheDir, "readings_pages")
            if (!root.exists()) return
            val dirs = root.listFiles()?.filter { it.isDirectory } ?: return
            if (dirs.size <= keepMaxDirs) return
            dirs.sortedByDescending { it.lastModified() }
                .drop(keepMaxDirs)
                .forEach { it.deleteRecursively() }
        }
    }

    internal fun parseInfoXml(stream: InputStream): ParsedReadingXmlInfo? =
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(stream, "UTF-8")
            val values = HashMap<String, String>()
            var currentTag: String? = null
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> currentTag = parser.name
                    XmlPullParser.TEXT -> {
                        val tag = currentTag
                        val text = parser.text?.trim()
                        if (!tag.isNullOrBlank() && !text.isNullOrBlank()) {
                            values[tag.lowercase(Locale.ROOT)] = text
                        }
                    }
                    XmlPullParser.END_TAG -> currentTag = null
                }
                eventType = parser.next()
            }
            ParsedReadingXmlInfo(
                title = values["title"],
                series = values["series"],
                summary = values["summary"],
                writer = values["writer"] ?: values["author"],
                penciller = values["penciller"] ?: values["artist"],
                publisher = values["publisher"],
                genre = values["genre"],
                number = values["number"]?.toFloatOrNull(),
                volume = values["volume"]?.toFloatOrNull(),
                pageCount = values["pagecount"]?.toIntOrNull(),
                languageIso = values["languageiso"] ?: values["lang"],
                colorMode = values["colormode"] ?: values["color"],
                direction = values["readingdirection"] ?: values["dir"]
            )
        }.getOrNull()

    private fun isImageName(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in IMAGE_EXTENSIONS
    }

    internal fun naturalCompare(a: String, b: String): Int {
        val na = a.substringAfterLast('/')
        val nb = b.substringAfterLast('/')
        var ia = 0
        var ib = 0
        while (ia < na.length && ib < nb.length) {
            val ca = na[ia]
            val cb = nb[ib]
            if (ca.isDigit() && cb.isDigit()) {
                var endA = ia
                while (endA < na.length && na[endA].isDigit()) endA++
                var endB = ib
                while (endB < nb.length && nb[endB].isDigit()) endB++
                val numA = na.substring(ia, endA).trimStart('0')
                val numB = nb.substring(ib, endB).trimStart('0')
                if (numA.length != numB.length) return numA.length.compareTo(numB.length)
                val cmp = numA.compareTo(numB)
                if (cmp != 0) return cmp
                ia = endA
                ib = endB
            } else {
                val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmp != 0) return cmp
                ia++
                ib++
            }
        }
        return na.length.compareTo(nb.length)
    }

    private fun sha256Short(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
}
