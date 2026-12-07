package com.hitarashi.multibox.presentation.viewmodel

import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import com.hitarashi.multibox.data.video.VideoStreamPresenter

data class VideoPlaybackCtaSummary(
    val hasResume: Boolean = false,
    val remainingMinutes: Long? = null,
    val remainingClockMinutes: Int? = null,
    val actionLabel: String = "No stream linked",
    val episodeActionLabel: String = "Watch Now",
    val subtitle: String? = null
)

object VideoDetailStateProjector {

    private const val RESUME_THRESHOLD_MS = 60_000L

    fun projectPlaybackCta(
        episode: MediaEpisodeGroup?,
        bundle: ResolvedPlaybackBundle?,
        isMovie: Boolean,
        totalEpisodesCount: Int
    ): VideoPlaybackCtaSummary {
        if (episode == null) return VideoPlaybackCtaSummary()

        val ep = episode.episode
        val prog = episode.progress
        val runtimeMinutes = ep.runtimeMinutes
        val durationMs = prog?.durationMs?.takeIf { it > 0L }
            ?: ((runtimeMinutes ?: 0) * 60_000L)
        val resumePosMs = prog?.positionMs ?: 0L
        val isWatched = prog?.isWatched == true
        val hasResume = resumePosMs > RESUME_THRESHOLD_MS && !isWatched

        val remainingMinutes = if (durationMs > resumePosMs && resumePosMs > 0L) {
            (durationMs - resumePosMs) / 60_000L
        } else {
            null
        }
        val remainingClockMinutes = when {
            durationMs > resumePosMs && resumePosMs > 0L && !isWatched ->
                ((durationMs - resumePosMs) / 60_000L).toInt().coerceAtLeast(1)
            runtimeMinutes != null && runtimeMinutes > 0 -> runtimeMinutes
            else -> null
        }

        val actionLabel = if (isMovie) {
            val cutTitle = ep.episodeTitle?.takeIf { title ->
                totalEpisodesCount > 1 && title.isNotBlank()
            }
            when {
                hasResume && cutTitle != null -> "Resume · $cutTitle"
                cutTitle != null -> "Watch · $cutTitle"
                hasResume -> "Resume Movie"
                else -> "Watch Movie"
            }
        } else if (hasResume) {
            "Resume S%d:E%d".format(ep.seasonNumber, ep.episodeNumber)
        } else {
            "Watch S%d:E%d".format(ep.seasonNumber, ep.episodeNumber)
        }

        val episodeActionLabel = if (hasResume) "Resume" else "Watch Now"
        val subtitle = bundle?.let {
            VideoStreamPresenter.formatWatchCtaSubtitle(
                bundle = it,
                runtimeMinutes = runtimeMinutes,
                remainingMinutes = remainingMinutes,
                hasResume = hasResume
            )
        }

        return VideoPlaybackCtaSummary(
            hasResume = hasResume,
            remainingMinutes = remainingMinutes,
            remainingClockMinutes = remainingClockMinutes,
            actionLabel = actionLabel,
            episodeActionLabel = episodeActionLabel,
            subtitle = subtitle
        )
    }
}
