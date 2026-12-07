package com.hitarashi.multibox.data.video

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.MediaCreditsClient
import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.core.model.media.MediaCreditScopes
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.MediaExpectedEpisode
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaPersonIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import com.hitarashi.multibox.core.model.media.MediaStreamKind
import com.hitarashi.multibox.core.model.media.PersonCreditEntry
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.MediaCreditsCacheEntity
import io.mockk.coVerify
import com.hitarashi.multibox.presentation.screens.video.formatContinueSubLine
import com.hitarashi.multibox.presentation.screens.video.formatEpisodicDate
import com.hitarashi.multibox.presentation.viewmodel.ContinueWatchingEntry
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
import com.hitarashi.multibox.data.database.MediaTitleWithEpisodesRelation
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import com.hitarashi.multibox.data.database.PersonProfileCacheEntity
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import kotlinx.coroutines.flow.first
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

        val extraSummary = repo.resolveNotificationSummary(
            chatId = -300L,
            messageId = 105L,
            rawCaption = """{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747"},"s":1,"extra":{"cat":"deleted_scene","name":"Mr White's Plan","id":"5d659277"},"kind":"video","res":"1080p","codec":"hevc","group":"Silence"}""",
            fileName = "Breaking Bad (2008) - S01 [Deleted Scene] Mr White's Plan.mkv"
        )!!
        assertThat(extraSummary.title).isEqualTo("Breaking Bad · S01 · Deleted Scene · Mr White's Plan")
        assertThat(extraSummary.body).isEqualTo("1080p · HEVC · Silence")
    }

    @Test
    fun `extras persist with season scoping and never enqueue external scrobbles`() = runTest {
        val gateway = mockk<TelegramMediaCatalogGateway>()
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val tokenStore = mockk<AppleMusicTokenStore>()
        val resolver = mockk<MediaMetadataClient>()
        val scrobbleCoordinator = mockk<MediaScrobbleCoordinator>(relaxed = true)
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }
        every { tokenStore.observeBotBinding() } returns flowOf(
            TelegramBotBinding(
                bot = TelegramBotSummary(1L, 10L, "Bot", "bot"),
                channels = listOf(TelegramAssignedChannel(-1001L, TelegramChannelPurpose.VIDEO, "Video"))
            )
        )
        coEvery { gateway.downloadMessageThumbnail(-1001L, 501L, 77) } returns "/cache/extra_frame.jpg"
        coEvery { gateway.scanChatMediaHistory(-1001L, 2_000) } returns Result.success(
            TelegramMediaScanResult(
                messages = listOf(
                    TelegramCatalogMediaMessage(
                        chatId = -1001L, messageId = 501L, fileId = 5, uniqueFileId = "u5",
                        fileName = "Mr White's Plan.mkv", mimeType = "video/x-matroska",
                        fileSizeBytes = 52_033_787L, durationSec = 240, width = 1920, height = 1080,
                        thumbnailFileId = 77, thumbnailWidth = 320, thumbnailHeight = 180,
                        caption = """{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747"},"s":1,"extra":{"cat":"deleted_scene","name":"Mr White's Plan","id":"5d659277"},"kind":"video","res":"1080p","codec":"hevc"}""",
                        dateEpochSec = 1_700_000_000L
                    ),
                    TelegramCatalogMediaMessage(
                        chatId = -1001L, messageId = 502L, fileId = 6, uniqueFileId = "u6",
                        fileName = "Inside Breaking Bad.mkv", mimeType = "video/x-matroska",
                        fileSizeBytes = 60_000_000L, durationSec = 300, width = 720, height = 480,
                        thumbnailFileId = 88, thumbnailWidth = 213, thumbnailHeight = 320,
                        caption = """{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747"},"s":1,"extra":{"cat":"featurette","name":"Inside Breaking Bad","id":"087a448e"},"kind":"video","res":"480p","codec":"hevc"}""",
                        dateEpochSec = 1_700_000_001L
                    )
                ),
                reachedHistoryEnd = true
            )
        )
        val episodesSlot = slot<List<MediaEpisodeEntity>>()
        coEvery { dao.getAllTitles() } returns emptyList()
        coEvery { dao.getEpisodesForTitle(any()) } returns emptyList()
        coEvery { dao.upsertEpisodes(capture(episodesSlot)) } returns Unit
        coEvery { dao.getTitlesPendingMetadata() } returns emptyList()

        val repo = VideoCatalogRepository(gateway, dao, tokenStore, resolver, prefs, scrobbleCoordinator)
        repo.syncAssignedVideoChannels().getOrThrow()

        val savedExtra = episodesSlot.captured.first { it.episodeKey == "tmdb:tv:1396|s1|extra|5d659277" }
        assertThat(savedExtra.episodeKey).isEqualTo("tmdb:tv:1396|s1|extra|5d659277")
        assertThat(savedExtra.seasonNumber).isEqualTo(1)
        assertThat(savedExtra.episodeNumber).isEqualTo(0)
        assertThat(savedExtra.episodeTitle).isEqualTo("Mr White's Plan")
        assertThat(savedExtra.stillUrl).isEqualTo("/cache/extra_frame.jpg")
        assertThat(savedExtra.isExtra).isTrue()
        assertThat(savedExtra.extraCategory).isEqualTo("deleted_scene")

        val savedPosterThumbExtra = episodesSlot.captured.first { it.episodeKey == "tmdb:tv:1396|s1|extra|087a448e" }
        assertThat(savedPosterThumbExtra.stillUrl).isNull()

        coEvery { dao.getEpisodeByKey(savedExtra.episodeKey) } returns savedExtra
        repo.saveWatchProgress(
            episodeKey = savedExtra.episodeKey,
            titleKey = savedExtra.titleKey,
            seasonNumber = savedExtra.seasonNumber,
            episodeNumber = savedExtra.episodeNumber,
            positionMs = 230_000L,
            durationMs = 240_000L
        )

        coVerify(exactly = 0) { scrobbleCoordinator.enqueueScrobble(any()) }
    }

    @Test
    fun `resolvePlaybackBundleSync distinguishes same-language audio tracks and skips commentary by default`() {
        val video = TelegramMediaStreamEntity(
            episodeKey = "tmdb:tv:1396|s1e2",
            titleKey = "tmdb:tv:1396",
            mediaType = "show",
            seasonNumber = 1,
            episodeNumber = 2,
            kind = "video",
            telegramChatId = -1001L,
            telegramMessageId = 10L,
            fileId = 1,
            uniqueFileId = "v1",
            fileName = "Breaking.Bad.S01E02.mkv",
            height = 1080,
            fileSizeBytes = 1_500_000_000L,
            qualityLabel = "1080p · HEVC 10-bit · Silence"
        )
        val commentary = TelegramMediaStreamEntity(
            episodeKey = "tmdb:tv:1396|s1e2",
            titleKey = "tmdb:tv:1396",
            mediaType = "show",
            seasonNumber = 1,
            episodeNumber = 2,
            kind = "audio",
            lang = "eng",
            telegramChatId = -1002L,
            telegramMessageId = 20L,
            fileId = 2,
            uniqueFileId = "a1",
            fileName = "ep2.commentary.ac3",
            fileSizeBytes = 40_000_000L,
            qualityLabel = "ENG · AC3 2.0 · AC3 2.0 Commentary by Vince Gilligan"
        )
        val dts = TelegramMediaStreamEntity(
            episodeKey = "tmdb:tv:1396|s1e2",
            titleKey = "tmdb:tv:1396",
            mediaType = "show",
            seasonNumber = 1,
            episodeNumber = 2,
            kind = "audio",
            lang = "eng",
            telegramChatId = -1002L,
            telegramMessageId = 21L,
            fileId = 3,
            uniqueFileId = "a2",
            fileName = "ep2.dts.dts",
            fileSizeBytes = 800_000_000L,
            qualityLabel = "ENG · DTS 5.1"
        )
        val aac = TelegramMediaStreamEntity(
            episodeKey = "tmdb:tv:1396|s1e2",
            titleKey = "tmdb:tv:1396",
            mediaType = "show",
            seasonNumber = 1,
            episodeNumber = 2,
            kind = "audio",
            lang = "eng",
            telegramChatId = -1002L,
            telegramMessageId = 22L,
            fileId = 4,
            uniqueFileId = "a3",
            fileName = "ep2.aac.m4a",
            fileSizeBytes = 120_000_000L,
            qualityLabel = "ENG · AAC 5.1"
        )
        val hin = TelegramMediaStreamEntity(
            episodeKey = "tmdb:tv:1396|s1e2",
            titleKey = "tmdb:tv:1396",
            mediaType = "show",
            seasonNumber = 1,
            episodeNumber = 2,
            kind = "audio",
            lang = "hin",
            telegramChatId = -1002L,
            telegramMessageId = 23L,
            fileId = 5,
            uniqueFileId = "a4",
            fileName = "ep2.hin.ac3",
            fileSizeBytes = 60_000_000L,
            qualityLabel = "HIN · AC3 2.0"
        )
        val ep = MediaEpisodeEntity(
            episodeKey = "tmdb:tv:1396|s1e2",
            titleKey = "tmdb:tv:1396",
            seasonNumber = 1,
            episodeNumber = 2
        )
        val titleEntity = MediaTitleEntity(titleKey = "tmdb:tv:1396", mediaType = "show", title = "Breaking Bad")

        // Default skips commentary even if it appears first in audioStreams
        val epGroup = MediaEpisodeGroup(
            episode = ep,
            videoStreams = listOf(video),
            audioStreams = listOf(commentary, dts, aac, hin),
            subtitleStreams = emptyList(),
            progress = null
        )
        val baseTitle = MediaTitleWithStreams(
            title = titleEntity,
            genres = emptyList(),
            episodes = listOf(epGroup),
            latestProgress = null
        )
        assertThat(VideoCatalogRepository.resolvePlaybackBundleSync(epGroup, baseTitle)?.audioStream?.telegramMessageId)
            .isEqualTo(21L)

        // Sticky track preference selects exact track even when sharing lang="eng"
        val aacKey = VideoCatalogRepository.trackPreferenceKey(aac)
        val epWithAacPref = epGroup.copy(
            progress = MediaWatchProgressEntity(
                episodeKey = ep.episodeKey,
                titleKey = ep.titleKey,
                seasonNumber = 1,
                episodeNumber = 2,
                preferredAudioLang = aacKey
            )
        )
        assertThat(VideoCatalogRepository.resolvePlaybackBundleSync(epWithAacPref, baseTitle)?.audioStream?.telegramMessageId)
            .isEqualTo(22L)

        // Sticky commentary preference from previous episode matches commentary on next episode instead of DTS
        val ep3Commentary = commentary.copy(
            episodeKey = "tmdb:tv:1396|s1e3",
            episodeNumber = 3,
            telegramMessageId = 30L,
            qualityLabel = "ENG · AC3 2.0 · AC3 2.0 Commentary by Cast"
        )
        val ep3Dts = dts.copy(episodeKey = "tmdb:tv:1396|s1e3", episodeNumber = 3, telegramMessageId = 31L)
        val ep3Group = MediaEpisodeGroup(
            episode = ep.copy(episodeKey = "tmdb:tv:1396|s1e3", episodeNumber = 3),
            videoStreams = listOf(video.copy(episodeKey = "tmdb:tv:1396|s1e3", episodeNumber = 3)),
            audioStreams = listOf(ep3Dts, ep3Commentary),
            subtitleStreams = emptyList(),
            progress = null
        )
        val titleWithCommentarySticky = baseTitle.copy(
            latestProgress = MediaWatchProgressEntity(
                episodeKey = ep.episodeKey,
                titleKey = ep.titleKey,
                seasonNumber = 1,
                episodeNumber = 2,
                preferredAudioLang = VideoCatalogRepository.trackPreferenceKey(commentary)
            )
        )
        assertThat(VideoCatalogRepository.resolvePlaybackBundleSync(ep3Group, titleWithCommentarySticky)?.audioStream?.telegramMessageId)
            .isEqualTo(30L)
        assertThat(VideoCatalogRepository.formatAudioChipLabel(commentary))
            .isEqualTo("ENG · AC3 2.0 Commentary by Vince Gilligan")
    }

    @Test
    fun `buildSeasonSummaries groups episodes and extras per season with season posters and watched counts`() {
        val show = MediaTitleEntity(
            titleKey = "tmdb:tv:1396",
            mediaType = "show",
            title = "Breaking Bad",
            posterUrl = "https://img.test/show_poster.jpg"
        )
        fun ep(season: Int, num: Int, watched: Boolean = false) = MediaEpisodeGroup(
            episode = MediaEpisodeEntity(
                episodeKey = "tmdb:tv:1396|s${season}e$num",
                titleKey = "tmdb:tv:1396",
                seasonNumber = season,
                episodeNumber = num,
                airDate = "2008-01-20"
            ),
            videoStreams = emptyList(),
            audioStreams = emptyList(),
            subtitleStreams = emptyList(),
            progress = if (watched) MediaWatchProgressEntity(
                episodeKey = "tmdb:tv:1396|s${season}e$num",
                titleKey = "tmdb:tv:1396",
                seasonNumber = season,
                episodeNumber = num,
                isWatched = true
            ) else null
        )
        val extra = MediaEpisodeGroup(
            episode = MediaEpisodeEntity(
                episodeKey = "tmdb:tv:1396|s2|extra|abc",
                titleKey = "tmdb:tv:1396",
                seasonNumber = 2,
                episodeNumber = 0,
                isExtra = true,
                extraCategory = "featurette"
            ),
            videoStreams = emptyList(),
            audioStreams = emptyList(),
            subtitleStreams = emptyList(),
            progress = null
        )
        val title = MediaTitleWithStreams(
            title = show,
            genres = emptyList(),
            seasonsMetadata = listOf(
                MediaSeasonMetadata(
                    seasonNumber = 1,
                    overview = "Season 1 summary",
                    posterUrl = "https://img.test/s1_poster.jpg",
                    airDate = "2008-01-20"
                ),
                MediaSeasonMetadata(
                    seasonNumber = 2,
                    overview = "Season 2 summary",
                    posterUrl = "https://img.test/s2_poster.jpg",
                    airDate = "2009-03-08"
                )
            ),
            episodes = listOf(ep(1, 1, watched = true), ep(1, 2, watched = true), ep(2, 1), ep(2, 2)),
            extras = listOf(extra),
            latestProgress = null
        )

        val summaries = title.buildSeasonSummaries()
        assertThat(summaries).hasSize(2)
        assertThat(summaries[0].label).isEqualTo("Season 1")
        assertThat(summaries[0].posterUrl).isEqualTo("https://img.test/s1_poster.jpg")
        assertThat(summaries[0].allWatched).isTrue()
        assertThat(summaries[0].unwatchedCount).isEqualTo(0)

        assertThat(summaries[1].label).isEqualTo("Season 2")
        assertThat(summaries[1].posterUrl).isEqualTo("https://img.test/s2_poster.jpg")
        assertThat(summaries[1].overview).isEqualTo("Season 2 summary")
        assertThat(summaries[1].unwatchedCount).isEqualTo(2)
        assertThat(summaries[1].extras).hasSize(1)
        assertThat(summaries[1].allWatched).isFalse()

        val movieTitle = title.copy(title = show.copy(mediaType = "movie"))
        assertThat(movieTitle.buildSeasonSummaries()).isEmpty()
    }

    @Test
    fun `observeTitle sorts non-commentary English subtitles first and avoids commentary default`() = runTest {
        val show = MediaTitleEntity(
            titleKey = "tmdb:tv:1396",
            mediaType = "show",
            title = "Breaking Bad"
        )
        val ep = MediaEpisodeEntity(
            episodeKey = "tmdb:tv:1396|s1e1",
            titleKey = "tmdb:tv:1396",
            seasonNumber = 1,
            episodeNumber = 1
        )
        fun mkStream(msgId: Long, kind: String, lang: String?, quality: String) = TelegramMediaStreamEntity(
            episodeKey = ep.episodeKey,
            titleKey = show.titleKey,
            mediaType = "show",
            seasonNumber = 1,
            episodeNumber = 1,
            kind = kind,
            lang = lang,
            telegramChatId = if (kind == "video") -1001L else -1003L,
            telegramMessageId = msgId,
            fileId = msgId.toInt(),
            uniqueFileId = "u$msgId",
            fileName = "f$msgId.mks",
            qualityLabel = quality
        )
        val relation = MediaTitleWithEpisodesRelation(
            title = show,
            episodes = listOf(ep),
            streams = listOf(
                mkStream(msgId = 10L, kind = MediaStreamKind.VIDEO.wireValue, lang = "en", quality = "1080p"),
                mkStream(msgId = 20L, kind = MediaStreamKind.SUBTITLE.wireValue, lang = "eng", quality = "ENG · (Commentary)"),
                mkStream(msgId = 21L, kind = MediaStreamKind.SUBTITLE.wireValue, lang = "eng", quality = "ENG · (SDH)"),
                mkStream(msgId = 22L, kind = MediaStreamKind.SUBTITLE.wireValue, lang = "fre", quality = "FRE · French"),
                mkStream(msgId = 23L, kind = MediaStreamKind.SUBTITLE.wireValue, lang = "eng", quality = "ENG · English")
            ),
            progress = emptyList()
        )
        val dao = mockk<MediaCatalogDao>(relaxed = true) {
            every { observeTitleWithDetails(show.titleKey) } returns flowOf(relation)
        }
        val repo = VideoCatalogRepository(
            telegramGateway = mockk(relaxed = true),
            mediaCatalogDao = dao,
            tokenStore = mockk(relaxed = true),
            metadataClient = mockk(relaxed = true),
            userPreferencesRepository = mockk(relaxed = true),
            scrobbleCoordinator = mockk(relaxed = true)
        )

        val built = repo.observeTitle(show.titleKey).first()!!
        val subs = built.episodes.single().subtitleStreams
        assertThat(subs.map { it.telegramMessageId }).containsExactly(23L, 21L, 22L, 20L).inOrder()

        val bundle = VideoCatalogRepository.resolvePlaybackBundleSync(built.episodes.single(), built)
        assertThat(bundle?.subtitleStream?.telegramMessageId).isEqualTo(23L)
    }

    @Test
    fun `syncAssignedVideoChannels prunes streams deleted from Telegram channel`() = runTest {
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
                channels = listOf(TelegramAssignedChannel(-1003L, TelegramChannelPurpose.SUBTITLE, "Subs"))
            )
        )
        coEvery { gateway.scanChatMediaHistory(-1003L, 2_000) } returns Result.success(
            TelegramMediaScanResult(messages = emptyList(), reachedHistoryEnd = true)
        )
        coEvery { dao.getStreamsForChat(-1003L) } returns listOf(
            TelegramMediaStreamEntity(
                episodeKey = "anilist:6447|s2e5",
                titleKey = "anilist:6447",
                mediaType = "anime",
                seasonNumber = 2,
                episodeNumber = 5,
                kind = "sub",
                lang = "eng",
                telegramChatId = -1003L,
                telegramMessageId = 999L,
                fileId = 1,
                uniqueFileId = "u999",
                fileName = "Breakage.mks",
                qualityLabel = "ENG"
            )
        )
        coEvery { dao.getTitlesPendingMetadata() } returns emptyList()

        val repo = VideoCatalogRepository(gateway, dao, tokenStore, resolver, prefs, mockk(relaxed = true))
        val report = repo.syncAssignedVideoChannels().getOrThrow()

        assertThat(report.removedStreams).isEqualTo(1)
        coVerify { dao.deleteStreamsByMessages(-1003L, listOf(999L)) }
        coVerify { dao.deleteOrphanEpisodes() }
        coVerify { dao.deleteOrphanTitles() }
    }

    @Test
    fun `ensureCreditsLoaded caches series, season, and episode scopes independently`() = runTest {
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val creditsClient = mockk<MediaCreditsClient>()
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }
        val titleEntity = MediaTitleEntity(
            titleKey = "tmdb:tv:1396",
            mediaType = "show",
            title = "Breaking Bad",
            tmdbId = "1396",
            imdbId = "tt0903747"
        )
        coEvery { dao.getCreditsCache(any(), any()) } returns null
        coEvery { dao.getTitleByKey("tmdb:tv:1396") } returns titleEntity

        val epBundle = MediaCreditsBundle(
            cast = listOf(
                MediaCreditPerson(
                    personKey = "trakt:297737",
                    ids = MediaPersonIds(trakt = "297737"),
                    name = "Bryan Cranston",
                    roleOrJob = "Walter White"
                )
            ),
            source = "trakt"
        )
        coEvery {
            creditsClient.getEpisodeCredits(match { it.tmdb == "1396" }, 2, 7)
        } returns Result.success(epBundle)

        val cacheSlot = slot<MediaCreditsCacheEntity>()
        coEvery { dao.upsertCreditsCache(capture(cacheSlot)) } returns Unit

        val repo = VideoCatalogRepository(
            telegramGateway = mockk(relaxed = true),
            mediaCatalogDao = dao,
            tokenStore = mockk(relaxed = true),
            metadataClient = mockk(relaxed = true),
            userPreferencesRepository = prefs,
            scrobbleCoordinator = mockk(relaxed = true),
            creditsClient = creditsClient
        )

        val resolved = repo.ensureCreditsLoaded("tmdb:tv:1396", MediaCreditScopes.forEpisode(2, 7))
        assertThat(resolved).isEqualTo(epBundle)
        assertThat(cacheSlot.captured.scopeKey).isEqualTo("episode:s2e7")
    }

    @Test
    fun `loadPersonProfile matches library shows and movies without tmdb namespace collisions`() = runTest {
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val creditsClient = mockk<MediaCreditsClient>()
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }
        coEvery { dao.getPersonProfileCache("trakt:297737") } returns null
        coEvery { dao.getAllTitles() } returns listOf(
            MediaTitleEntity(
                titleKey = "tmdb:tv:1396",
                mediaType = "show",
                title = "Breaking Bad",
                tmdbId = "1396",
                imdbId = "tt0903747"
            )
        )
        coEvery { creditsClient.getPersonProfile("trakt:297737", null) } returns Result.success(
            PersonProfile(
                personKey = "trakt:297737",
                ids = MediaPersonIds(trakt = "297737"),
                name = "Bryan Cranston",
                credits = listOf(
                    PersonCreditEntry(
                        title = "Breaking Bad",
                        mediaType = VideoMediaType.SHOW,
                        ids = MediaExternalIds(tmdb = "1396"),
                        roleOrJob = "Walter White",
                        isCrew = false
                    ),
                    PersonCreditEntry(
                        title = "Some Unrelated Film With Same Numeric TMDB ID",
                        mediaType = VideoMediaType.MOVIE,
                        ids = MediaExternalIds(tmdb = "1396"),
                        roleOrJob = "Cameo",
                        isCrew = false
                    )
                )
            )
        )

        val repo = VideoCatalogRepository(
            telegramGateway = mockk(relaxed = true),
            mediaCatalogDao = dao,
            tokenStore = mockk(relaxed = true),
            metadataClient = mockk(relaxed = true),
            userPreferencesRepository = prefs,
            scrobbleCoordinator = mockk(relaxed = true),
            creditsClient = creditsClient
        )

        val profile = repo.loadPersonProfile("trakt:297737")!!
        assertThat(profile.credits[0].matchedLibraryTitleKey).isEqualTo("tmdb:tv:1396")
        assertThat(profile.credits[1].matchedLibraryTitleKey).isNull()
    }

    @Test
    fun `ensurePersonProfileLoaded serves fresh Room and memory cache without network refetch`() = runTest {
        val now = System.currentTimeMillis()
        val cachedProfile = PersonProfile(
            personKey = "trakt:297737",
            ids = MediaPersonIds(trakt = "297737"),
            name = "Bryan Cranston",
            credits = listOf(
                PersonCreditEntry(
                    title = "Breaking Bad",
                    mediaType = VideoMediaType.SHOW,
                    ids = MediaExternalIds(tmdb = "1396"),
                    roleOrJob = "Walter White",
                    isCrew = false
                )
            )
        )
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val creditsClient = mockk<MediaCreditsClient>(relaxed = true)
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }
        coEvery { dao.getPersonProfileCache("trakt:297737") } returns PersonProfileCacheEntity(
            personKey = "trakt:297737",
            profileJson = PersonProfile.encode(cachedProfile),
            fetchedAt = now - 60_000L
        )
        coEvery { dao.getLatestTitleUpdatedAt() } returns (now - 120_000L)

        val repo = VideoCatalogRepository(
            telegramGateway = mockk(relaxed = true),
            mediaCatalogDao = dao,
            tokenStore = mockk(relaxed = true),
            metadataClient = mockk(relaxed = true),
            userPreferencesRepository = prefs,
            scrobbleCoordinator = mockk(relaxed = true),
            creditsClient = creditsClient
        )

        val first = repo.ensurePersonProfileLoaded("trakt:297737")!!
        val second = repo.ensurePersonProfileLoaded("trakt:297737")!!
        val snapshot = repo.getCachedPersonProfileSnapshot("trakt:297737")

        assertThat(first.name).isEqualTo("Bryan Cranston")
        assertThat(second).isEqualTo(first)
        assertThat(snapshot).isEqualTo(cachedProfile)
        coVerify(exactly = 1) { dao.getPersonProfileCache("trakt:297737") }
        coVerify(exactly = 0) { creditsClient.getPersonProfile(any(), any()) }
    }

    @Test
    fun `ensurePersonProfileLoaded revalidates when library item is newer than cache and keeps fallback on failure`() = runTest {
        val now = System.currentTimeMillis()
        val oldProfile = PersonProfile(
            personKey = "trakt:297737",
            ids = MediaPersonIds(trakt = "297737"),
            name = "Bryan Cranston"
        )
        val freshProfile = oldProfile.copy(biography = "Updated bio after new release")
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val creditsClient = mockk<MediaCreditsClient>()
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }
        coEvery { dao.getPersonProfileCache("trakt:297737") } returns PersonProfileCacheEntity(
            personKey = "trakt:297737",
            profileJson = PersonProfile.encode(oldProfile),
            fetchedAt = now - 60_000L
        )
        coEvery { dao.getLatestTitleUpdatedAt() } returns now
        coEvery { creditsClient.getPersonProfile("trakt:297737", null) } returnsMany listOf(
            Result.failure(IllegalStateException("network timeout")),
            Result.success(freshProfile)
        )

        val repo = VideoCatalogRepository(
            telegramGateway = mockk(relaxed = true),
            mediaCatalogDao = dao,
            tokenStore = mockk(relaxed = true),
            metadataClient = mockk(relaxed = true),
            userPreferencesRepository = prefs,
            scrobbleCoordinator = mockk(relaxed = true),
            creditsClient = creditsClient
        )

        val fallback = repo.ensurePersonProfileLoaded("trakt:297737")!!
        assertThat(fallback).isEqualTo(oldProfile)

        val revalidated = repo.ensurePersonProfileLoaded("trakt:297737")!!
        assertThat(revalidated.biography).isEqualTo("Updated bio after new release")
        assertThat(repo.getCachedPersonProfileSnapshot("trakt:297737")?.biography)
            .isEqualTo("Updated bio after new release")
        coVerify(exactly = 1) { dao.upsertPersonProfileCache(any()) }
    }

    @Test
    fun `formatContinueSubLine shows SxEy for episodic continue watching and year for movies`() {
        val showEntry = ContinueWatchingEntry(
            title = MediaTitleWithStreams(
                title = MediaTitleEntity(
                    titleKey = "tmdb:tv:1396",
                    mediaType = VideoMediaType.SHOW.wireValue,
                    title = "Breaking Bad",
                    releaseYear = 2008,
                    rating = 9.5f
                ),
                genres = emptyList(),
                episodes = emptyList(),
                latestProgress = null
            ),
            episode = MediaEpisodeGroup(
                episode = MediaEpisodeEntity(
                    episodeKey = "tmdb:tv:1396:s1e1",
                    titleKey = "tmdb:tv:1396",
                    seasonNumber = 1,
                    episodeNumber = 1,
                    episodeTitle = "Pilot"
                ),
                videoStreams = emptyList(),
                audioStreams = emptyList(),
                subtitleStreams = emptyList(),
                progress = null
            ),
            progressFraction = 0.45f,
            remainingMinutes = 30
        )
        val movieEntry = showEntry.copy(
            title = showEntry.title.copy(
                title = showEntry.title.title.copy(
                    titleKey = "tmdb:movie:693134",
                    mediaType = VideoMediaType.MOVIE.wireValue,
                    title = "Dune: Part Two",
                    releaseYear = 2024,
                    rating = 8.4f
                )
            )
        )

        assertThat(formatContinueSubLine(showEntry, showProgressOnly = true))
            .isEqualTo("S1E1 · ★ 9.5 · 30m left")
        assertThat(formatContinueSubLine(showEntry, showProgressOnly = false))
            .isEqualTo("S1E1 · Pilot")
        assertThat(formatContinueSubLine(movieEntry, showProgressOnly = true))
            .isEqualTo("2024 · ★ 8.4 · 30m left")
    }

    @Test
    fun `hydrateMissingMetadata marks movie episode rows hydrated and preserves custom cut titles`() = runTest {
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val metadataClient = mockk<MediaMetadataClient>()
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }
        val movieEntity = MediaTitleEntity(
            titleKey = "tmdb:movie:603",
            mediaType = VideoMediaType.MOVIE.wireValue,
            title = "The Matrix (1999)",
            tmdbId = "603"
        )
        val mainRow = MediaEpisodeEntity(
            episodeKey = "tmdb:movie:603|movie",
            titleKey = "tmdb:movie:603",
            seasonNumber = 0,
            episodeNumber = 0,
            episodeTitle = "The Matrix (1999)",
            metadataFetchedAt = 0L
        )
        val cutRow = MediaEpisodeEntity(
            episodeKey = "tmdb:movie:603|movie|cut|extended_cut",
            titleKey = "tmdb:movie:603",
            seasonNumber = 0,
            episodeNumber = 0,
            episodeTitle = "Extended Cut",
            metadataFetchedAt = 0L
        )
        coEvery { dao.getTitlesPendingMetadata() } returns listOf(movieEntity)
        coEvery { dao.getEpisodesForTitle("tmdb:movie:603") } returns listOf(mainRow, cutRow)
        coEvery {
            metadataClient.resolveMedia(VideoMediaType.MOVIE, any(), any())
        } returns Result.success(
            ResolvedMediaMetadata(
                title = "The Matrix",
                overview = "Welcome to the Real World.",
                releaseYear = 1999,
                backdropUrl = "https://img/matrix_bg.jpg",
                tmdbId = "603"
            )
        )
        val upsertedEpisodes = slot<List<MediaEpisodeEntity>>()
        coEvery { dao.upsertEpisodes(capture(upsertedEpisodes)) } returns Unit

        val repo = VideoCatalogRepository(
            telegramGateway = mockk(relaxed = true),
            mediaCatalogDao = dao,
            tokenStore = mockk(relaxed = true),
            metadataClient = metadataClient,
            userPreferencesRepository = prefs,
            scrobbleCoordinator = mockk(relaxed = true)
        )

        val hydrated = repo.hydrateMissingMetadata()
        assertThat(hydrated).isEqualTo(1)
        assertThat(upsertedEpisodes.captured).hasSize(2)
        val hydratedMain = upsertedEpisodes.captured.first { it.episodeKey == "tmdb:movie:603|movie" }
        val hydratedCut = upsertedEpisodes.captured.first { it.episodeKey == "tmdb:movie:603|movie|cut|extended_cut" }
        assertThat(hydratedMain.episodeTitle).isEqualTo("The Matrix")
        assertThat(hydratedMain.metadataFetchedAt).isGreaterThan(0L)
        assertThat(hydratedMain.stillUrl).isEqualTo("https://img/matrix_bg.jpg")
        assertThat(hydratedCut.episodeTitle).isEqualTo("Extended Cut")
        assertThat(hydratedCut.metadataFetchedAt).isGreaterThan(0L)
    }

    @Test
    fun `stream presentation formats binary sizes, video specs, commentary badges, and watch CTA subtitle`() {
        assertThat(VideoCatalogRepository.formatStreamFileSize(0L)).isNull()
        assertThat(VideoCatalogRepository.formatStreamFileSize(95_000L)).isEqualTo("93 KB")
        assertThat(VideoCatalogRepository.formatStreamFileSize(25L * 1024 * 1024)).isEqualTo("25.0 MB")
        assertThat(VideoCatalogRepository.formatStreamFileSize(394L * 1024 * 1024)).isEqualTo("394 MB")
        assertThat(VideoCatalogRepository.formatStreamFileSize(2_814_311_644L)).isEqualTo("2.62 GB")

        val video = TelegramMediaStreamEntity(
            episodeKey = "tmdb:movie:559969|movie",
            titleKey = "tmdb:movie:559969",
            mediaType = "movie",
            seasonNumber = 0,
            episodeNumber = 0,
            kind = "video",
            telegramChatId = -1001L,
            telegramMessageId = 18L,
            fileId = 1,
            uniqueFileId = "v18",
            fileName = "El.Camino.nAV1gator.mkv",
            fileSizeBytes = 2_814_311_644L,
            durationSec = 7338,
            width = 1920,
            height = 1080,
            qualityLabel = "1080p · AV1 10-bit · nAV1gator"
        )
        val audio = TelegramMediaStreamEntity(
            episodeKey = "tmdb:movie:559969|movie",
            titleKey = "tmdb:movie:559969",
            mediaType = "movie",
            seasonNumber = 0,
            episodeNumber = 0,
            kind = "audio",
            lang = "eng",
            telegramChatId = -1002L,
            telegramMessageId = 44L,
            fileId = 2,
            uniqueFileId = "a44",
            fileName = "El.Camino.eng.opus",
            fileSizeBytes = 152_000_000L,
            durationSec = 7338,
            qualityLabel = "ENG · Opus 5.1 · nAV1gator"
        )
        val commentarySub = TelegramMediaStreamEntity(
            episodeKey = "tmdb:movie:559969|movie",
            titleKey = "tmdb:movie:559969",
            mediaType = "movie",
            seasonNumber = 0,
            episodeNumber = 0,
            kind = "subtitle",
            lang = "eng",
            fontTitle = "nAV1gator",
            telegramChatId = -1003L,
            telegramMessageId = 132L,
            fileId = 3,
            uniqueFileId = "s132",
            fileName = "El.Camino.Commentary.SDH.mks",
            fileSizeBytes = 26_100_000L,
            qualityLabel = "ENG · Commentary"
        )

        val videoSpec = VideoCatalogRepository.presentVideoStream(video)
        assertThat(videoSpec.primaryLabel).isEqualTo("1080p · AV1 10-bit")
        assertThat(videoSpec.sizeLabel).isEqualTo("2.62 GB")
        assertThat(videoSpec.supportingText).contains("nAV1gator")
        assertThat(videoSpec.supportingText).contains("1920×1080")
        assertThat(videoSpec.supportingText).contains("Mbps")

        val audioSpec = VideoCatalogRepository.presentAudioStream(audio)
        assertThat(audioSpec.primaryLabel).isEqualTo("ENG · Opus 5.1 · nAV1gator")
        assertThat(audioSpec.sizeLabel).isEqualTo("145 MB")
        assertThat(audioSpec.supportingText).contains("kbps")
        assertThat(audioSpec.isSecondary).isFalse()

        val subSpec = VideoCatalogRepository.presentSubtitleStream(commentarySub)
        assertThat(subSpec.primaryLabel).isEqualTo("nAV1gator · ENG · Commentary")
        assertThat(subSpec.sizeLabel).isEqualTo("24.9 MB")
        assertThat(subSpec.supportingText).contains("Commentary")
        assertThat(subSpec.isSecondary).isTrue()

        val ctaSubtitle = VideoCatalogRepository.formatWatchCtaSubtitle(
            bundle = ResolvedPlaybackBundle(
                episodeKey = video.episodeKey,
                videoStream = video,
                audioStream = audio,
                subtitleStream = commentarySub
            ),
            runtimeMinutes = 122,
            remainingMinutes = null,
            hasResume = false
        )
        assertThat(ctaSubtitle).isEqualTo("122m · 1080p · AV1 10-bit • 2.62 GB · ENG · SUB:ENG")
    }

    @Test
    fun `buildVideoSeasonEpisodeDisplayList and buildSeasonSummaries detect missing episodes and whole missing seasons`() {
        fun sampleEpisode(season: Int, ep: Int) = MediaEpisodeGroup(
            episode = MediaEpisodeEntity(
                episodeKey = "tvdb:1|s${season}e$ep",
                titleKey = "tvdb:1",
                seasonNumber = season,
                episodeNumber = ep,
                episodeTitle = "Ep $ep"
            ),
            videoStreams = emptyList(),
            audioStreams = emptyList(),
            subtitleStreams = emptyList(),
            progress = null
        )

        val s1Meta = MediaSeasonMetadata(
            seasonNumber = 1,
            episodeCount = 5,
            episodes = listOf(
                MediaExpectedEpisode(1, 1, "Pilot", airDate = "2020-01-01"),
                MediaExpectedEpisode(1, 3, "Middle Gap", airDate = "2020-01-15"),
                MediaExpectedEpisode(1, 5, "Aired Trailing", airDate = "2020-02-01"),
                MediaExpectedEpisode(1, 6, "Future Unaired", airDate = "2099-01-01")
            )
        )
        val display = buildVideoSeasonEpisodeDisplayList(
            seasonNumber = 1,
            uploadedEpisodes = listOf(sampleEpisode(1, 2), sampleEpisode(1, 4)),
            seasonMeta = s1Meta,
            todayIso = "2026-12-05"
        )
        assertThat(display.missingNumbers).containsExactly(1, 3, 5).inOrder()
        assertThat(display.missingCount).isEqualTo(3)
        assertThat(
            display.allItems.map {
                when (it) {
                    is VideoEpisodeListEntry.Available -> "A:${it.episodeNumber}"
                    is VideoEpisodeListEntry.Missing -> "M:${it.episodeNumber}:${it.episodeTitle.orEmpty()}"
                }
            }
        ).containsExactly(
            "M:1:Pilot",
            "A:2",
            "M:3:Middle Gap",
            "A:4",
            "M:5:Aired Trailing"
        ).inOrder()

        // Split-episode guard: 4 uploaded rows when API episodeCount = 4 should NOT report trailing gap on E5 if only 1..4 missing/present.
        val show = MediaTitleWithStreams(
            title = MediaTitleEntity(
                titleKey = "tvdb:1",
                mediaType = VideoMediaType.SHOW.wireValue,
                title = "Sample Show"
            ),
            genres = emptyList(),
            seasonsMetadata = listOf(
                s1Meta,
                MediaSeasonMetadata(seasonNumber = 2, episodeCount = 4, airDate = "2021-01-01"),
                MediaSeasonMetadata(seasonNumber = 3, episodeCount = 2, airDate = "2022-01-01"),
                MediaSeasonMetadata(seasonNumber = 4, episodeCount = 3, airDate = "2023-01-01"),
                MediaSeasonMetadata(seasonNumber = 5, episodeCount = 0, airDate = "2099-01-01")
            ),
            episodes = listOf(sampleEpisode(1, 2), sampleEpisode(1, 4), sampleEpisode(3, 1), sampleEpisode(3, 2)),
            latestProgress = null
        )
        val summaries = show.buildSeasonSummaries(todayIso = "2026-12-05")
        assertThat(summaries.map { it.seasonNumber }).containsExactly(1, 2, 3, 4).inOrder()
        assertThat(summaries[0].isMissing).isFalse()
        assertThat(summaries[0].missingEpisodeCount).isEqualTo(3)
        assertThat(summaries[1].isMissing).isTrue()
        assertThat(summaries[1].missingEpisodeCount).isEqualTo(4)
        assertThat(summaries[2].isMissing).isFalse()
        assertThat(summaries[2].missingEpisodeCount).isEqualTo(0)
        assertThat(summaries[3].isMissing).isTrue()
        assertThat(summaries[3].missingEpisodeCount).isEqualTo(3)
    }

    @Test
    fun `cacheOnlinePreviewHit and observeTitleOrPreview resolve full unavailable video metadata and credits without seasons`() = runTest {
        val gateway = mockk<TelegramMediaCatalogGateway>(relaxed = true)
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val tokenStore = mockk<AppleMusicTokenStore>(relaxed = true)
        val resolver = mockk<MediaMetadataClient>()
        val creditsClient = mockk<MediaCreditsClient>()
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }

        val targetKey = "tmdb:movie:603"
        every { dao.observeTitleWithDetails(targetKey) } returns flowOf(null)
        coEvery { dao.getTitleByKey(targetKey) } returns null
        every { dao.observeCreditsCache(targetKey, MediaCreditScopes.SERIES_SCOPE) } returns flowOf(null)
        coEvery { dao.getCreditsCache(targetKey, MediaCreditScopes.SERIES_SCOPE) } returns null
        coEvery { resolver.resolveMedia(VideoMediaType.MOVIE, any(), any()) } returns Result.success(
            ResolvedMediaMetadata(
                title = "The Matrix",
                overview = "A computer hacker learns about the true nature of reality.",
                releaseYear = 1999,
                genres = listOf("Action", "Sci-Fi"),
                rating = 8.7f,
                tmdbId = "603",
                imdbId = "tt0133093",
                providerRatings = listOf(MediaProviderRating("tmdb", "8.7", 8.7f)),
                seasons = listOf(MediaSeasonMetadata(seasonNumber = 1, episodeCount = 1))
            )
        )
        coEvery { creditsClient.getTitleCredits(VideoMediaType.MOVIE, any()) } returns Result.success(
            MediaCreditsBundle(
                cast = listOf(
                    MediaCreditPerson(
                        personKey = "tmdb:6384",
                        name = "Keanu Reeves",
                        roleOrJob = "Neo",
                        ids = MediaPersonIds(tmdb = "6384")
                    )
                )
            )
        )

        val repo = VideoCatalogRepository(
            telegramGateway = gateway,
            mediaCatalogDao = dao,
            tokenStore = tokenStore,
            metadataClient = resolver,
            userPreferencesRepository = prefs,
            scrobbleCoordinator = mockk(relaxed = true),
            creditsClient = creditsClient
        )

        val hit = MediaSearchHit(
            type = VideoMediaType.MOVIE,
            title = "The Matrix",
            releaseYear = 1999,
            posterUrl = "https://example.com/matrix.jpg",
            overview = "Short overview",
            ids = MediaExternalIds(tmdb = "603")
        )
        val key = repo.cacheOnlinePreviewHit(hit)
        assertThat(key).isEqualTo(targetKey)

        val detail = repo.observeTitleOrPreview(targetKey).first { it != null && it.genres.isNotEmpty() }
        assertThat(detail).isNotNull()
        assertThat(detail!!.isAvailableInLibrary).isFalse()
        assertThat(detail.title.title).isEqualTo("The Matrix")
        assertThat(detail.genres).containsExactly("Action", "Sci-Fi").inOrder()
        assertThat(detail.episodes).isEmpty()
        assertThat(detail.buildSeasonSummaries()).isEmpty()

        val loadedCredits = repo.ensureCreditsLoaded(targetKey, MediaCreditScopes.SERIES_SCOPE)
        assertThat(loadedCredits?.cast?.map { it.name }).containsExactly("Keanu Reeves")
        val observedCredits = repo.observeCredits(targetKey, MediaCreditScopes.SERIES_SCOPE).first()
        assertThat(observedCredits?.cast?.map { it.name }).containsExactly("Keanu Reeves")
    }

    @Test
    fun `non-library show preview exposes seasons and ensureSeasonMetadataLoaded populates missing episode info`() = runTest {
        val gateway = mockk<TelegramMediaCatalogGateway>(relaxed = true)
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val tokenStore = mockk<AppleMusicTokenStore>(relaxed = true)
        val resolver = mockk<MediaMetadataClient>()
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }

        val targetKey = "anilist:113415"
        every { dao.observeTitleWithDetails(targetKey) } returns flowOf(null)
        coEvery { dao.getTitleByKey(targetKey) } returns null
        coEvery { resolver.resolveMedia(VideoMediaType.ANIME, any(), setOf(1)) } returns Result.success(
            ResolvedMediaMetadata(
                title = "Jujutsu Kaisen",
                releaseYear = 2020,
                anilistId = "113415",
                seasons = listOf(
                    MediaSeasonMetadata(seasonNumber = 1, episodeCount = 24),
                    MediaSeasonMetadata(seasonNumber = 2, episodeCount = 23)
                )
            )
        )
        coEvery { resolver.resolveMedia(VideoMediaType.ANIME, any(), setOf(2)) } returns Result.success(
            ResolvedMediaMetadata(
                title = "Jujutsu Kaisen",
                releaseYear = 2020,
                anilistId = "113415",
                seasons = listOf(
                    MediaSeasonMetadata(
                        seasonNumber = 2,
                        episodeCount = 23,
                        episodes = listOf(
                            MediaExpectedEpisode(
                                seasonNumber = 2,
                                episodeNumber = 1,
                                episodeTitle = "Hidden Inventory",
                                overview = "Gojo and Geto's past.",
                                airDate = "2023-07-06",
                                runtimeMinutes = 24,
                                rating = 8.4f
                            )
                        )
                    )
                )
            )
        )

        val repo = VideoCatalogRepository(
            telegramGateway = gateway,
            mediaCatalogDao = dao,
            tokenStore = tokenStore,
            metadataClient = resolver,
            userPreferencesRepository = prefs,
            scrobbleCoordinator = mockk(relaxed = true)
        )

        repo.cacheOnlinePreviewHit(
            MediaSearchHit(
                type = VideoMediaType.ANIME,
                title = "Jujutsu Kaisen",
                releaseYear = 2020,
                ids = MediaExternalIds(anilist = "113415")
            )
        )

        val initial = repo.observeTitleOrPreview(targetKey).first { it != null && it.seasonsMetadata.isNotEmpty() }!!
        val initialSeasons = initial.buildSeasonSummaries(todayIso = "2026-12-05")
        assertThat(initialSeasons.map { it.seasonNumber }).containsExactly(1, 2).inOrder()
        assertThat(initialSeasons.all { it.isMissing }).isTrue()

        val loaded = repo.ensureSeasonMetadataLoaded(targetKey, 2)
        assertThat(loaded).isTrue()

        val updated = repo.observeTitleOrPreview(targetKey).first {
            it != null && it.seasonsMetadata.firstOrNull { s -> s.seasonNumber == 2 }?.episodes?.isNotEmpty() == true
        }!!
        val s2Display = buildVideoSeasonEpisodeDisplayList(
            seasonNumber = 2,
            uploadedEpisodes = emptyList(),
            seasonMeta = updated.seasonsMetadata.first { it.seasonNumber == 2 },
            todayIso = "2026-12-05"
        )
        val firstEp = s2Display.allItems.first() as VideoEpisodeListEntry.Missing
        assertThat(firstEp.episodeTitle).isEqualTo("Hidden Inventory")
        assertThat(firstEp.overview).isEqualTo("Gojo and Geto's past.")
        assertThat(firstEp.rating).isEqualTo(8.4f)
        assertThat(s2Display.missingCount).isEqualTo(23)
    }
}
