package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.data.DailyMixManager
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.SmartPlaylistRule
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SortOption
import com.hitarashi.multibox.data.model.fromPlaylistSource
import com.hitarashi.multibox.data.model.isSmartPlaylist
import com.hitarashi.multibox.data.model.toPlaylistSource
import com.hitarashi.multibox.data.playlist.SmartPlaylistBuilder
import com.hitarashi.multibox.data.preferences.PlaylistPreferencesRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.presentation.viewmodel.PlaylistSongsOrderMode
import com.hitarashi.multibox.presentation.viewmodel.PlaylistUiState
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)
open class PlaylistViewModel(
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val musicRepository: MusicRepository,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val dailyMixManager: DailyMixManager,
    private val platformGateway: PlaylistPlatformGateway = DefaultPlaylistPlatformGateway
) : ViewModel() {

    private val log = Logger.withTag("PlaylistViewModel")
    private val _uiState = MutableStateFlow(PlaylistUiState())
    val uiState: StateFlow<PlaylistUiState> = _uiState.asStateFlow()

    private val _playlistCreationEvent = MutableSharedFlow<Boolean>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val playlistCreationEvent: SharedFlow<Boolean> = _playlistCreationEvent.asSharedFlow()

    companion object {
        const val FOLDER_PLAYLIST_PREFIX = "folder_playlist:"
        private const val MANUAL_ORDER_MODE = "manual"
        private const val SMART_PLAYLIST_MAX_ITEMS = 100

        fun sanitizeFileName(name: String): String {
            val sanitized = name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_')
            return sanitized.ifEmpty { "Playlist" }
        }
    }

    private fun resolvePlaylistSortOption(optionKey: String?): SortOption {
        return SortOption.fromStorageKey(
            optionKey,
            SortOption.PLAYLISTS,
            SortOption.PlaylistNameAZ
        )
    }

    init {
        loadPlaylistsAndInitialSortOption()
        observePlaylistOrderModes()
    }

    private fun observePlaylistOrderModes() {
        viewModelScope.launch {
            playlistPreferencesRepository.playlistSongOrderModesFlow.collect { storedModes ->
                val resolvedModes = storedModes.mapValues { (_, value) ->
                    decodeOrderMode(value)
                }
                _uiState.update { it.copy(playlistOrderModes = resolvedModes) }
            }
        }
    }

    private fun loadPlaylistsAndInitialSortOption() {
        viewModelScope.launch {
            val initialSortOptionName = playlistPreferencesRepository.playlistsSortOptionFlow.first()
            val initialSortOption = resolvePlaylistSortOption(initialSortOptionName)
            _uiState.update { it.copy(currentPlaylistSortOption = initialSortOption) }

            playlistPreferencesRepository.userPlaylistsFlow.collect { playlists ->
                val currentSortOption =
                    _uiState.value.currentPlaylistSortOption
                val sortedPlaylists = sortPlaylistsList(playlists, currentSortOption)
                _uiState.update { it.copy(playlists = sortedPlaylists.toImmutableList()) }
            }
        }
        viewModelScope.launch {
            playlistPreferencesRepository.playlistsSortOptionFlow.collect { optionName ->
                val newSortOption = resolvePlaylistSortOption(optionName)
                if (_uiState.value.currentPlaylistSortOption != newSortOption) {
                    sortPlaylists(newSortOption)
                }
            }
        }
    }

    fun loadPlaylistDetails(playlistId: String) {
        viewModelScope.launch {
            val shouldKeepExisting = _uiState.value.currentPlaylistDetails?.id == playlistId
            _uiState.update {
                it.copy(
                    isLoading = true,
                    playlistNotFound = false,
                    currentPlaylistDetails = if (shouldKeepExisting) it.currentPlaylistDetails else null,
                    currentPlaylistSongs = if (shouldKeepExisting) it.currentPlaylistSongs else emptyList(),
                    importedApplePlaylistMeta = if (shouldKeepExisting) it.importedApplePlaylistMeta else null,
                    pendingApplePlaylistTracks = if (shouldKeepExisting) it.pendingApplePlaylistTracks else emptyList()
                )
            }
            try {
                if (isFolderPlaylistId(playlistId)) {
                    val folderPath = decodePercentEncoded(
                        raw = playlistId.removePrefix(FOLDER_PLAYLIST_PREFIX),
                        decodePlusAsSpace = false
                    )
                    val folders = musicRepository.getMusicFolders().first()
                    val folder = findFolder(folderPath, folders)

                    if (folder != null) {
                        val songsList = withContext(platformIoDispatcher) {
                            val rawSongs = folder.collectAllSongs()
                            if (rawSongs.any { it.contentUriString.isBlank() }) {
                                musicRepository.getSongsByIds(rawSongs.map { it.id }).first()
                            } else {
                                rawSongs
                            }
                        }
                        val pseudoPlaylist = Playlist(
                            id = playlistId,
                            name = folder.name,
                            songIds = songsList.map { it.id }
                        )

                        val folderSortOption = _uiState.value.currentPlaylistSongsSortOption
                        val sortedFolderSongs = withContext(Dispatchers.Default) {
                            applySortToSongs(songsList, folderSortOption)
                        }
                        _uiState.update {
                            it.copy(
                                currentPlaylistDetails = pseudoPlaylist,
                                currentPlaylistSongs = sortedFolderSongs,
                                playlistSongsOrderMode = PlaylistSongsOrderMode.Sorted(folderSortOption),
                                isLoading = false,
                                playlistNotFound = false
                            )
                        }
                    } else {
                        log.w { "Folder playlist with path $folderPath not found." }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                playlistNotFound = true,
                                currentPlaylistDetails = null,
                                currentPlaylistSongs = emptyList()
                            )
                        }
                    }
                } else {
                    val playlist = playlistPreferencesRepository.userPlaylistsFlow.first()
                        .find { it.id == playlistId }

                    if (playlist != null) {
                        val playlistForDisplay = refreshSmartPlaylistIfNeeded(playlist)
                        val orderMode = _uiState.value.playlistOrderModes[playlistId]
                            ?: PlaylistSongsOrderMode.Manual

                        val songsList: List<Song> = withContext(platformIoDispatcher) {
                            musicRepository.getSongsByIds(playlistForDisplay.songIds).first()
                        }

                        val orderedSongs = when (orderMode) {
                            is PlaylistSongsOrderMode.Sorted -> withContext(Dispatchers.Default) {
                                applySortToSongs(songsList, orderMode.option)
                            }
                            PlaylistSongsOrderMode.Manual -> songsList
                        }

                        val importedBundle = withContext(platformIoDispatcher) {
                            val isApplePlaylist = playlistId.startsWith(AppleCatalogRepository.APPLE_PLAYLIST_LOCAL_PREFIX) ||
                                playlistForDisplay.source.equals(AppleCatalogRepository.APPLE_PLAYLIST_SOURCE, ignoreCase = true)
                            if (!isApplePlaylist) {
                                null
                            } else {
                                appleCatalogRepository.getImportedApplePlaylistMetadata(playlistId)?.let { (meta, entries) ->
                                    val probeMeta = entries.map { entry ->
                                        AppleMusicTrackMetadata(
                                            trackId = entry.appleTrackId,
                                            title = entry.title,
                                            artistName = entry.artistName,
                                            albumName = entry.albumName,
                                            composerName = entry.composerName,
                                            workName = entry.workName,
                                            movementName = entry.movementName,
                                            durationMs = entry.durationMs,
                                            isrc = entry.isrc,
                                            artworkUrlTemplate = entry.artworkUrlTemplate,
                                            albumCatalogId = entry.albumCatalogId
                                        )
                                    }
                                    val matchedIds = appleCatalogRepository.matchAppleTracksToOwnedSongIds(probeMeta).keys
                                    val pending = entries.filterNot { it.appleTrackId in matchedIds }
                                    meta to pending
                                }
                            }
                        }

                        _uiState.update {
                            it.copy(
                                currentPlaylistDetails = playlistForDisplay,
                                currentPlaylistSongs = orderedSongs,
                                importedApplePlaylistMeta = importedBundle?.first,
                                pendingApplePlaylistTracks = importedBundle?.second ?: emptyList(),
                                currentPlaylistSongsSortOption = (orderMode as? PlaylistSongsOrderMode.Sorted)?.option
                                    ?: it.currentPlaylistSongsSortOption,
                                playlistSongsOrderMode = orderMode,
                                playlistOrderModes = it.playlistOrderModes + (playlistId to orderMode),
                                isLoading = false,
                                playlistNotFound = false
                            )
                        }
                    } else {
                        log.w { "Playlist with id $playlistId not found." }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                playlistNotFound = true,
                                currentPlaylistDetails = null,
                                currentPlaylistSongs = emptyList()
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                log.e(e) { "Error loading playlist details for id $playlistId" }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        playlistNotFound = true,
                        currentPlaylistDetails = null,
                        currentPlaylistSongs = emptyList()
                    )
                }
            }
        }
    }

    fun syncImportedApplePlaylist(playlistId: String) {
        if (_uiState.value.isSyncingApplePlaylist) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingApplePlaylist = true) }
            try {
                val result = withContext(platformIoDispatcher) {
                    appleCatalogRepository.refreshImportedApplePlaylist(playlistId)
                }
                if (result != null) {
                    val pending = (result.totalCount - result.matchedCount).coerceAtLeast(0)
                    platformGateway.showMessage(
                        "Synced ${result.matchedCount}/${result.totalCount} tracks ($pending pending)"
                    )
                } else {
                    platformGateway.showMessage("Unable to sync playlist with Apple Music right now")
                }
                loadPlaylistDetails(playlistId)
            } finally {
                _uiState.update { it.copy(isSyncingApplePlaylist = false) }
            }
        }
    }

    fun createPlaylist(
        name: String,
        coverImageUri: String? = null,
        coverColor: Int? = null,
        coverIcon: String? = null,
        songIds: List<String> = emptyList(),
        cropScale: Float = 1f,
        cropPanX: Float = 0f,
        cropPanY: Float = 0f,
        isQueueGenerated: Boolean = false,
        coverShapeType: String? = null,
        coverShapeDetail1: Float? = null,
        coverShapeDetail2: Float? = null,
        coverShapeDetail3: Float? = null,
        coverShapeDetail4: Float? = null,
        source: String = "LOCAL",
        smartRuleKey: String? = null
    ) {
        viewModelScope.launch {
            var savedCoverPath: String? = null

            if (coverImageUri != null) {
                val imageId = Uuid.random().toString()
                savedCoverPath = platformGateway.saveCoverImage(
                    imageUri = coverImageUri,
                    uniqueId = imageId,
                    cropScale = cropScale,
                    cropPanX = cropPanX,
                    cropPanY = cropPanY
                )
            }

            val resolvedSmartRule = SmartPlaylistRule.fromStorageKey(smartRuleKey)
            val resolvedSongIds = if (resolvedSmartRule != null) {
                buildSmartPlaylistSongIds(
                    rule = resolvedSmartRule,
                    limit = SMART_PLAYLIST_MAX_ITEMS
                )
            } else {
                songIds
            }
            val resolvedSource = resolvedSmartRule?.toPlaylistSource() ?: source

            playlistPreferencesRepository.createPlaylist(
                name = name,
                songIds = resolvedSongIds,
                isQueueGenerated = isQueueGenerated,
                coverImageUri = savedCoverPath,
                coverColorArgb = coverColor,
                coverIconName = coverIcon,
                coverShapeType = coverShapeType,
                coverShapeDetail1 = coverShapeDetail1,
                coverShapeDetail2 = coverShapeDetail2,
                coverShapeDetail3 = coverShapeDetail3,
                coverShapeDetail4 = coverShapeDetail4,
                source = resolvedSource
            )
            _playlistCreationEvent.emit(true)
        }
    }

    private suspend fun buildSmartPlaylistSongIds(
        rule: SmartPlaylistRule,
        limit: Int
    ): List<String> {
        val allSongs = musicRepository.getAllSongsOnce()
        if (allSongs.isEmpty()) return emptyList()

        return SmartPlaylistBuilder.buildSongIds(
            rule = rule,
            allSongs = allSongs,
            engagements = dailyMixManager.getAllEngagementStats(),
            favoriteIds = musicRepository.getFavoriteSongIdsOnce(),
            now = Clock.System.now().toEpochMilliseconds(),
            limit = limit
        )
    }

    private suspend fun refreshSmartPlaylistIfNeeded(playlist: Playlist): Playlist {
        val smartRule = SmartPlaylistRule.fromPlaylistSource(playlist.source) ?: return playlist
        val refreshedSongIds = buildSmartPlaylistSongIds(
            rule = smartRule,
            limit = SMART_PLAYLIST_MAX_ITEMS
        )

        if (refreshedSongIds == playlist.songIds) return playlist

        val refreshedPlaylist = playlist.copy(
            songIds = refreshedSongIds,
            lastModified = Clock.System.now().toEpochMilliseconds()
        )
        playlistPreferencesRepository.updatePlaylist(refreshedPlaylist)
        return refreshedPlaylist
    }

    fun deletePlaylist(playlistId: String) {
        if (isFolderPlaylistId(playlistId)) return
        viewModelScope.launch {
            playlistPreferencesRepository.deletePlaylist(playlistId)
        }
    }

    fun importM3u(uri: String) {
        viewModelScope.launch {
            try {
                val (name, songIds) = platformGateway.parseM3u(uri)
                if (songIds.isNotEmpty()) {
                    playlistPreferencesRepository.createPlaylist(name, songIds)
                }
            } catch (e: Exception) {
                log.e(e) { "Error importing M3U" }
            }
        }
    }

    fun exportM3u(playlist: Playlist, uri: String) {
        viewModelScope.launch {
            try {
                val songs = musicRepository.getSongsByIds(playlist.songIds).first()
                platformGateway.exportM3u(playlist, songs, uri)
            } catch (e: Exception) {
                log.e(e) { "Error exporting M3U" }
            }
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        if (isFolderPlaylistId(playlistId)) return
        viewModelScope.launch {
            playlistPreferencesRepository.renamePlaylist(playlistId, newName)
            if (_uiState.value.currentPlaylistDetails?.id == playlistId) {
                _uiState.update {
                    it.copy(
                        currentPlaylistDetails = it.currentPlaylistDetails?.copy(
                            name = newName
                        )
                    )
                }
            }
        }
    }

    fun updatePlaylistParameters(
        playlistId: String,
        name: String,
        coverImageUri: String?,
        coverColor: Int?,
        coverIcon: String?,
        cropScale: Float,
        cropPanX: Float,
        cropPanY: Float,
        coverShapeType: String?,
        coverShapeDetail1: Float?,
        coverShapeDetail2: Float?,
        coverShapeDetail3: Float?,
        coverShapeDetail4: Float?
    ) {
        if (isFolderPlaylistId(playlistId)) return
        val currentPlaylist = _uiState.value.currentPlaylistDetails ?: return
        if (currentPlaylist.id != playlistId) return

        viewModelScope.launch {
            var savedCoverPath: String? = currentPlaylist.coverImageUri

            val isNewImage = coverImageUri != null && coverImageUri != currentPlaylist.coverImageUri
            val isAdjusted = cropScale != 1f || cropPanX != 0f || cropPanY != 0f

            if (coverImageUri != null && (isNewImage || isAdjusted)) {
                val imageId = Uuid.random().toString()
                val newPath = platformGateway.saveCoverImage(
                    imageUri = coverImageUri,
                    uniqueId = imageId,
                    cropScale = cropScale,
                    cropPanX = cropPanX,
                    cropPanY = cropPanY
                )
                if (newPath != null) {
                    currentPlaylist.coverImageUri?.let { oldPath ->
                        platformGateway.deleteManagedCoverImage(oldPath)
                    }
                    savedCoverPath = newPath
                }
            } else if (coverImageUri == null) {
                currentPlaylist.coverImageUri?.let { oldPath ->
                    platformGateway.deleteManagedCoverImage(oldPath)
                }
                savedCoverPath = null
            }


            val updatedPlaylist = currentPlaylist.copy(
                name = name,
                coverImageUri = savedCoverPath,
                coverColorArgb = coverColor,
                coverIconName = coverIcon,
                coverShapeType = coverShapeType,
                coverShapeDetail1 = coverShapeDetail1,
                coverShapeDetail2 = coverShapeDetail2,
                coverShapeDetail3 = coverShapeDetail3,
                coverShapeDetail4 = coverShapeDetail4
            )

            _uiState.update {
                it.copy(currentPlaylistDetails = updatedPlaylist)
            }

            playlistPreferencesRepository.updatePlaylist(updatedPlaylist)
        }
    }

    fun addSongsToPlaylist(playlistId: String, songIdsToAdd: List<String>) {
        if (isFolderPlaylistId(playlistId)) return
        viewModelScope.launch {
            if (playlistPreferencesRepository.getPlaylistsOnce().any { it.id == playlistId && it.isSmartPlaylist }) {
                return@launch
            }
            playlistPreferencesRepository.addSongsToPlaylist(playlistId, songIdsToAdd)
            if (_uiState.value.currentPlaylistDetails?.id == playlistId) {
                loadPlaylistDetails(playlistId)
            }
        }
    }

    /**
     * @param playlistIds Ids of playlists to add the song to
     * */
    fun addOrRemoveSongFromPlaylists(
        songId: String,
        playlistIds: List<String>,
        currentPlaylistId: String?
    ) {
        viewModelScope.launch {
            val smartPlaylistIds = playlistPreferencesRepository.getPlaylistsOnce()
                .filter { it.isSmartPlaylist }
                .map { it.id }
                .toSet()
            val editablePlaylistIds = playlistIds.filterNot { it in smartPlaylistIds }
            val removedFromPlaylists =
                playlistPreferencesRepository.addOrRemoveSongFromPlaylists(songId, editablePlaylistIds)
            if (currentPlaylistId != null && removedFromPlaylists.contains (currentPlaylistId)) {
                removeSongFromPlaylist(currentPlaylistId, songId)
            }
        }
    }

    fun addSongsToPlaylists(songIds: List<String>, playlistIds: List<String>) {
        viewModelScope.launch {
            val smartPlaylistIds = playlistPreferencesRepository.getPlaylistsOnce()
                .filter { it.isSmartPlaylist }
                .map { it.id }
                .toSet()
            playlistIds.filterNot { it in smartPlaylistIds }.forEach { playlistId ->
                playlistPreferencesRepository.addSongsToPlaylist(playlistId, songIds)
            }
        }
    }

    fun removeSongFromPlaylist(playlistId: String, songIdToRemove: String) {
        if (isFolderPlaylistId(playlistId)) return
        viewModelScope.launch {
            if (playlistPreferencesRepository.getPlaylistsOnce().any { it.id == playlistId && it.isSmartPlaylist }) {
                return@launch
            }
            playlistPreferencesRepository.removeSongFromPlaylist(playlistId, songIdToRemove)
            if (_uiState.value.currentPlaylistDetails?.id == playlistId) {
                _uiState.update {
                    it.copy(
                        currentPlaylistDetails = it.currentPlaylistDetails?.let { details ->
                            details.copy(songIds = details.songIds.filterNot { id -> id == songIdToRemove })
                        },
                        currentPlaylistSongs = it.currentPlaylistSongs.filterNot { s -> s.id == songIdToRemove }
                    )
                }
            }
        }
    }

    fun reorderSongsInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        if (isFolderPlaylistId(playlistId)) return
        val currentPlaylist = _uiState.value.currentPlaylistDetails ?: return
        if (currentPlaylist.id != playlistId || currentPlaylist.isSmartPlaylist) return
        viewModelScope.launch {
            val currentSongs = _uiState.value.currentPlaylistSongs.toMutableList()
            if (fromIndex in currentSongs.indices && toIndex in currentSongs.indices) {
                val item = currentSongs.removeAt(fromIndex)
                currentSongs.add(toIndex, item)
                // The repository merges the visible order into the stored one, so songs that
                // are unavailable right now keep their place instead of being dropped.
                val fullOrder = playlistPreferencesRepository.reorderSongsInPlaylist(
                    playlistId,
                    currentSongs.map { it.id }
                )
                if (fullOrder == null) {
                    log.w { "Reorder of playlist $playlistId rejected; reloading it." }
                    if (_uiState.value.currentPlaylistDetails?.id == playlistId) {
                        loadPlaylistDetails(playlistId)
                    }
                    return@launch
                }
                playlistPreferencesRepository.setPlaylistSongOrderMode(
                    playlistId,
                    MANUAL_ORDER_MODE
                )
                _uiState.update {
                    val updatedModes = it.playlistOrderModes + (playlistId to PlaylistSongsOrderMode.Manual)
                    val details = it.currentPlaylistDetails
                    if (details?.id != playlistId) {
                        return@update it.copy(playlistOrderModes = updatedModes)
                    }
                    it.copy(
                        currentPlaylistDetails = details.copy(songIds = fullOrder),
                        currentPlaylistSongs = currentSongs,
                        playlistSongsOrderMode = PlaylistSongsOrderMode.Manual,
                        playlistOrderModes = updatedModes
                    )
                }
            }
        }
    }

    fun sortPlaylists(sortOption: SortOption) {
        if (_uiState.value.currentPlaylistSortOption.storageKey == sortOption.storageKey) {
            return
        }

        _uiState.update { it.copy(currentPlaylistSortOption = sortOption) }

        val currentPlaylists = _uiState.value.playlists
        val sortedPlaylists = sortPlaylistsList(currentPlaylists, sortOption)

        _uiState.update { it.copy(playlists = sortedPlaylists.toImmutableList()) }

        viewModelScope.launch {
            playlistPreferencesRepository.setPlaylistsSortOption(sortOption.storageKey)
        }
    }

    fun sortPlaylistSongs(sortOption: SortOption) {
        val playlistId = _uiState.value.currentPlaylistDetails?.id

        if (sortOption == SortOption.SongDefaultOrder) {
            if (playlistId != null) {
                viewModelScope.launch {
                    playlistPreferencesRepository.setPlaylistSongOrderMode(
                        playlistId,
                        MANUAL_ORDER_MODE
                    )
                    loadPlaylistDetails(playlistId)
                }
            }
            return
        }

        val currentSongs = _uiState.value.currentPlaylistSongs
        viewModelScope.launch {
            val sortedSongs = withContext(Dispatchers.Default) {
                sortSongsList(currentSongs, sortOption)
            }

            _uiState.update {
                if (playlistId != it.currentPlaylistDetails?.id) {
                    return@update it
                }
                val updatedModes = if (playlistId != null) {
                    it.playlistOrderModes + (playlistId to PlaylistSongsOrderMode.Sorted(sortOption))
                } else {
                    it.playlistOrderModes
                }
                it.copy(
                    currentPlaylistSongs = sortedSongs,
                    currentPlaylistSongsSortOption = sortOption,
                    playlistSongsOrderMode = PlaylistSongsOrderMode.Sorted(sortOption),
                    playlistOrderModes = updatedModes
                )
            }

            if (playlistId != null) {
                playlistPreferencesRepository.setPlaylistSongOrderMode(
                    playlistId,
                    sortOption.storageKey
                )
            }
        }
    }

    private fun isFolderPlaylistId(playlistId: String): Boolean =
        playlistId.startsWith(FOLDER_PLAYLIST_PREFIX)

    private fun findFolder(
        targetPath: String,
        folders: List<com.hitarashi.multibox.data.model.MusicFolder>
    ): com.hitarashi.multibox.data.model.MusicFolder? {
        val queue: ArrayDeque<com.hitarashi.multibox.data.model.MusicFolder> = ArrayDeque(folders)
        while (queue.isNotEmpty()) {
            val folder = queue.removeFirst()
            if (folder.path == targetPath) {
                return folder
            }
            folder.subFolders.forEach { queue.addLast(it) }
        }
        return null
    }

    private fun com.hitarashi.multibox.data.model.MusicFolder.collectAllSongs(): List<Song> {
        return songs + subFolders.flatMap { it.collectAllSongs() }
    }

    private fun applySortToSongs(songs: List<Song>, sortOption: SortOption): List<Song> {
        return sortSongsList(songs, sortOption)
    }

    private fun sortPlaylistsList(
        playlists: List<com.hitarashi.multibox.data.model.Playlist>,
        sortOption: SortOption
    ): List<com.hitarashi.multibox.data.model.Playlist> {
        return when (sortOption) {
            SortOption.PlaylistNameAZ -> playlists.sortedWith(
                compareBy<com.hitarashi.multibox.data.model.Playlist> { it.name.lowercase() }
                    .thenByDescending { it.lastModified }
                    .thenBy { it.id }
            )
            SortOption.PlaylistNameZA -> playlists.sortedWith(
                compareByDescending<com.hitarashi.multibox.data.model.Playlist> { it.name.lowercase() }
                    .thenByDescending { it.lastModified }
                    .thenBy { it.id }
            )
            SortOption.PlaylistDateCreated -> playlists.sortedWith(
                compareByDescending<com.hitarashi.multibox.data.model.Playlist> { it.lastModified }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.PlaylistDateCreatedAsc -> playlists.sortedWith(
                compareBy<com.hitarashi.multibox.data.model.Playlist> { it.lastModified }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id }
            )
            else -> playlists.sortedWith(
                compareBy<com.hitarashi.multibox.data.model.Playlist> { it.name.lowercase() }
                    .thenByDescending { it.lastModified }
                    .thenBy { it.id }
            )
        }
    }

    private fun sortSongsList(
        songs: List<Song>,
        sortOption: SortOption
    ): List<Song> {
        return when (sortOption) {
            SortOption.SongTitleAZ -> songs.sortedWith(
                compareBy<Song> { it.title.lowercase() }
                    .thenBy { it.artist.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongTitleZA -> songs.sortedWith(
                compareByDescending<Song> { it.title.lowercase() }
                    .thenBy { it.artist.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongArtist -> songs.sortedWith(
                compareBy<Song> { it.artist.lowercase() }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongArtistDesc -> songs.sortedWith(
                compareByDescending<Song> { it.artist.lowercase() }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongAlbum -> songs.sortedWith(
                compareBy<Song> { it.album.lowercase() }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongAlbumDesc -> songs.sortedWith(
                compareByDescending<Song> { it.album.lowercase() }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongDuration -> songs.sortedWith(
                compareByDescending<Song> { it.duration }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongDurationAsc -> songs.sortedWith(
                compareBy<Song> { it.duration }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongDateAdded -> songs.sortedWith(
                compareByDescending<Song> { it.dateAdded }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongDateAddedAsc -> songs.sortedWith(
                compareBy<Song> { it.dateAdded }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongDateModified -> songs.sortedWith(
                compareByDescending<Song> { it.dateModified }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            SortOption.SongDateModifiedAsc -> songs.sortedWith(
                compareBy<Song> { it.dateModified }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            else -> songs
        }
    }

    private fun decodeOrderMode(value: String): PlaylistSongsOrderMode {
        return if (value == MANUAL_ORDER_MODE) {
            PlaylistSongsOrderMode.Manual
        } else {
            val option = SortOption.fromStorageKey(value, SortOption.SONGS, SortOption.SongTitleAZ)
            PlaylistSongsOrderMode.Sorted(option)
        }
    }

    /**
     * Delete multiple playlists in batch
     */
    fun deletePlaylistsInBatch(playlistIds: List<String>) {
        viewModelScope.launch {
            playlistIds.forEach { playlistId ->
                if (!isFolderPlaylistId(playlistId)) {
                    playlistPreferencesRepository.deletePlaylist(playlistId)
                }
            }
        }
    }

    /**
     * Merge selected playlists into a new playlist
     * Collects all songs from all selected playlists (removing duplicates)
     */
    fun mergeSelectedPlaylists(playlistIds: List<String>, newPlaylistName: String) {
        if (newPlaylistName.isBlank()) return

        viewModelScope.launch {
            try {
                val selectedPlaylists = _uiState.value.playlists.filter { it.id in playlistIds }
                val mergedSongIds = selectedPlaylists
                    .flatMap { it.songIds }
                    .distinct()
                    .toList()

                if (mergedSongIds.isNotEmpty()) {
                    playlistPreferencesRepository.createPlaylist(newPlaylistName, mergedSongIds)
                    _playlistCreationEvent.emit(true)
                }
            } catch (e: Exception) {
                log.e(e) { "Error merging playlists" }
            }
        }
    }

    /**
     * Get all playlists with their song data for bulk operations
     */
    suspend fun getPlaylistsWithSongs(playlistIds: List<String>): List<Pair<Playlist, List<Song>>> {
        return try {
            val selectedPlaylists = _uiState.value.playlists.filter { it.id in playlistIds }
            selectedPlaylists.map { playlist ->
                val songs = musicRepository.getSongsByIds(playlist.songIds).first()
                playlist to songs
            }
        } catch (e: Exception) {
            log.e(e) { "Error getting playlists with songs" }
            emptyList()
        }
    }

    /**
     * Merge multiple playlists into one new playlist
     * @param playlistIds List of playlist IDs to merge
     * @param newPlaylistName Name for the merged playlist
     */
    fun mergePlaylistsIntoOne(playlistIds: List<String>, newPlaylistName: String) {
        if (playlistIds.isEmpty() || newPlaylistName.isEmpty()) return

        viewModelScope.launch {
            try {
                val currentPlaylists = _uiState.value.playlists

                val allSongs = mutableSetOf<String>()
                playlistIds.forEach { playlistId ->
                    val playlist = currentPlaylists.find { it.id == playlistId }
                    if (playlist != null) {
                        allSongs.addAll(playlist.songIds)
                    }
                }

                playlistPreferencesRepository.createPlaylist(
                    name = newPlaylistName,
                    songIds = allSongs.toList(),
                    isQueueGenerated = false
                )

                log.d { "Successfully merged ${playlistIds.size} playlists into '$newPlaylistName' with ${allSongs.size} total unique songs" }

            } catch (e: Exception) {
                log.e(e) { "Error merging playlists" }
            }
        }
    }

    /**
     * Export selected playlists as M3U files to device storage
     */
    fun exportPlaylistsAsM3u(playlistIds: List<String>) {
        if (playlistIds.isEmpty()) return

        viewModelScope.launch {
            val playlistsWithSongs = getPlaylistsWithSongs(playlistIds)
            platformGateway.exportPlaylistsAsM3u(playlistsWithSongs)
        }
    }
}
