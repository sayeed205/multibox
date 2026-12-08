package com.hitarashi.multibox.presentation.viewmodel

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.R
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.data.applemusic.AppleAlbumDetailBundle
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.applemusic.TelegramVariantKey
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.repository.MusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AlbumTrackEntry(
    val key: String,
    val appleTrackId: String?,
    val trackNumber: Int,
    val discNumber: Int,
    val title: String,
    val artistName: String,
    val durationMs: Long,
    val contentRating: String? = null,
    val hasLyrics: Boolean = false,
    val audioTraits: List<String> = emptyList(),
    val ownedSong: Song? = null,
    val isHighlighted: Boolean = false,
    val downloadState: TelegramDownloadState? = null,
    val workName: String? = null,
    val movementName: String? = null,
    val movementNumber: Int? = null,
    val movementCount: Int? = null,
    val composerName: String? = null
) {
    val isOwned: Boolean get() = ownedSong != null
}

data class AlbumDetailUiState(
    val album: Album? = null,
    val songs: List<Song> = emptyList(),
    val officialTrackRows: List<AlbumTrackEntry> = emptyList(),
    val appleAlbum: AppleMusicAlbumSummary? = null,
    val albumArtists: List<AppleMusicArtistSummary> = emptyList(),
    val highlightTrackId: String? = null,
    val isPreviewOnly: Boolean = false,
    val ownedCount: Int = 0,
    val downloadedCount: Int = 0,
    val downloadingCount: Int = 0,
    val aggregateDownloadProgress: Float = 0f,
    val isLoading: Boolean = false,
    val isLoadingAppleDetails: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class AlbumDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val telegramDownloadManager: TelegramDownloadManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(AlbumDetailUiState())
    val uiState: StateFlow<AlbumDetailUiState> = _uiState.asStateFlow()

    private val rawAlbumIdParam: String? = savedStateHandle.get<String>("albumId")
        ?.let { raw -> if ('%' in raw) java.net.URLDecoder.decode(raw, "UTF-8") else raw }
    private val highlightTrackId: String? = savedStateHandle.get<String>("highlightTrackId")
        ?.let { raw -> if ('%' in raw) java.net.URLDecoder.decode(raw, "UTF-8") else raw }
        ?.takeIf { it.isNotBlank() }

    private var trackIdBySongId: Map<Long, String> = emptyMap()

    init {
        if (!rawAlbumIdParam.isNullOrBlank()) {
            loadAlbumData(rawAlbumIdParam)
        } else {
            _uiState.update {
                it.copy(
                    error = context.getString(R.string.album_id_not_found),
                    isLoading = false
                )
            }
        }
    }

    private fun resolveProjectionAlbumId(param: String): Long? {
        if (param.startsWith(AppleCatalogRepository.APPLE_ROUTE_PREFIX)) {
            val appleId = param.removePrefix(AppleCatalogRepository.APPLE_ROUTE_PREFIX)
                .takeIf { it.isNotBlank() } ?: return null
            return AppleCatalogRepository.stableNegativeId("tg_album", appleId)
        }
        return param.toLongOrNull()
    }

    private fun loadAlbumData(param: String) {
        val projectionAlbumId = resolveProjectionAlbumId(param)
        if (projectionAlbumId == null) {
            _uiState.update {
                it.copy(error = context.getString(R.string.invalid_album_id), isLoading = false)
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isLoadingAppleDetails = true,
                    highlightTrackId = highlightTrackId,
                    error = null
                )
            }

            val appleBundleFlow = flow<Pair<Boolean, AppleAlbumDetailBundle?>> {
                emit(true to null)
                val resolved = runCatching { appleCatalogRepository.resolveAlbumDetail(param) }
                    .getOrNull()
                emit(false to resolved)
            }

            try {
                combine(
                    musicRepository.getAlbumById(projectionAlbumId),
                    musicRepository.getSongsForAlbum(projectionAlbumId),
                    appleBundleFlow,
                    telegramDownloadManager.downloadStates
                ) { localAlbum, localSongs, (stillFetchingApple, appleBundle), downloadStates ->
                    val sortedOwned = localSongs.sortedWith(
                        compareBy<Song> { it.discNumber ?: 1 }
                            .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                            .thenBy { it.title.lowercase() }
                    )

                    val songIds = sortedOwned.mapNotNull { it.id.toLongOrNull() }
                    if (songIds.isNotEmpty()) {
                        trackIdBySongId = telegramDownloadManager.resolveTrackIdMapForSongIds(songIds)
                    }

                    val effectiveAlbum = localAlbum ?: appleBundle?.appleAlbum?.let { summary ->
                        Album(
                            id = appleBundle.projectionAlbumId,
                            title = summary.title,
                            artist = summary.artistName,
                            year = summary.releaseDate?.take(4)?.toIntOrNull() ?: 0,
                            dateAdded = 0L,
                            albumArtUriString = summary.artworkUrl(1200),
                            songCount = summary.trackCount.takeIf { it > 0 } ?: appleBundle.tracks.size,
                            albumArtist = summary.artistName
                        )
                    }

                    if (effectiveAlbum == null) {
                        if (stillFetchingApple) {
                            return@combine AlbumDetailUiState(
                                highlightTrackId = highlightTrackId,
                                isLoading = true,
                                isLoadingAppleDetails = true
                            )
                        }
                        return@combine AlbumDetailUiState(
                            error = context.getString(R.string.album_not_found),
                            isLoading = false,
                            isLoadingAppleDetails = false
                        )
                    }

                    val ownedBySongId = sortedOwned.associateBy { it.id.toLongOrNull() }
                    val rows = buildTrackEntries(
                        ownedSongs = sortedOwned,
                        ownedBySongId = ownedBySongId,
                        appleBundle = appleBundle,
                        downloadStates = downloadStates
                    )

                    val ownedTelegram = sortedOwned.filter { it.isTelegramTrack }
                    val downloadedCount = ownedTelegram.count { it.isOfflineDownloaded }
                    val activeDownloadStates = sortedOwned.mapNotNull { song ->
                        val trackId = song.id.toLongOrNull()?.let { trackIdBySongId[it] } ?: return@mapNotNull null
                        activeDownloadStateForTrack(trackId, downloadStates)
                    }
                    val downloadingCount = activeDownloadStates.count {
                        it is TelegramDownloadState.Queued || it is TelegramDownloadState.Downloading
                    }
                    val avgProgress = if (ownedTelegram.isEmpty()) {
                        0f
                    } else {
                        val inFlightSum = activeDownloadStates.sumOf { st ->
                            when (st) {
                                is TelegramDownloadState.Downloading -> st.progress.toDouble()
                                else -> 0.0
                            }
                        }.toFloat()
                        ((downloadedCount + inFlightSum) / ownedTelegram.size.toFloat()).coerceIn(0f, 1f)
                    }

                    AlbumDetailUiState(
                        album = effectiveAlbum,
                        songs = sortedOwned,
                        officialTrackRows = rows,
                        appleAlbum = appleBundle?.appleAlbum,
                        albumArtists = appleBundle?.artists.orEmpty(),
                        highlightTrackId = highlightTrackId,
                        isPreviewOnly = sortedOwned.isEmpty() && appleBundle != null,
                        ownedCount = sortedOwned.size,
                        downloadedCount = downloadedCount,
                        downloadingCount = downloadingCount,
                        aggregateDownloadProgress = avgProgress,
                        isLoading = false,
                        isLoadingAppleDetails = stillFetchingApple
                    )
                }
                    .catch { e ->
                        emit(
                            AlbumDetailUiState(
                                error = context.getString(R.string.error_loading_album, e.localizedMessage ?: ""),
                                isLoading = false,
                                isLoadingAppleDetails = false
                            )
                        )
                    }
                    .collect { state ->
                        _uiState.value = state
                    }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        error = context.getString(R.string.error_loading_album, e.localizedMessage ?: ""),
                        isLoading = false,
                        isLoadingAppleDetails = false
                    )
                }
            }
        }
    }

    private fun buildTrackEntries(
        ownedSongs: List<Song>,
        ownedBySongId: Map<Long?, Song>,
        appleBundle: AppleAlbumDetailBundle?,
        downloadStates: Map<TelegramVariantKey, TelegramDownloadState>
    ): List<AlbumTrackEntry> {
        val officialTracks = appleBundle?.tracks.orEmpty()
        if (officialTracks.isEmpty()) {
            return ownedSongs.map { song ->
                val trackId = song.id.toLongOrNull()?.let { trackIdBySongId[it] }
                AlbumTrackEntry(
                    key = "owned_${song.id}",
                    appleTrackId = trackId,
                    trackNumber = song.trackNumber,
                    discNumber = song.discNumber ?: 1,
                    title = song.title,
                    artistName = song.displayArtist,
                    durationMs = song.duration,
                    ownedSong = song,
                    isHighlighted = trackId != null && trackId == highlightTrackId,
                    downloadState = trackId?.let { activeDownloadStateForTrack(it, downloadStates) }
                )
            }
        }

        val usedOwnedSongIds = HashSet<String>()
        val rows = ArrayList<AlbumTrackEntry>(officialTracks.size + ownedSongs.size)

        officialTracks.forEachIndexed { idx, meta ->
            val matchedSongId = appleBundle?.ownedTrackToSongId?.get(meta.trackId)
            val ownedSong = matchedSongId?.let { ownedBySongId[it] }
                ?: ownedSongs.firstOrNull { song ->
                    song.id !in usedOwnedSongIds &&
                        song.title.equals(meta.title, ignoreCase = true) &&
                        (meta.trackNumber <= 0 || song.trackNumber <= 0 || song.trackNumber == meta.trackNumber)
                }
            if (ownedSong != null) usedOwnedSongIds.add(ownedSong.id)

            rows += AlbumTrackEntry(
                key = "apple_${meta.trackId}_$idx",
                appleTrackId = meta.trackId,
                trackNumber = meta.trackNumber.takeIf { it > 0 } ?: (idx + 1),
                discNumber = meta.discNumber.coerceAtLeast(1),
                title = meta.title,
                artistName = meta.artistName,
                durationMs = meta.durationMs,
                contentRating = meta.contentRating,
                hasLyrics = meta.hasLyrics,
                audioTraits = meta.audioTraits,
                ownedSong = ownedSong,
                isHighlighted = meta.trackId == highlightTrackId,
                downloadState = activeDownloadStateForTrack(meta.trackId, downloadStates),
                workName = meta.workName,
                movementName = meta.movementName,
                movementNumber = meta.movementNumber,
                movementCount = meta.movementCount,
                composerName = meta.composerName
            )
        }

        // Preserve any owned tracks linked to this album that were not returned in Apple's list
        ownedSongs.filterNot { it.id in usedOwnedSongIds }.forEach { extra ->
            val trackId = extra.id.toLongOrNull()?.let { trackIdBySongId[it] }
            rows += AlbumTrackEntry(
                key = "extra_${extra.id}",
                appleTrackId = trackId,
                trackNumber = extra.trackNumber,
                discNumber = extra.discNumber ?: 1,
                title = extra.title,
                artistName = extra.displayArtist,
                durationMs = extra.duration,
                ownedSong = extra,
                isHighlighted = trackId != null && trackId == highlightTrackId,
                downloadState = trackId?.let { activeDownloadStateForTrack(it, downloadStates) }
            )
        }

        return rows
    }

    private fun activeDownloadStateForTrack(
        trackId: String,
        downloadStates: Map<TelegramVariantKey, TelegramDownloadState>
    ): TelegramDownloadState? {
        return downloadStates.entries.firstOrNull { it.key.appleTrackId == trackId }?.value
    }

    fun downloadAllOwned() {
        val pendingIds = _uiState.value.songs
            .filter { it.isTelegramTrack && !it.isOfflineDownloaded }
            .mapNotNull { it.id.toLongOrNull() }
        if (pendingIds.isEmpty()) return
        viewModelScope.launch {
            telegramDownloadManager.enqueueBatchDownloadBySongIds(pendingIds)
        }
    }

    fun downloadSingleSong(song: Song) {
        val songId = song.id.toLongOrNull() ?: return
        viewModelScope.launch {
            telegramDownloadManager.enqueueDownloadBySongId(songId)
        }
    }

    fun removeSingleSongDownload(song: Song) {
        val songId = song.id.toLongOrNull() ?: return
        viewModelScope.launch {
            telegramDownloadManager.deleteBatchDownloadsBySongIds(listOf(songId))
        }
    }

    fun removeAllAlbumDownloads() {
        val downloadedIds = _uiState.value.songs
            .filter { it.isOfflineDownloaded }
            .mapNotNull { it.id.toLongOrNull() }
        if (downloadedIds.isEmpty()) return
        viewModelScope.launch {
            telegramDownloadManager.deleteBatchDownloadsBySongIds(downloadedIds)
        }
    }

    /** Re-attempts loading the album after a failure (wired to the error-state retry button). */
    fun retry() {
        rawAlbumIdParam?.let { loadAlbumData(it) }
    }

    fun update(songs: List<Song>) {
        _uiState.update {
            it.copy(
                isLoading = false,
                songs = songs
            )
        }
    }
}
