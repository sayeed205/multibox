package com.hitarashi.multibox.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ts.Ac3Extractor
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.service.player.MultiboxMediaDataSourceFactory
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoStreamPresenter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class VideoPlayerUiState(
    val titleKey: String = "",
    val episodeKey: String = "",
    val media: MediaTitleWithStreams? = null,
    val episode: MediaEpisodeGroup? = null,
    val bundle: ResolvedPlaybackBundle? = null,
    val previousEpisode: MediaEpisodeGroup? = null,
    val nextEpisode: MediaEpisodeGroup? = null,
    val initialPositionMs: Long = 0L,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
@HiltViewModel
class VideoPlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val videoCatalogRepository: VideoCatalogRepository,
    telegramGateway: TelegramFileStreamGateway
) : ViewModel() {

    private val titleKey: String = Uri.decode(savedStateHandle.get<String>("titleKey").orEmpty())
    private val initialEpisodeKey: String = Uri.decode(savedStateHandle.get<String>("episodeKey").orEmpty())

    private val dataSourceFactory: DataSource.Factory = MultiboxMediaDataSourceFactory(
        context = context,
        telegramGateway = telegramGateway,
        streamCacheManager = null
    )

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

    /**
     * Composes split Telegram Video + Audio + MKS/Subtitle streams into one synchronized
     * Media3 [MediaSource] backed by libass (`ass-media`) for ASS/SSA and font attachments.
     */
    fun buildMediaSource(bundle: ResolvedPlaybackBundle, assHandler: AssHandler): MediaSource {
        val assSubtitleParserFactory = AssSubtitleParserFactory(assHandler)
        val baseExtractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .withAssMkvSupport(assSubtitleParserFactory, assHandler)
        val episodeFallbackDurationUs = _uiState.value.episode?.let { ep ->
            ep.progress?.durationMs?.takeIf { it > 0L }?.times(1_000L)
                ?: ep.episode.runtimeMinutes?.takeIf { it > 0 }?.let { it * 60L * C.MICROS_PER_SECOND }
        } ?: 0L
        val audioDurationSec = (bundle.audioStream?.durationSec ?: 0)
            .takeIf { it > 0 }
            ?: bundle.videoStream.durationSec
        val expectedDtsDurationUs = if (audioDurationSec > 0) {
            audioDurationSec.toLong() * C.MICROS_PER_SECOND
        } else {
            episodeFallbackDurationUs
        }
        val extractorsFactory = ExtractorsFactory {
            val base = baseExtractorsFactory.createExtractors().filterNot { it is Ac3Extractor }
            arrayOf(
                RawDtsExtractor(expectedDurationUs = expectedDtsDurationUs),
                SeekableAc3Extractor(),
                *base.toTypedArray()
            )
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setSubtitleParserFactory(assSubtitleParserFactory)

        val sources = mutableListOf<MediaSource>(
            mediaSourceFactory.createMediaSource(
                MediaItem.fromUri(resolveStreamUri(bundle.videoStream))
            )
        )

        bundle.audioStream?.let { audio ->
            sources += mediaSourceFactory.createMediaSource(
                MediaItem.fromUri(resolveStreamUri(audio))
            )
        }

        bundle.subtitleStream?.let { sub ->
            val subUri = resolveStreamUri(sub)
            val lower = sub.fileName.lowercase()
            if (lower.endsWith(".mks") || lower.endsWith(".mkv")) {
                // Subtitle-only Matroska container carries tracks + font attachments for AssMatroskaExtractor.
                sources += mediaSourceFactory.createMediaSource(MediaItem.fromUri(subUri))
            } else {
                val mime = detectSubtitleMimeType(sub.fileName, sub.mimeType.orEmpty())
                val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                    .setMimeType(mime)
                    .setLanguage(sub.lang ?: "und")
                    .setLabel(sub.qualityLabel)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
                sources += SingleSampleMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(subConfig, C.TIME_UNSET)
            }
        }

        return if (sources.size == 1) {
            sources.first()
        } else {
            MergingMediaSource(true, false, *sources.toTypedArray())
        }
    }

    private fun resolveStreamUri(stream: TelegramMediaStreamEntity): Uri {
        val local = stream.localPath?.let(::File)?.takeIf { it.exists() }
        if (local != null) return local.toUri()
        return "tg://chat/${stream.telegramChatId}/msg/${stream.telegramMessageId}?file=${stream.fileId}".toUri()
    }

    private fun detectSubtitleMimeType(fileName: String, rawMime: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            lower.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
            rawMime.contains("ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
            rawMime.contains("vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }
}
