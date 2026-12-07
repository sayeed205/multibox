package com.hitarashi.multibox.presentation.viewmodel

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaCreditScopes
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaSeasonSummary
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.PersonCreditsRepository
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import com.hitarashi.multibox.data.video.TelegramVideoStreamKey
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoDownloadManager
import com.hitarashi.multibox.data.video.VideoDownloadState
import com.hitarashi.multibox.data.video.VideoEpisodeListEntry
import com.hitarashi.multibox.data.video.VideoStreamPresenter
import com.hitarashi.multibox.data.video.buildVideoSeasonEpisodeDisplayList
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VideoDetailUiState(
    val titleKey: String = "",
    val media: MediaTitleWithStreams? = null,
    val isAvailableInLibrary: Boolean = true,
    val isMovie: Boolean = false,
    val seasons: List<Int> = emptyList(),
    val seasonSummaries: List<MediaSeasonSummary> = emptyList(),
    val missingEpisodesTotal: Int = 0,
    val missingSeasonCount: Int = 0,
    val selectedSeason: Int? = null,
    val selectedSeasonSummary: MediaSeasonSummary? = null,
    val episodesInSeason: List<MediaEpisodeGroup> = emptyList(),
    val seasonDisplayEntries: List<VideoEpisodeListEntry> = emptyList(),
    val seasonMissingCount: Int = 0,
    val extrasInSeason: List<MediaEpisodeGroup> = emptyList(),
    val primaryEpisode: MediaEpisodeGroup? = null,
    val missingEpisode: VideoEpisodeListEntry.Missing? = null,
    val primaryBundle: ResolvedPlaybackBundle? = null,
    val primaryPlaybackCta: VideoPlaybackCtaSummary = VideoPlaybackCtaSummary(),
    val credits: MediaCreditsBundle? = null,
    val isLoadingCredits: Boolean = false,
    val isRefreshingMetadata: Boolean = false,
    val downloadStates: Map<TelegramVideoStreamKey, VideoDownloadState> = emptyMap(),
    val statusMessage: String? = null,
    val highlightedEpisodeKey: String? = null
)

@HiltViewModel
class VideoDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val videoCatalogRepository: VideoCatalogRepository,
    private val personCreditsRepository: PersonCreditsRepository,
    private val videoDownloadManager: VideoDownloadManager,
    private val themeStateHolder: ThemeStateHolder
) : ViewModel() {

    private val titleKey: String = Uri.decode(savedStateHandle.get<String>("titleKey").orEmpty())
    private val fixedSeasonNumber: Int? = savedStateHandle.get<Int>("seasonNumber")?.takeIf { it >= 0 }
    private val fixedEpisodeKey: String? = savedStateHandle
        .get<String>("episodeKey")
        ?.let(Uri::decode)
        ?.takeIf { it.isNotBlank() }
    private val fixedMissingPair: Pair<Int, Int>? = fixedEpisodeKey?.let(::parseMissingEpisodeKey)
    private val initialHighlightEpisodeKey: String? = savedStateHandle
        .get<String>("highlightKey")
        ?.let(Uri::decode)
        ?.takeIf { it.isNotBlank() }
    private val selectedSeasonFlow = MutableStateFlow<Int?>(fixedSeasonNumber)
    private val highlightedEpisodeKeyFlow = MutableStateFlow(initialHighlightEpisodeKey)
    private val isRefreshingFlow = MutableStateFlow(false)
    private val isLoadingCreditsFlow = MutableStateFlow(false)
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    private val creditsScopeFlow: StateFlow<String?> = videoCatalogRepository.observeTitleOrPreview(titleKey)
        .map { media -> resolveCreditsScopeKey(media) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, resolveInitialScopeKey())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val observedCreditsFlow: StateFlow<MediaCreditsBundle?> = creditsScopeFlow
        .flatMapLatest { scopeKey ->
            if (titleKey.isBlank() || scopeKey.isNullOrBlank()) {
                flowOf(null)
            } else {
                personCreditsRepository.observeCredits(titleKey, scopeKey)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _showColorScheme = MutableStateFlow<ColorSchemePair?>(null)
    val showColorScheme: StateFlow<ColorSchemePair?> = _showColorScheme.asStateFlow()

    init {
        videoCatalogRepository.observeTitleOrPreview(titleKey)
            .map { media ->
                val epArtwork = fixedEpisodeKey?.let { epKey ->
                    (media?.episodes.orEmpty() + media?.extras.orEmpty())
                        .firstOrNull { ep ->
                            ep.episode.episodeKey == epKey ||
                                (fixedMissingPair != null && !ep.episode.isExtra &&
                                    ep.episode.seasonNumber == fixedMissingPair.first &&
                                    ep.episode.episodeNumber == fixedMissingPair.second)
                        }
                        ?.episode
                        ?.stillUrl
                        ?.takeIf { it.isNotBlank() && !it.startsWith("/") }
                } ?: fixedMissingPair?.let { (sNum, eNum) ->
                    val sMeta = media?.seasonsMetadata?.firstOrNull { it.seasonNumber == sNum }
                    sMeta?.episodes?.firstOrNull { it.episodeNumber == eNum }?.stillUrl
                        ?: sMeta?.bannerUrl
                        ?: sMeta?.posterUrl
                }
                val seasonPoster = (fixedSeasonNumber ?: fixedMissingPair?.first)?.let { seasonNum ->
                    media?.seasonsMetadata?.firstOrNull { it.seasonNumber == seasonNum }?.posterUrl
                }
                epArtwork
                    ?: seasonPoster
                    ?: media?.title?.posterUrl
                    ?: media?.title?.bannerUrl
                    ?: media?.title?.backdropUrl
            }
            .distinctUntilChanged()
            .onEach { artUrl ->
                _showColorScheme.value = if (!artUrl.isNullOrBlank()) {
                    runCatching { themeStateHolder.getOrGenerateColorScheme(artUrl) }.getOrNull()
                } else {
                    null
                }
            }
            .launchIn(viewModelScope)

        if (titleKey.isNotBlank()) {
            viewModelScope.launch {
                runCatching { videoCatalogRepository.ensureLatestEnrichment(titleKey) }
                val targetSeason = fixedSeasonNumber ?: fixedMissingPair?.first
                if (targetSeason != null && targetSeason > 0) {
                    runCatching { videoCatalogRepository.ensureSeasonMetadataLoaded(titleKey, targetSeason) }
                }
            }
        }

        creditsScopeFlow
            .onEach { scopeKey ->
                if (titleKey.isNotBlank() && !scopeKey.isNullOrBlank()) {
                    loadCreditsForScope(scopeKey, forceRefresh = false)
                }
            }
            .launchIn(viewModelScope)

        videoCatalogRepository.observeTitleOrPreview(titleKey)
            .map { it?.title?.metadataFetchedAt ?: 0L }
            .distinctUntilChanged()
            .onEach { fetchedAt ->
                if (fetchedAt > 0L && fixedSeasonNumber == null && fixedEpisodeKey == null && titleKey.isNotBlank()) {
                    loadCreditsForScope(MediaCreditScopes.forTitle(), forceRefresh = false)
                }
            }
            .launchIn(viewModelScope)
    }

    private fun resolveInitialScopeKey(): String? = when {
        fixedMissingPair != null -> MediaCreditScopes.forEpisode(fixedMissingPair.first, fixedMissingPair.second)
        fixedEpisodeKey != null -> null
        fixedSeasonNumber != null -> MediaCreditScopes.forSeason(fixedSeasonNumber)
        titleKey.isNotBlank() -> MediaCreditScopes.forTitle()
        else -> null
    }

    private fun resolveCreditsScopeKey(media: MediaTitleWithStreams?): String? {
        if (titleKey.isBlank()) return null
        if (fixedMissingPair != null) {
            return if (media?.title?.mediaType == VideoMediaType.MOVIE.wireValue) {
                MediaCreditScopes.forTitle()
            } else {
                MediaCreditScopes.forEpisode(fixedMissingPair.first, fixedMissingPair.second)
            }
        }
        if (fixedEpisodeKey != null) {
            val ep = (media?.episodes.orEmpty() + media?.extras.orEmpty())
                .firstOrNull { it.episode.episodeKey == fixedEpisodeKey }
                ?.episode
                ?: return null
            if (ep.isExtra) return null
            return if (media?.title?.mediaType == VideoMediaType.MOVIE.wireValue) {
                MediaCreditScopes.forTitle()
            } else {
                MediaCreditScopes.forEpisode(ep.seasonNumber, ep.episodeNumber)
            }
        }
        if (fixedSeasonNumber != null) {
            return MediaCreditScopes.forSeason(fixedSeasonNumber)
        }
        return MediaCreditScopes.forTitle()
    }

    private suspend fun loadCreditsForScope(scopeKey: String, forceRefresh: Boolean) {
        isLoadingCreditsFlow.value = true
        try {
            runCatching { personCreditsRepository.ensureCreditsLoaded(titleKey, scopeKey, forceRefresh) }
        } finally {
            isLoadingCreditsFlow.value = false
        }
    }

    val uiState: StateFlow<VideoDetailUiState> = combine(
        combine(
            videoCatalogRepository.observeTitleOrPreview(titleKey),
            selectedSeasonFlow,
            highlightedEpisodeKeyFlow
        ) { media, explicitSeason, highlightedKey ->
            Triple(media, explicitSeason, highlightedKey)
        },
        combine(observedCreditsFlow, isLoadingCreditsFlow) { credits, loadingCredits ->
            credits to loadingCredits
        },
        isRefreshingFlow,
        videoDownloadManager.downloadStates,
        statusMessageFlow
    ) { (media, explicitSeason, highlightedKey), (credits, loadingCredits), isRefreshing, dlStates, statusMsg ->
        if (media == null) {
            return@combine VideoDetailUiState(
                titleKey = titleKey,
                isRefreshingMetadata = isRefreshing,
                downloadStates = dlStates,
                statusMessage = statusMsg,
                highlightedEpisodeKey = highlightedKey
            )
        }
        val isMovie = media.title.mediaType == VideoMediaType.MOVIE.wireValue
        val seasonSummaries = media.buildSeasonSummaries()
        val seasons = seasonSummaries.map { it.seasonNumber }
        val highlightedEp = highlightedKey?.let { key ->
            (media.episodes + media.extras).firstOrNull { it.episode.episodeKey == key }
        }
        val nextUp = media.nextUpEpisode ?: media.episodes.firstOrNull()
        val fixedEpisode = fixedEpisodeKey?.let { epKey ->
            (media.episodes + media.extras).firstOrNull { ep ->
                ep.episode.episodeKey == epKey ||
                    (fixedMissingPair != null && !ep.episode.isExtra &&
                        ep.episode.seasonNumber == fixedMissingPair.first &&
                        ep.episode.episodeNumber == fixedMissingPair.second)
            }
        }
        val missingEpisode = if (fixedEpisode == null && fixedMissingPair != null) {
            val (mSeason, mEpNum) = fixedMissingPair
            val sMeta = media.seasonsMetadata.firstOrNull { it.seasonNumber == mSeason }
            val expectedEp = sMeta?.episodes?.firstOrNull { it.episodeNumber == mEpNum }
            VideoEpisodeListEntry.Missing(
                seasonNumber = mSeason,
                episodeNumber = mEpNum,
                episodeTitle = expectedEp?.episodeTitle,
                overview = expectedEp?.overview,
                stillUrl = expectedEp?.stillUrl ?: sMeta?.bannerUrl ?: sMeta?.posterUrl,
                airDate = expectedEp?.airDate,
                runtimeMinutes = expectedEp?.runtimeMinutes,
                rating = expectedEp?.rating
            )
        } else {
            null
        }
        val activeSeason = when {
            fixedSeasonNumber != null -> fixedSeasonNumber
            fixedEpisode != null -> fixedEpisode.episode.seasonNumber
            fixedMissingPair != null -> fixedMissingPair.first
            explicitSeason != null && explicitSeason in seasons -> explicitSeason
            highlightedEp != null -> highlightedEp.episode.seasonNumber
            nextUp != null -> nextUp.episode.seasonNumber
            else -> seasons.firstOrNull()
        }
        val selectedSummary = activeSeason?.let { seasonNum ->
            seasonSummaries.firstOrNull { it.seasonNumber == seasonNum }
        }
        val seasonEpisodes = selectedSummary?.episodes ?: if (activeSeason == null) {
            media.episodes
        } else {
            media.episodes
                .filter { it.episode.seasonNumber == activeSeason }
                .sortedBy { it.episode.episodeNumber }
        }
        val seasonExtras = selectedSummary?.extras ?: if (activeSeason == null) {
            media.extras
        } else {
            media.extras.filter { it.episode.seasonNumber == activeSeason }
        }
        val focused = when {
            fixedEpisode != null -> fixedEpisode
            fixedSeasonNumber != null -> selectedSummary?.primaryEpisode ?: seasonEpisodes.firstOrNull()
            else -> nextUp ?: seasonEpisodes.firstOrNull()
        }
        val bundle = focused?.let { VideoStreamPresenter.resolvePlaybackBundleSync(it, media) }
        val seasonMeta = activeSeason?.let { sNum ->
            media.seasonsMetadata.firstOrNull { it.seasonNumber == sNum }
        }
        val seasonDisplay = activeSeason?.let { sNum ->
            buildVideoSeasonEpisodeDisplayList(
                seasonNumber = sNum,
                uploadedEpisodes = seasonEpisodes,
                seasonMeta = seasonMeta
            )
        }
        val missingEpisodesTotal = if (media.isAvailableInLibrary) {
            seasonSummaries.sumOf { it.missingEpisodeCount }
        } else {
            0
        }
        val missingSeasonCount = if (media.isAvailableInLibrary) {
            seasonSummaries.count { it.isMissing }
        } else {
            0
        }

        val primaryPlaybackCta = VideoDetailStateProjector.projectPlaybackCta(
            episode = focused,
            bundle = bundle,
            isMovie = isMovie,
            totalEpisodesCount = media.episodes.size
        )

        VideoDetailUiState(
            titleKey = titleKey,
            media = media,
            isAvailableInLibrary = media.isAvailableInLibrary,
            isMovie = isMovie,
            seasons = seasons,
            seasonSummaries = seasonSummaries,
            missingEpisodesTotal = missingEpisodesTotal,
            missingSeasonCount = missingSeasonCount,
            selectedSeason = activeSeason,
            selectedSeasonSummary = selectedSummary,
            episodesInSeason = seasonEpisodes,
            seasonDisplayEntries = seasonDisplay?.allItems.orEmpty(),
            seasonMissingCount = seasonDisplay?.missingCount ?: 0,
            extrasInSeason = seasonExtras,
            primaryEpisode = focused,
            missingEpisode = missingEpisode,
            primaryBundle = bundle,
            primaryPlaybackCta = primaryPlaybackCta,
            credits = credits,
            isLoadingCredits = loadingCredits,
            isRefreshingMetadata = isRefreshing,
            downloadStates = dlStates,
            statusMessage = statusMsg,
            highlightedEpisodeKey = highlightedEp?.episode?.episodeKey
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VideoDetailUiState(titleKey = titleKey))

    fun selectSeason(seasonNumber: Int) {
        selectedSeasonFlow.value = seasonNumber
    }

    fun clearHighlightedEpisode() {
        highlightedEpisodeKeyFlow.value = null
    }

    fun dismissStatusMessage() {
        statusMessageFlow.value = null
    }

    fun refreshMetadata() {
        if (isRefreshingFlow.value || titleKey.isBlank()) return
        viewModelScope.launch {
            isRefreshingFlow.value = true
            try {
                val snap = uiState.value
                val isPreviewOnly = !snap.isAvailableInLibrary
                val isUnavailableItem = isPreviewOnly ||
                    (snap.selectedSeasonSummary?.isMissing == true && snap.episodesInSeason.isEmpty()) ||
                    (snap.primaryEpisode == null && snap.missingEpisode != null)
                val ok = if (isPreviewOnly) {
                    val syncOk = videoCatalogRepository.syncAssignedVideoChannels().isSuccess
                    val previewOk = videoCatalogRepository.refreshOnlinePreview(titleKey, force = true).isSuccess
                    syncOk || previewOk
                } else {
                    if (isUnavailableItem) {
                        videoCatalogRepository.syncAssignedVideoChannels()
                    }
                    videoCatalogRepository.refreshTitleMetadata(titleKey)
                }
                val targetSeason = fixedSeasonNumber ?: fixedMissingPair?.first
                if (targetSeason != null && targetSeason > 0) {
                    runCatching { videoCatalogRepository.ensureSeasonMetadataLoaded(titleKey, targetSeason) }
                }
                creditsScopeFlow.value?.let { scopeKey ->
                    loadCreditsForScope(scopeKey, forceRefresh = true)
                }
                if (isUnavailableItem && ok) {
                    statusMessageFlow.value = "Library refreshed."
                } else if (!ok && creditsScopeFlow.value == null) {
                    statusMessageFlow.value = "Could not reach metadata providers."
                }
            } finally {
                isRefreshingFlow.value = false
            }
        }
    }

    fun toggleTitleFavorite() {
        val current = uiState.value.media?.title?.isFavorite == true
        viewModelScope.launch {
            videoCatalogRepository.toggleTitleFavorite(titleKey, !current)
        }
    }

    fun toggleTitleWatchlist() {
        val current = uiState.value.media?.title?.isWatchlist == true
        viewModelScope.launch {
            videoCatalogRepository.toggleTitleWatchlist(titleKey, !current)
        }
    }

    fun toggleEpisodeFavorite(episode: MediaEpisodeGroup) {
        val current = episode.episode.isFavorite
        viewModelScope.launch {
            videoCatalogRepository.toggleEpisodeFavorite(episode.episode.episodeKey, !current)
        }
    }

    fun updateArtwork(kind: MediaArtworkKind, url: String?) {
        viewModelScope.launch {
            videoCatalogRepository.setArtworkSelection(titleKey, kind, url)
            statusMessageFlow.value = "${kind.displayLabel} updated."
        }
    }

    fun updateSeasonArtwork(seasonNumber: Int, kind: MediaArtworkKind, url: String?) {
        viewModelScope.launch {
            videoCatalogRepository.setSeasonArtworkSelection(titleKey, seasonNumber, kind, url)
            statusMessageFlow.value = "Season $seasonNumber ${kind.displayLabel.lowercase()} updated."
        }
    }

    fun enqueueDownload(
        episodes: List<MediaEpisodeGroup>,
        preferredQualityLabel: String?,
        selectedAudioLangs: Set<String>,
        selectedSubLangs: Set<String>
    ) {
        val media = uiState.value.media ?: return
        val queued = videoDownloadManager.enqueueEpisodesDownload(
            showTitle = media.title.title,
            episodes = episodes,
            preferredQualityLabel = preferredQualityLabel,
            selectedAudioLangs = selectedAudioLangs,
            selectedSubLangs = selectedSubLangs,
            includeVideo = true
        )
        statusMessageFlow.value = if (queued > 0) {
            "Queued $queued file${if (queued == 1) "" else "s"} for offline download."
        } else {
            "Selected episodes are already downloaded or queued."
        }
    }

    fun deleteEpisodeDownload(episode: MediaEpisodeGroup) {
        viewModelScope.launch {
            videoDownloadManager.deleteEpisodeDownloads(episode)
            statusMessageFlow.value = "Removed downloaded episode files."
        }
    }

    fun selectVideoQuality(episode: MediaEpisodeGroup, qualityLabel: String) {
        saveStickyPreference(episode, quality = qualityLabel)
    }

    fun selectAudioLang(episode: MediaEpisodeGroup, lang: String) {
        saveStickyPreference(episode, audioLang = lang)
    }

    fun selectSubLang(episode: MediaEpisodeGroup, lang: String) {
        saveStickyPreference(episode, subLang = lang)
    }

    fun toggleWatched(episode: MediaEpisodeGroup) {
        val targetWatched = !(episode.progress?.isWatched == true)
        viewModelScope.launch {
            videoCatalogRepository.setEpisodeWatched(episode, targetWatched)
        }
    }

    fun toggleSeasonWatched(season: MediaSeasonSummary) {
        viewModelScope.launch {
            videoCatalogRepository.setSeasonWatched(season.episodes, !season.allWatched)
        }
    }

    private fun saveStickyPreference(
        episode: MediaEpisodeGroup,
        quality: String? = null,
        audioLang: String? = null,
        subLang: String? = null
    ) {
        val ep = episode.episode
        val existing = episode.progress
        val durationMs = existing?.durationMs?.takeIf { it > 0L }
            ?: ((episode.videoStreams.firstOrNull()?.durationSec ?: 0) * 1_000L)
        viewModelScope.launch {
            videoCatalogRepository.saveWatchProgress(
                episodeKey = ep.episodeKey,
                titleKey = ep.titleKey,
                seasonNumber = ep.seasonNumber,
                episodeNumber = ep.episodeNumber,
                positionMs = existing?.positionMs ?: 0L,
                durationMs = durationMs,
                preferredVideoQuality = quality,
                preferredAudioLang = audioLang,
                preferredSubLang = subLang
            )
        }
    }

    private companion object {
        val MISSING_EPISODE_KEY_REGEX = Regex("^missing_s(\\d+)_e(\\d+)$")

        fun parseMissingEpisodeKey(raw: String): Pair<Int, Int>? {
            val match = MISSING_EPISODE_KEY_REGEX.matchEntire(raw.trim()) ?: return null
            val season = match.groupValues.getOrNull(1)?.toIntOrNull() ?: return null
            val episode = match.groupValues.getOrNull(2)?.toIntOrNull() ?: return null
            return if (season >= 1 && episode >= 1) season to episode else null
        }
    }
}
