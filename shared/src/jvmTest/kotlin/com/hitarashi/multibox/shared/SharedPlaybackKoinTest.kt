package com.hitarashi.multibox.shared

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import com.hitarashi.multibox.core.clients.MediaCreditsClient
import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.core.playback.VideoPlayerEngine
import com.hitarashi.multibox.shared.presentation.viewmodel.AccountOverviewViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.AccountsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.AlbumDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ArtistDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ArtistSettingsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.AudioBookmarksViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.AudioOutputViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.DailyMixStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.DuplicateSongsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.EqualizerViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.GenreDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.HomeDiscoveryViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.LibraryStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.LibraryTabsStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.LibraryViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ListeningStatsTracker
import com.hitarashi.multibox.shared.presentation.viewmodel.LyricsStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.MainViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.MashupViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.MultiSelectionStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.PersonDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistDismissUndoStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistSelectionStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.QueueStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingReaderViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingsHubViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.RecapEntryViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.RecapViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SearchStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SmartMixStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.SmartMixViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.StatsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.TelegramBackfillViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.TelegramCatalogViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.TransitionViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.UpdatesViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoHubViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoPlayerViewModel
import com.hitarashi.multibox.data.DailyMixManager
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.applemusic.TelegramAutoDownloadCoordinator
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.applemusic.TelegramProfileMusicCoordinator
import com.hitarashi.multibox.data.backup.format.BackupArchiveReader
import com.hitarashi.multibox.data.backup.format.BackupWriter
import com.hitarashi.multibox.data.backup.history.BackupHistoryRepository
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.module.BackupModuleHandler
import com.hitarashi.multibox.data.backup.restore.RestoreExecutor
import com.hitarashi.multibox.data.backup.restore.RestorePlanner
import com.hitarashi.multibox.data.backup.validation.ValidationPipeline
import com.hitarashi.multibox.data.database.AlbumEntity
import com.hitarashi.multibox.data.database.ArtistEntity
import com.hitarashi.multibox.data.database.MediaEpisodeEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.MultiboxDatabase
import com.hitarashi.multibox.data.database.SongEntity
import com.hitarashi.multibox.data.database.createInMemoryMultiboxDatabase
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.MixPreferences
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.stats.StatsTimeRange
import com.hitarashi.multibox.shared.ui.util.mapRecentlyAddedSongs
import com.hitarashi.multibox.data.listenbrainz.ListenBrainzRepository
import com.hitarashi.multibox.data.listenbrainz.ScrobbleManager
import com.hitarashi.multibox.data.musicbrainz.MusicBrainzRepository
import com.hitarashi.multibox.data.playlist.NlpPlaylistGenerator
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.repository.AudioBookmarkRepository
import com.hitarashi.multibox.data.repository.LyricsRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.repository.TransitionRepository
import com.hitarashi.multibox.data.stats.PlaybackStatsRepository
import com.hitarashi.multibox.data.telegram.TelegramBotCoordinator
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillCoordinator
import com.hitarashi.multibox.data.telegram.TelegramChannelNotificationCoordinator
import com.hitarashi.multibox.data.video.ExternalTrackerCoordinator
import com.hitarashi.multibox.data.video.MediaScrobbleCoordinator
import com.hitarashi.multibox.data.video.PersonCreditsRepository
import com.hitarashi.multibox.data.video.TraktAuthCoordinator
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoDownloadManager
import com.hitarashi.multibox.shared.di.SharedNetworkStatus
import com.hitarashi.multibox.shared.di.SharedPlatformPaths
import com.hitarashi.multibox.shared.di.sharedFoundationModules
import java.io.File
import java.nio.file.Files
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toPath
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class SharedPlaybackKoinTest {

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun allExtractedFeatureModulesResolveThroughSharedKoin() = runBlocking {
        val tempRoot = Files.createTempDirectory("multibox-shared-phase5-").toFile()
        val filesDir = File(tempRoot, "files").apply { mkdirs() }
        val cacheDir = File(tempRoot, "cache").apply { mkdirs() }
        val prefsFile = File(tempRoot, "test_prefs.preferences_pb")
        Dispatchers.setMain(UnconfinedTestDispatcher())

        val testDbModule = module {
            single<MultiboxDatabase> { createInMemoryMultiboxDatabase() }
        }
        val testPrefsModule = module {
            single<DataStore<Preferences>> {
                PreferenceDataStoreFactory.createWithPath(
                    produceFile = { prefsFile.absolutePath.toPath() }
                )
            }
            single {
                MixPreferences(
                    dataStore = PreferenceDataStoreFactory.createWithPath(
                        produceFile = { File(tempRoot, "smart_mix.preferences_pb").absolutePath.toPath() }
                    )
                )
            }
        }
        val testFeatureModule = module {
            single {
                SharedPlatformPaths(
                    filesDirPath = filesDir.absolutePath,
                    cacheDirPath = cacheDir.absolutePath
                )
            }
            single { SharedNetworkStatus { true } }
        }

        val app = koinApplication {
            modules(
                sharedFoundationModules(
                    databaseModule = testDbModule,
                    preferencesModule = testPrefsModule,
                    featureModule = testFeatureModule
                )
            )
        }
        val viewModelStore = ViewModelStore()
        var vmCounter = 0
        try {
            val koin = app.koin
            fun <T : ViewModel> managedVm(clazz: KClass<T>, vararg args: Any?): T {
                val key = "all_${clazz.qualifiedName}_${vmCounter++}"
                val provider = ViewModelProvider.create(
                    viewModelStore,
                    object : ViewModelProvider.Factory {
                        override fun <V : ViewModel> create(modelClass: KClass<V>, extras: CreationExtras): V =
                            koin.get(clazz = modelClass, parameters = { parametersOf(*args) })
                    }
                )
                return provider[key, clazz]
            }

            // Clients
            assertNotNull(koin.get<MediaMetadataClient>())
            assertNotNull(koin.get<ReadingMetadataClient>())
            assertNotNull(koin.get<MediaCreditsClient>())

            // Video
            assertNotNull(koin.get<VideoCatalogRepository>())
            assertNotNull(koin.get<PersonCreditsRepository>())
            assertNotNull(koin.get<VideoDownloadManager>())
            assertNotNull(koin.get<MediaScrobbleCoordinator>())
            assertNotNull(koin.get<TraktAuthCoordinator>())
            assertNotNull(koin.get<ExternalTrackerCoordinator>())

            // Reading
            assertNotNull(koin.get<ReadingsRepository>())

            // Music
            assertNotNull(koin.get<LyricsRepository>())
            assertNotNull(koin.get<MusicBrainzRepository>())
            assertNotNull(koin.get<TransitionRepository>())
            assertNotNull(koin.get<PlaybackStatsRepository>())
            assertNotNull(koin.get<ListenBrainzRepository>())
            assertNotNull(koin.get<ScrobbleManager>())
            assertNotNull(koin.get<MusicRepository>())

            // Apple Music & Telegram Audio
            assertNotNull(koin.get<AppleMusicTokenStore>())
            assertNotNull(koin.get<AppleCatalogRepository>())
            assertNotNull(koin.get<TelegramDownloadManager>())
            assertNotNull(koin.get<TelegramProfileMusicCoordinator>())
            assertNotNull(koin.get<TelegramAutoDownloadCoordinator>())

            // Sync & Playlists
            assertNotNull(koin.get<DailyMixManager>())
            assertNotNull(koin.get<NlpPlaylistGenerator>())
            assertNotNull(koin.get<TelegramCatalogBackfillCoordinator>())
            assertNotNull(koin.get<TelegramBotCoordinator>())
            assertNotNull(koin.get<TelegramChannelNotificationCoordinator>())

            // Playback
            assertNotNull(koin.get<AudioPlayerEngine>())
            assertNotNull(koin.get<VideoPlayerEngine>())

            // Shared ViewModels
            assertNotNull(managedVm(AccountOverviewViewModel::class))
            assertNotNull(managedVm(AccountsViewModel::class))
            assertNotNull(managedVm(TelegramBackfillViewModel::class))
            assertNotNull(managedVm(TelegramCatalogViewModel::class))
            assertNotNull(managedVm(VideoHubViewModel::class))
            assertNotNull(managedVm(VideoDetailViewModel::class, "movie:1"))
            assertNotNull(managedVm(PersonDetailViewModel::class, "person:1"))
            assertNotNull(managedVm(ReadingsHubViewModel::class))
            assertNotNull(managedVm(ReadingDetailViewModel::class, "reading:1"))
            assertNotNull(managedVm(ReadingReaderViewModel::class, "reading:1", "ch:1"))
            assertNotNull(managedVm(HomeDiscoveryViewModel::class))
            assertNotNull(managedVm(AudioBookmarksViewModel::class))
            assertNotNull(managedVm(TransitionViewModel::class, "playlist:1"))
            assertNotNull(koin.get<LibraryTabsStateHolder>())
            assertNotNull(managedVm(UpdatesViewModel::class))
            assertNotNull(managedVm(DuplicateSongsViewModel::class))
            assertNotNull(managedVm(ArtistSettingsViewModel::class))
            assertNotNull(managedVm(MainViewModel::class))
            assertNotNull(managedVm(GenreDetailViewModel::class, "indie_rock"))
            assertNotNull(managedVm(StatsViewModel::class))
            assertNotNull(managedVm(RecapEntryViewModel::class))
            assertNotNull(managedVm(RecapViewModel::class, 2026))
            assertNotNull(koin.get<SearchStateHolder>())
            assertNotNull(koin.get<DailyMixStateHolder>())
            assertNotNull(koin.get<SmartMixStateHolder>())
            assertNotNull(managedVm(SmartMixViewModel::class))
            assertNotNull(managedVm(AlbumDetailViewModel::class, "1"))
            assertNotNull(managedVm(ArtistDetailViewModel::class, "1"))
            assertNotNull(managedVm(EqualizerViewModel::class))
            assertNotNull(koin.get<QueueStateHolder>())
            assertNotNull(koin.get<PlaylistSelectionStateHolder>())
            assertNotNull(koin.get<MultiSelectionStateHolder>())
            assertNotNull(koin.get<LibraryStateHolder>())
            assertNotNull(managedVm(LibraryViewModel::class))
            assertNotNull(koin.get<LyricsStateHolder>())
            assertNotNull(koin.get<ListeningStatsTracker>())
            assertNotNull(koin.get<PlaylistDismissUndoStateHolder>())
            assertNotNull(managedVm(AudioOutputViewModel::class))
            assertNotNull(managedVm(SetupViewModel::class))
            assertNotNull(managedVm(SettingsViewModel::class))
            assertNotNull(managedVm(PlaylistViewModel::class))
            assertNotNull(managedVm(VideoPlayerViewModel::class, "movie:1", "ep:1"))
            assertNotNull(managedVm(MashupViewModel::class))
            assertNotNull(managedVm(SharedPlayerViewModel::class))

            // Backup & Bookmarks
            assertNotNull(koin.get<AudioBookmarkRepository>())
            assertNotNull(koin.get<BackupHistoryRepository>())
            assertNotNull(koin.get<BackupArchiveReader>())
            assertNotNull(koin.get<BackupWriter>())
            assertNotNull(koin.get<ValidationPipeline>())
            val handlers = koin.get<Map<BackupSection, BackupModuleHandler>>(named("backupHandlers"))
            assertEquals(12, handlers.size)
            assertNotNull(koin.get<RestorePlanner>())
            assertNotNull(koin.get<RestoreExecutor>())
        } finally {
            viewModelStore.clear()
            app.koin.get<MultiboxDatabase>().close()
            app.close()
            Dispatchers.resetMain()
            tempRoot.deleteRecursively()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun videoAndReaderViewModelsBindPositionalKoinParametersAccurately() = runBlocking {
        val tempRoot = Files.createTempDirectory("multibox-koin-params-").toFile()
        val filesDir = File(tempRoot, "files").apply { mkdirs() }
        val cacheDir = File(tempRoot, "cache").apply { mkdirs() }
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val app = koinApplication {
            modules(
                sharedFoundationModules(
                    databaseModule = module { single<MultiboxDatabase> { createInMemoryMultiboxDatabase() } },
                    preferencesModule = module {
                        single<DataStore<Preferences>> {
                            PreferenceDataStoreFactory.createWithPath(
                                produceFile = { File(tempRoot, "prefs.preferences_pb").absolutePath.toPath() }
                            )
                        }
                        single {
                            MixPreferences(
                                dataStore = PreferenceDataStoreFactory.createWithPath(
                                    produceFile = { File(tempRoot, "mix.preferences_pb").absolutePath.toPath() }
                                )
                            )
                        }
                    },
                    featureModule = module {
                        single { SharedPlatformPaths(filesDir.absolutePath, cacheDir.absolutePath) }
                        single { SharedNetworkStatus { false } }
                    }
                )
            )
        }
        val viewModelStore = ViewModelStore()
        var vmCounter = 0
        try {
            val koin = app.koin
            fun <T : ViewModel> managedVm(clazz: KClass<T>, vararg args: Any?): T {
                val key = "params_${clazz.qualifiedName}_${vmCounter++}"
                val provider = ViewModelProvider.create(
                    viewModelStore,
                    object : ViewModelProvider.Factory {
                        override fun <V : ViewModel> create(modelClass: KClass<V>, extras: CreationExtras): V =
                            koin.get(clazz = modelClass, parameters = { parametersOf(*args) })
                    }
                )
                return provider[key, clazz]
            }
            val dao = koin.get<MultiboxDatabase>().mediaCatalogDao()
            dao.upsertTitles(
                listOf(
                    MediaTitleEntity(
                        titleKey = "show:wb",
                        mediaType = "anime",
                        title = "Wind Breaker",
                        metadataFetchedAt = 1_000L
                    )
                )
            )
            dao.upsertEpisodes(
                listOf(
                    MediaEpisodeEntity("show:wb|s1e1", "show:wb", seasonNumber = 1, episodeNumber = 1, episodeTitle = "Ep 1"),
                    MediaEpisodeEntity("show:wb|s1e2", "show:wb", seasonNumber = 1, episodeNumber = 2, episodeTitle = "Ep 2"),
                    MediaEpisodeEntity("show:wb|s2e1", "show:wb", seasonNumber = 2, episodeNumber = 1, episodeTitle = "S2 Ep 1"),
                    MediaEpisodeEntity("show:wb|s2e2", "show:wb", seasonNumber = 2, episodeNumber = 2, episodeTitle = "S2 Ep 2")
                )
            )

            // VideoEpisodeDetailScreen parameters: (titleKey, null, episodeKey, null)
            val epVm = managedVm(VideoDetailViewModel::class, "show:wb", null, "show:wb|s2e2", null)
            val epState = withTimeout(10_000L) { epVm.uiState.first { it.primaryEpisode != null } }
            assertEquals(2, epState.selectedSeason)
            assertEquals("show:wb|s2e2", epState.primaryEpisode?.episode?.episodeKey)

            // VideoSeasonDetailScreen parameters for Season 2: (titleKey, 2, null, null)
            val seasonVm = managedVm(VideoDetailViewModel::class, "show:wb", 2, null, null)
            val seasonState = withTimeout(10_000L) { seasonVm.uiState.first { it.primaryEpisode != null } }
            assertEquals(2, seasonState.selectedSeason)
            assertEquals("show:wb|s2e1", seasonState.primaryEpisode?.episode?.episodeKey)

            // Unavailable episode key must never fall back to S1E1 / nextUp.
            val missingVm = managedVm(VideoDetailViewModel::class, "show:wb", null, "missing_s2_e3", null)
            val missingState = withTimeout(10_000L) { missingVm.uiState.first { it.missingEpisode != null } }
            assertEquals(2, missingState.missingEpisode?.seasonNumber)
            assertEquals(3, missingState.missingEpisode?.episodeNumber)
            assertNull(missingState.primaryEpisode)

            // PersonDetailViewModel, VideoPlayerViewModel, ReadingReaderViewModel
            val personVm = managedVm(PersonDetailViewModel::class, "tmdb:99", "Haruka Sakura", "https://img/p.jpg")
            assertEquals("Haruka Sakura", personVm.uiState.value.displayName)
            assertEquals("https://img/p.jpg", personVm.uiState.value.previewHeadshotUrl)

            val playerVm = managedVm(VideoPlayerViewModel::class, "show:wb", "show:wb|s2e2")
            assertEquals("show:wb|s2e2", playerVm.uiState.value.episodeKey)

            assertNotNull(managedVm(ReadingReaderViewModel::class, "manga:wb", "ch:2:5"))
        } finally {
            viewModelStore.clear()
            app.koin.get<MultiboxDatabase>().close()
            app.close()
            Dispatchers.resetMain()
            tempRoot.deleteRecursively()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun dailyMixStateHolderRestoresSameDayPersistedMixOnColdStart() = runBlocking {
        val tempRoot = Files.createTempDirectory("multibox-dailymix-").toFile()
        val filesDir = File(tempRoot, "files").apply { mkdirs() }
        val cacheDir = File(tempRoot, "cache").apply { mkdirs() }
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val app = koinApplication {
            modules(
                sharedFoundationModules(
                    databaseModule = module { single<MultiboxDatabase> { createInMemoryMultiboxDatabase() } },
                    preferencesModule = module {
                        single<DataStore<Preferences>> {
                            PreferenceDataStoreFactory.createWithPath(
                                produceFile = { File(tempRoot, "prefs.preferences_pb").absolutePath.toPath() }
                            )
                        }
                        single {
                            MixPreferences(
                                dataStore = PreferenceDataStoreFactory.createWithPath(
                                    produceFile = { File(tempRoot, "mix.preferences_pb").absolutePath.toPath() }
                                )
                            )
                        }
                    },
                    featureModule = module {
                        single { SharedPlatformPaths(filesDir.absolutePath, cacheDir.absolutePath) }
                        single { SharedNetworkStatus { false } }
                    }
                )
            )
        }
        try {
            val koin = app.koin
            val db = koin.get<MultiboxDatabase>()
            val musicDao = db.musicDao()
            musicDao.insertArtists(listOf(ArtistEntity(id = 10L, name = "A.R. Rahman", trackCount = 2)))
            musicDao.insertAlbums(
                listOf(
                    AlbumEntity(
                        id = 20L,
                        title = "Rockstar",
                        artistName = "A.R. Rahman",
                        artistId = 10L,
                        albumArtUriString = null,
                        songCount = 2,
                        dateAdded = 1_700_000_000_000L,
                        year = 2011
                    )
                )
            )
            musicDao.insertSongs(
                listOf(
                    SongEntity(
                        id = 101L,
                        title = "Kun Faya Kun",
                        artistName = "A.R. Rahman",
                        artistId = 10L,
                        albumName = "Rockstar",
                        albumId = 20L,
                        contentUriString = "tg://1/101",
                        albumArtUriString = null,
                        duration = 470_000L,
                        genre = "Sufi",
                        filePath = "",
                        parentDirectoryPath = ""
                    ),
                    SongEntity(
                        id = 102L,
                        title = "Nadaan Parindey",
                        artistName = "A.R. Rahman",
                        artistId = 10L,
                        albumName = "Rockstar",
                        albumId = 20L,
                        contentUriString = "tg://1/102",
                        albumArtUriString = null,
                        duration = 385_000L,
                        genre = "Rock",
                        filePath = "",
                        parentDirectoryPath = ""
                    )
                )
            )

            val prefs = koin.get<UserPreferencesRepository>()
            val now = System.currentTimeMillis()
            prefs.saveLastDailyMixUpdateTimestamp(now)
            prefs.saveDailyMixSongIds(listOf("102", "101"))

            val holderScope = CoroutineScope(coroutineContext + Job())
            val holder = koin.get<DailyMixStateHolder>()
            holder.initialize(holderScope)
            holder.checkAndUpdateIfNeeded(kotlinx.coroutines.flow.flowOf(emptySet()))

            val restored = withTimeout(5_000L) { holder.dailyMixSongs.first { it.isNotEmpty() } }
            assertEquals(listOf("102", "101"), restored.map { it.id })
            holder.onCleared(holderScope)
            holderScope.cancel()
        } finally {
            app.koin.get<MultiboxDatabase>().close()
            app.close()
            Dispatchers.resetMain()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun mapRecentlyAddedSongsNormalizesTimestampsSortsDescAndFiltersRange() {
        val nowMillis = 1_734_177_600_000L // 2024-12-14T12:00:00Z
        val todaySeconds = (nowMillis - 60_000L) / 1_000L
        val weekMillis = nowMillis - 2 * 86_400_000L
        val oldMillis = nowMillis - 400L * 86_400_000L

        fun song(id: String, added: Long) = Song(
            id = id,
            title = "Song $id",
            artist = "Artist",
            artistId = 1L,
            album = "Album",
            albumId = 1L,
            path = "",
            contentUriString = "tg://1/$id",
            albumArtUriString = null,
            duration = 120_000L,
            genre = null,
            lyrics = null,
            trackNumber = 1,
            year = 2024,
            dateAdded = added,
            mimeType = "audio/mp4",
            bitrate = 256_000,
            sampleRate = 44_100
        )

        val songs = listOf(song("old", oldMillis), song("today", todaySeconds), song("week", weekMillis))

        val allItems = mapRecentlyAddedSongs(songs, range = StatsTimeRange.ALL, nowMillis = nowMillis)
        assertEquals(listOf("today", "week", "old"), allItems.map { it.song.id })
        assertTrue(allItems.first().timestampMillis >= nowMillis - 3_600_000L)

        val dayItems = mapRecentlyAddedSongs(songs, range = StatsTimeRange.DAY, nowMillis = nowMillis)
        assertEquals(listOf("today"), dayItems.map { it.song.id })
    }
}
