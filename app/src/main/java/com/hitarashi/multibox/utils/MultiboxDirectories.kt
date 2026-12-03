package com.hitarashi.multibox.utils

import android.os.Environment
import java.io.File

/**
 * Canonical Multibox-owned user storage layout under `Download/Multibox/`.
 * Keeping media discovery scoped here avoids ingesting unrelated phone ringtones, voice notes,
 * or camera recordings into the Multibox library.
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

    fun rootDirectory(): File {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(downloads, ROOT_DIR_NAME)
    }

    fun musicDirectory(): File = File(rootDirectory(), MUSIC_DIR_NAME)

    fun moviesDirectory(): File = File(rootDirectory(), MOVIES_DIR_NAME)

    fun showsDirectory(): File = File(rootDirectory(), SHOWS_DIR_NAME)

    fun animeDirectory(): File = File(rootDirectory(), ANIME_DIR_NAME)

    fun readingsDirectory(): File = File(rootDirectory(), READINGS_DIR_NAME)

    fun ensureAllDirectories(): List<File> {
        val dirs = listOf(
            rootDirectory(),
            musicDirectory(),
            moviesDirectory(),
            showsDirectory(),
            animeDirectory(),
            readingsDirectory()
        )
        dirs.forEach { dir ->
            runCatching { if (!dir.exists()) dir.mkdirs() }
        }
        return dirs
    }

    fun isInsideMultiboxRoot(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val normalized = path.replace('\\', '/').lowercase()
        return normalized.contains("/download/multibox/") || normalized.endsWith("/download/multibox")
    }

    /**
     * Resolves a clean destination path inside `Download/Multibox/Music/<Artist>/<Album>/<Track> [<Codec>].<ext>`
     * for offline Telegram track downloads.
     */
    fun offlineMusicTrackFile(
        artist: String,
        album: String,
        title: String,
        codecLabel: String,
        originalFileName: String,
        mimeType: String?,
        musicDir: File = musicDirectory()
    ): File {
        val safeArtist = sanitizePathSegment(artist.ifBlank { "Telegram Music" })
        val safeAlbum = sanitizePathSegment(album.ifBlank { "Singles" })
        val safeTitle = sanitizePathSegment(title.ifBlank { "Track" })
        val safeCodec = sanitizePathSegment(codecLabel.ifBlank { "Audio" })
        val ext = resolveAudioExtension(originalFileName, mimeType)
        val targetDir = File(File(musicDir, safeArtist), safeAlbum)
        return File(targetDir, "$safeTitle [$safeCodec].$ext")
    }

    /**
     * Deletes a file only when it lives inside the Multibox-managed directory tree (`Download/Multibox/`),
     * then prunes empty `<Album>` and `<Artist>` folders underneath `Music/`.
     */
    fun deleteManagedAudioFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val file = File(path)
        if (!isInsideMultiboxRoot(file.absolutePath)) return false
        val deleted = !file.exists() || file.delete()
        val albumDir = file.parentFile
        if (albumDir != null && albumDir.exists() && albumDir.list()?.isEmpty() == true) {
            runCatching { albumDir.delete() }
            val artistDir = albumDir.parentFile
            if (artistDir != null &&
                artistDir.name != MUSIC_DIR_NAME &&
                artistDir.exists() &&
                artistDir.list()?.isEmpty() == true
            ) {
                runCatching { artistDir.delete() }
            }
        }
        return deleted
    }

    /**
     * Resolves a destination path inside `Download/Multibox/<Movies|Shows|Anime>/<Title>/...`
     * for offline Telegram video, audio, or subtitle stream downloads.
     */
    fun offlineVideoStreamFile(
        mediaType: String,
        title: String,
        seasonNumber: Int,
        episodeNumber: Int,
        kind: String,
        lang: String?,
        originalFileName: String,
        mimeType: String?
    ): File {
        val baseDir = when (mediaType.lowercase()) {
            "anime" -> animeDirectory()
            "show", "series" -> showsDirectory()
            else -> moviesDirectory()
        }
        val safeTitle = sanitizePathSegment(title.ifBlank { "Video" })
        val targetDir = if (seasonNumber > 0 || episodeNumber > 0) {
            File(File(baseDir, safeTitle), "Season ${seasonNumber.coerceAtLeast(0)}")
        } else {
            File(baseDir, safeTitle)
        }
        val epPrefix = if (seasonNumber > 0 || episodeNumber > 0) {
            "S%02dE%02d ".format(seasonNumber.coerceAtLeast(0), episodeNumber.coerceAtLeast(0))
        } else {
            ""
        }
        val langTag = lang?.trim()?.takeIf { it.isNotEmpty() }?.let { " [${it.uppercase()}]" }.orEmpty()
        val kindTag = if (kind != "video") " ($kind)" else ""
        val rawBase = originalFileName.substringBeforeLast('.').ifBlank { safeTitle }
        val ext = resolveVideoExtension(originalFileName, mimeType, kind)
        val fileName = sanitizePathSegment("$epPrefix$rawBase$kindTag$langTag")
        return File(targetDir, "$fileName.$ext")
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
