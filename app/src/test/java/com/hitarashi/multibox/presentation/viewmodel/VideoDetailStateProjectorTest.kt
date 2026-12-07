package com.hitarashi.multibox.presentation.viewmodel

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.data.database.MediaEpisodeEntity
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import org.junit.jupiter.api.Test

class VideoDetailStateProjectorTest {

    private fun sampleStream(kind: String, label: String, msgId: Long, lang: String? = null) =
        TelegramMediaStreamEntity(
            episodeKey = "ep1",
            titleKey = "t1",
            mediaType = "show",
            seasonNumber = 1,
            episodeNumber = 1,
            kind = kind,
            lang = lang,
            telegramChatId = -1001L,
            telegramMessageId = msgId,
            fileId = msgId.toInt(),
            uniqueFileId = "u$msgId",
            fileName = "ep.mkv",
            fileSizeBytes = 500_000_000L,
            qualityLabel = label
        )

    @Test
    fun `projects unwatched episode and resume movie cuts consistently`() {
        val video = sampleStream("video", "1080p · HEVC", 1L)
        val audio = sampleStream("audio", "ENG", 2L, lang = "eng")
        val epGroup = MediaEpisodeGroup(
            episode = MediaEpisodeEntity(
                episodeKey = "tmdb:tv:1|s2e4",
                titleKey = "tmdb:tv:1",
                seasonNumber = 2,
                episodeNumber = 4,
                runtimeMinutes = 45
            ),
            videoStreams = listOf(video),
            audioStreams = listOf(audio),
            subtitleStreams = emptyList(),
            progress = MediaWatchProgressEntity(
                episodeKey = "tmdb:tv:1|s2e4",
                titleKey = "tmdb:tv:1",
                seasonNumber = 2,
                episodeNumber = 4,
                positionMs = 15 * 60_000L,
                durationMs = 45 * 60_000L,
                isWatched = false
            )
        )
        val bundle = ResolvedPlaybackBundle("tmdb:tv:1|s2e4", video, audio, null)

        val showCta = VideoDetailStateProjector.projectPlaybackCta(
            episode = epGroup,
            bundle = bundle,
            isMovie = false,
            totalEpisodesCount = 10
        )
        assertThat(showCta.hasResume).isTrue()
        assertThat(showCta.remainingMinutes).isEqualTo(30L)
        assertThat(showCta.remainingClockMinutes).isEqualTo(30)
        assertThat(showCta.actionLabel).isEqualTo("Resume S2:E4")
        assertThat(showCta.episodeActionLabel).isEqualTo("Resume")
        assertThat(showCta.subtitle).contains("30m left")

        val movieCutGroup = epGroup.copy(
            episode = epGroup.episode.copy(
                episodeKey = "tmdb:movie:603|movie|cut|extended",
                seasonNumber = 0,
                episodeNumber = 0,
                episodeTitle = "Extended Cut",
                runtimeMinutes = 140
            ),
            progress = null
        )
        val movieCta = VideoDetailStateProjector.projectPlaybackCta(
            episode = movieCutGroup,
            bundle = ResolvedPlaybackBundle(movieCutGroup.episode.episodeKey, video, audio, null),
            isMovie = true,
            totalEpisodesCount = 2
        )
        assertThat(movieCta.hasResume).isFalse()
        assertThat(movieCta.remainingClockMinutes).isEqualTo(140)
        assertThat(movieCta.actionLabel).isEqualTo("Watch · Extended Cut")
        assertThat(movieCta.episodeActionLabel).isEqualTo("Watch Now")
        assertThat(movieCta.subtitle).contains("140m")
    }
}
