package com.hitarashi.multibox.presentation.viewmodel

import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle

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
