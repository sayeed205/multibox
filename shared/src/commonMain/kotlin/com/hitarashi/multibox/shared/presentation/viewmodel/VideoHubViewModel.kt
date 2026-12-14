package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.telegram.TelegramBotBinding
import com.hitarashi.multibox.data.telegram.TelegramBotBindingStore
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillCoordinator
import com.hitarashi.multibox.data.video.ExternalTrackerCoordinator
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.TraktAuthCoordinator
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContinueWatchingEntry(
    val title: MediaTitleWithStreams,
    val episode: MediaEpisodeGroup,
    val progressFraction: Float,
    val remainingMinutes: Int?
)

data class VideoGenreSection(
    val genre: String,
    val items: List<MediaTitleWithStreams>
)

data class VideoHubUiState(
    val activeExperience: AppExperience = AppExperience.MOVIES,
    val filterType: VideoMediaType? = null,
    val searchQuery: String = "",
    val heroItem: MediaTitleWithStreams? = null,
    val heroCarouselItems: List<MediaTitleWithStreams> = emptyList(),
    val continueWatching: List<ContinueWatchingEntry> = emptyList(),
    val nextUp: List<ContinueWatchingEntry> = emptyList(),
    val movies: List<MediaTitleWithStreams> = emptyList(),
    val shows: List<MediaTitleWithStreams> = emptyList(),
    val anime: List<MediaTitleWithStreams> = emptyList(),
    val spaceTitles: List<MediaTitleWithStreams> = emptyList(),
    val latestAdded: List<MediaTitleWithStreams> = emptyList(),
    val watchlist: List<MediaTitleWithStreams> = emptyList(),
    val favorites: List<MediaTitleWithStreams> = emptyList(),
    val genreSections: List<VideoGenreSection> = emptyList(),
    val watchedOrLiked: List<MediaTitleWithStreams> = emptyList(),
    val filteredTitles: List<MediaTitleWithStreams> = emptyList(),
    val isSyncing: Boolean = false,
    val hasBotChannels: Boolean = false,
    val isTraktConnected: Boolean = false,
    val traktUsername: String? = null,
    val telegramUser: TelegramSessionUser? = null,
    val isTelegramConnected: Boolean = false,
    val botTitle: String? = null,
    val botUsername: String? = null,
    val botAvatarPath: String? = null,
    val connectedTrackerLabels: List<String> = emptyList(),
    val statusMessage: String? = null
)

open class VideoHubViewModel(
    private val videoCatalogRepository: VideoCatalogRepository,
    private val botBindingStore: TelegramBotBindingStore,
    private val telegramAuthGateway: TelegramAuthGateway,
    private val traktAuthCoordinator: TraktAuthCoordinator,
    private val externalTrackerCoordinator: ExternalTrackerCoordinator,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val backfillCoordinator: TelegramCatalogBackfillCoordinator? = null
) : ViewModel() {

    private val filterType = MutableStateFlow<VideoMediaType?>(null)
    private val searchQuery = MutableStateFlow("")
    private val isSyncing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val botAvatarPath = MutableStateFlow<String?>(null)
    private val _onlineSearchResults = MutableStateFlow<List<MediaSearchHit>>(emptyList())
    val onlineSearchResults: StateFlow<List<MediaSearchHit>> = _onlineSearchResults.asStateFlow()
    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                searchQuery,
                filterType,
                userPreferencesRepository.activeExperienceFlow
            ) { q, explicit, exp ->
                q.trim() to (explicit ?: exp.mediaFilter)
            }
                .distinctUntilChanged()
                .collectLatest { (cleanQuery, mediaTypeFilter) ->
                    if (cleanQuery.length < 2) {
                        _onlineSearchResults.value = emptyList()
                        _isSearchingOnline.value = false
                        return@collectLatest
                    }
                    delay(300)
                    _isSearchingOnline.value = true
                    try {
                        _onlineSearchResults.value = runCatching {
                            videoCatalogRepository.searchOnlineTitles(
                                query = cleanQuery,
                                type = mediaTypeFilter
                            )
                        }.getOrDefault(emptyList())
                    } finally {
                        _isSearchingOnline.value = false
                    }
                }
        }
        viewModelScope.launch {
            combine(
                botBindingStore.observeBotBinding(),
                telegramAuthGateway.authState
            ) { binding, auth ->
                if (auth is TelegramAuthState.Ready) binding?.bot?.botUserId else null
            }
                .distinctUntilChanged()
                .collectLatest { botUserId ->
                    botAvatarPath.value = botUserId?.let { id ->
                        telegramAuthGateway.fetchUserAvatarPath(id)
                    }
                }
        }
    }

    private val accountMetaSliceFlow = combine(
        telegramAuthGateway.authState,
        telegramAuthGateway.currentUser,
        botAvatarPath,
        externalTrackerCoordinator.simklAuthState,
        externalTrackerCoordinator.mdblistAuthState
    ) { tgAuth, tgUser, botPhoto, simklAuth, mdblistAuth ->
        AccountMetaSlice(tgAuth, tgUser, botPhoto, simklAuth, mdblistAuth)
    }

    val uiState: StateFlow<VideoHubUiState> = combine(
        videoCatalogRepository.observeCatalogTitles(),
        filterType,
        searchQuery,
        userPreferencesRepository.activeExperienceFlow,
        combine(
            isSyncing,
            statusMessage,
            botBindingStore.observeBotBinding(),
            traktAuthCoordinator.authState,
            accountMetaSliceFlow
        ) { syncing, msg, binding, trakt, accountMeta ->
            HubMetaSlice(syncing, msg, binding, trakt, accountMeta)
        }
    ) { allTitles, explicitFilter, query, activeExperience, meta ->
        val effectiveFilter = explicitFilter ?: activeExperience.mediaFilter
        val cleanQuery = query.trim()

        val spaceScoped = if (effectiveFilter == null) {
            allTitles
        } else {
            allTitles.filter { it.title.mediaType == effectiveFilter.wireValue }
        }

        val queryFiltered = if (cleanQuery.isEmpty()) {
            allTitles
        } else {
            allTitles.filter { item ->
                item.title.title.contains(cleanQuery, ignoreCase = true) ||
                    item.title.originalTitle?.contains(cleanQuery, ignoreCase = true) == true ||
                    item.genres.any { it.contains(cleanQuery, ignoreCase = true) }
            }
        }

        val typeFiltered = if (effectiveFilter == null) {
            queryFiltered
        } else {
            queryFiltered.filter { it.title.mediaType == effectiveFilter.wireValue }
        }

        val continueList = spaceScoped.mapNotNull { item ->
            val target = item.nextUpEpisode ?: return@mapNotNull null
            val prog = target.progress ?: return@mapNotNull null
            if (prog.isWatched || prog.positionMs <= 0L) return@mapNotNull null
            buildContinueEntry(item, target)
        }.sortedByDescending { it.title.latestProgress?.lastWatchedAt ?: 0L }

        val continueKeys = continueList.mapTo(HashSet()) { it.episode.episode.episodeKey }

        val nextUpList = spaceScoped
            .filter { it.title.mediaType != VideoMediaType.MOVIE.wireValue }
            .mapNotNull { item ->
                val target = item.nextUpEpisode ?: return@mapNotNull null
                if (target.episode.episodeKey in continueKeys) return@mapNotNull null
                val hasWatchedPrevious = item.episodes.any { it.progress?.isWatched == true }
                if (!hasWatchedPrevious && item.episodes.isEmpty()) return@mapNotNull null
                // Surface the first/next unwatched episode cleanly for Findroid-style Next Up.
                if (!hasWatchedPrevious && item.episodes.none { it.progress != null }) return@mapNotNull null
                buildContinueEntry(item, target)
            }
            .sortedByDescending { it.title.latestProgress?.lastWatchedAt ?: it.title.title.updatedAt }

        val movies = allTitles.filter { it.title.mediaType == VideoMediaType.MOVIE.wireValue }
        val shows = allTitles.filter { it.title.mediaType == VideoMediaType.SHOW.wireValue }
        val anime = allTitles.filter { it.title.mediaType == VideoMediaType.ANIME.wireValue }

        val carousel = buildList<MediaTitleWithStreams> {
            continueList.forEach { entry ->
                if (none { it.title.titleKey == entry.title.title.titleKey }) add(entry.title)
            }
            spaceScoped
                .sortedByDescending { it.title.rating ?: 0f }
                .forEach { item ->
                    if (size < 6 && none { it.title.titleKey == item.title.titleKey }) add(item)
                }
        }.ifEmpty {
            typeFiltered.take(6)
        }

        val latest = spaceScoped.sortedByDescending { it.title.updatedAt }
        val watchlistItems = spaceScoped.filter { it.title.isWatchlist }
        val favoriteItems = spaceScoped.filter { it.title.isFavorite }

        val genresMap = linkedMapOf<String, MutableList<MediaTitleWithStreams>>()
        spaceScoped.forEach { item ->
            item.genres.forEach { genre ->
                val normalized = genre.trim()
                if (normalized.isNotEmpty()) {
                    genresMap.getOrPut(normalized) { mutableListOf() }.add(item)
                }
            }
        }
        val genreSections = genresMap.entries
            .sortedByDescending { it.value.size }
            .take(6)
            .map { VideoGenreSection(genre = it.key, items = it.value.distinctBy { m -> m.title.titleKey }) }

        val watchedOrLiked = spaceScoped.filter { media ->
            media.episodes.any { it.progress?.isWatched == true } || (media.title.rating ?: 0f) >= 8.0f
        }

        val hero = continueList.firstOrNull()?.title
            ?: carousel.firstOrNull { !it.title.backdropUrl.isNullOrBlank() || !it.title.posterUrl.isNullOrBlank() }
            ?: carousel.firstOrNull()

        val hasChannels = meta.binding?.channels?.any { it.purpose.isVideoMediaCatalog } == true
        val traktConnected = meta.trakt as? TrackerAuthState.Connected
        val trackerLabels = buildList {
            traktConnected?.let { add("Trakt · ${it.username}") }
            (meta.accountMeta.simklAuthState as? TrackerAuthState.Connected)?.let {
                add("Simkl · ${it.username}")
            }
            (meta.accountMeta.mdblistAuthState as? TrackerAuthState.Connected)?.let {
                add("MDBList · ${it.username}")
            }
        }

        VideoHubUiState(
            activeExperience = activeExperience,
            filterType = effectiveFilter,
            searchQuery = query,
            heroItem = hero,
            heroCarouselItems = carousel,
            continueWatching = continueList,
            nextUp = nextUpList,
            movies = movies,
            shows = shows,
            anime = anime,
            spaceTitles = spaceScoped,
            latestAdded = latest,
            watchlist = watchlistItems,
            favorites = favoriteItems,
            genreSections = genreSections,
            watchedOrLiked = watchedOrLiked,
            filteredTitles = typeFiltered,
            isSyncing = meta.isSyncing,
            hasBotChannels = hasChannels,
            isTraktConnected = traktConnected != null,
            traktUsername = traktConnected?.username,
            telegramUser = meta.accountMeta.tgUser,
            isTelegramConnected = meta.accountMeta.tgAuthState is TelegramAuthState.Ready,
            botTitle = meta.binding?.bot?.title,
            botUsername = meta.binding?.bot?.username,
            botAvatarPath = meta.accountMeta.botAvatarPath,
            connectedTrackerLabels = trackerLabels,
            statusMessage = meta.statusMessage
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VideoHubUiState())

    fun setFilter(type: VideoMediaType?) {
        filterType.value = type
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun openOnlineSearchHit(hit: MediaSearchHit): String =
        videoCatalogRepository.cacheOnlinePreviewHit(hit)

    fun switchExperience(experience: AppExperience) {
        viewModelScope.launch {
            userPreferencesRepository.setActiveExperience(experience)
        }
    }

    fun dismissStatusMessage() {
        statusMessage.value = null
    }

    fun enrichTitlesOnDemand(titleKeys: Collection<String>) {
        if (titleKeys.isEmpty()) return
        viewModelScope.launch {
            runCatching { videoCatalogRepository.hydrateTitlesOnDemand(titleKeys) }
        }
    }

    fun syncCatalog() {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            statusMessage.value = null
            try {
                val coordinator = backfillCoordinator
                val incompleteBackfill = coordinator?.progress?.value?.let {
                    it.totalChannels > 0 && it.completedChannels < it.totalChannels
                } == true
                if (coordinator != null && incompleteBackfill) {
                    coordinator.resume()
                    statusMessage.value = "Catalog sync resumed"
                    return@launch
                }
                val reportResult = videoCatalogRepository.syncAssignedVideoChannels()
                if (reportResult.isSuccess) {
                    val report = reportResult.getOrThrow()
                    val trackerSync = externalTrackerCoordinator.syncAllConnectedTwoWay()
                    statusMessage.value = buildString {
                        append("Scanned ${report.scannedChannels} channels · ${report.parsedStreams} streams")
                        if (report.resolvedTitles > 0) append(" · ${report.resolvedTitles} enriched")
                        val totalTrackerChanges = trackerSync.pulledWatched + trackerSync.pushedWatched
                        if (totalTrackerChanges > 0) append(" · $totalTrackerChanges synced with trackers")
                    }
                } else {
                    statusMessage.value = reportResult.exceptionOrNull()?.message ?: "Video sync failed"
                }
            } finally {
                isSyncing.value = false
            }
        }
    }

    private fun buildContinueEntry(
        item: MediaTitleWithStreams,
        target: MediaEpisodeGroup
    ): ContinueWatchingEntry {
        val prog = target.progress
        val durationMs = prog?.durationMs?.takeIf { it > 0L }
            ?: ((target.episode.runtimeMinutes ?: 0) * 60_000L)
        val fraction = if (durationMs > 0L && prog != null) {
            (prog.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val remainingMin = if (durationMs > 0L && prog != null) {
            ((durationMs - prog.positionMs).coerceAtLeast(0L) / 60_000L).toInt()
        } else {
            target.episode.runtimeMinutes
        }
        return ContinueWatchingEntry(
            title = item,
            episode = target,
            progressFraction = fraction,
            remainingMinutes = remainingMin
        )
    }

    private data class AccountMetaSlice(
        val tgAuthState: TelegramAuthState,
        val tgUser: TelegramSessionUser?,
        val botAvatarPath: String?,
        val simklAuthState: TrackerAuthState,
        val mdblistAuthState: TrackerAuthState
    )

    private data class HubMetaSlice(
        val isSyncing: Boolean,
        val statusMessage: String?,
        val binding: TelegramBotBinding?,
        val trakt: TrackerAuthState,
        val accountMeta: AccountMetaSlice
    )
}
