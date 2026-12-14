package com.hitarashi.multibox.data.video

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.MediaCreditsClient
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.core.model.media.MediaCreditScopes
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaPersonIds
import com.hitarashi.multibox.core.model.media.PersonCreditEntry
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.MediaCreditsCacheEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.PersonProfileCacheEntity
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class PersonCreditsRepositoryTest {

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

        val repo = PersonCreditsRepository(
            mediaCatalogDao = dao,
            userPreferencesRepository = prefs,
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

        val repo = PersonCreditsRepository(
            mediaCatalogDao = dao,
            userPreferencesRepository = prefs,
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

        val repo = PersonCreditsRepository(
            mediaCatalogDao = dao,
            userPreferencesRepository = prefs,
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

        val repo = PersonCreditsRepository(
            mediaCatalogDao = dao,
            userPreferencesRepository = prefs,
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
    fun `ensureCreditsLoaded invalidates cached credits older than repaired title metadata`() = runTest {
        val now = System.currentTimeMillis()
        val staleBundle = MediaCreditsBundle(
            cast = listOf(
                MediaCreditPerson(
                    personKey = "trakt:1",
                    ids = MediaPersonIds(trakt = "1"),
                    name = "Aina Suzuki",
                    roleOrJob = "Shizuka Gozen"
                )
            )
        )
        val freshBundle = MediaCreditsBundle(
            cast = listOf(
                MediaCreditPerson(
                    personKey = "trakt:2",
                    ids = MediaPersonIds(trakt = "2"),
                    name = "Natsuki Hanae",
                    roleOrJob = "Tanjiro Kamado"
                )
            )
        )

        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val creditsClient = mockk<MediaCreditsClient>()
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns flowOf(false)
        }
        coEvery { dao.getCreditsCache("anilist:101922", MediaCreditScopes.SERIES_SCOPE) } returns MediaCreditsCacheEntity(
            titleKey = "anilist:101922",
            scopeKey = MediaCreditScopes.SERIES_SCOPE,
            bundleJson = MediaCreditsBundle.encode(staleBundle),
            fetchedAt = now - 60_000L
        )
        coEvery { dao.getTitleByKey("anilist:101922") } returns MediaTitleEntity(
            titleKey = "anilist:101922",
            mediaType = "anime",
            title = "Demon Slayer: Kimetsu no Yaiba",
            metadataFetchedAt = now - 1_000L
        )
        coEvery { creditsClient.getTitleCredits(VideoMediaType.ANIME, any()) } returns Result.success(freshBundle)

        val repo = PersonCreditsRepository(
            mediaCatalogDao = dao,
            userPreferencesRepository = prefs,
            creditsClient = creditsClient
        )

        val resolved = repo.ensureCreditsLoaded("anilist:101922", MediaCreditScopes.SERIES_SCOPE)!!
        assertThat(resolved.cast.single().name).isEqualTo("Natsuki Hanae")
        coVerify(exactly = 1) { dao.upsertCreditsCache(any()) }
    }
}
