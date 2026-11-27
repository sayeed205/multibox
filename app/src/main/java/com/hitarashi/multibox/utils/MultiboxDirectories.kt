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
    const val COMICS_DIR_NAME = "Comics"

    const val RELATIVE_ROOT_SEGMENT = "Download/Multibox"
    const val RELATIVE_MUSIC_SEGMENT = "Download/Multibox/Music"
    const val RELATIVE_MOVIES_SEGMENT = "Download/Multibox/Movies"
    const val RELATIVE_COMICS_SEGMENT = "Download/Multibox/Comics"

    fun rootDirectory(): File {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(downloads, ROOT_DIR_NAME)
    }

    fun musicDirectory(): File = File(rootDirectory(), MUSIC_DIR_NAME)

    fun moviesDirectory(): File = File(rootDirectory(), MOVIES_DIR_NAME)

    fun comicsDirectory(): File = File(rootDirectory(), COMICS_DIR_NAME)

    fun ensureAllDirectories(): List<File> {
        val dirs = listOf(rootDirectory(), musicDirectory(), moviesDirectory(), comicsDirectory())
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
}
