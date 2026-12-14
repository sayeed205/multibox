package com.hitarashi.multibox.data.backup.module

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.backup.model.ArtistImageBackupEntry
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlin.io.encoding.Base64
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM

class ArtistImagesModuleHandler(
    private val artistImagesDirPath: String,
    private val musicDao: MusicDao,
    json: Json
) : BackupModuleHandler {

    private val log = Logger.withTag(TAG)
    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.ARTIST_IMAGES

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        val artists = musicDao.getAllArtistsListRaw()
        val entries = artists
            .mapNotNull { artist ->
                val imageUrl = artist.imageUrl?.takeIf { it.isNotBlank() }
                val customImageBase64 = artist.customImageUri
                    ?.takeIf { it.isNotBlank() }
                    ?.let { readFileAsBase64(it) }
                if (imageUrl == null && customImageBase64 == null) return@mapNotNull null
                ArtistImageBackupEntry(
                    artistName = artist.name,
                    imageUrl = imageUrl ?: "",
                    customImageBase64 = customImageBase64
                )
            }
        backupJson.encodeToString(entries)
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        musicDao.getAllArtistsListRaw().count {
            !it.imageUrl.isNullOrEmpty() || !it.customImageUri.isNullOrEmpty()
        }
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val entries: List<ArtistImageBackupEntry> = backupJson.decodeFromString(payload)
        val fs = FileSystem.SYSTEM
        val baseDir = artistImagesDirPath.trimEnd('/', '\\')
        fs.createDirectories(baseDir.toPath())
        entries.forEach { entry ->
            val artistId = musicDao.getArtistIdByName(entry.artistName) ?: return@forEach
            if (entry.imageUrl.isNotBlank()) {
                musicDao.updateArtistImageUrl(artistId, entry.imageUrl)
            }
            val customBase64 = entry.customImageBase64
            if (customBase64 != null) {
                try {
                    val bytes = Base64.decode(customBase64)
                    val targetPath = "$baseDir/artist_art_${artistId}.jpg"
                    fs.write(targetPath.toPath()) { write(bytes) }
                    musicDao.updateArtistCustomImage(artistId, targetPath)
                } catch (e: Exception) {
                    log.w(e) { "Failed to restore custom image for artist: ${entry.artistName}" }
                }
            }
        }
    }

    /**
     * restore() is additive — it never writes blank values — so replaying the snapshot
     * through it cannot undo image data a failed restore wrote onto artists that had none
     * before. Rollback instead forces every artist back to exactly its snapshot state,
     * clearing URLs/custom images for artists absent from the snapshot.
     */
    override suspend fun rollback(snapshot: String): Unit = withContext(platformIoDispatcher) {
        val entries: List<ArtistImageBackupEntry> = backupJson.decodeFromString(snapshot)
        val snapshotByName = entries.associateBy { it.artistName }
        val fs = FileSystem.SYSTEM
        val baseDir = artistImagesDirPath.trimEnd('/', '\\')
        fs.createDirectories(baseDir.toPath())

        musicDao.getAllArtistsListRaw().forEach { artist ->
            val entry = snapshotByName[artist.name]
            musicDao.updateArtistImageUrl(artist.id, entry?.imageUrl.orEmpty())

            val targetPath = "$baseDir/artist_art_${artist.id}.jpg"
            val customBase64 = entry?.customImageBase64
            if (customBase64 != null) {
                try {
                    val bytes = Base64.decode(customBase64)
                    fs.write(targetPath.toPath()) { write(bytes) }
                    musicDao.updateArtistCustomImage(artist.id, targetPath)
                } catch (e: Exception) {
                    log.w(e) { "Failed to roll back custom image for artist: ${artist.name}" }
                }
            } else {
                runCatching { fs.delete(targetPath.toPath(), mustExist = false) }
                musicDao.updateArtistCustomImage(artist.id, null)
            }
        }
    }

    private fun readFileAsBase64(path: String): String? {
        return try {
            val fs = FileSystem.SYSTEM
            val filePath = path.toPath()
            val size = fs.metadataOrNull(filePath)?.size ?: 0L
            if (!fs.exists(filePath) || size == 0L) return null
            val bytes = fs.read(filePath) { readByteArray() }
            Base64.encode(bytes)
        } catch (e: Exception) {
            log.w(e) { "Failed to read artist image: $path" }
            null
        }
    }

    companion object {
        private const val TAG = "ArtistImagesHandler"
    }
}
