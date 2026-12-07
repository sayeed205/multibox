package com.hitarashi.multibox.data.video

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaStreamKind
import com.hitarashi.multibox.core.model.media.ParsedMediaCaption
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.MediaEpisodeEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import org.junit.jupiter.api.Test

class VideoStreamPresenterTest {

    @Test
    fun `deriveQualityLabel formats video audio and subtitle labels`() {
        val videoParsed = ParsedMediaCaption(
            type = VideoMediaType.MOVIE,
            ids = MediaExternalIds(tmdb = "603"),
            season = null,
            episode = null,
            kind = MediaStreamKind.VIDEO,
            lang = null,
            title = null,
            res = "1080p",
            codec = "x265",
            bitDepth = 10,
            hdr = "HDR10",
            group = "QxR"
        )
        assertThat(VideoStreamPresenter.deriveQualityLabel(videoParsed, 1080, "Matrix.mkv"))
            .isEqualTo("1080p · HEVC 10-bit HDR10 · QxR")

        val audioParsed = ParsedMediaCaption(
            type = VideoMediaType.MOVIE,
            ids = MediaExternalIds(tmdb = "603"),
            season = null,
            episode = null,
            kind = MediaStreamKind.AUDIO,
            lang = "jpn",
            title = null,
            codec = "eac3",
            channels = "5.1"
        )
        assertThat(VideoStreamPresenter.deriveQualityLabel(audioParsed, 0, "Matrix.mka"))
            .isEqualTo("JPN · DDP 5.1")
        assertThat(VideoStreamPresenter.deriveNotificationTrackSummary(audioParsed, 0, "Matrix.mka"))
            .isEqualTo("Japanese · DDP 5.1")
    }

    @Test
    fun `resolvePlaybackBundleSync honors explicit SUB_OFF_SENTINEL`() {
        val title = MediaTitleWithStreams(
            title = MediaTitleEntity(
                titleKey = "tmdb:movie:603",
                mediaType = "movie",
                title = "The Matrix"
            ),
            genres = emptyList(),
            providerRatings = emptyList(),
            artworkOptions = emptyList(),
            seasonsMetadata = emptyList(),
            episodes = emptyList(),
            extras = emptyList(),
            latestProgress = null
        )
        val ep = MediaEpisodeGroup(
            episode = MediaEpisodeEntity(
                episodeKey = "tmdb:movie:603|movie",
                titleKey = "tmdb:movie:603",
                seasonNumber = 0,
                episodeNumber = 0
            ),
            videoStreams = listOf(
                TelegramMediaStreamEntity(
                    episodeKey = "tmdb:movie:603|movie",
                    titleKey = "tmdb:movie:603",
                    mediaType = "movie",
                    seasonNumber = 0,
                    episodeNumber = 0,
                    kind = "video",
                    telegramChatId = -1L,
                    telegramMessageId = 10L,
                    fileId = 10,
                    uniqueFileId = "v10",
                    fileName = "matrix.mkv",
                    qualityLabel = "1080p"
                )
            ),
            audioStreams = emptyList(),
            subtitleStreams = listOf(
                TelegramMediaStreamEntity(
                    episodeKey = "tmdb:movie:603|movie",
                    titleKey = "tmdb:movie:603",
                    mediaType = "movie",
                    seasonNumber = 0,
                    episodeNumber = 0,
                    kind = "subtitle",
                    lang = "eng",
                    telegramChatId = -1L,
                    telegramMessageId = 11L,
                    fileId = 11,
                    uniqueFileId = "s11",
                    fileName = "matrix.eng.srt",
                    qualityLabel = "ENG"
                )
            ),
            progress = MediaWatchProgressEntity(
                episodeKey = "tmdb:movie:603|movie",
                titleKey = "tmdb:movie:603",
                seasonNumber = 0,
                episodeNumber = 0,
                preferredSubLang = VideoStreamPresenter.SUB_OFF_SENTINEL
            )
        )

        val resolved = VideoStreamPresenter.resolvePlaybackBundleSync(ep, title)!!
        assertThat(resolved.subtitleStream).isNull()
    }
}
