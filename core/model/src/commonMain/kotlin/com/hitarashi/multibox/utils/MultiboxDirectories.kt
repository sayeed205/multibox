package com.hitarashi.multibox.utils

import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM

internal expect fun multiboxDownloadsRootPath(): String

/**
 * Canonical Multibox-owned user storage layout under `Download/Multibox/`.
 * Keeping media discovery scoped here avoids ingesting unrelated files into the Multibox library.
 */
object MultiboxDirectories {
    const val ROOT_DIR_NAME = "Multibox"
    const val MUSIC_DIR_NAME = "Music"
    const val MOVIES_DIR_NAME = "Movies"
    const val SHOWS_DIR_NAME = "Shows"
    const val ANIME_DIR_NAME = "Anime"
    const val READINGS_DIR_NAME = "Readings"

    const val RELATIVE_ROOT_SEGMENT = "Download/Multibox"
    const val RELATIVE_MUSIC_SEGMENT = "Download/Multibox/Music"
    const val RELATIVE_MOVIES_SEGMENT = "Download/Multibox/Movies"
    const val RELATIVE_SHOWS_SEGMENT = "Download/Multibox/Shows"
    const val RELATIVE_ANIME_SEGMENT = "Download/Multibox/Anime"
    const val RELATIVE_READINGS_SEGMENT = "Download/Multibox/Readings"

    fun rootDirectoryPath(): String = "${multiboxDownloadsRootPath().trimEnd('/', '\\')}/$ROOT_DIR_NAME"

    fun musicDirectoryPath(): String = "${rootDirectoryPath()}/$MUSIC_DIR_NAME"

    fun moviesDirectoryPath(): String = "${rootDirectoryPath()}/$MOVIES_DIR_NAME"

    fun showsDirectoryPath(): String = "${rootDirectoryPath()}/$SHOWS_DIR_NAME"

    fun animeDirectoryPath(): String = "${rootDirectoryPath()}/$ANIME_DIR_NAME"

    fun readingsDirectoryPath(): String = "${rootDirectoryPath()}/$READINGS_DIR_NAME"

    fun ensureAllDirectoryPaths(): List<String> {
        val dirs = listOf(
            rootDirectoryPath(),
            musicDirectoryPath(),
            moviesDirectoryPath(),
            showsDirectoryPath(),
            animeDirectoryPath(),
            readingsDirectoryPath()
        )
        val fs = FileSystem.SYSTEM
        dirs.forEach { dir ->
            runCatching { fs.createDirectories(dir.toPath()) }
        }
        return dirs
    }

    fun isInsideMultiboxRoot(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val normalized = path.replace('\\', '/').lowercase()
        val rootNormalized = runCatching { rootDirectoryPath() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() && it != "/$ROOT_DIR_NAME" }
            ?.replace('\\', '/')
            ?.lowercase()
            ?.trimEnd('/')
        return (rootNormalized != null && (normalized.startsWith("$rootNormalized/") || normalized == rootNormalized)) ||
            normalized.contains("/download/multibox/") ||
            normalized.endsWith("/download/multibox")
    }

    fun offlineMusicTrackPath(
        artist: String,
        album: String,
        title: String,
        codecLabel: String,
        originalFileName: String,
        mimeType: String?,
        musicDirPath: String = musicDirectoryPath()
    ): String {
        val safeArtist = sanitizePathSegment(artist.ifBlank { "Telegram Music" })
        val safeAlbum = sanitizePathSegment(album.ifBlank { "Singles" })
        val safeTitle = sanitizePathSegment(title.ifBlank { "Track" })
        val safeCodec = sanitizePathSegment(codecLabel.ifBlank { "Audio" })
        val ext = resolveAudioExtension(originalFileName, mimeType)
        return "${musicDirPath.trimEnd('/', '\\')}/$safeArtist/$safeAlbum/$safeTitle [$safeCodec].$ext"
    }

    fun offlineVideoStreamPath(
        mediaType: String,
        title: String,
        seasonNumber: Int,
        episodeNumber: Int,
        kind: String,
        lang: String?,
        originalFileName: String,
        mimeType: String?
    ): String {
        val baseDir = when (mediaType.lowercase()) {
            "anime" -> animeDirectoryPath()
            "show", "series" -> showsDirectoryPath()
            else -> moviesDirectoryPath()
        }
        val safeTitle = sanitizePathSegment(title.ifBlank { "Video" })
        val targetDir = if (seasonNumber > 0 || episodeNumber > 0) {
            "$baseDir/$safeTitle/Season ${seasonNumber.coerceAtLeast(0)}"
        } else {
            "$baseDir/$safeTitle"
        }
        val epPrefix = if (seasonNumber > 0 || episodeNumber > 0) {
            val s = seasonNumber.coerceAtLeast(0).toString().padStart(2, '0')
            val e = episodeNumber.coerceAtLeast(0).toString().padStart(2, '0')
            "S${s}E${e} "
        } else {
            ""
        }
        val langTag = lang?.trim()?.takeIf { it.isNotEmpty() }?.let { " [${it.uppercase()}]" }.orEmpty()
        val kindTag = if (kind != "video") " ($kind)" else ""
        val rawBase = originalFileName.substringBeforeLast('.').ifBlank { safeTitle }
        val ext = resolveVideoExtension(originalFileName, mimeType, kind)
        val fileName = sanitizePathSegment("$epPrefix$rawBase$kindTag$langTag")
        return "$targetDir/$fileName.$ext"
    }

    fun deleteManagedAudioFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val fs = FileSystem.SYSTEM
        val filePath = path.toPath()
        if (!isInsideMultiboxRoot(filePath.toString())) return false
        val deleted = !fs.exists(filePath) || runCatching {
            fs.delete(filePath)
            true
        }.getOrDefault(false)
        val albumDir = filePath.parent
        if (albumDir != null && fs.exists(albumDir) && fs.listOrNull(albumDir).orEmpty().isEmpty()) {
            runCatching { fs.delete(albumDir) }
            val artistDir = albumDir.parent
            if (artistDir != null &&
                artistDir.name != MUSIC_DIR_NAME &&
                fs.exists(artistDir) &&
                fs.listOrNull(artistDir).orEmpty().isEmpty()
            ) {
                runCatching { fs.delete(artistDir) }
            }
        }
        return deleted
    }

    fun deleteManagedVideoFile(path: String?): Boolean = deleteManagedAudioFile(path)

    private fun sanitizePathSegment(raw: String): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
        return cleaned.ifBlank { "Unknown" }.take(96)
    }

    private fun resolveAudioExtension(originalFileName: String, mimeType: String?): String {
        val rawExt = originalFileName
            .substringAfterLast('.', "")
            .lowercase()
            .takeIf { it in setOf("m4a", "alac", "aac", "ec3", "eac3", "flac", "mp3", "wav", "ogg", "opus") }
        if (rawExt != null) return rawExt
        return when (mimeType?.trim()?.lowercase()) {
            "audio/eac3", "audio/e-ac-3" -> "ec3"
            "audio/flac" -> "flac"
            "audio/mpeg" -> "mp3"
            "audio/aac", "audio/x-aac" -> "aac"
            else -> "m4a"
        }
    }

    private fun resolveVideoExtension(originalFileName: String, mimeType: String?, kind: String): String {
        val rawExt = originalFileName
            .substringAfterLast('.', "")
            .lowercase()
            .takeIf { it in setOf("mkv", "mp4", "webm", "avi", "mov", "m4v", "mka", "aac", "ac3", "eac3", "opus", "srt", "ass", "ssa", "vtt", "ttf", "otf") }
        if (rawExt != null) return rawExt
        return when (kind) {
            "sub" -> "srt"
            "audio" -> "mka"
            "font" -> "ttf"
            else -> when (mimeType?.trim()?.lowercase()) {
                "video/webm" -> "webm"
                "video/mp4" -> "mp4"
                else -> "mkv"
            }
        }
    }
}
