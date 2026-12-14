package com.hitarashi.multibox.data.image

import coil3.ImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.hitarashi.multibox.utils.AlbumArtUtils
import com.hitarashi.multibox.utils.LocalArtworkUri
import okio.FileSystem
import okio.Path.Companion.toPath

class LocalArtworkCoil3Fetcher(
    private val uri: Uri,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val songId = LocalArtworkUri.parseSongId(uri.toString()) ?: return null
        val cachedFile = AlbumArtUtils.ensureAlbumArtCachedFile(
            appContext = options.context,
            songId = songId
        ) ?: return null

        return SourceFetchResult(
            source = ImageSource(
                file = cachedFile.absolutePath.toPath(),
                fileSystem = FileSystem.SYSTEM
            ),
            mimeType = null,
            dataSource = DataSource.DISK
        )
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            return if (LocalArtworkUri.isLocalArtworkUri(data.toString())) {
                LocalArtworkCoil3Fetcher(data, options)
            } else {
                null
            }
        }
    }
}
