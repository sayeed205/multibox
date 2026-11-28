package com.hitarashi.multibox.data.musicbrainz

import com.hitarashi.multibox.core.clients.MusicBrainzClient
import com.hitarashi.multibox.core.clients.MusicBrainzMatch
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.model.Song
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class MusicBrainzRepository @Inject constructor(
    private val client: MusicBrainzClient,
    private val musicDao: MusicDao
) {
    suspend fun search(song: Song): List<MusicBrainzMatch> = withContext(Dispatchers.IO) {
        client.searchRecording(
            title = song.title,
            artist = song.displayArtist,
            album = song.album,
            durationMs = song.duration.takeIf { it > 0L }
        )
    }

    suspend fun apply(song: Song, match: MusicBrainzMatch) = withContext(Dispatchers.IO) {
        val songId = song.id.toLongOrNull()
            ?: musicDao.getSongIdByContentUri(song.contentUriString)
            ?: error("Song is not present in the unified library")
        musicDao.applyMusicBrainzMatch(
            songId = songId,
            title = match.title,
            artist = match.artist,
            album = match.album,
            year = match.year,
            recordingId = match.recordingId,
            releaseId = match.releaseId,
            artistId = match.artistId
        )
    }
}
