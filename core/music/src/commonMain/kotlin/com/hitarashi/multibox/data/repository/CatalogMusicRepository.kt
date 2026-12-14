package com.hitarashi.multibox.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.hitarashi.multibox.data.database.FavoritesDao
import com.hitarashi.multibox.data.database.FavoritesEntity
import com.hitarashi.multibox.data.database.MultiboxDatabase
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.database.SearchHistoryDao
import com.hitarashi.multibox.data.database.SearchHistoryEntity
import com.hitarashi.multibox.data.database.toAlbum
import com.hitarashi.multibox.data.database.toAlbums
import com.hitarashi.multibox.data.database.toArtist
import com.hitarashi.multibox.data.database.toArtists
import com.hitarashi.multibox.data.database.toSearchHistoryItem
import com.hitarashi.multibox.data.database.toSong
import com.hitarashi.multibox.data.database.toSongs
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Genre
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.LyricsSourcePreference
import com.hitarashi.multibox.data.model.MusicFolder
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.SearchFilterType
import com.hitarashi.multibox.data.model.SearchHistoryItem
import com.hitarashi.multibox.data.model.SearchResultItem
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SortOption
import com.hitarashi.multibox.data.model.StorageFilter
import com.hitarashi.multibox.data.preferences.PlaylistPreferencesRepository
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.DirectoryFilterUtils
import com.hitarashi.multibox.utils.GenreParser
import com.hitarashi.multibox.utils.lyricsContainPhrase
import com.hitarashi.multibox.utils.normalizeLyricSearchQuery
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Multiplatform Room + catalog-backed [MusicRepository] shared across all KMP targets.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CatalogMusicRepository(
    private val musicDao: MusicDao,
    private val favoritesDao: FavoritesDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val lyricsRepository: LyricsRepository,
    private val database: MultiboxDatabase? = null,
    private val artistImageGateway: ArtistImageGateway? = null
) : MusicRepository {

    companion object {
        private const val PAGE_SIZE = 50
        private const val SEARCH_RESULTS_LIMIT = 50
        private const val LYRIC_SEARCH_BATCH_SIZE = 32
        private val NO_FOLDER_ARTWORK_REVISION = MutableStateFlow(0L)
    }

    private val prefetchScope = CoroutineScope(platformIoDispatcher + SupervisorJob())
    @Volatile private var artistsPrefetchJob: Job? = null
    @Volatile private var songArtistsPrefetchJob: Job? = null
    @Volatile private var songArtistsPrefetchId: Long? = null

    private fun folderArtworkRevisionFlow() =
        artistImageGateway?.folderArtworkRevision ?: NO_FOLDER_ARTWORK_REVISION

    private suspend fun Artist.withFolderArtwork(): Artist {
        val gateway = artistImageGateway ?: return this
        if (!customImageUri.isNullOrBlank()) return this
        val folderImage = gateway.getFolderArtistImageUrl(id, name) ?: return this
        return copy(imageUrl = folderImage)
    }

    private fun Flow<List<Artist>>.withFolderArtwork(): Flow<List<Artist>> {
        if (artistImageGateway == null) return this
        return combine(this, folderArtworkRevisionFlow()) { artists, _ ->
            artists.map { it.withFolderArtwork() }
        }
    }

    private fun List<Artist>.missingImageCandidates(): List<Pair<Long, String>> =
        asSequence()
            .filter { it.effectiveImageUrl.isNullOrBlank() && it.name.isNotBlank() }
            .map { it.id to it.name }
            .distinctBy { (_, name) -> name.trim().lowercase() }
            .toList()

    private fun directoryScopeFlow(): Flow<Pair<List<String>, Boolean>> =
        combine(
            userPreferencesRepository.isFolderFilterActiveFlow,
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { active, allowed, blocked ->
            Triple(active, allowed, blocked)
        }.flatMapLatest { (active, allowed, blocked) ->
            kotlinx.coroutines.flow.flow {
                if (!active || blocked.isEmpty()) {
                    emit(emptyList<String>() to false)
                } else {
                    emit(
                        DirectoryFilterUtils.computeAllowedParentDirs(
                            allowedDirs = allowed,
                            blockedDirs = blocked,
                            getAllParentDirs = { musicDao.getDistinctParentDirectories() },
                            normalizePath = { it.trimEnd('/', '\\') }
                        )
                    )
                }
            }
        }

    private suspend fun directoryScopeOnce(): Pair<List<String>, Boolean> {
        if (!userPreferencesRepository.isFolderFilterActiveFlow.first()) {
            return emptyList<String>() to false
        }
        val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
        if (blocked.isEmpty()) return emptyList<String>() to false
        val allowed = userPreferencesRepository.allowedDirectoriesFlow.first()
        return DirectoryFilterUtils.computeAllowedParentDirs(
            allowedDirs = allowed,
            blockedDirs = blocked,
            getAllParentDirs = { musicDao.getDistinctParentDirectories() },
            normalizePath = { it.trimEnd('/', '\\') }
        )
    }

    override fun getAudioFiles(): Flow<List<Song>> =
        directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.getAllSongs(dirs, apply).map { it.toSongs() }
        }.flowOn(platformIoDispatcher)

    override fun getPaginatedSongs(
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): Flow<PagingData<Song>> = combine(
        directoryScopeFlow(),
        userPreferencesRepository.songsSecondarySortOptionFlow
    ) { (dirs, apply), secondarySort ->
        Triple(dirs, apply, secondarySort?.storageKey)
    }.flatMapLatest { (dirs, apply, secondaryKey) ->
        Pager(PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false)) {
            musicDao.getSongsPaginated(
                allowedParentDirs = dirs,
                applyDirectoryFilter = apply,
                sortOrder = sortOption.storageKey,
                filterMode = storageFilter.value,
                secondarySortOrder = secondaryKey
            )
        }.flow.map { pagingData -> pagingData.map { it.toSong() } }
    }

    override fun getPaginatedAlbums(
        sortOption: SortOption,
        storageFilter: StorageFilter,
        minTracks: Int
    ): Flow<PagingData<Album>> = directoryScopeFlow().flatMapLatest { (dirs, apply) ->
        Pager(PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false)) {
            musicDao.getAlbumsPaginated(
                allowedParentDirs = dirs,
                applyDirectoryFilter = apply,
                filterMode = storageFilter.value,
                sortOrder = sortOption.storageKey,
                minTracks = minTracks
            )
        }.flow.map { pagingData -> pagingData.map { it.toAlbum() } }
    }

    override fun getPaginatedArtists(
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): Flow<PagingData<Artist>> = combine(
        directoryScopeFlow(),
        userPreferencesRepository.groupByAlbumArtistFlow,
        userPreferencesRepository.minTracksPerArtistFlow
    ) { (dirs, apply), groupByAlbumArtist, minTracks ->
        Triple(dirs to apply, groupByAlbumArtist, minTracks)
    }.flatMapLatest { (dirScope, groupByAlbumArtist, minTracks) ->
        val (dirs, apply) = dirScope
        val paged = Pager(PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false)) {
            if (groupByAlbumArtist) {
                musicDao.getArtistsPaginatedByAlbumArtist(
                    allowedParentDirs = dirs,
                    applyDirectoryFilter = apply,
                    filterMode = storageFilter.value,
                    sortOrder = sortOption.storageKey,
                    minTracks = minTracks
                )
            } else {
                musicDao.getArtistsPaginated(
                    allowedParentDirs = dirs,
                    applyDirectoryFilter = apply,
                    filterMode = storageFilter.value,
                    sortOrder = sortOption.storageKey,
                    minTracks = minTracks
                )
            }
        }.flow.map { pagingData -> pagingData.map { it.toArtist() } }
        val gateway = artistImageGateway ?: return@flatMapLatest paged
        combine(paged, gateway.folderArtworkRevision) { pagingData, _ ->
            pagingData.map { it.withFolderArtwork() }
        }
    }

    override fun getPaginatedFavoriteSongs(
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): Flow<PagingData<Song>> = directoryScopeFlow().flatMapLatest { (dirs, apply) ->
        Pager(PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false)) {
            musicDao.getFavoriteSongsPaginated(
                allowedParentDirs = dirs,
                applyDirectoryFilter = apply,
                sortOrder = sortOption.storageKey,
                filterMode = storageFilter.value
            )
        }.flow.map { pagingData -> pagingData.map { it.toSong() } }
    }

    override suspend fun getFavoriteSongsOnce(storageFilter: StorageFilter): List<Song> {
        val (dirs, apply) = directoryScopeOnce()
        return musicDao.getFavoriteSongsList(dirs, apply, storageFilter.value).toSongs()
    }

    override suspend fun getFavoriteSongsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Song> {
        val (dirs, apply) = directoryScopeOnce()
        return musicDao.getFavoriteSongsPage(
            allowedParentDirs = dirs,
            applyDirectoryFilter = apply,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.value,
            limit = limit,
            offset = offset
        ).toSongs()
    }

    override fun getFavoriteSongCountFlow(storageFilter: StorageFilter): Flow<Int> =
        directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.getFavoriteSongCount(dirs, apply, storageFilter.value)
        }.flowOn(platformIoDispatcher)

    override fun getSongCountFlow(): Flow<Int> = musicDao.getSongCount()

    override fun getCloudSongCountFlow(): Flow<Int> = musicDao.getCloudSongCount()

    override suspend fun getRandomSongs(limit: Int): List<Song> {
        val (dirs, apply) = directoryScopeOnce()
        return musicDao.getRandomSongs(limit, dirs, apply).toSongs()
    }

    override suspend fun getSongsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Song> {
        val (dirs, apply) = directoryScopeOnce()
        val secondary = userPreferencesRepository.songsSecondarySortOptionFlow.first()?.storageKey
        return musicDao.getSongsPage(
            allowedParentDirs = dirs,
            applyDirectoryFilter = apply,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.value,
            limit = limit,
            offset = offset,
            secondarySortOrder = secondary
        ).toSongs()
    }

    override suspend fun getAlbumsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter,
        minTracks: Int
    ): List<Album> {
        val (dirs, apply) = directoryScopeOnce()
        return musicDao.getAlbumsPage(
            allowedParentDirs = dirs,
            applyDirectoryFilter = apply,
            filterMode = storageFilter.value,
            sortOrder = sortOption.storageKey,
            minTracks = minTracks,
            limit = limit,
            offset = offset
        ).toAlbums()
    }

    override suspend fun getArtistsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Artist> {
        val (dirs, apply) = directoryScopeOnce()
        val groupByAlbumArtist = userPreferencesRepository.groupByAlbumArtistFlow.first()
        return if (groupByAlbumArtist) {
            musicDao.getArtistsPageByAlbumArtist(
                allowedParentDirs = dirs,
                applyDirectoryFilter = apply,
                filterMode = storageFilter.value,
                sortOrder = sortOption.storageKey,
                limit = limit,
                offset = offset
            )
        } else {
            musicDao.getArtistsPage(
                allowedParentDirs = dirs,
                applyDirectoryFilter = apply,
                filterMode = storageFilter.value,
                sortOrder = sortOption.storageKey,
                limit = limit,
                offset = offset
            )
        }.toArtists()
    }

    override suspend fun getFirstPlayableSong(): Song? {
        val (dirs, apply) = directoryScopeOnce()
        return musicDao.getFirstPlayableSong(dirs, apply)?.toSong()
    }

    override fun getAlbums(storageFilter: StorageFilter, minTracks: Int): Flow<List<Album>> =
        directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.getAlbums(dirs, apply, storageFilter.value, minTracks).map { it.toAlbums() }
        }.flowOn(platformIoDispatcher)

    override fun getArtists(storageFilter: StorageFilter): Flow<List<Artist>> =
        directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.getArtistsWithSongCountsFiltered(
                allowedParentDirs = dirs,
                applyDirectoryFilter = apply,
                filterMode = storageFilter.value
            )
                .distinctUntilChanged()
                .map { it.toArtists() }
                .withFolderArtwork()
                .map { artists ->
                    val gateway = artistImageGateway
                    val missing = if (gateway != null) artists.missingImageCandidates() else emptyList()
                    if (gateway != null && missing.isNotEmpty()) {
                        artistsPrefetchJob?.cancel()
                        artistsPrefetchJob = prefetchScope.launch {
                            gateway.prefetchArtistImages(missing)
                        }
                    }
                    artists
                }
        }.flowOn(platformIoDispatcher)

    override suspend fun getAllSongsOnce(): List<Song> {
        val (dirs, apply) = directoryScopeOnce()
        return musicDao.getAllSongs(dirs, apply).first().toSongs()
    }

    override suspend fun getSongsByIdsOnce(songIds: Collection<String>): List<Song> {
        val ids = songIds.mapNotNull { it.toLongOrNull() }.distinct()
        if (ids.isEmpty()) return emptyList()
        val (dirs, apply) = directoryScopeOnce()
        val batchSize = (900 - dirs.size).coerceAtLeast(100)
        return ids.chunked(batchSize).flatMap { chunk ->
            musicDao.getSongsByIds(chunk, dirs, apply).first().toSongs()
        }
    }

    override fun getDistinctAlbumArtSongs(): Flow<List<Song>> =
        directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.getDistinctAlbumArtSongs(dirs, apply).map { it.toSongs() }
        }.flowOn(platformIoDispatcher)

    override fun getHomeMixPreviewSongs(limit: Int): Flow<List<Song>> =
        directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.getHomeMixPreviewSongs(limit, dirs, apply).map { it.toSongs() }
        }.flowOn(platformIoDispatcher)

    override fun getOfflineReadyPreviewSongs(limit: Int): Flow<List<Song>> =
        directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.getOfflineReadyPreviewSongs(limit, dirs, apply).map { it.toSongs() }
        }.flowOn(platformIoDispatcher)

    override suspend fun getAllAlbumsOnce(storageFilter: StorageFilter, minTracks: Int): List<Album> {
        val (dirs, apply) = directoryScopeOnce()
        return musicDao.getAlbums(dirs, apply, storageFilter.value, minTracks).first().toAlbums()
    }

    override suspend fun getAllArtistsOnce(): List<Artist> {
        val (dirs, apply) = directoryScopeOnce()
        return musicDao.getAllArtistsList(dirs, apply).toArtists()
    }

    override fun getAlbumById(id: Long): Flow<Album?> =
        musicDao.getAlbumById(id).map { it?.toAlbum() }

    override fun getSongsForAlbum(albumId: Long): Flow<List<Song>> =
        musicDao.getSongsByAlbumId(albumId).map { it.toSongs() }

    override fun getSongsForArtist(artistId: Long): Flow<List<Song>> =
        musicDao.getSongsForArtist(artistId).map { it.toSongs() }

    override fun getSongsByIds(songIds: List<String>): Flow<List<Song>> {
        val ids = songIds.mapNotNull { it.toLongOrNull() }
        if (ids.isEmpty()) return flowOf(emptyList())
        return directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.getSongsByIds(ids, dirs, apply).map { entities ->
                val byId = entities.associateBy { it.id.toString() }
                songIds.mapNotNull { byId[it]?.toSong() }
            }
        }
    }

    override suspend fun getSongByPath(path: String): Song? =
        musicDao.getSongByPath(path)?.toSong()

    override suspend fun getAllUniqueAudioDirectories(): Set<String> =
        musicDao.getDistinctParentDirectories().toSet()

    override fun getAllUniqueAlbumArtUriStrings(): Flow<List<String>> =
        musicDao.getAllUniqueAlbumArtUrisFromSongs()

    override suspend fun invalidateCachesDependentOnAllowedDirectories() = Unit

    override fun searchSongs(query: String): Flow<List<Song>> {
        if (query.isBlank()) return flowOf(emptyList())
        return directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.searchSongsLimited(query, dirs, apply, SEARCH_RESULTS_LIMIT)
                .map { deduplicateSearchSongs(it.toSongs()) }
        }.flowOn(platformIoDispatcher)
    }

    private fun deduplicateSearchSongs(songs: List<Song>): List<Song> {
        if (songs.size <= 1) return songs
        data class DedupKey(
            val title: String,
            val artist: String,
            val album: String,
            val durationSec: Long
        )
        val bestIndexByKey = HashMap<DedupKey, Int>(songs.size)
        val chosen = ArrayList<Song>(songs.size)
        songs.forEach { song ->
            val key = DedupKey(
                title = song.title.trim().lowercase(),
                artist = song.displayArtist.trim().lowercase(),
                album = song.album.trim().lowercase(),
                durationSec = song.duration / 1000L
            )
            val existingIdx = bestIndexByKey[key]
            if (existingIdx == null) {
                bestIndexByKey[key] = chosen.size
                chosen.add(song)
            } else {
                val existing = chosen[existingIdx]
                val preferCandidate = (!existing.isPlayableOffline && song.isPlayableOffline) ||
                    (existing.isPlayableOffline == song.isPlayableOffline &&
                        (song.bitrate ?: 0) > (existing.bitrate ?: 0))
                if (preferCandidate) {
                    chosen[existingIdx] = song
                }
            }
        }
        return chosen
    }

    override fun searchAlbums(query: String, minTracks: Int): Flow<List<Album>> {
        if (query.isBlank()) return flowOf(emptyList())
        return directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.searchAlbums(query, dirs, apply, minTracks).map { it.toAlbums() }
        }.flowOn(platformIoDispatcher)
    }

    override fun searchArtists(query: String): Flow<List<Artist>> {
        if (query.isBlank()) return flowOf(emptyList())
        return directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.searchArtists(query, dirs, apply).map { it.toArtists() }
        }.flowOn(platformIoDispatcher)
    }

    override suspend fun searchPlaylists(query: String): List<Playlist> {
        if (query.isBlank()) return emptyList()
        val trimmed = query.trim()
        return playlistPreferencesRepository.getPlaylistsOnce().filter {
            it.name.contains(trimmed, ignoreCase = true)
        }
    }

    override fun searchAll(query: String, filterType: SearchFilterType): Flow<List<SearchResultItem>> {
        if (query.isBlank()) return flowOf(emptyList())
        if (filterType == SearchFilterType.LYRICS) {
            return searchSongsByLyrics(query)
        }
        val albumsFlow = userPreferencesRepository.minTracksPerAlbumFlow.flatMapLatest { minTracks ->
            searchAlbums(query, minTracks)
        }
        return combine(
            searchSongs(query),
            albumsFlow,
            searchArtists(query),
            playlistPreferencesRepository.userPlaylistsFlow
        ) { songs, albums, artists, playlists ->
            val trimmed = query.trim()
            val matchedPlaylists = playlists.filter { it.name.contains(trimmed, ignoreCase = true) }
            buildList {
                if (filterType == SearchFilterType.ALL || filterType == SearchFilterType.SONGS) {
                    songs.forEach { add(SearchResultItem.SongItem(it)) }
                }
                if (filterType == SearchFilterType.ALL || filterType == SearchFilterType.ALBUMS) {
                    albums.forEach { add(SearchResultItem.AlbumItem(it)) }
                }
                if (filterType == SearchFilterType.ALL || filterType == SearchFilterType.ARTISTS) {
                    artists.forEach { add(SearchResultItem.ArtistItem(it)) }
                }
                if (filterType == SearchFilterType.ALL || filterType == SearchFilterType.PLAYLISTS) {
                    matchedPlaylists.forEach { add(SearchResultItem.PlaylistItem(it)) }
                }
            }
        }
    }

    private fun searchSongsByLyrics(query: String): Flow<List<SearchResultItem>> {
        val phrase = normalizeLyricSearchQuery(query)
        if (phrase.isEmpty()) return flowOf(emptyList())

        val invalidationFlow: Flow<Any> = database?.invalidationTracker
            ?.createFlow("songs", "lyrics", emitInitialState = true)
            ?: flowOf(Unit)

        return combine(directoryScopeFlow(), invalidationFlow) { scope, _ -> scope }
            .mapLatest { (dirs, apply) ->
                val matchingIds = ArrayList<Long>(SEARCH_RESULTS_LIMIT)
                var afterId = Long.MIN_VALUE
                while (matchingIds.size < SEARCH_RESULTS_LIMIT) {
                    val rows = musicDao.getSongLyricSearchBatch(
                        afterId, dirs, apply, LYRIC_SEARCH_BATCH_SIZE
                    )
                    if (rows.isEmpty()) break
                    for (row in rows) {
                        currentCoroutineContext().ensureActive()
                        if (lyricsContainPhrase(row.content, phrase)) {
                            matchingIds.add(row.id)
                            if (matchingIds.size == SEARCH_RESULTS_LIMIT) break
                        }
                    }
                    if (rows.size < LYRIC_SEARCH_BATCH_SIZE) break
                    afterId = rows.last().id
                }
                if (matchingIds.isEmpty()) {
                    emptyList()
                } else {
                    musicDao.getSongsByIdsListSimple(matchingIds)
                        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                        .map { SearchResultItem.SongItem(it.toSong()) }
                }
            }
            .flowOn(platformIoDispatcher)
    }

    override suspend fun addSearchHistoryItem(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        searchHistoryDao.deleteByQuery(trimmed)
        searchHistoryDao.insert(
            SearchHistoryEntity(
                query = trimmed,
                timestamp = Clock.System.now().toEpochMilliseconds()
            )
        )
    }

    override suspend fun getRecentSearchHistory(limit: Int): List<SearchHistoryItem> =
        searchHistoryDao.getRecentSearches(limit).map { it.toSearchHistoryItem() }

    override suspend fun deleteSearchHistoryItemByQuery(query: String) {
        searchHistoryDao.deleteByQuery(query)
    }

    override suspend fun clearSearchHistory() {
        searchHistoryDao.clearAll()
    }

    override fun getMusicByGenre(genreId: String): Flow<List<Song>> =
        combine(
            userPreferencesRepository.mockGenresEnabledFlow,
            directoryScopeFlow()
        ) { mockEnabled, scope -> mockEnabled to scope }
            .flatMapLatest { (mockEnabled, scope) ->
                val (dirs, apply) = scope
                val genreName = if (mockEnabled) "Mock" else genreId
                if (genreName.equals("unknown", ignoreCase = true)) {
                    musicDao.getUnknownGenreSongCandidates(GenreParser.noGenreCharacters, dirs, apply)
                        .map { entities ->
                            entities.filter { GenreParser.split(it.genre).isEmpty() }.toSongs()
                        }
                } else {
                    musicDao.getSongsWithGenreLike(GenreParser.likePattern(genreName), dirs, apply)
                        .map { entities ->
                            entities.filter { GenreParser.matches(it.genre, genreName) }.toSongs()
                        }
                }
            }.flowOn(platformIoDispatcher)

    override suspend fun toggleFavoriteStatus(songId: String): Boolean {
        val numericId = songId.toLongOrNull() ?: return false
        val newStatus = musicDao.toggleFavoriteStatus(numericId)
        if (newStatus) {
            favoritesDao.setFavorite(FavoritesEntity(songId = numericId, isFavorite = true))
        } else {
            favoritesDao.removeFavorite(numericId)
        }
        return newStatus
    }

    override suspend fun setFavoriteStatus(songId: String, isFavorite: Boolean) {
        val numericId = songId.toLongOrNull() ?: return
        musicDao.setFavoriteStatus(numericId, isFavorite)
        if (isFavorite) {
            favoritesDao.setFavorite(FavoritesEntity(songId = numericId, isFavorite = true))
        } else {
            favoritesDao.removeFavorite(numericId)
        }
    }

    override suspend fun getFavoriteSongIdsOnce(): Set<String> =
        favoritesDao.getFavoriteSongIdsOnce().map { it.toString() }.toSet()

    override fun getFavoriteSongIdsFlow(): Flow<Set<String>> =
        favoritesDao.getFavoriteSongIds().map { ids -> ids.map { it.toString() }.toSet() }

    override fun getSong(songId: String): Flow<Song?> {
        val numericId = songId.toLongOrNull() ?: return flowOf(null)
        return musicDao.getSongById(numericId).map { it?.toSong() }
    }

    override fun getArtistById(artistId: Long): Flow<Artist?> =
        combine(
            musicDao.getArtistById(artistId),
            folderArtworkRevisionFlow()
        ) { entity, _ -> entity?.toArtist()?.withFolderArtwork() }.flowOn(platformIoDispatcher)

    override suspend fun getArtistIdByName(name: String): Long? =
        musicDao.getArtistIdByName(name)

    override fun getArtistsForSong(songId: Long): Flow<List<Artist>> =
        musicDao.getArtistsForSong(songId)
            .map { it.toArtists() }
            .withFolderArtwork()
            .distinctUntilChanged()
            .onEach { artists ->
                val gateway = artistImageGateway ?: return@onEach
                val missing = artists.missingImageCandidates()
                if (missing.isEmpty()) return@onEach
                val isNewSong = songArtistsPrefetchId != songId
                if (isNewSong) {
                    songArtistsPrefetchJob?.cancel()
                    songArtistsPrefetchId = songId
                } else if (songArtistsPrefetchJob?.isActive == true) {
                    return@onEach
                }
                songArtistsPrefetchJob = prefetchScope.launch {
                    gateway.prefetchArtistImages(missing)
                }
            }
            .flowOn(platformIoDispatcher)

    override fun getGenres(): Flow<List<Genre>> =
        directoryScopeFlow().flatMapLatest { (dirs, apply) ->
            musicDao.getGenreSongCounts(dirs, apply).map { rows ->
                val counts = LinkedHashMap<String, Int>()
                val spellings = HashMap<String, LinkedHashMap<String, Int>>()
                var unknownCount = 0
                for (row in rows) {
                    val splitGenres = GenreParser.split(row.genre)
                    if (splitGenres.isEmpty()) {
                        unknownCount += row.songCount
                    } else {
                        for (genreName in splitGenres) {
                            if (GenreParser.isSourcePlaceholder(genreName)) continue
                            val key = GenreParser.key(genreName)
                            counts[key] = (counts[key] ?: 0) + row.songCount
                            val map = spellings.getOrPut(key) { LinkedHashMap() }
                            map[genreName] = (map[genreName] ?: 0) + row.songCount
                        }
                    }
                }
                val known = counts.entries
                    .mapNotNull { (id, count) ->
                        if (count <= 0) null
                        else {
                            val displayName = spellings[id]?.maxByOrNull { it.value }?.key ?: id
                            Genre(id = id, name = displayName, songCount = count)
                        }
                    }
                    .sortedBy { it.name.lowercase() }
                if (unknownCount > 0) {
                    known + Genre(id = "unknown", name = "Unknown", songCount = unknownCount)
                } else {
                    known
                }
            }
        }.flowOn(platformIoDispatcher)

    override suspend fun getLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference,
        forceRefresh: Boolean
    ): Lyrics? = lyricsRepository.getLyrics(song, sourcePreference, forceRefresh)

    override suspend fun getLyricsWithUpdates(
        song: Song,
        forceRefresh: Boolean,
        onIntermediateLyrics: suspend (Lyrics) -> Unit
    ): Lyrics? = lyricsRepository.getLyricsWithUpdates(song, forceRefresh, onIntermediateLyrics)

    override suspend fun getStoredLyrics(song: Song): Pair<Lyrics, String>? =
        lyricsRepository.getStoredLyrics(song)

    override suspend fun getLyricsFromRemote(song: Song): Result<Pair<Lyrics, String>> =
        lyricsRepository.fetchFromRemote(song)

    override suspend fun searchRemoteLyrics(song: Song): Result<Pair<String, List<LyricsSearchResult>>> =
        lyricsRepository.searchRemote(song)

    override suspend fun searchRemoteLyricsByQuery(
        title: String,
        artist: String?
    ): Result<Pair<String, List<LyricsSearchResult>>> =
        lyricsRepository.searchRemoteByQuery(title, artist)

    override fun streamRemoteLyricsSearch(
        song: Song?,
        titleOverride: String?,
        artistOverride: String?
    ): Flow<LyricsSearchStreamEvent> =
        lyricsRepository.streamRemoteSearch(song, titleOverride, artistOverride)

    override suspend fun savePickedLyrics(song: Song, result: LyricsSearchResult) =
        lyricsRepository.savePickedLyrics(song, result)

    override suspend fun translateLyrics(
        song: Song,
        lyrics: Lyrics,
        targetLanguageCode: String
    ): Result<Lyrics> = lyricsRepository.translateLyrics(song, lyrics, targetLanguageCode)

    override suspend fun updateLyrics(songId: Long, lyrics: String) =
        lyricsRepository.updateLyrics(songId, lyrics)

    override suspend fun resetLyrics(songId: Long) =
        lyricsRepository.resetLyrics(songId)

    override suspend fun resetAllLyrics() =
        lyricsRepository.resetAllLyrics()

    override fun getMusicFolders(storageFilter: StorageFilter): Flow<List<MusicFolder>> =
        flowOf(emptyList())

    override suspend fun deleteById(id: Long) {
        musicDao.deleteById(id)
    }

    override suspend fun getSongIdsSorted(
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Long> {
        val (dirs, apply) = directoryScopeOnce()
        val secondary = userPreferencesRepository.songsSecondarySortOptionFlow.first()?.storageKey
        return musicDao.getSongIdsSorted(
            allowedParentDirs = dirs,
            applyDirectoryFilter = apply,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.value,
            secondarySortOrder = secondary
        )
    }

    override suspend fun getFavoriteSongIdsSorted(
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Long> {
        val (dirs, apply) = directoryScopeOnce()
        return musicDao.getFavoriteSongIdsSorted(
            allowedParentDirs = dirs,
            applyDirectoryFilter = apply,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.value
        )
    }

    override suspend fun getSongIdByContentUri(contentUri: String): Long? =
        musicDao.getSongIdByContentUri(contentUri)
}
