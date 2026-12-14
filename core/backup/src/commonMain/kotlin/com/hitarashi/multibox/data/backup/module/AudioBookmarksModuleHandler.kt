package com.hitarashi.multibox.data.backup.module

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.database.AudioBookmarkDao
import com.hitarashi.multibox.data.database.AudioBookmarkEntity
import com.hitarashi.multibox.data.database.backupSongIdOfRestoredBookmark
import com.hitarashi.multibox.data.database.restoredBookmarkSongId
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * Audio bookmarks, as an array of [AudioBookmarkEntity] (the shape every version reads).
 *
 * Bookmarks name their song by MediaStore id, which differs on another device and can be
 * reused for a different song after a rescan. So each bookmark also carries its song's library
 * metadata under [SONG], and restore points it at this library's id for that song; older
 * versions ignore the extra field. A backup without it is matched on the title and artist the
 * bookmark already stores. The stored artwork uri is device-specific too, so it is refreshed
 * from the matched song. A local song that can't be matched yet, because it is missing or the
 * library hasn't been scanned, gets a [restoredBookmarkSongId] rather than an id that may name
 * another song here.
 */
class AudioBookmarksModuleHandler(
    private val audioBookmarkDao: AudioBookmarkDao,
    private val songResolver: BackupSongResolver,
    json: Json
) : BackupModuleHandler {

    private val log = Logger.withTag(TAG)
    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.AUDIO_BOOKMARKS

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        val bookmarks = audioBookmarkDao.getAllBookmarksOnce()
        val metadata = songResolver.metadataFor(bookmarks.map { it.songId })
        val array = buildJsonArray {
            bookmarks.forEach { bookmark ->
                val baseObj = backupJson.encodeToJsonElement(bookmark).jsonObject
                val enriched = buildJsonObject {
                    baseObj.forEach { (key, value) -> put(key, value) }
                    metadata[bookmark.songId]?.let { put(SONG, backupJson.encodeToJsonElement(it)) }
                }
                add(enriched)
            }
        }
        backupJson.encodeToString(JsonArray.serializer(), array)
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        audioBookmarkDao.getAllBookmarksOnce().size
    }

    // Rollback restores this device's own rows, so its ids need no matching.
    override suspend fun snapshot(): String = withContext(platformIoDispatcher) {
        backupJson.encodeToString(audioBookmarkDao.getAllBookmarksOnce())
    }

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val entries = backupJson.parseToJsonElement(payload).jsonArray
            .mapNotNull { it as? JsonObject }
            .mapNotNull { parseEntry(it) }
        val library = songResolver.library()

        var unmatched = 0
        val remapped = entries.map { (bookmark, meta) ->
            // Nothing to tell its song by, so nothing to check its id against either.
            if (meta == null) return@map bookmark
            // A backup taken before a restored bookmark was matched still has its restored id.
            val backupSongId = backupSongIdOfRestoredBookmark(bookmark.songId) ?: bookmark.songId
            val resolvedId = library.resolve(backupSongId, meta)
            when {
                resolvedId != null -> bookmark.copy(songId = resolvedId)
                // A local song's id is MediaStore's, which differs on another device: here it may
                // name another song, or one a scan hasn't reached yet will be given it. Keep the
                // bookmark under an id no song has until its own is found; the bookmarks screen
                // matches it later. The stored artwork uri is the old device's, so it goes too.
                isMediaStoreId(backupSongId) -> {
                    unmatched++
                    bookmark.copy(songId = restoredBookmarkSongId(backupSongId), albumArtUri = null)
                }
                // A cloud song's id is derived from the server's, the same on every device.
                else -> bookmark
            }
        }
        if (unmatched > 0) {
            log.i { "Bookmark restore: $unmatched kept aside until their songs are found" }
        }

        val songs = songResolver.songsFor(remapped.map { it.songId })
        val withArtwork = remapped.map { bookmark ->
            val song = songs[bookmark.songId] ?: return@map bookmark
            bookmark.copy(albumArtUri = song.albumArtUriString)
        }
        audioBookmarkDao.replaceAll(withArtwork)
    }

    override suspend fun rollback(snapshot: String) = withContext(platformIoDispatcher) {
        val bookmarks: List<AudioBookmarkEntity> = backupJson.decodeFromString(snapshot)
        audioBookmarkDao.replaceAll(bookmarks)
    }

    private fun parseEntry(obj: JsonObject): Pair<AudioBookmarkEntity, BackupSongMetadata?>? {
        val exportedMeta = (obj[SONG] as? JsonObject)
            ?.let { songObj ->
                val title = (songObj["title"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull ?: return@let null
                val artist = (songObj["artist"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull ?: return@let null
                val album = (songObj["album"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull ?: ""
                val duration = (songObj["duration"] as? JsonPrimitive)?.longOrNull ?: 0L
                BackupSongMetadata(title = title, artist = artist, album = album, duration = duration)
            }
        val cleaned = JsonObject(obj.filterKeys { it != SONG })
        val raw = runCatching { backupJson.decodeFromJsonElement<AudioBookmarkEntity>(cleaned) }.getOrNull() ?: return null
        val songId = raw.songId.trim().ifEmpty { return null }

        val bookmark = raw.copy(
            songId = songId,
            timestampMs = raw.timestampMs.coerceAtLeast(0L)
        )
        val meta = exportedMeta
            ?: BackupSongMetadata(bookmark.songTitle, bookmark.artistName, album = "", duration = 0L)
                .takeIf { bookmark.songTitle.isNotBlank() }
        return bookmark to meta
    }

    private companion object {
        const val TAG = "AudioBookmarksBackup"
        const val SONG = "song"

        /** Local songs are keyed by MediaStore id, a positive number. */
        fun isMediaStoreId(songId: String): Boolean = (songId.toLongOrNull() ?: 0L) > 0L
    }
}
