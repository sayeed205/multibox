package com.hitarashi.multibox.shared.presentation.viewmodel

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.model.SearchFilterType
import com.hitarashi.multibox.data.model.SearchHistoryItem
import com.hitarashi.multibox.data.model.SearchResultItem
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.presentation.viewmodel.OwnerStack
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppleMusicOnlineSearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val songs: ImmutableList<AppleMusicTrackMetadata> = persistentListOf(),
    val albums: ImmutableList<AppleMusicAlbumSummary> = persistentListOf(),
    val artists: ImmutableList<AppleMusicArtistSummary> = persistentListOf()
) {
    val hasAnyResults: Boolean
        get() = songs.isNotEmpty() || albums.isNotEmpty() || artists.isNotEmpty()
}

/**
 * Manages search state and operations.
 * Extracted from PlayerViewModel to improve modularity.
 *
 * Responsibilities:
 * - Search query execution
 * - Search filter management
 * - Search history CRUD operations
 */
@OptIn(ExperimentalAtomicApi::class)
open class SearchStateHolder(
    private val musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository?,
    private val appleCatalogRepository: AppleCatalogRepository?
) {
    constructor(musicRepository: MusicRepository) : this(musicRepository, null, null)
    constructor(
        musicRepository: MusicRepository,
        userPreferencesRepository: UserPreferencesRepository?
    ) : this(musicRepository, userPreferencesRepository, null)
    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }

    private data class SearchRequest(
        val query: String,
        val filter: SearchFilterType,
        val requestId: Long,
        // A filter change re-runs a query the user already finished typing, so it skips the
        // typing debounce.
        val immediate: Boolean = false,
    )

    private val _searchResults = MutableStateFlow<ImmutableList<SearchResultItem>>(persistentListOf())
    val searchResults = _searchResults.asStateFlow()

    private val _selectedSearchFilter = MutableStateFlow(SearchFilterType.ALL)
    val selectedSearchFilter = _selectedSearchFilter.asStateFlow()

    private val _searchHistory = MutableStateFlow<ImmutableList<SearchHistoryItem>>(persistentListOf())
    val searchHistory = _searchHistory.asStateFlow()

    private val _onlineSearchState = MutableStateFlow(AppleMusicOnlineSearchUiState())
    val onlineSearchState = _onlineSearchState.asStateFlow()

    // Replays the latest request so a collector restarted for another PlayerViewModel resumes
    // the current search; the request id check below drops a replayed query that is stale.
    private val searchRequests = MutableSharedFlow<SearchRequest>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val latestSearchRequestId = AtomicLong(0L)

    private var scope: CoroutineScope? = null
    private var searchJob: Job? = null
    private val owners = OwnerStack<CoroutineScope> { it }

    /**
     * Initialize with ViewModel scope.
     */
    fun initialize(scope: CoroutineScope) {
        owners.push(scope)
        this.scope = scope
        observeSearchRequests()
    }

    @OptIn(FlowPreview::class)
    private fun observeSearchRequests() {
        searchJob?.cancel()
        searchJob = scope?.launch {
            searchRequests
                .debounce { request -> if (request.immediate) 0L else SEARCH_DEBOUNCE_MS }
                .collectLatest { request ->
                    val normalizedQuery = request.query

                    if (normalizedQuery.isBlank()) {
                        if (_searchResults.value.isNotEmpty()) {
                            _searchResults.value = persistentListOf()
                        }
                        if (_onlineSearchState.value != AppleMusicOnlineSearchUiState()) {
                            _onlineSearchState.value = AppleMusicOnlineSearchUiState()
                        }
                        return@collectLatest
                    }

                    val offlineFlow = userPreferencesRepository?.offlineModeEnabledFlow ?: flowOf(false)
                    val catalogRepo = appleCatalogRepository
                    val onlineSearchJob = if (
                        catalogRepo != null &&
                        normalizedQuery.length >= 2 &&
                        request.filter != SearchFilterType.PLAYLISTS &&
                        request.filter != SearchFilterType.LYRICS
                    ) {
                        scope?.launch {
                            val isOffline = runCatching { offlineFlow.first() }.getOrDefault(false)
                            if (isOffline) {
                                _onlineSearchState.value = AppleMusicOnlineSearchUiState()
                                return@launch
                            }
                            _onlineSearchState.value = AppleMusicOnlineSearchUiState(
                                query = normalizedQuery,
                                isLoading = true
                            )
                            val rawCatalog = runCatching {
                                catalogRepo.searchAppleCatalog(normalizedQuery, limit = 15)
                            }.getOrNull()
                            if (request.requestId != latestSearchRequestId.load()) return@launch
                            if (rawCatalog == null) {
                                _onlineSearchState.value = AppleMusicOnlineSearchUiState(
                                    query = normalizedQuery,
                                    isLoading = false
                                )
                                return@launch
                            }
                            scope?.launch {
                                runCatching { catalogRepo.matchAndEnrichOwnedFromSearch(rawCatalog) }
                            }
                            combine(
                                catalogRepo.observeOwnedTrackIds(),
                                catalogRepo.observeOwnedAlbumIds(),
                                catalogRepo.observeOwnedArtistIds()
                            ) { ownedTracks, ownedAlbums, ownedArtists ->
                                val showSongs = request.filter == SearchFilterType.ALL || request.filter == SearchFilterType.SONGS
                                val showAlbums = request.filter == SearchFilterType.ALL || request.filter == SearchFilterType.ALBUMS
                                val showArtists = request.filter == SearchFilterType.ALL || request.filter == SearchFilterType.ARTISTS
                                AppleMusicOnlineSearchUiState(
                                    query = normalizedQuery,
                                    isLoading = false,
                                    songs = if (showSongs) {
                                        rawCatalog.songs.filterNot { it.trackId in ownedTracks }.toImmutableList()
                                    } else persistentListOf(),
                                    albums = if (showAlbums) {
                                        rawCatalog.albums.filterNot { it.albumId in ownedAlbums }.toImmutableList()
                                    } else persistentListOf(),
                                    artists = if (showArtists) {
                                        rawCatalog.artists.filterNot { it.artistId in ownedArtists }.toImmutableList()
                                    } else persistentListOf()
                                )
                            }.collect { filteredOnline ->
                                if (request.requestId == latestSearchRequestId.load()) {
                                    _onlineSearchState.value = filteredOnline
                                }
                            }
                        }
                    } else {
                        _onlineSearchState.value = AppleMusicOnlineSearchUiState()
                        null
                    }

                    try {
                        combine(
                            musicRepository.searchAll(normalizedQuery, request.filter),
                            offlineFlow
                        ) { resultsList, offlineOnly ->
                            val visible = if (offlineOnly) {
                                resultsList.filter { item ->
                                    when (item) {
                                        is SearchResultItem.SongItem -> item.song.isPlayableOffline
                                        else -> true
                                    }
                                }
                            } else {
                                resultsList
                            }
                            visible.sortedWith(
                                compareBy { result ->
                                    when (result) {
                                        is SearchResultItem.SongItem -> 0
                                        is SearchResultItem.AlbumItem -> 1
                                        is SearchResultItem.ArtistItem -> 2
                                        is SearchResultItem.PlaylistItem -> 3
                                    }
                                }
                            )
                        }.collect { sortedResults ->
                            if (request.requestId != latestSearchRequestId.load()) {
                                return@collect
                            }

                            val immutableResults = sortedResults.toImmutableList()
                            if (_searchResults.value != immutableResults) {
                                _searchResults.value = immutableResults
                            }
                        }
                    } catch (_: CancellationException) {
                    } catch (e: Exception) {
                        if (request.requestId == latestSearchRequestId.load()) {
                            Logger.e(e) { "Error performing search for query: $normalizedQuery" }
                            _searchResults.value = persistentListOf()
                        }
                    } finally {
                        onlineSearchJob?.cancel()
                    }
                }
        }
    }

    /**
     * Selects [filterType] and re-runs the current query with it straight away, so the results
     * switch together with the chip instead of after the screen re-issues the query and the
     * typing debounce runs out.
     */
    fun updateSearchFilter(filterType: SearchFilterType) {
        val previousFilter = _selectedSearchFilter.value
        if (previousFilter == filterType) return
        if (filterType == SearchFilterType.LYRICS || previousFilter == SearchFilterType.LYRICS) {
            _searchResults.value = persistentListOf()
        }
        _selectedSearchFilter.value = filterType

        val currentQuery = searchRequests.replayCache.lastOrNull()?.query
        if (!currentQuery.isNullOrBlank()) {
            requestSearch(currentQuery, immediate = true)
        }
    }

    fun loadSearchHistory(limit: Int = 15) {
        scope?.launch {
            try {
                val history = withContext(platformIoDispatcher) {
                    musicRepository.getRecentSearchHistory(limit)
                }
                _searchHistory.value = history.toImmutableList()
            } catch (e: Exception) {
                Logger.e(e) { "Error loading search history" }
            }
        }
    }

    fun onSearchQuerySubmitted(query: String) {
        scope?.launch {
            if (query.isNotBlank()) {
                try {
                    withContext(platformIoDispatcher) {
                        musicRepository.addSearchHistoryItem(query)
                    }
                    loadSearchHistory()
                } catch (e: Exception) {
                    Logger.e(e) { "Error adding search history item" }
                }
            }
        }
    }

    fun performSearch(query: String) {
        requestSearch(query.trim(), immediate = false)
    }

    private fun requestSearch(normalizedQuery: String, immediate: Boolean) {
        val requestId = latestSearchRequestId.incrementAndFetch()

                    if (normalizedQuery.isBlank()) {
            if (_searchResults.value.isNotEmpty()) {
                _searchResults.value = persistentListOf()
            }
            if (_onlineSearchState.value != AppleMusicOnlineSearchUiState()) {
                _onlineSearchState.value = AppleMusicOnlineSearchUiState()
            }
        }

        // The request carries its filter, so a request replayed for another PlayerViewModel
        // searches with the filter it was made for.
        searchRequests.tryEmit(
            SearchRequest(
                query = normalizedQuery,
                filter = _selectedSearchFilter.value,
                requestId = requestId,
                immediate = immediate,
            )
        )
    }

    fun deleteSearchHistoryItem(query: String) {
        scope?.launch {
            try {
                withContext(platformIoDispatcher) {
                    musicRepository.deleteSearchHistoryItemByQuery(query)
                }
                loadSearchHistory()
            } catch (e: Exception) {
                Logger.e(e) { "Error deleting search history item" }
            }
        }
    }

    fun clearSearchHistory() {
        scope?.launch {
            try {
                withContext(platformIoDispatcher) {
                    musicRepository.clearSearchHistory()
                }
                _searchHistory.value = persistentListOf()
            } catch (e: Exception) {
                Logger.e(e) { "Error clearing search history" }
            }
        }
    }

    suspend fun resolveAlbumIdForOnlineSong(song: AppleMusicTrackMetadata): String? {
        return song.albumCatalogId?.takeIf { it.isNotBlank() }
            ?: appleCatalogRepository?.resolveAlbumIdForTrack(song.trackId)
    }

    /**
     * A stale PlayerViewModel clearing leaves the newer binding alone; the current one clearing
     * moves the search collector to the previous live PlayerViewModel's scope, where it resumes
     * the current query, so search keeps answering after ExternalPlayerActivity finishes over
     * MainActivity.
     */
    fun onCleared(owner: CoroutineScope) {
        owners.remove(owner) { next ->
            scope = next
            if (next != null) observeSearchRequests() else searchJob?.cancel()
        }
    }
}
