package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.playback.VideoPlayerEngine
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoStreamPresenter
import com.hitarashi.multibox.presentation.viewmodel.VideoPlayerUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

open class VideoPlayerViewModel(
    titleKeyRaw: String,
    episodeKeyRaw: String,
    private val videoCatalogRepository: VideoCatalogRepository,
    val videoPlayerEngine: VideoPlayerEngine
) : ViewModel() {

    private val titleKey: String = decodePercentEncoded(titleKeyRaw, decodePlusAsSpace = false)
    private val initialEpisodeKey: String = decodePercentEncoded(episodeKeyRaw, decodePlusAsSpace = false)

    private val _uiState = MutableStateFlow(
        VideoPlayerUiState(titleKey = titleKey, episodeKey = initialEpisodeKey)
    )
    val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

    init {
        loadEpisode(initialEpisodeKey, resumeOverrideMs = null)
    }

    fun loadEpisode(episodeKey: String, resumeOverrideMs: Long? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val media = videoCatalogRepository.observeTitle(titleKey).filterNotNull().first()
            val allPlayables = media.episodes + media.extras
            val epGroup = allPlayables.firstOrNull { it.episode.episodeKey == episodeKey }
            if (epGroup == null) {
                _uiState.value = _uiState.value.copy(
                    media = media,
                    isLoading = false,
                    errorMessage = "Episode stream not found in catalog."
                )
                return@launch
            }
            val siblings = if (epGroup.episode.isExtra) {
                media.extras.filter { it.episode.seasonNumber == epGroup.episode.seasonNumber }
            } else {
                media.episodes.sortedWith(
                    compareBy({ it.episode.seasonNumber }, { it.episode.episodeNumber })
                )
            }
            val idx = siblings.indexOfFirst { it.episode.episodeKey == episodeKey }
            val bundle = videoCatalogRepository.resolvePlaybackBundle(epGroup, media)
            if (bundle == null) {
                _uiState.value = _uiState.value.copy(
                    media = media,
                    episode = epGroup,
                    isLoading = false,
                    errorMessage = "No playable video stream attached to this entry."
                )
                return@launch
            }
            val prev = if (idx > 0) siblings[idx - 1] else null
            val next = if (idx >= 0 && idx + 1 < siblings.size) siblings[idx + 1] else null
            val resumeMs = resumeOverrideMs ?: epGroup.progress?.let { prog ->
                if (!prog.isWatched && prog.positionMs > 0L) prog.positionMs else 0L
            } ?: 0L

            _uiState.value = VideoPlayerUiState(
                titleKey = titleKey,
                episodeKey = episodeKey,
                media = media,
                episode = epGroup,
                bundle = bundle,
                previousEpisode = prev,
                nextEpisode = next,
                initialPositionMs = resumeMs,
                isLoading = false,
                errorMessage = null
            )
        }
    }

    fun selectVideoQuality(qualityLabel: String, currentPositionMs: Long, durationMs: Long) {
        switchTrack(currentPositionMs, durationMs, quality = qualityLabel)
    }

    fun selectAudioLang(lang: String, currentPositionMs: Long, durationMs: Long) {
        switchTrack(currentPositionMs, durationMs, audioLang = lang)
    }

    fun selectSubtitleLang(lang: String, currentPositionMs: Long, durationMs: Long) {
        switchTrack(currentPositionMs, durationMs, subLang = lang)
    }

    private fun switchTrack(
        currentPositionMs: Long,
        durationMs: Long,
        quality: String? = null,
        audioLang: String? = null,
        subLang: String? = null
    ) {
        val state = _uiState.value
        val ep = state.episode ?: return
        viewModelScope.launch {
            videoCatalogRepository.saveWatchProgress(
                episodeKey = ep.episode.episodeKey,
                titleKey = ep.episode.titleKey,
                seasonNumber = ep.episode.seasonNumber,
                episodeNumber = ep.episode.episodeNumber,
                positionMs = currentPositionMs,
                durationMs = durationMs,
                preferredVideoQuality = quality,
                preferredAudioLang = audioLang,
                preferredSubLang = subLang
            )
            loadEpisode(ep.episode.episodeKey, resumeOverrideMs = currentPositionMs)
        }
    }

    fun persistSubtitleOffPreference(positionMs: Long, durationMs: Long) {
        val ep = _uiState.value.episode ?: return
        viewModelScope.launch {
            videoCatalogRepository.saveWatchProgress(
                episodeKey = ep.episode.episodeKey,
                titleKey = ep.episode.titleKey,
                seasonNumber = ep.episode.seasonNumber,
                episodeNumber = ep.episode.episodeNumber,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                preferredSubLang = VideoStreamPresenter.SUB_OFF_SENTINEL
            )
        }
    }

    fun persistProgress(positionMs: Long, durationMs: Long) {
        val state = _uiState.value
        val ep = state.episode ?: return
        if (durationMs <= 0L && positionMs <= 0L) return
        viewModelScope.launch {
            videoCatalogRepository.saveWatchProgress(
                episodeKey = ep.episode.episodeKey,
                titleKey = ep.episode.titleKey,
                seasonNumber = ep.episode.seasonNumber,
                episodeNumber = ep.episode.episodeNumber,
                positionMs = positionMs,
                durationMs = durationMs
            )
        }
    }

    fun loadCurrentBundleIntoEngine() {
        val state = _uiState.value
        val media = state.media ?: return
        val ep = state.episode ?: return
        val bundle = state.bundle ?: return
        viewModelScope.launch {
            videoPlayerEngine.load(
                media = media,
                episode = ep,
                bundle = bundle,
                startPositionMs = state.initialPositionMs
            )
        }
    }
}
