package com.hitarashi.multibox.presentation.viewmodel

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import co.touchlab.kermit.Logger
import com.hitarashi.multibox.R
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.playlist.M3uManager
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel.Companion.sanitizeFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class AndroidPlaylistPlatformGateway(
    private val context: Context,
    private val m3uManager: M3uManager
) : PlaylistPlatformGateway {

    private val log = Logger.withTag("PlaylistViewModel")

    override suspend fun saveCoverImage(
        imageUri: String,
        uniqueId: String,
        cropScale: Float,
        cropPanX: Float,
        cropPanY: Float
    ): String? = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(imageUri)
            val originalBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = when {
                    uri.scheme == "content" -> ImageDecoder.createSource(context.contentResolver, uri)
                    uri.scheme == "file" || uri.path?.startsWith("/") == true ->
                        ImageDecoder.createSource(File(uri.path ?: ""))
                    else -> ImageDecoder.createSource(context.contentResolver, uri)
                }
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                @Suppress("DEPRECATION")
                if (uri.scheme == "content") {
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                } else {
                    android.graphics.BitmapFactory.decodeFile(uri.path)
                }
            }

            if (originalBitmap == null) return@withContext null

            val targetSize = 1024
            val targetBitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(targetBitmap)

            val bitmapWidth = originalBitmap.width.toFloat()
            val bitmapHeight = originalBitmap.height.toFloat()
            val bitmapRatio = bitmapWidth / bitmapHeight

            val (baseWidth, baseHeight) = if (bitmapRatio > 1f) {
                targetSize * bitmapRatio to targetSize.toFloat()
            } else {
                targetSize.toFloat() to targetSize / bitmapRatio
            }

            val scaledWidth = baseWidth * cropScale
            val scaledHeight = baseHeight * cropScale
            val panPxX = cropPanX * targetSize
            val panPxY = cropPanY * targetSize
            val dx = (targetSize - scaledWidth) / 2f + panPxX
            val dy = (targetSize - scaledHeight) / 2f + panPxY

            val matrix = android.graphics.Matrix()
            matrix.postScale(scaledWidth / bitmapWidth, scaledHeight / bitmapHeight)
            matrix.postTranslate(dx, dy)
            canvas.drawBitmap(originalBitmap, matrix, null)

            val file = File(context.filesDir, "playlist_cover_$uniqueId.jpg")
            FileOutputStream(file).use { out ->
                targetBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            if (originalBitmap != targetBitmap) originalBitmap.recycle()

            file.absolutePath
        } catch (e: Exception) {
            log.e(e) { "Failed to save playlist cover image" }
            null
        }
    }

    override fun deleteManagedCoverImage(path: String) {
        if (path.contains("playlist_cover_")) {
            runCatching { File(path).delete() }
        }
    }

    override suspend fun parseM3u(uri: String): Pair<String, List<String>> =
        m3uManager.parseM3u(Uri.parse(uri))

    override suspend fun exportM3u(playlist: Playlist, songs: List<Song>, uri: String) {
        val m3uContent = m3uManager.generateM3u(playlist, songs)
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(Uri.parse(uri))?.use { outputStream ->
                OutputStreamWriter(outputStream).use { writer ->
                    writer.write(m3uContent)
                }
            }
        }
    }

    override suspend fun exportPlaylistsAsM3u(playlistsWithSongs: List<Pair<Playlist, List<Song>>>) {
        try {
            val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            if (!musicDir.exists()) {
                musicDir.mkdirs()
            }
            val exportDir = File(musicDir, "Multibox Exports")
            if (!exportDir.exists()) {
                exportDir.mkdirs()
            }
            if (playlistsWithSongs.isEmpty()) {
                log.w { "No playlists found to export" }
                showMessage(context.getString(R.string.playlist_none_to_export))
                return
            }

            playlistsWithSongs.forEach { (playlist, songs) ->
                val m3uContent = m3uManager.generateM3u(playlist, songs)
                val baseName = sanitizeFileName(playlist.name)
                var file = File(exportDir, "$baseName.m3u")
                var counter = 1
                while (file.exists()) {
                    file = File(exportDir, "${baseName}_$counter.m3u")
                    counter++
                }
                file.writeText(m3uContent)
                log.d { "Exported playlist '${playlist.name}' to ${file.absolutePath}" }
            }

            val count = playlistsWithSongs.size
            val folderLabel = context.getString(R.string.playlist_export_folder_display)
            val exportedMsg = context.resources.getQuantityString(
                R.plurals.exported_playlists_message,
                count,
                count,
                folderLabel
            )
            showMessage(exportedMsg)
        } catch (e: Exception) {
            log.e(e) { "Error exporting playlists" }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    context.getString(R.string.playlist_export_failed, e.message ?: ""),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override suspend fun showMessage(message: String) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun shareSelectedPlaylistsAsZip(
        playlistsWithSongs: List<Pair<Playlist, List<Song>>>,
        activity: Activity?
    ) {
        if (activity == null) {
            log.w { "Activity is null, cannot share" }
            return
        }
        try {
            if (playlistsWithSongs.isEmpty()) {
                log.w { "No playlists found to share" }
                showMessage(context.getString(R.string.playlist_none_to_share))
                return
            }

            val shareFile: File
            val shareMimeType: String

            if (playlistsWithSongs.size == 1) {
                val (playlist, songs) = playlistsWithSongs.first()
                val m3uContent = m3uManager.generateM3u(playlist, songs)
                val shareFileName = "${sanitizeFileName(playlist.name)}.m3u"
                shareFile = File(context.cacheDir, shareFileName)
                withContext(Dispatchers.IO) { shareFile.writeText(m3uContent) }
                shareMimeType = "audio/mpegurl"
            } else {
                val firstPlaylistName = sanitizeFileName(playlistsWithSongs.first().first.name)
                val zipFileName = "Playlists_${firstPlaylistName}_and_${playlistsWithSongs.size - 1}_more.zip"
                shareFile = File(context.cacheDir, zipFileName)
                withContext(Dispatchers.IO) {
                    ZipOutputStream(FileOutputStream(shareFile)).use { zipOut ->
                        val usedNames = mutableSetOf<String>()
                        playlistsWithSongs.forEach { (playlist, songs) ->
                            val m3uContent = m3uManager.generateM3u(playlist, songs)
                            val baseName = sanitizeFileName(playlist.name)
                            var entryName = "$baseName.m3u"
                            var counter = 1
                            while (usedNames.contains(entryName)) {
                                entryName = "${baseName}_$counter.m3u"
                                counter++
                            }
                            usedNames.add(entryName)
                            zipOut.putNextEntry(ZipEntry(entryName))
                            zipOut.write(m3uContent.toByteArray())
                            zipOut.closeEntry()
                        }
                    }
                }
                shareMimeType = "application/zip"
            }

            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                shareFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = shareMimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(
                Intent.createChooser(shareIntent, context.getString(R.string.playlist_share_chooser_title))
            )
            val n = playlistsWithSongs.size
            val sharingMsg = context.resources.getQuantityString(R.plurals.sharing_playlists_message, n, n)
            showMessage(sharingMsg)
        } catch (e: Exception) {
            log.e(e) { "Error sharing playlists" }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    context.getString(R.string.playlist_share_failed, e.message ?: ""),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
