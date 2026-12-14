package com.hitarashi.multibox.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.core.graphics.scale
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.AlbumArtUtils
import com.hitarashi.multibox.utils.FolderArtistArtUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Resolves local folder artist portraits, user custom artist photos, and locally cached artist
 * image URLs from Room without external artist image scrapers.
 */
class ArtistImageRepository constructor(
    private val musicDao: MusicDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val context: Context
) : ArtistImageGateway {
    companion object {
        private const val TAG = "ArtistImageRepository"
        private const val CACHE_SIZE = 100
        private const val FOLDER_IMAGE_CACHE_SIZE = 4_096
        private const val MAX_ARTIST_DIRECTORIES = 64
        private const val MAX_CUSTOM_IMAGE_SOURCE_BYTES = 24L * 1024L * 1024L
        private const val MAX_CUSTOM_IMAGE_DIMENSION_PX = 16_384
        private const val MAX_CUSTOM_IMAGE_TOTAL_PIXELS = 80_000_000L
        private const val TARGET_CUSTOM_IMAGE_MAX_DIMENSION_PX = 2_048
        private const val TARGET_CUSTOM_IMAGE_MAX_PIXELS = 4_194_304L

        internal fun calculateCustomImageSampleSize(width: Int, height: Int): Int {
            var sampleSize = 1
            while (
                width / sampleSize > TARGET_CUSTOM_IMAGE_MAX_DIMENSION_PX ||
                height / sampleSize > TARGET_CUSTOM_IMAGE_MAX_DIMENSION_PX ||
                (width.toLong() / sampleSize) * (height.toLong() / sampleSize) > TARGET_CUSTOM_IMAGE_MAX_PIXELS
            ) {
                sampleSize = sampleSize shl 1
            }
            return sampleSize.coerceAtLeast(1)
        }
    }

    private val memoryCache = LruCache<String, String>(CACHE_SIZE)
    private data class FolderImageResult(val path: String?, val revision: Long)
    private val folderImageCache = LruCache<Long, FolderImageResult>(FOLDER_IMAGE_CACHE_SIZE)
    private val folderLookupMutex = Mutex()
    private val _folderArtworkRevision = MutableStateFlow(0L)
    override val folderArtworkRevision: StateFlow<Long> = _folderArtworkRevision.asStateFlow()

    /**
     * Resolves the artist image URL from an opted-in local folder portrait or any cached DB URL.
     */
    override suspend fun getArtistImageUrl(artistName: String, artistId: Long): String? {
        if (artistName.isBlank()) return null
        getFolderArtistImageUrl(artistId, artistName)?.let { return it }

        val normalizedName = artistName.trim().lowercase()
        memoryCache.get(normalizedName)?.let { return it }

        val dbCachedUrl = withContext(Dispatchers.IO) {
            val canonicalArtistId = musicDao.getArtistIdByNormalizedName(artistName) ?: artistId
            musicDao.getArtistImageUrl(canonicalArtistId)
                ?: musicDao.getArtistImageUrlByNormalizedName(artistName)
        }
        if (!dbCachedUrl.isNullOrEmpty()) {
            memoryCache.put(normalizedName, dbCachedUrl)
            return dbCachedUrl
        }
        return null
    }

    /**
     * Retained for callers that warm local folder artist portraits asynchronously.
     */
    override suspend fun prefetchArtistImages(artists: List<Pair<Long, String>>) {
        if (!isFolderArtworkEnabled()) return
        artists.forEach { (artistId, artistName) ->
            getFolderArtistImageUrl(artistId, artistName)
        }
    }

    /**
     * Clear all cached images and bump [folderArtworkRevision] for active observers.
     */
    fun clearCache() {
        memoryCache.evictAll()
        folderImageCache.evictAll()
        _folderArtworkRevision.update { it + 1 }
    }

    /**
     * Folder images are kept separate from persisted URLs and user overrides so disabling the
     * option immediately restores any existing image.
     */
    override suspend fun getFolderArtistImageUrl(artistId: Long, artistName: String): String? {
        if (artistName.isBlank() || !isFolderArtworkEnabled()) return null
        return withContext(Dispatchers.IO) {
            folderLookupMutex.withLock {
                if (!isFolderArtworkEnabled()) return@withLock null
                val revision = _folderArtworkRevision.value
                folderImageCache.get(artistId)?.takeIf { it.revision == revision }?.let { cached ->
                    if (cached.path == null || File(cached.path).let { it.isFile && it.canRead() }) {
                        return@withLock cached.path
                    }
                }
                val directories = musicDao.getLocalArtistDirectories(
                    artistId,
                    MAX_ARTIST_DIRECTORIES
                )
                val imagePath = FolderArtistArtUtils.findArtistImage(directories, artistName)?.absolutePath
                if (revision != _folderArtworkRevision.value || !isFolderArtworkEnabled()) {
                    return@withLock null
                }
                folderImageCache.put(artistId, FolderImageResult(imagePath, revision))
                imagePath
            }
        }
    }

    private suspend fun isFolderArtworkEnabled(): Boolean {
        return userPreferencesRepository.useFolderAlbumArtFlow.first() &&
            AlbumArtUtils.canReadImageFiles(context)
    }

    /**
     * Returns the effective image URL for an artist:
     * - If a custom (user-set) image exists in DB -> returns that path
     * - Otherwise prefers an opted-in folder portrait or cached DB image URL
     */
    override suspend fun getEffectiveArtistImageUrl(artistId: Long, artistName: String): String? {
        val customUri = withContext(Dispatchers.IO) { musicDao.getArtistCustomImage(artistId) }
        if (!customUri.isNullOrBlank()) return customUri
        return getArtistImageUrl(artistName, artistId)
    }

    override suspend fun setCustomArtistImageFromUri(artistId: Long, sourceUriString: String): String? =
        setCustomArtistImage(context, artistId, Uri.parse(sourceUriString))

    override suspend fun clearCustomArtistImage(artistId: Long) =
        clearCustomArtistImage(context, artistId)

    /**
     * Saves a user-selected image as the artist's custom image in internal storage.
     */
    suspend fun setCustomArtistImage(context: Context, artistId: Long, sourceUri: Uri): String? {
        return withContext(Dispatchers.IO) {
            try {
                val bitmap = decodeCustomArtistBitmap(context, sourceUri) ?: return@withContext null
                val scaledBitmap = scaleBitmapIfNeeded(bitmap)
                try {
                    val destFile = File(context.filesDir, "artist_art_${artistId}.jpg")
                    FileOutputStream(destFile).use { out ->
                        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }

                    val internalPath = destFile.absolutePath
                    musicDao.updateArtistCustomImage(artistId, internalPath)
                    Timber.tag(TAG).d("Custom artist image saved: $internalPath")
                    internalPath
                } finally {
                    if (scaledBitmap !== bitmap) {
                        bitmap.recycle()
                    }
                    scaledBitmap.recycle()
                }
            } catch (e: Exception) {
                Timber.tag(TAG).e("Failed to save custom artist image for id=$artistId: ${e.message}")
                null
            }
        }
    }

    private fun decodeCustomArtistBitmap(context: Context, sourceUri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(sourceUri)?.lowercase()
        if (mimeType != null && !mimeType.startsWith("image/")) {
            Timber.tag(TAG).w("Rejected custom artist image with unsupported MIME type: $mimeType")
            return null
        }

        runCatching { resolver.openAssetFileDescriptor(sourceUri, "r") }.getOrNull()?.use { descriptor ->
            val declaredLength = descriptor.length
            if (declaredLength > MAX_CUSTOM_IMAGE_SOURCE_BYTES) {
                Timber.tag(TAG)
                    .w("Rejected custom artist image larger than allowed source size: $declaredLength")
                return null
            }
        }

        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(sourceUri)?.use { inputStream ->
            BitmapFactory.decodeStream(inputStream, null, bounds)
        }

        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) {
            Timber.tag(TAG).w("Rejected custom artist image with invalid bounds: ${width}x${height}")
            return null
        }
        if (width > MAX_CUSTOM_IMAGE_DIMENSION_PX || height > MAX_CUSTOM_IMAGE_DIMENSION_PX) {
            Timber.tag(TAG).w("Rejected custom artist image with oversized bounds: ${width}x${height}")
            return null
        }
        if (width.toLong() * height.toLong() > MAX_CUSTOM_IMAGE_TOTAL_PIXELS) {
            Timber.tag(TAG).w("Rejected custom artist image with excessive pixel count: ${width}x${height}")
            return null
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateCustomImageSampleSize(width, height)
            inPreferredConfig = Bitmap.Config.RGB_565
        }

        return try {
            resolver.openInputStream(sourceUri)?.use { inputStream ->
                BitmapFactory.decodeStream(inputStream, null, decodeOptions)
            }
        } catch (oom: OutOfMemoryError) {
            Timber.tag(TAG).e(oom, "Failed to decode custom artist image due to OOM")
            null
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap): Bitmap {
        val longestEdge = max(bitmap.width, bitmap.height)
        if (longestEdge <= TARGET_CUSTOM_IMAGE_MAX_DIMENSION_PX) {
            return bitmap
        }

        val scale = TARGET_CUSTOM_IMAGE_MAX_DIMENSION_PX.toFloat() / longestEdge.toFloat()
        val scaledWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val scaledHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return bitmap.scale(scaledWidth, scaledHeight)
    }

    /**
     * Removes the user's custom artist image, reverting to any folder portrait or cached URL.
     */
    suspend fun clearCustomArtistImage(context: Context, artistId: Long) {
        withContext(Dispatchers.IO) {
            try {
                val destFile = File(context.filesDir, "artist_art_${artistId}.jpg")
                if (destFile.exists()) {
                    destFile.delete()
                    Timber.tag(TAG).d("Deleted custom artist image file: ${destFile.absolutePath}")
                }
                musicDao.updateArtistCustomImage(artistId, null)
            } catch (e: Exception) {
                Timber.tag(TAG)
                    .e("Failed to clear custom artist image for id=$artistId: ${e.message}")
            }
        }
    }
}
