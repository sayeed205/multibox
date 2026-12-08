package com.hitarashi.multibox.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.R
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistDetail
import com.hitarashi.multibox.data.applemusic.AppleArtistDetailBundle
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.applemusic.TelegramVariantKey
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.ArtistImageRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.utils.GenreParser
import com.hitarashi.multibox.utils.LocalArtworkUri
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Holds the full UI state for ArtistDetailScreen.
 *
 * [effectiveImageUrl] is the resolved image to display (custom takes priority over fallback).
 * It is updated after artist data loads and again whenever the user changes the custom image.
 *
 * [albumsCollapsedByDefault] is the "start with albums collapsed" preference, read once per load
 * and set in the same update as [albumSections], so the first frame never shows them expanded.
 */
data class ArtistDetailUiState(
    val artist: Artist? = null,
    val songs: List<Song> = emptyList(),
    val albumSections: List<ArtistAlbumSection> = emptyList(),
    val albumsCollapsedByDefault: Boolean = false,
    val effectiveImageUrl: String? = null,
    val appleArtistDetail: AppleMusicArtistDetail? = null,
    val ownedTrackToSongId: Map<String, Long> = emptyMap(),
    val ownedAlbumIds: Set<String> = emptySet(),
    val isPreviewOnly: Boolean = false,
    val downloadedCount: Int = 0,
    val downloadingCount: Int = 0,
    val aggregateDownloadProgress: Float = 0f,
    val isLoading: Boolean = false,
    val error: String? = null
)

@Immutable
data class ArtistAlbumSection(
    val albumId: Long,
    val title: String,
    val year: Int?,
    val albumArtUriString: String?,
    val songs: List<Song>,
    /** The genre most of the album's tracks share, or null when none is tagged. */
    val genre: String? = null
)

@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val artistImageRepository: ArtistImageRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val telegramDownloadManager: TelegramDownloadManager,
    val themeStateHolder: ThemeStateHolder,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArtistDetailUiState())
    val uiState: StateFlow<ArtistDetailUiState> = _uiState.asStateFlow()

    /**
     * Pre-warmed color scheme for the current artist image.
     * This is populated synchronously (from the processor's LRU/DB cache) before [uiState]
     * marks [ArtistDetailUiState.isLoading] = false, so the screen has the correct palette
     * on its very first composition — no flash from system colors.
     *
     * Consumers should read this directly instead of calling [ThemeStateHolder.getAlbumColorSchemeFlow]
     * in order to avoid the initial-null-emission that causes the flash.
     */
    private val _artistColorScheme = MutableStateFlow<ColorSchemePair?>(null)
    val artistColorScheme: StateFlow<ColorSchemePair?> = _artistColorScheme.asStateFlow()

    /**
     * Album sections the user expanded or collapsed on this visit, by [collapseKey]. Sections not
     * listed follow [ArtistDetailUiState.albumsCollapsedByDefault] (see [isAlbumSectionExpanded]).
     * Held here rather than in the screen so the choice survives configuration changes and
     * coming back from another destination.
     */
    private val _albumExpansionOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val albumExpansionOverrides: StateFlow<Map<String, Boolean>> = _albumExpansionOverrides.asStateFlow()

    private data class ArtistCombinedInputs(
        val localArtist: Artist?,
        val localSongs: List<Song>,
        val groupLocalAlbumsByTitle: Boolean,
        val appleState: Pair<Boolean, AppleArtistDetailBundle?>,
        val downloadStates: Map<TelegramVariantKey, TelegramDownloadState>
    )

    init {
        savedStateHandle.getStateFlow<String?>("artistId", null)
            .onEach { rawIdString ->
                val decoded = rawIdString?.let { raw ->
                    if ('%' in raw) java.net.URLDecoder.decode(raw, "UTF-8") else raw
                }
                if (!decoded.isNullOrBlank()) {
                    loadArtistData(decoded)
                } else {
                    _uiState.update { it.copy(error = context.getString(R.string.artist_id_not_found), isLoading = false) }
                }
            }
            .launchIn(viewModelScope)
    }

    private var currentLoadJob: Job? = null
    private var loadedArtistParam: String? = null
    private var trackIdBySongId: Map<Long, String> = emptyMap()

    private fun resolveProjectionArtistId(param: String): Long? {
        if (param.startsWith(AppleCatalogRepository.APPLE_ROUTE_PREFIX)) {
            val appleId = param.removePrefix(AppleCatalogRepository.APPLE_ROUTE_PREFIX)
                .takeIf { it.isNotBlank() } ?: return null
            return AppleCatalogRepository.stableNegativeId("tg_artist", appleId)
        }
        return param.toLongOrNull()
    }

    private fun loadArtistData(param: String) {
        loadedArtistParam = param
        val id = resolveProjectionArtistId(param)
        if (id == null) {
            _uiState.update {
                it.copy(error = context.getString(R.string.invalid_artist_id), isLoading = false)
            }
            return
        }
        currentLoadJob?.cancel()
        currentLoadJob = viewModelScope.launch {
            Timber.tag("ArtistDebug").d("loadArtistData: param=$param projId=$id")
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                // "Start with": a page that is already open keeps its layout if the setting changes.
                val albumsCollapsedByDefault =
                    userPreferencesRepository.artistAlbumsCollapsedByDefaultFlow.first()
                val artistDetailsFlow = musicRepository.getArtistById(id)
                val artistSongsFlow = musicRepository.getSongsForArtist(id)
                val appleDetailFlow = flow<Pair<Boolean, AppleArtistDetailBundle?>> {
                    emit(true to null)
                    val resolved = runCatching { appleCatalogRepository.resolveArtistDetail(param) }
                        .getOrNull()
                    emit(false to resolved)
                }

                combine(
                    artistDetailsFlow,
                    artistSongsFlow,
                    userPreferencesRepository.groupLocalAlbumsByTitleFlow,
                    appleDetailFlow,
                    telegramDownloadManager.downloadStates
                ) { artist, songs, groupLocalAlbumsByTitle, appleState, downloadStates ->
                    ArtistCombinedInputs(
                        localArtist = artist,
                        localSongs = songs,
                        groupLocalAlbumsByTitle = groupLocalAlbumsByTitle,
                        appleState = appleState,
                        downloadStates = downloadStates
                    )
                }
                    .catch { e ->
                        _uiState.update {
                            it.copy(
                                error = context.getString(R.string.error_loading_artist, e.localizedMessage ?: ""),
                                isLoading = false
                            )
                        }
                    }
                    .collect { inputs ->
                        val (stillFetchingApple, appleBundle) = inputs.appleState
                        val effectiveArtist = inputs.localArtist ?: appleBundle?.detail?.artist?.let { appleArtist ->
                            Artist(
                                id = appleBundle.projectionArtistId,
                                name = appleArtist.name,
                                songCount = 0,
                                imageUrl = appleArtist.artworkUrl(800),
                                customImageUri = null
                            )
                        }

                        if (effectiveArtist == null) {
                            if (!stillFetchingApple) {
                                _uiState.update {
                                    it.copy(error = context.getString(R.string.could_not_find_artist), isLoading = false)
                                }
                            }
                            return@collect
                        }

                        val albumSections = buildAlbumSections(inputs.localSongs, inputs.groupLocalAlbumsByTitle)
                        val orderedSongs = albumSections.flatMap { it.songs }
                        val songIds = orderedSongs.mapNotNull { it.id.toLongOrNull() }
                        if (songIds.isNotEmpty()) {
                            trackIdBySongId = telegramDownloadManager.resolveTrackIdMapForSongIds(songIds)
                        }

                        val resolvedAppleImage = appleBundle?.detail?.artist?.artworkUrl(1000)
                        val effectiveUrl = try {
                            if (!effectiveArtist.customImageUri.isNullOrBlank()) {
                                artistImageRepository.getEffectiveArtistImageUrl(
                                    artistId = effectiveArtist.id,
                                    artistName = effectiveArtist.name
                                )
                            } else {
                                resolvedAppleImage ?: artistImageRepository.getEffectiveArtistImageUrl(
                                    artistId = effectiveArtist.id,
                                    artistName = effectiveArtist.name
                                )
                            }
                        } catch (e: Exception) {
                            Timber.tag("ArtistDebug").w("Failed to resolve effective artist image: ${e.message}")
                            resolvedAppleImage ?: effectiveArtist.effectiveImageUrl
                        }

                        val newScheme = if (!effectiveUrl.isNullOrBlank()) {
                            try {
                                themeStateHolder.getOrGenerateColorScheme(effectiveUrl)
                            } catch (e: Exception) {
                                Timber.tag("ArtistDebug").w("Color scheme pre-warm failed: ${e.message}")
                                null
                            }
                        } else null

                        val ownedTelegram = orderedSongs.filter { it.isTelegramTrack }
                        val downloadedCount = ownedTelegram.count { it.isOfflineDownloaded }
                        val activeStates = orderedSongs.mapNotNull { song ->
                            val trackId = song.id.toLongOrNull()?.let { trackIdBySongId[it] } ?: return@mapNotNull null
                            inputs.downloadStates.entries.firstOrNull { it.key.appleTrackId == trackId }?.value
                        }
                        val downloadingCount = activeStates.count {
                            it is TelegramDownloadState.Queued || it is TelegramDownloadState.Downloading
                        }
                        val aggregateProgress = if (ownedTelegram.isEmpty()) {
                            0f
                        } else {
                            val inFlight = activeStates.sumOf { st ->
                                if (st is TelegramDownloadState.Downloading) st.progress.toDouble() else 0.0
                            }.toFloat()
                            ((downloadedCount + inFlight) / ownedTelegram.size.toFloat()).coerceIn(0f, 1f)
                        }

                        _artistColorScheme.value = newScheme
                        pruneAlbumExpansionOverrides(albumSections)
                        _uiState.value = ArtistDetailUiState(
                            artist = effectiveArtist.copy(
                                imageUrl = if (effectiveArtist.customImageUri.isNullOrBlank()) effectiveUrl else effectiveArtist.imageUrl
                            ),
                            songs = orderedSongs,
                            albumSections = albumSections,
                            albumsCollapsedByDefault = albumsCollapsedByDefault,
                            effectiveImageUrl = effectiveUrl,
                            appleArtistDetail = appleBundle?.detail,
                            ownedTrackToSongId = appleBundle?.ownedTrackToSongId.orEmpty(),
                            ownedAlbumIds = appleBundle?.ownedAlbumIds.orEmpty(),
                            isPreviewOnly = orderedSongs.isEmpty() && appleBundle != null,
                            downloadedCount = downloadedCount,
                            downloadingCount = downloadingCount,
                            aggregateDownloadProgress = aggregateProgress,
                            isLoading = false
                        )
                    }

            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        error = context.getString(R.string.error_loading_artist, e.localizedMessage ?: ""),
                        isLoading = false
                    )
                }
            }
        }
    }

    /** Re-attempts loading the artist after a failure (wired to the error-state retry button). */
    fun retry() {
        loadedArtistParam?.let { loadArtistData(it) }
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

    fun removeAllArtistDownloads() {
        val downloadedIds = _uiState.value.songs
            .filter { it.isOfflineDownloaded }
            .mapNotNull { it.id.toLongOrNull() }
        if (downloadedIds.isEmpty()) return
        viewModelScope.launch {
            telegramDownloadManager.deleteBatchDownloadsBySongIds(downloadedIds)
        }
    }

    fun setCustomImage(sourceUri: Uri) {
        val artistId = _uiState.value.artist?.id ?: return
        viewModelScope.launch {
            try {
                val internalPath = artistImageRepository.setCustomArtistImage(context, artistId, sourceUri)
                if (!internalPath.isNullOrBlank()) {
                    val oldEffectiveUrl = _uiState.value.effectiveImageUrl

                    if (!oldEffectiveUrl.isNullOrBlank() && oldEffectiveUrl != internalPath) {
                        themeStateHolder.forceRegenerateColorScheme(oldEffectiveUrl)
                    }
                    val newScheme = try {
                        themeStateHolder.forceRegenerateColorScheme(internalPath)
                        themeStateHolder.getOrGenerateColorScheme(internalPath)
                    } catch (e: Exception) {
                        Timber.tag("ArtistDebug").w("Failed to regenerate color scheme for custom image: ${e.message}")
                        null
                    }

                    _artistColorScheme.value = newScheme
                    _uiState.update { state ->
                        val effectiveUrlWithBust = "$internalPath?t=${System.currentTimeMillis()}"
                        state.copy(
                            effectiveImageUrl = effectiveUrlWithBust,
                            artist = state.artist?.copy(customImageUri = internalPath)
                        )
                    }
                }
            } catch (e: Exception) {
                Timber.tag("ArtistDebug").e("Failed to set custom image: ${e.message}")
            }
        }
    }

    /**
     * Called when the user wants to revert to the folder/cached artist image.
     */
    fun clearCustomImage() {
        val artist = _uiState.value.artist ?: return
        viewModelScope.launch {
            try {
                val oldEffectiveUrl = _uiState.value.effectiveImageUrl
                artistImageRepository.clearCustomArtistImage(context, artist.id)

                val fallbackUrl = artistImageRepository.getArtistImageUrl(artist.name, artist.id)
                val newEffectiveUrl = fallbackUrl.takeIf { !it.isNullOrBlank() }

                if (!oldEffectiveUrl.isNullOrBlank()) {
                    themeStateHolder.forceRegenerateColorScheme(oldEffectiveUrl)
                }

                val newScheme = if (!newEffectiveUrl.isNullOrBlank()) {
                    try {
                        themeStateHolder.getOrGenerateColorScheme(newEffectiveUrl)
                    } catch (e: Exception) {
                        Timber.tag("ArtistDebug").w("Failed to regenerate palette after clear: ${e.message}")
                        null
                    }
                } else null

                _artistColorScheme.value = newScheme
                _uiState.update { state ->
                    state.copy(
                        effectiveImageUrl = newEffectiveUrl,
                        artist = state.artist?.copy(customImageUri = null, imageUrl = fallbackUrl)
                    )
                }

            } catch (e: Exception) {
                Timber.tag("ArtistDebug").e("Failed to clear custom image: ${e.message}")
            }
        }
    }

    fun removeSongFromAlbumSection(songId: String) {
        val updatedState = _uiState.updateAndGet { currentState ->
            val updatedAlbumSections = currentState.albumSections.map { section ->
                val updatedSongs = section.songs.filterNot { it.id == songId }
                section.copy(songs = updatedSongs)
            }.filter { it.songs.isNotEmpty() }

            currentState.copy(
                albumSections = updatedAlbumSections,
                songs = currentState.songs.filterNot { it.id == songId }
            )
        }
        pruneAlbumExpansionOverrides(updatedState.albumSections)
    }

    /** Expands or collapses one album section, keyed by [collapseKey], for the rest of this visit. */
    fun setAlbumSectionExpanded(sectionKey: String, expanded: Boolean) {
        _albumExpansionOverrides.update { it + (sectionKey to expanded) }
    }

    /** Expands or collapses every album section of the artist ("Expand all" / "Collapse all"). */
    fun setAllAlbumSectionsExpanded(expanded: Boolean) {
        _albumExpansionOverrides.value = _uiState.value.albumSections
            .filter { it.songs.isNotEmpty() }
            .associate { it.collapseKey() to expanded }
    }

    /** Drops the choices made for albums the artist no longer has. */
    private fun pruneAlbumExpansionOverrides(sections: List<ArtistAlbumSection>) {
        val currentKeys = sections.mapTo(HashSet()) { it.collapseKey() }
        _albumExpansionOverrides.update { overrides -> overrides.filterKeys { it in currentKeys } }
    }
}

private val songDisplayComparator = compareBy<Song> { it.discNumber ?: 1 }
    .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
    .thenBy { it.title.lowercase() }

internal fun buildAlbumSections(
    songs: List<Song>,
    groupLocalAlbumsByTitle: Boolean = false
): List<ArtistAlbumSection> {
    if (songs.isEmpty()) return emptyList()

    val sections = songs
        .groupBy { song ->
            val title = if (groupLocalAlbumsByTitle && LocalArtworkUri.isLikelyLocalMedia(song.contentUriString)) {
                song.album.trim().lowercase()
            } else {
                song.album
            }
            song.albumId to title
        }
        .map { (key, albumSongs) ->
            val sortedSongs = albumSongs.sortedWith(songDisplayComparator)
            val albumYear = albumSongs.mapNotNull { song -> song.year.takeIf { it > 0 } }.maxOrNull()
            val albumArtUri = albumSongs.firstNotNullOfOrNull { it.albumArtUriString }
            ArtistAlbumSection(
                albumId = key.first,
                title = albumSongs.first().album.ifBlank { "Unknown Album" },
                year = albumYear,
                albumArtUriString = albumArtUri,
                songs = sortedSongs,
                // Track order settles ties, so a two-genre album shows its first track's genre.
                genre = GenreParser.dominantGenre(sortedSongs.map { it.genre })
            )
        }

    val (withYear, withoutYear) = sections.partition { it.year != null }
    val withYearSorted = withYear.sortedWith(
        compareByDescending<ArtistAlbumSection> { it.year ?: Int.MIN_VALUE }
            .thenBy { it.title.lowercase() }
    )
    val withoutYearSorted = withoutYear.sortedBy { it.title.lowercase() }

    return withYearSorted + withoutYearSorted
}
