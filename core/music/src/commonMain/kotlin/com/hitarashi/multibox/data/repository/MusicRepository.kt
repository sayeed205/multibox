package com.hitarashi.multibox.data.repository

import androidx.paging.PagingData
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.LyricsSourcePreference
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.SearchFilterType
import com.hitarashi.multibox.data.model.SearchHistoryItem
import com.hitarashi.multibox.data.model.SearchResultItem
import com.hitarashi.multibox.data.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface MusicRepository {
    fun getAudioFiles(): Flow<List<Song>>

    fun getPaginatedSongs(sortOption: com.hitarashi.multibox.data.model.SortOption, storageFilter: com.hitarashi.multibox.data.model.StorageFilter): Flow<PagingData<Song>>

    fun getPaginatedAlbums(
        sortOption: com.hitarashi.multibox.data.model.SortOption,
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL,
        minTracks: Int = 1
    ): Flow<PagingData<Album>>

    fun getPaginatedArtists(
        sortOption: com.hitarashi.multibox.data.model.SortOption,
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL
    ): Flow<PagingData<Artist>>

    fun getPaginatedFavoriteSongs(
        sortOption: com.hitarashi.multibox.data.model.SortOption,
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL
    ): Flow<PagingData<Song>>

    suspend fun getFavoriteSongsOnce(
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL
    ): List<Song>

    suspend fun getFavoriteSongsPage(
        limit: Int,
        offset: Int,
        sortOption: com.hitarashi.multibox.data.model.SortOption = com.hitarashi.multibox.data.model.SortOption.LikedSongTitleAZ,
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL
    ): List<Song>

    fun getFavoriteSongCountFlow(
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL
    ): Flow<Int>

    fun getSongCountFlow(): Flow<Int>

    fun getCloudSongCountFlow(): Flow<Int>

    suspend fun getRandomSongs(limit: Int): List<Song>

    suspend fun getSongsPage(
        limit: Int,
        offset: Int,
        sortOption: com.hitarashi.multibox.data.model.SortOption = com.hitarashi.multibox.data.model.SortOption.SongDefaultOrder,
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL
    ): List<Song>

    suspend fun getAlbumsPage(
        limit: Int,
        offset: Int,
        sortOption: com.hitarashi.multibox.data.model.SortOption = com.hitarashi.multibox.data.model.SortOption.AlbumTitleAZ,
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL,
        minTracks: Int = 1
    ): List<Album>

    suspend fun getArtistsPage(
        limit: Int,
        offset: Int,
        sortOption: com.hitarashi.multibox.data.model.SortOption = com.hitarashi.multibox.data.model.SortOption.ArtistNameAZ,
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL
    ): List<Artist>

    suspend fun getFirstPlayableSong(): Song?

    fun getAlbums(
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL,
        minTracks: Int = 1
    ): Flow<List<Album>>

    fun getArtists(
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL
    ): Flow<List<Artist>>

    suspend fun getAllSongsOnce(): List<Song>

    /**
     * The songs among [songIds] that [getAllSongsOnce] would return, under the same directory
     * filter, in no particular order. Ids that are not library songs are skipped.
     */
    suspend fun getSongsByIdsOnce(songIds: Collection<String>): List<Song>

    fun getDistinctAlbumArtSongs(): Flow<List<Song>>

    fun getHomeMixPreviewSongs(limit: Int): Flow<List<Song>>

    fun getOfflineReadyPreviewSongs(limit: Int): Flow<List<Song>> =
        getAudioFiles().map { songs ->
            songs.asSequence()
                .filter { it.isPlayableOffline }
                .sortedByDescending { it.dateAdded }
                .take(limit)
                .toList()
        }

    suspend fun getAllAlbumsOnce(
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL,
        minTracks: Int = 1
    ): List<Album>

    suspend fun getAllArtistsOnce(): List<Artist>

    fun getAlbumById(id: Long): Flow<Album?>

    fun getSongsForAlbum(albumId: Long): Flow<List<Song>>

    fun getSongsForArtist(artistId: Long): Flow<List<Song>>

    fun getSongsByIds(songIds: List<String>): Flow<List<Song>>

    suspend fun getSongByPath(path: String): Song?

    /**
     * Returns all unique directories that contain audio files.
     * This is mainly used for the initial directory setup.
     * It also handles the initial save of allowed directories on first run.
     * @return Set of unique directory paths.
     */
    suspend fun getAllUniqueAudioDirectories(): Set<String>

    fun getAllUniqueAlbumArtUriStrings(): Flow<List<String>>

    suspend fun invalidateCachesDependentOnAllowedDirectories()

    fun searchSongs(query: String): Flow<List<Song>>
    fun searchAlbums(query: String, minTracks: Int = 1): Flow<List<Album>>
    fun searchArtists(query: String): Flow<List<Artist>>
    suspend fun searchPlaylists(query: String): List<Playlist>
    fun searchAll(query: String, filterType: SearchFilterType): Flow<List<SearchResultItem>>

    suspend fun addSearchHistoryItem(query: String)
    suspend fun getRecentSearchHistory(limit: Int): List<SearchHistoryItem>
    suspend fun deleteSearchHistoryItemByQuery(query: String)
    suspend fun clearSearchHistory()

    fun getMusicByGenre(genreId: String): Flow<List<Song>>

    suspend fun toggleFavoriteStatus(songId: String): Boolean

    suspend fun setFavoriteStatus(songId: String, isFavorite: Boolean)

    suspend fun getFavoriteSongIdsOnce(): Set<String>

    fun getFavoriteSongIdsFlow(): Flow<Set<String>>

    fun getSong(songId: String): Flow<Song?>
    fun getArtistById(artistId: Long): Flow<Artist?>
    suspend fun getArtistIdByName(name: String): Long?
    fun getArtistsForSong(songId: Long): Flow<List<Artist>>

    fun getGenres(): Flow<List<com.hitarashi.multibox.data.model.Genre>>

    suspend fun getLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference = LyricsSourcePreference.API_FIRST,
        forceRefresh: Boolean = false
    ): Lyrics?

    suspend fun getLyricsWithUpdates(
        song: Song,
        forceRefresh: Boolean = false,
        onIntermediateLyrics: suspend (Lyrics) -> Unit = {}
    ): Lyrics?

    suspend fun getStoredLyrics(song: Song): Pair<Lyrics, String>?

    suspend fun getLyricsFromRemote(song: Song): Result<Pair<Lyrics, String>>

    suspend fun searchRemoteLyrics(song: Song): Result<Pair<String, List<LyricsSearchResult>>>

    suspend fun searchRemoteLyricsByQuery(title: String, artist: String? = null): Result<Pair<String, List<LyricsSearchResult>>>

    fun streamRemoteLyricsSearch(
        song: Song? = null,
        titleOverride: String? = null,
        artistOverride: String? = null
    ): Flow<LyricsSearchStreamEvent>

    suspend fun savePickedLyrics(song: Song, result: LyricsSearchResult)

    suspend fun translateLyrics(
        song: Song,
        lyrics: com.hitarashi.multibox.data.model.Lyrics,
        targetLanguageCode: String
    ): Result<com.hitarashi.multibox.data.model.Lyrics>

    suspend fun updateLyrics(songId: Long, lyrics: String)

    suspend fun resetLyrics(songId: Long)

    suspend fun resetAllLyrics()

    fun getMusicFolders(
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter = com.hitarashi.multibox.data.model.StorageFilter.ALL
    ): Flow<List<com.hitarashi.multibox.data.model.MusicFolder>>

    suspend fun deleteById(id: Long)

    suspend fun getSongIdsSorted(
        sortOption: com.hitarashi.multibox.data.model.SortOption,
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter
    ): List<Long>

    suspend fun getFavoriteSongIdsSorted(
        sortOption: com.hitarashi.multibox.data.model.SortOption,
        storageFilter: com.hitarashi.multibox.data.model.StorageFilter
    ): List<Long>

    /**
     * Resolves the unified-table song id for a content URI. Returns null if no
     * matching row exists. Used by locate-current-song to recover from playback
     * sessions where `Song.id` is a non-numeric source-specific string.
     */
    suspend fun getSongIdByContentUri(contentUri: String): Long?
}
