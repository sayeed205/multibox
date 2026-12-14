package com.hitarashi.multibox.data.readings

import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM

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
    val pagePaths: List<String>,
    val infoXml: ParsedReadingXmlInfo?
)

/**
 * High-speed reader helper for uncompressed/compressed `.cbz` / `.zip` reading archives:
 * - Natural alphanumeric page sorting (`2.jpg` before `10.jpg`)
 * - Optional `Info.xml` / `ComicInfo.xml` parsing
 * - Idempotent extraction to `<pagesCacheRootDir>/<hash>/` for smooth Coil & pager rendering
 */
object CbzArchiveHelper {
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif")
    private val XML_LEAF_TAG_REGEX = Regex(
        pattern = "<([A-Za-z0-9_:-]+)(?:\\s[^>]*)?>([^<]*)</\\1>",
        options = setOf(RegexOption.DOT_MATCHES_ALL)
    )

    fun defaultPagesCacheRootDir(): String =
        FileSystem.SYSTEM_TEMPORARY_DIRECTORY.resolve("readings_pages").toString()

    suspend fun extractChapterPages(
        pagesCacheRootDir: String = defaultPagesCacheRootDir(),
        archivePath: String,
        chapterKey: String
    ): Result<ExtractedChapterPages> = withContext(platformIoDispatcher) {
        runCatching {
            val fs = FileSystem.SYSTEM
            val archiveOkioPath = archivePath.toPath()
            val metadata = fs.metadataOrNull(archiveOkioPath)
            require(metadata != null && metadata.isRegularFile) {
                "Archive file not found: $archivePath"
            }
            val size = metadata.size ?: 0L
            val mtime = metadata.lastModifiedAtMillis ?: 0L
            val keyHash = sha256Short("$chapterKey|$size|$mtime")
            val targetDir = pagesCacheRootDir.toPath().resolve(keyHash)
            val marker = targetDir.resolve(".complete")

            val entries = inspectCbzEntries(archivePath)
            val xmlEntry = entries.firstOrNull { entry ->
                !entry.isDirectory &&
                    (entry.name.equals("Info.xml", ignoreCase = true) ||
                        entry.name.endsWith("/Info.xml", ignoreCase = true) ||
                        entry.name.equals("ComicInfo.xml", ignoreCase = true) ||
                        entry.name.endsWith("/ComicInfo.xml", ignoreCase = true))
            }
            val parsedXml = xmlEntry?.let { entry ->
                readCbzEntryText(archivePath, entry.name)?.let(::parseInfoXml)
            }

            if (fs.exists(marker)) {
                val cachedImages = fs.listOrNull(targetDir)
                    .orEmpty()
                    .filter { path ->
                        fs.metadataOrNull(path)?.isRegularFile == true && isImageName(path.name)
                    }
                    .sortedWith { a, b -> naturalCompare(a.name, b.name) }
                if (cachedImages.isNotEmpty()) {
                    return@runCatching ExtractedChapterPages(
                        pagePaths = cachedImages.map(Path::toString),
                        infoXml = parsedXml
                    )
                }
            }

            fs.createDirectories(targetDir)
            val imageEntries = entries
                .filter { !it.isDirectory && !it.name.startsWith("__MACOSX/") && isImageName(it.name) }
                .sortedWith { a, b -> naturalCompare(a.name, b.name) }

            require(imageEntries.isNotEmpty()) {
                "No image pages found inside ${archiveOkioPath.name}"
            }

            val entryToOutPath = imageEntries.mapIndexed { idx, entry ->
                val ext = entry.name.substringAfterLast('.', "jpg").lowercase()
                val fileName = "${(idx + 1).toString().padStart(4, '0')}.$ext"
                entry.name to targetDir.resolve(fileName).toString()
            }
            extractCbzEntries(archivePath, entryToOutPath)
            val outPaths = entryToOutPath.map { it.second }
            fs.write(marker) {
                writeUtf8("ok:${outPaths.size}")
            }
            ExtractedChapterPages(pagePaths = outPaths, infoXml = parsedXml)
        }
    }

    fun inspectPageCountAndInfo(archivePath: String): Pair<Int, ParsedReadingXmlInfo?>? =
        runCatching {
            val fs = FileSystem.SYSTEM
            val metadata = fs.metadataOrNull(archivePath.toPath()) ?: return null
            if (!metadata.isRegularFile) return null
            val entries = inspectCbzEntries(archivePath)
            val count = entries.count { !it.isDirectory && !it.name.startsWith("__MACOSX/") && isImageName(it.name) }
            val xmlEntry = entries.firstOrNull { entry ->
                !entry.isDirectory &&
                    (entry.name.equals("Info.xml", ignoreCase = true) ||
                        entry.name.endsWith("/Info.xml", ignoreCase = true) ||
                        entry.name.equals("ComicInfo.xml", ignoreCase = true) ||
                        entry.name.endsWith("/ComicInfo.xml", ignoreCase = true))
            }
            val info = xmlEntry?.let { entry ->
                readCbzEntryText(archivePath, entry.name)?.let(::parseInfoXml)
            }
            count to info
        }.getOrNull()

    fun pruneCache(
        pagesCacheRootDir: String = defaultPagesCacheRootDir(),
        keepMaxDirs: Int = 12
    ) {
        runCatching {
            val fs = FileSystem.SYSTEM
            val root = pagesCacheRootDir.toPath()
            if (!fs.exists(root)) return
            val dirs = fs.listOrNull(root)
                .orEmpty()
                .filter { path -> fs.metadataOrNull(path)?.isDirectory == true }
            if (dirs.size <= keepMaxDirs) return
            dirs.sortedByDescending { path -> fs.metadataOrNull(path)?.lastModifiedAtMillis ?: 0L }
                .drop(keepMaxDirs)
                .forEach { dir -> fs.deleteRecursively(dir) }
        }
    }

    internal fun parseInfoXml(xmlText: String): ParsedReadingXmlInfo? =
        runCatching {
            val values = HashMap<String, String>()
            XML_LEAF_TAG_REGEX.findAll(xmlText).forEach { match ->
                val tag = match.groupValues[1].lowercase()
                val text = decodeXmlEntities(match.groupValues[2]).trim()
                if (tag.isNotBlank() && text.isNotBlank()) {
                    values[tag] = text
                }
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

    private fun decodeXmlEntities(raw: String): String =
        raw.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")

    private fun isImageName(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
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
        input.encodeUtf8().sha256().hex().take(24)
}
