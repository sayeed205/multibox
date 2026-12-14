package com.hitarashi.multibox.shared

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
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
import com.hitarashi.multibox.data.database.MultiboxDatabase
import com.hitarashi.multibox.data.database.createInMemoryMultiboxDatabase
import com.hitarashi.multibox.data.preferences.MixPreferences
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class SharedPhase5KoinTest {

    @Test
    fun allExtractedFeatureModulesResolveThroughSharedKoin() = runTest {
        val tempRoot = Files.createTempDirectory("multibox-shared-phase5-").toFile()
        val filesDir = File(tempRoot, "files").apply { mkdirs() }
        val cacheDir = File(tempRoot, "cache").apply { mkdirs() }
        val prefsFile = File(tempRoot, "test_prefs.preferences_pb")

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
        try {
            val koin = app.koin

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

            // Phase 6B Shared ViewModels
            assertNotNull(koin.get<AccountOverviewViewModel>())
            assertNotNull(koin.get<AccountsViewModel>())
            assertNotNull(koin.get<TelegramBackfillViewModel>())
            assertNotNull(koin.get<TelegramCatalogViewModel>())
            assertNotNull(koin.get<VideoHubViewModel>())
            assertNotNull(koin.get<VideoDetailViewModel> { parametersOf("movie:1") })
            assertNotNull(koin.get<PersonDetailViewModel> { parametersOf("person:1") })
            assertNotNull(koin.get<ReadingsHubViewModel>())
            assertNotNull(koin.get<ReadingDetailViewModel> { parametersOf("reading:1") })
            assertNotNull(koin.get<ReadingReaderViewModel> { parametersOf("reading:1", "ch:1") })
            assertNotNull(koin.get<HomeDiscoveryViewModel>())
            assertNotNull(koin.get<AudioBookmarksViewModel>())
            assertNotNull(koin.get<TransitionViewModel> { parametersOf("playlist:1") })
            assertNotNull(koin.get<LibraryTabsStateHolder>())
            assertNotNull(koin.get<UpdatesViewModel>())
            assertNotNull(koin.get<DuplicateSongsViewModel>())
            assertNotNull(koin.get<ArtistSettingsViewModel>())
            assertNotNull(koin.get<MainViewModel>())
            assertNotNull(koin.get<GenreDetailViewModel> { parametersOf("indie_rock") })
            assertNotNull(koin.get<StatsViewModel>())
            assertNotNull(koin.get<RecapEntryViewModel>())
            assertNotNull(koin.get<RecapViewModel> { parametersOf(2026) })
            assertNotNull(koin.get<SearchStateHolder>())
            assertNotNull(koin.get<DailyMixStateHolder>())
            assertNotNull(koin.get<SmartMixStateHolder>())
            assertNotNull(koin.get<SmartMixViewModel>())
            assertNotNull(koin.get<AlbumDetailViewModel> { parametersOf("1") })
            assertNotNull(koin.get<ArtistDetailViewModel> { parametersOf("1") })
            assertNotNull(koin.get<EqualizerViewModel>())
            assertNotNull(koin.get<QueueStateHolder>())
            assertNotNull(koin.get<PlaylistSelectionStateHolder>())
            assertNotNull(koin.get<MultiSelectionStateHolder>())
            assertNotNull(koin.get<LibraryStateHolder>())
            assertNotNull(koin.get<LibraryViewModel>())
            assertNotNull(koin.get<LyricsStateHolder>())
            assertNotNull(koin.get<ListeningStatsTracker>())
            assertNotNull(koin.get<PlaylistDismissUndoStateHolder>())
            assertNotNull(koin.get<AudioOutputViewModel>())
            assertNotNull(koin.get<SetupViewModel>())
            assertNotNull(koin.get<SettingsViewModel>())
            assertNotNull(koin.get<PlaylistViewModel>())
            assertNotNull(koin.get<VideoPlayerViewModel> { parametersOf("movie:1", "ep:1") })
            assertNotNull(koin.get<MashupViewModel>())
            assertNotNull(koin.get<SharedPlayerViewModel>())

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
            app.koin.get<MultiboxDatabase>().close()
            app.close()
            tempRoot.deleteRecursively()
        }
    }
}
