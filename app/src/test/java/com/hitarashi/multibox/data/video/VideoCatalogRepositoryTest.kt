package com.hitarashi.multibox.data.video

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.presentation.screens.video.formatEpisodicDate
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.data.applemusic.TelegramBotBinding
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.core.model.telegram.TelegramMediaScanResult
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.MediaEpisodeEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class VideoCatalogRepositoryTest {

    @Test
    fun `syncAssignedVideoChannels merges split video, audio, and mks subtitle streams across IDs`() = runTest {
        val gateway = mockk<TelegramMediaCatalogGateway>()
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val tokenStore = mockk<AppleMusicTokenStore>()
        val resolver = mockk<MediaMetadataClient>()
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }

        val bot = TelegramBotSummary(1L, 10L, "Bot", "bot")
        every { tokenStore.observeBotBinding() } returns flowOf(
            TelegramBotBinding(
                bot = bot,
                channels = listOf(
                    TelegramAssignedChannel(-1001L, TelegramChannelPurpose.VIDEO, "Video"),
                    TelegramAssignedChannel(-1002L, TelegramChannelPurpose.AUDIO, "Audio"),
                    TelegramAssignedChannel(-1003L, TelegramChannelPurpose.SUBTITLE, "Subs")
                )
            )
        )

        coEvery { gateway.scanChatMediaHistory(-1001L, 2_000) } returns Result.success(
            TelegramMediaScanResult(
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -1001L, messageId = 101L, fileId = 1, uniqueFileId = "u1",
                        fileName = "AoT_S01E01_1080p_HEVC.mkv", mimeType = "video/x-matroska",
                        fileSizeBytes = 900_000_000L, durationSec = 1440, width = 1920, height = 1080,
                        caption = """{"type":"anime","ids":{"tmdb":1429,"anilist":16498},"s":1,"e":1,"kind":"video","lang":"ja"}""",
                        dateEpochSec = 1_700_000_000L
                    )
                ),
                reachedHistoryEnd = true
            )
        )
        coEvery { gateway.scanChatMediaHistory(-1002L, 2_000) } returns Result.success(
            TelegramMediaScanResult(
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -1002L, messageId = 201L, fileId = 2, uniqueFileId = "u2",
                        fileName = "AoT_S01E01_EN.m4a", mimeType = "audio/mp4",
                        fileSizeBytes = 40_000_000L, durationSec = 1440,
                        caption = """{"type":"anime","ids":{"anilist":16498},"s":1,"e":1,"kind":"audio","lang":"en"}""",
                        dateEpochSec = 1_700_000_100L
                    )
                ),
                reachedHistoryEnd = true
            )
        )
        coEvery { gateway.scanChatMediaHistory(-1003L, 2_000) } returns Result.success(
            TelegramMediaScanResult(
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -1003L, messageId = 301L, fileId = 3, uniqueFileId = "u3",
                        fileName = "AoT_S01E01.mks", mimeType = "application/octet-stream",
                        fileSizeBytes = 320_000L, durationSec = 0,
                        caption = """{"type":"anime","ids":{"tmdb":1429},"s":1,"e":1,"kind":"sub","lang":"eng","codec":"mks","title":"Judas ASS"}""",
                        dateEpochSec = 1_700_000_200L
                    )
                ),
                reachedHistoryEnd = true
            )
        )

        val titlesSlot = slot<List<MediaTitleEntity>>()
        val streamsSlot = slot<List<TelegramMediaStreamEntity>>()
        coEvery { dao.getAllTitles() } returns emptyList()
        coEvery { dao.upsertTitles(capture(titlesSlot)) } returns Unit
        coEvery { dao.upsertStreams(capture(streamsSlot)) } returns Unit
        coEvery { dao.getTitlesPendingMetadata() } returnsMany listOf(
            listOf(
                MediaTitleEntity(
                    titleKey = "anilist:16498",
                    mediaType = "anime",
                    title = "Attack on Titan",
                    tmdbId = "1429",
                    anilistId = "16498"
                )
            )
        )
        coEvery { dao.getEpisodesForTitle("anilist:16498") } returns listOf(
            MediaEpisodeEntity("anilist:16498|s1e1", "anilist:16498", 1, 1)
        )
        coEvery {
            resolver.resolveMedia(VideoMediaType.ANIME, MediaExternalIds(tmdb = "1429", anilist = "16498"), setOf(1))
        } returns Result.success(
            ResolvedMediaMetadata(
                title = "Attack on Titan",
                posterUrl = "https://cdn.anilist.co/poster.jpg"
            )
        )

        val repo = VideoCatalogRepository(gateway, dao, tokenStore, resolver, prefs, mockk(relaxed = true))
        val report = repo.syncAssignedVideoChannels().getOrThrow()

        assertThat(report.scannedChannels).isEqualTo(3)
        assertThat(report.parsedStreams).isEqualTo(3)
        assertThat(report.resolvedTitles).isEqualTo(1)
        assertThat(titlesSlot.captured).hasSize(1)
        assertThat(titlesSlot.captured.first().titleKey).isEqualTo("anilist:16498")
        // All 3 split streams (video, audio, and .mks sub matched only by tmdb=1429) collapsed to one titleKey!
        assertThat(streamsSlot.captured.map { it.titleKey }.distinct()).containsExactly("anilist:16498")
        assertThat(streamsSlot.captured.first { it.kind == "sub" }.fontTitle).isEqualTo("Judas ASS")
    }

    @Test
    fun `deriveQualityLabel renders rich video, audio channel layout, and mks subtitle details`() = runTest {
        val gateway = mockk<TelegramMediaCatalogGateway>()
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val tokenStore = mockk<AppleMusicTokenStore>()
        val resolver = mockk<MediaMetadataClient>()
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }
        every { tokenStore.observeBotBinding() } returns flowOf(
            TelegramBotBinding(
                bot = TelegramBotSummary(1L, 10L, "Bot", "bot"),
                channels = listOf(
                    TelegramAssignedChannel(-1001L, TelegramChannelPurpose.VIDEO, "Video"),
                    TelegramAssignedChannel(-1002L, TelegramChannelPurpose.AUDIO, "Audio"),
                    TelegramAssignedChannel(-1003L, TelegramChannelPurpose.SUBTITLE, "Subs")
                )
            )
        )
        coEvery { gateway.scanChatMediaHistory(-1001L, 2_000) } returns Result.success(
            TelegramMediaScanResult(
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -1001L, messageId = 101L, fileId = 1, uniqueFileId = "u1",
                        fileName = "Ep01.Video.mkv", mimeType = "video/x-matroska",
                        fileSizeBytes = 350_000_000L, durationSec = 1440, width = 0, height = 0,
                        caption = """{"type":"anime","ids":{"anilist":16498},"s":1,"e":1,"kind":"video","res":"1080p","codec":"hevc","bit":10,"group":"Judas"}""",
                        dateEpochSec = 1_700_000_000L
                    )
                ),
                reachedHistoryEnd = true
            )
        )
        coEvery { gateway.scanChatMediaHistory(-1002L, 2_000) } returns Result.success(
            TelegramMediaScanResult(
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -1002L, messageId = 201L, fileId = 2, uniqueFileId = "u2",
                        fileName = "Ep01.eng.eac3.mka", mimeType = "audio/x-matroska",
                        fileSizeBytes = 40_000_000L, durationSec = 1440,
                        caption = """{"type":"anime","ids":{"anilist":16498},"s":1,"e":1,"kind":"audio","lang":"eng","codec":"eac3","ch":"7.1"}""",
                        dateEpochSec = 1_700_000_100L
                    )
                ),
                reachedHistoryEnd = true
            )
        )
        coEvery { gateway.scanChatMediaHistory(-1003L, 2_000) } returns Result.success(
            TelegramMediaScanResult(
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -1003L, messageId = 301L, fileId = 3, uniqueFileId = "u3",
                        fileName = "Ep01.mks", mimeType = "application/octet-stream",
                        fileSizeBytes = 320_000L, durationSec = 0,
                        caption = """{"type":"anime","ids":{"anilist":16498},"s":1,"e":1,"kind":"sub","lang":"eng","langs":["eng","bn"],"group":"Judas","subs":["ENG: Signs-Songs","BN: Full"]}""",
                        dateEpochSec = 1_700_000_200L
                    )
                ),
                reachedHistoryEnd = true
            )
        )
        val streamsSlot = slot<List<TelegramMediaStreamEntity>>()
        coEvery { dao.getAllTitles() } returns emptyList()
        coEvery { dao.upsertStreams(capture(streamsSlot)) } returns Unit
        coEvery { dao.getTitlesPendingMetadata() } returns emptyList()
        coEvery { dao.getEpisodesForTitle(any()) } returns emptyList()

        val repo = VideoCatalogRepository(gateway, dao, tokenStore, resolver, prefs, mockk(relaxed = true))
        repo.syncAssignedVideoChannels().getOrThrow()

        assertThat(streamsSlot.captured.first { it.kind == "video" }.qualityLabel).isEqualTo("1080p · HEVC 10-bit · Judas")
        assertThat(streamsSlot.captured.first { it.kind == "audio" }.qualityLabel).isEqualTo("ENG · DDP 7.1")
        assertThat(streamsSlot.captured.first { it.kind == "sub" }.qualityLabel).isEqualTo("ENG, BN · ENG: Signs-Songs, BN: Full · Judas")
        assertThat(streamsSlot.captured.first { it.kind == "sub" }.fontTitle).isEqualTo("Judas")
    }

    @Test
    fun `nextUpEpisode promotes next episode after watched episode`() {
        val ep1 = MediaEpisodeGroup(
            episode = MediaEpisodeEntity("k|s1e1", "k", 1, 1, "Ep 1"),
            videoStreams = emptyList(), audioStreams = emptyList(), subtitleStreams = emptyList(),
            progress = MediaWatchProgressEntity("k|s1e1", "k", 1, 1, isWatched = true, lastWatchedAt = 100L)
        )
        val ep2 = MediaEpisodeGroup(
            episode = MediaEpisodeEntity("k|s1e2", "k", 1, 2, "Ep 2"),
            videoStreams = emptyList(), audioStreams = emptyList(), subtitleStreams = emptyList(),
            progress = null
        )
        val title = MediaTitleWithStreams(
            title = MediaTitleEntity("k", "anime", "Test"),
            genres = emptyList(),
            episodes = listOf(ep1, ep2),
            latestProgress = ep1.progress
        )
        assertThat(title.nextUpEpisode).isEqualTo(ep2)
    }

    @Test
    fun `formatEpisodicDate renders day month year and provider ratings round-trip cleanly`() {
        assertThat(formatEpisodicDate("2024-07-15")).isEqualTo("15 Jul 2024")
        assertThat(formatEpisodicDate("2013-04-07")).isEqualTo("7 Apr 2013")
        assertThat(MediaArtworkKind.fromWire("logo")).isEqualTo(MediaArtworkKind.LOGO)
        assertThat(MediaProviderRating("imdb", "9.1", 9.1f).provider).isEqualTo("imdb")
    }

    @Test
    fun `resolveNotificationSummary formats human-readable track info and artwork URLs`() = runTest {
        val gateway = mockk<TelegramMediaCatalogGateway>()
        val dao = mockk<MediaCatalogDao>(relaxed = true) {
            coEvery { getStreamsByMessages(-100L, listOf(55L)) } returns listOf(
                TelegramMediaStreamEntity(
                    episodeKey = "anilist:16498|s3e12",
                    titleKey = "anilist:16498",
                    mediaType = "anime",
                    seasonNumber = 3,
                    episodeNumber = 12,
                    kind = "audio",
                    lang = "jpn",
                    telegramChatId = -100L,
                    telegramMessageId = 55L,
                    fileId = 1,
                    uniqueFileId = "u1",
                    fileName = "Attack.on.Titan.S03E12.ZeroBuild.jpn.opus",
                    qualityLabel = "JPN · Opus 2.0 · ZeroBuild"
                )
            )
            coEvery { getTitleByKey("anilist:16498") } returns MediaTitleEntity(
                titleKey = "anilist:16498",
                mediaType = "anime",
                title = "Attack on Titan",
                posterUrl = "https://img.test/poster.jpg",
                backdropUrl = "https://img.test/backdrop.jpg"
            )
        }
        val repo = VideoCatalogRepository(
            gateway,
            dao,
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true)
        )

        val audioSummary = repo.resolveNotificationSummary(
            chatId = -100L,
            messageId = 55L,
            rawCaption = """{"type":"anime","ids":{"anilist":16498},"s":3,"e":12,"kind":"audio","lang":"jpn","codec":"opus","ch":"2.0","group":"ZeroBuild"}""",
            fileName = "Attack.on.Titan.S03E12.ZeroBuild.jpn.opus"
        )!!
        assertThat(audioSummary.title).isEqualTo("Attack on Titan · S03E12")
        assertThat(audioSummary.body).isEqualTo("Japanese · Opus 2.0 · ZeroBuild")
        assertThat(audioSummary.largeIconUrl).isEqualTo("https://img.test/poster.jpg")
        assertThat(audioSummary.bigPictureUrl).isEqualTo("https://img.test/backdrop.jpg")

        val videoSummary = repo.resolveNotificationSummary(
            chatId = -200L,
            messageId = 99L,
            rawCaption = """{"type":"anime","ids":{"anilist":16498},"s":2,"e":1,"kind":"video","res":"1080p","codec":"hevc","bit":10,"group":"Judas","seg":{"op":[167.7,257.7],"ed":[1430,1461]}}""",
            fileName = "[Judas] Shingeki no Kyojin S2 - 01.mkv"
        )!!
        assertThat(videoSummary.title).isEqualTo("Shingeki no Kyojin · S02E01")
        assertThat(videoSummary.body).isEqualTo("1080p · HEVC 10-bit · Judas · Intro, Outro")
    }
}
