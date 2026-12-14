package com.hitarashi.multibox.shared.di

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.clients.AniListClientIdProvider
import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.clients.AppleMusicDeveloperTokenStore
import com.hitarashi.multibox.core.clients.AppleMusicStorefrontProvider
import com.hitarashi.multibox.core.clients.BangumiOAuthCredentialsProvider
import com.hitarashi.multibox.core.clients.ComicVineApiKeyProvider
import com.hitarashi.multibox.core.clients.ListenBrainzClient
import com.hitarashi.multibox.core.clients.MalClientIdProvider
import com.hitarashi.multibox.core.clients.MdblistClientIdProvider
import com.hitarashi.multibox.core.clients.MediaCreditsClient
import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MetronCredentials
import com.hitarashi.multibox.core.clients.MetronCredentialsProvider
import com.hitarashi.multibox.core.clients.MusicBrainzClient
import com.hitarashi.multibox.core.clients.MusicBrainzUserAgentProvider
import com.hitarashi.multibox.core.clients.ProviderOAuthCredentials
import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.clients.ShikimoriOAuthCredentialsProvider
import com.hitarashi.multibox.core.clients.SimklClientIdProvider
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.metadata.AniListCreditsAdapter
import com.hitarashi.multibox.core.clients.metadata.AniListMetadataAdapter
import com.hitarashi.multibox.core.clients.metadata.CompositeMediaCreditsClient
import com.hitarashi.multibox.core.clients.metadata.CompositeMediaMetadataClient
import com.hitarashi.multibox.core.clients.metadata.MultiSourceEnrichmentAdapter
import com.hitarashi.multibox.core.clients.metadata.RadarrMetadataAdapter
import com.hitarashi.multibox.core.clients.metadata.SonarrSkyHookMetadataAdapter
import com.hitarashi.multibox.core.clients.metadata.TraktCreditsAdapter
import com.hitarashi.multibox.core.clients.metadata.TraktMetadataAdapter
import com.hitarashi.multibox.core.clients.music.AppleMusicClientAdapter
import com.hitarashi.multibox.core.clients.music.ListenBrainzClientAdapter
import com.hitarashi.multibox.core.clients.music.MusicBrainzClientAdapter
import com.hitarashi.multibox.core.clients.reading.ComicVineMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.CompositeReadingMetadataClient
import com.hitarashi.multibox.core.clients.reading.JikanReadingMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.KitsuReadingMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.MangaDexMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.MangaUpdatesMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.MetronMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.OpenLibraryMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.WikipediaReadingChaptersAdapter
import com.hitarashi.multibox.core.clients.tracker.AniListTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.BangumiTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.KitsuTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MalTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MangaDexTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MangaUpdatesTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MdblistClientAdapter
import com.hitarashi.multibox.core.clients.tracker.ShikimoriTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.SimklClientAdapter
import com.hitarashi.multibox.core.clients.tracker.TraktClientAdapter
import com.hitarashi.multibox.core.lyrics.BetterLyricsRemoteProvider
import com.hitarashi.multibox.core.lyrics.BinimumRemoteProvider
import com.hitarashi.multibox.core.lyrics.KuGouRemoteProvider
import com.hitarashi.multibox.core.lyrics.LrcRedRemoteProvider
import com.hitarashi.multibox.core.lyrics.LyricsProviderId
import com.hitarashi.multibox.core.lyrics.RemoteLyricsProvider
import com.hitarashi.multibox.core.lyrics.RemoteLyricsRaceEngine
import com.hitarashi.multibox.core.lyrics.UnisonRemoteProvider
import com.hitarashi.multibox.core.lyrics.YouLyPlusRemoteProvider
import com.hitarashi.multibox.core.model.dsp.EqualizerSettingsStore
import com.hitarashi.multibox.core.model.dsp.UsbDacPreferences
import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.core.playback.VideoPlayerEngine
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramBotGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.model.telegram.TelegramProfileAudioGateway
import com.hitarashi.multibox.core.telegram.TdlibAuthGateway
import com.hitarashi.multibox.core.telegram.TdlibMediaCatalogGateway
import com.hitarashi.multibox.data.DailyMixManager
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.applemusic.PlatformAudioCodecSupport
import com.hitarashi.multibox.data.applemusic.TelegramAutoDownloadCoordinator
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.applemusic.TelegramProfileMusicCoordinator
import com.hitarashi.multibox.data.backup.format.BackupFormatDetector
import com.hitarashi.multibox.data.backup.format.LegacyPayloadAdapter
import com.hitarashi.multibox.data.backup.history.BackupHistoryRepository
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.module.ArtistImagesModuleHandler
import com.hitarashi.multibox.data.backup.module.AudioBookmarksModuleHandler
import com.hitarashi.multibox.data.backup.module.BackupModuleHandler
import com.hitarashi.multibox.data.backup.module.BackupSongResolver
import com.hitarashi.multibox.data.backup.module.EngagementStatsModuleHandler
import com.hitarashi.multibox.data.backup.module.EqualizerModuleHandler
import com.hitarashi.multibox.data.backup.module.FavoritesModuleHandler
import com.hitarashi.multibox.data.backup.module.GlobalSettingsModuleHandler
import com.hitarashi.multibox.data.backup.module.LyricsModuleHandler
import com.hitarashi.multibox.data.backup.module.PlaybackHistoryModuleHandler
import com.hitarashi.multibox.data.backup.module.PlaylistsModuleHandler
import com.hitarashi.multibox.data.backup.module.QuickFillModuleHandler
import com.hitarashi.multibox.data.backup.module.SearchHistoryModuleHandler
import com.hitarashi.multibox.data.backup.module.TransitionsModuleHandler
import com.hitarashi.multibox.data.backup.restore.RestoreExecutor
import com.hitarashi.multibox.data.backup.restore.RestorePlanner
import com.hitarashi.multibox.data.backup.validation.ContentSanitizer
import com.hitarashi.multibox.data.backup.validation.ManifestValidator
import com.hitarashi.multibox.data.backup.validation.ModuleSchemaValidator
import com.hitarashi.multibox.data.backup.validation.ValidationPipeline
import com.hitarashi.multibox.data.database.MultiboxDatabase
import com.hitarashi.multibox.data.equalizer.AutoEqRepository
import com.hitarashi.multibox.data.equalizer.EqualizerManager
import com.hitarashi.multibox.data.listenbrainz.ListenBrainzCredentialStore
import com.hitarashi.multibox.data.listenbrainz.ListenBrainzRepository
import com.hitarashi.multibox.data.listenbrainz.NoOpScrobbleFlushScheduler
import com.hitarashi.multibox.data.listenbrainz.OkioListenBrainzCredentialStore
import com.hitarashi.multibox.data.listenbrainz.ScrobbleFlushScheduler
import com.hitarashi.multibox.data.listenbrainz.ScrobbleManager
import com.hitarashi.multibox.data.musicbrainz.MusicBrainzRepository
import com.hitarashi.multibox.data.network.lyrics.KtorLrcLibApiService
import com.hitarashi.multibox.data.network.lyrics.LrcLibApiService
import com.hitarashi.multibox.data.playlist.ArtistGenreLoader
import com.hitarashi.multibox.data.playlist.ConceptTableLoader
import com.hitarashi.multibox.data.playlist.NlpPlaylistGenerator
import com.hitarashi.multibox.data.playlist.nlp.ArtistGenreTable
import com.hitarashi.multibox.data.playlist.nlp.ConceptTable
import com.hitarashi.multibox.data.preferences.EqualizerPreferencesRepository
import com.hitarashi.multibox.data.preferences.ListenBrainzPreferencesRepository
import com.hitarashi.multibox.data.preferences.M3uSyncPreferences
import com.hitarashi.multibox.data.preferences.MixPreferences
import com.hitarashi.multibox.data.preferences.PlaylistPreferencesRepository
import com.hitarashi.multibox.data.preferences.ThemePreferencesRepository
import com.hitarashi.multibox.data.preferences.TrackerPreferencesRepository
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.repository.AudioBookmarkRepository
import com.hitarashi.multibox.data.repository.AudioBookmarkRepositoryImpl
import com.hitarashi.multibox.data.repository.CatalogMusicRepository
import com.hitarashi.multibox.data.repository.LyricsRepository
import com.hitarashi.multibox.data.repository.LyricsRepositoryImpl
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.repository.TransitionRepository
import com.hitarashi.multibox.data.repository.TransitionRepositoryImpl
import com.hitarashi.multibox.data.stats.PlaybackStatsRepository
import com.hitarashi.multibox.data.telegram.CatalogSyncAdapter
import com.hitarashi.multibox.data.telegram.MusicCatalogSyncAdapter
import com.hitarashi.multibox.data.telegram.ReadingsCatalogSyncAdapter
import com.hitarashi.multibox.data.telegram.TelegramBotBindingStore
import com.hitarashi.multibox.data.telegram.TelegramBotCoordinator
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillCoordinator
import com.hitarashi.multibox.data.telegram.TelegramChannelNotificationCoordinator
import com.hitarashi.multibox.data.telegram.VideoCatalogSyncAdapter
import com.hitarashi.multibox.data.video.DataStoreTrackerTokenStore
import com.hitarashi.multibox.data.video.ExternalTrackerCoordinator
import com.hitarashi.multibox.data.video.MediaScrobbleCoordinator
import com.hitarashi.multibox.data.video.PersonCreditsRepository
import com.hitarashi.multibox.data.video.TraktAuthCoordinator
import com.hitarashi.multibox.di.DefaultDispatcherProvider
import com.hitarashi.multibox.di.DispatcherProvider
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoDownloadManager
import com.hitarashi.multibox.data.video.VideoPreviewStateStore
import com.hitarashi.multibox.lyrics.GoogleLyricsTranslator
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module

data class SharedPlatformPaths(
    val filesDirPath: String,
    val cacheDirPath: String
)

fun interface SharedNetworkStatus {
    fun isUnmetered(): Boolean
}

interface BackfillWorkerScheduler {
    fun schedule(forceRestart: Boolean)
    fun cancel() {}
}

fun interface AudioBpmReader {
    fun readBpm(path: String): Float?
}

fun defaultSharedNetworkModule(): Module = module {
    single { HttpClient(CIO) }
}

fun defaultClientsCredentialsModule(): Module = module {
    single { MusicBrainzUserAgentProvider { "Multibox/0.0.1 (https://github.com/sayeed205/multibox)" } }
    single { AppleMusicStorefrontProvider { "us" } }
    single { TraktClientIdProvider { "" } }
    single { SimklClientIdProvider { "" } }
    single { MdblistClientIdProvider { "" } }
    single { AniListClientIdProvider { "" } }
    single { MalClientIdProvider { "" } }
    single { ShikimoriOAuthCredentialsProvider { ProviderOAuthCredentials("", "") } }
    single { BangumiOAuthCredentialsProvider { ProviderOAuthCredentials("", "") } }
    single { ComicVineApiKeyProvider { "" } }
    single { MetronCredentialsProvider { MetronCredentials("", "") } }
}

fun defaultSharedLyricsPlatformModule(): Module = module {
    single<LrcLibApiService> { KtorLrcLibApiService(httpClient = get()) }
    single<LyricsRepository> {
        LyricsRepositoryImpl(
            lyricsStorageRootDir = "${get<SharedPlatformPaths>().cacheDirPath}/lyrics",
            lrcLibApiService = get(),
            lyricsDao = get(),
            appleCatalogDao = get(),
            httpClient = get(),
            userPreferencesRepository = get(),
            customRemoteProviders = get(),
            customRaceEngine = get()
        )
    }
}

fun defaultSharedMusicPlatformModule(): Module = module {
    single<ListenBrainzCredentialStore> {
        OkioListenBrainzCredentialStore(
            filePath = "${get<SharedPlatformPaths>().filesDirPath}/listenbrainz_credentials.json"
        )
    }
    single<ScrobbleFlushScheduler> { NoOpScrobbleFlushScheduler() }
}

fun defaultSharedSyncPlatformModule(): Module = module {
    single { ConceptTableLoader { ConceptTable.EMPTY } }
    single { ArtistGenreLoader { ArtistGenreTable.EMPTY } }
}

fun sharedFoundationModules(
    databaseModule: Module = platformDatabaseModule(),
    preferencesModule: Module = platformPreferencesModule(),
    telegramModule: Module = platformTelegramModule(),
    featureModule: Module = platformFeatureModule(),
    backupModule: Module = platformBackupModule(),
    playbackModule: Module = platformPlaybackModule(),
    gatewaysModule: Module = platformGatewaysModule(),
    networkModule: Module = defaultSharedNetworkModule(),
    clientsCredentialsModule: Module = defaultClientsCredentialsModule(),
    lyricsPlatformModule: Module = defaultSharedLyricsPlatformModule(),
    musicPlatformModule: Module = defaultSharedMusicPlatformModule(),
    syncPlatformModule: Module = defaultSharedSyncPlatformModule(),
    extraModules: List<Module> = emptyList()
): List<Module> = listOf(
    featureModule,
    sharedCoreModule,
    networkModule,
    databaseModule,
    sharedDatabaseModule,
    preferencesModule,
    sharedPreferencesModule,
    sharedDspModule,
    sharedLyricsModule,
    lyricsPlatformModule,
    clientsCredentialsModule,
    sharedClientsModule,
    telegramModule,
    sharedTelegramModule,
    sharedVideoModule,
    sharedReadingModule,
    musicPlatformModule,
    sharedMusicModule,
    sharedAppleMusicModule,
    syncPlatformModule,
    sharedSyncModule,
    backupModule,
    sharedBackupModule,
    playbackModule,
    sharedPlaybackModule,
    gatewaysModule,
    sharedGatewaysModule,
    sharedViewModelsModule
) + extraModules

internal expect fun platformDatabaseModule(): Module

internal expect fun platformPreferencesModule(): Module

internal expect fun platformTelegramModule(): Module

internal expect fun platformFeatureModule(): Module

internal expect fun platformBackupModule(): Module

internal expect fun platformPlaybackModule(): Module

internal expect fun platformGatewaysModule(): Module

val sharedGatewaysModule: Module = module {
    single<DispatcherProvider> { DefaultDispatcherProvider() }
}

val sharedDatabaseModule: Module = module {
    single { get<MultiboxDatabase>().albumArtThemeDao() }
    single { get<MultiboxDatabase>().searchHistoryDao() }
    single { get<MultiboxDatabase>().musicDao() }
    single { get<MultiboxDatabase>().transitionDao() }
    single { get<MultiboxDatabase>().engagementDao() }
    single { get<MultiboxDatabase>().favoritesDao() }
    single { get<MultiboxDatabase>().lyricsDao() }
    single { get<MultiboxDatabase>().localPlaylistDao() }
    single { get<MultiboxDatabase>().listenBrainzDao() }
    single { get<MultiboxDatabase>().audioBookmarkDao() }
    single { get<MultiboxDatabase>().appleCatalogDao() }
    single { get<MultiboxDatabase>().mediaCatalogDao() }
    single { get<MultiboxDatabase>().readingDao() }
    single { get<MultiboxDatabase>().telegramChannelSyncDao() }
}

val sharedCoreModule: Module = module {
    single { Logger.withTag("MultiboxShared") }
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
            coerceInputValues = true
        }
    }
}

val sharedPreferencesModule: Module = module {
    single { UserPreferencesRepository(dataStore = get(), json = get()) }
    single { ThemePreferencesRepository(dataStore = get()) }
    single {
        PlaylistPreferencesRepository(
            localPlaylistDao = get(),
            userPreferencesRepository = get(),
            transitionDao = get()
        )
    }
    single { EqualizerPreferencesRepository(dataStore = get(), json = get()) }
    single { TrackerPreferencesRepository(dataStore = get()) }
    single { ListenBrainzPreferencesRepository(dataStore = get()) }
    single { M3uSyncPreferences(dataStore = get(), json = get()) }
    single { MixPreferences(dataStore = get()) }
    single<UsbDacPreferences> {
        val prefs: UserPreferencesRepository = get()
        object : UsbDacPreferences {
            override val exclusiveUsbAudioEnabledFlow: Flow<Boolean> =
                prefs.exclusiveUsbAudioEnabledFlow
        }
    }
    single<EqualizerSettingsStore> {
        val eqPrefs: EqualizerPreferencesRepository = get()
        object : EqualizerSettingsStore {
            override val equalizerEnabledFlow: Flow<Boolean> = eqPrefs.equalizerEnabledFlow
            override val equalizerPresetFlow: Flow<String> = eqPrefs.equalizerPresetFlow
            override val equalizerCustomBandsFlow: Flow<List<Int>> = eqPrefs.equalizerCustomBandsFlow
            override val bassBoostEnabledFlow: Flow<Boolean> = eqPrefs.bassBoostEnabledFlow
            override val bassBoostStrengthFlow: Flow<Int> = eqPrefs.bassBoostStrengthFlow
            override val virtualizerEnabledFlow: Flow<Boolean> = eqPrefs.virtualizerEnabledFlow
            override val virtualizerStrengthFlow: Flow<Int> = eqPrefs.virtualizerStrengthFlow
            override val loudnessEnhancerEnabledFlow: Flow<Boolean> = eqPrefs.loudnessEnhancerEnabledFlow
            override val loudnessEnhancerStrengthFlow: Flow<Int> = eqPrefs.loudnessEnhancerStrengthFlow

            override suspend fun findCustomPresetBandLevels(presetName: String): List<Int>? =
                eqPrefs.customPresetsFlow.first().find { it.name == presetName }?.bandLevels
        }
    }
}

val sharedDspModule: Module = module {
    single { AutoEqRepository() }
    single { EqualizerManager(preferences = get(), autoEqRepository = get()) }
}

val sharedLyricsModule: Module = module {
    single { RemoteLyricsRaceEngine() }
    single { GoogleLyricsTranslator(httpClient = get()) }
    single<List<RemoteLyricsProvider>> {
        val httpClient: HttpClient = get()
        listOf(
            BetterLyricsRemoteProvider(httpClient, id = LyricsProviderId.BETTER_LYRICS),
            BetterLyricsRemoteProvider(httpClient, id = LyricsProviderId.BETTER_LYRICS_PORTATO),
            YouLyPlusRemoteProvider(httpClient),
            BinimumRemoteProvider(httpClient),
            LrcRedRemoteProvider(httpClient),
            KuGouRemoteProvider(httpClient),
            UnisonRemoteProvider(httpClient)
        )
    }
}

val sharedClientsModule: Module = module {
    single { RadarrMetadataAdapter(httpClient = get(), json = get()) }
    single { SonarrSkyHookMetadataAdapter(httpClient = get(), json = get()) }
    single { TraktMetadataAdapter(httpClient = get(), clientIdProvider = get(), json = get()) }
    single { AniListMetadataAdapter(httpClient = get(), json = get()) }
    single { MultiSourceEnrichmentAdapter(httpClient = get(), simklClientIdProvider = get(), json = get()) }
    single { TraktCreditsAdapter(httpClient = get(), clientIdProvider = get(), json = get()) }
    single { AniListCreditsAdapter(httpClient = get(), json = get()) }
    single { MangaDexMetadataAdapter(httpClient = get(), json = get()) }
    single { MangaUpdatesMetadataAdapter(httpClient = get(), json = get()) }
    single { JikanReadingMetadataAdapter(httpClient = get(), json = get()) }
    single { KitsuReadingMetadataAdapter(httpClient = get(), json = get()) }
    single { OpenLibraryMetadataAdapter(httpClient = get(), json = get()) }
    single { ComicVineMetadataAdapter(httpClient = get(), json = get(), apiKeyProvider = get()) }
    single { MetronMetadataAdapter(httpClient = get(), json = get(), credentialsProvider = get()) }
    single { WikipediaReadingChaptersAdapter(httpClient = get(), json = get()) }
    single { AppleMusicClientAdapter(httpClient = get(), tokenStore = get(), storefrontProvider = get()) }
    single<AppleMusicCatalogClient> { get<AppleMusicClientAdapter>() }
    single { MusicBrainzClientAdapter(httpClient = get(), userAgentProvider = get()) }
    single<MusicBrainzClient> { get<MusicBrainzClientAdapter>() }
    single { ListenBrainzClientAdapter(httpClient = get()) }
    single<ListenBrainzClient> { get<ListenBrainzClientAdapter>() }

    single { TraktClientAdapter(baseClient = get(), tokenStore = get(), clientIdProvider = get(), json = get()) }
    single { SimklClientAdapter(baseClient = get(), tokenStore = get(), clientIdProvider = get(), json = get()) }
    single { MdblistClientAdapter(baseClient = get(), tokenStore = get(), clientIdProvider = get(), json = get()) }
    single { AniListTrackerClientAdapter(httpClient = get(), tokenStore = get(), aniListMetadata = get(), json = get()) }
    single { MalTrackerClientAdapter(baseClient = get(), tokenStore = get(), clientIdProvider = get(), json = get()) }
    single { KitsuTrackerClientAdapter(baseClient = get(), tokenStore = get(), json = get()) }
    single { MangaUpdatesTrackerClientAdapter(httpClient = get(), tokenStore = get(), json = get()) }
    single { ShikimoriTrackerClientAdapter(baseClient = get(), tokenStore = get(), credentialsProvider = get(), json = get()) }
    single { BangumiTrackerClientAdapter(baseClient = get(), tokenStore = get(), credentialsProvider = get(), json = get()) }
    single { MangaDexTrackerClientAdapter(baseClient = get(), tokenStore = get(), json = get()) }
    single<Set<MediaScrobbleClient>>(named("scrobbleClients")) {
        setOf(
            get<TraktClientAdapter>(),
            get<SimklClientAdapter>(),
            get<MdblistClientAdapter>(),
            get<AniListTrackerClientAdapter>(),
            get<MalTrackerClientAdapter>(),
            get<KitsuTrackerClientAdapter>(),
            get<MangaUpdatesTrackerClientAdapter>(),
            get<ShikimoriTrackerClientAdapter>(),
            get<BangumiTrackerClientAdapter>(),
            get<MangaDexTrackerClientAdapter>()
        )
    }

    single {
        CompositeMediaMetadataClient(
            radarrAdapter = get(),
            sonarrAdapter = get(),
            traktAdapter = get(),
            aniListAdapter = get(),
            enrichmentAdapter = get(),
            simklClient = get(),
            mdblistClient = get()
        )
    }
    single<MediaMetadataClient> { get<CompositeMediaMetadataClient>() }
    single {
        CompositeReadingMetadataClient(
            aniListAdapter = get(),
            mangaDexAdapter = get(),
            mangaUpdatesAdapter = get(),
            jikanAdapter = get(),
            kitsuAdapter = get(),
            openLibraryAdapter = get(),
            comicVineAdapter = get(),
            metronAdapter = get(),
            wikipediaChaptersAdapter = get()
        )
    }
    single<ReadingMetadataClient> { get<CompositeReadingMetadataClient>() }
    single {
        CompositeMediaCreditsClient(
            traktCreditsAdapter = get(),
            aniListCreditsAdapter = get()
        )
    }
    single<MediaCreditsClient> { get<CompositeMediaCreditsClient>() }
}

val sharedTelegramModule: Module = module {
    single { TelegramBotBindingStore(dataStore = get()) }
    single { TdlibAuthGateway(platformConfig = get(), appScope = get()) }
    single<TelegramAuthGateway> { get<TdlibAuthGateway>() }
    single { TdlibMediaCatalogGateway(authGateway = get()) }
    single<TelegramBotGateway> { get<TdlibMediaCatalogGateway>() }
    single<TelegramChannelFeedGateway> { get<TdlibMediaCatalogGateway>() }
    single<TelegramFileStreamGateway> { get<TdlibMediaCatalogGateway>() }
    single<TelegramProfileAudioGateway> { get<TdlibMediaCatalogGateway>() }
}

val sharedVideoModule: Module = module {
    single { DataStoreTrackerTokenStore(dataStore = get(), json = get()) }
    single<TrackerTokenStore> { get<DataStoreTrackerTokenStore>() }
    single { VideoPreviewStateStore() }
    single {
        PersonCreditsRepository(
            mediaCatalogDao = get(),
            userPreferencesRepository = get(),
            creditsClient = get(),
            previewStateStore = get()
        )
    }
    single {
        VideoDownloadManager(
            telegramGateway = get(),
            mediaCatalogDao = get()
        )
    }
    single {
        MediaScrobbleCoordinator(
            clients = get(named("scrobbleClients")),
            mediaCatalogDao = get(),
            userPreferencesRepository = get(),
            trackerPreferencesRepository = get()
        )
    }
    single {
        TraktAuthCoordinator(
            traktClient = get(),
            clientIdProvider = get(),
            mediaCatalogDao = get(),
            scrobbleCoordinator = get(),
            scope = get()
        )
    }
    single {
        ExternalTrackerCoordinator(
            simklClient = get(),
            mdblistClient = get(),
            traktClient = get(),
            simklClientIdProvider = get(),
            mdblistClientIdProvider = get(),
            traktClientIdProvider = get(),
            aniListClientIdProvider = get(),
            malClientIdProvider = get(),
            shikimoriCredentialsProvider = get(),
            bangumiCredentialsProvider = get(),
            mediaCatalogDao = get(),
            scrobbleCoordinator = get(),
            trackerPreferencesRepository = get(),
            scope = get()
        )
    }
    single {
        VideoCatalogRepository(
            telegramChannelFeedGateway = get(),
            telegramFileStreamGateway = get(),
            mediaCatalogDao = get(),
            botBindingStore = get(),
            metadataClient = get(),
            userPreferencesRepository = get(),
            scrobbleCoordinator = get(),
            previewStateStore = get()
        )
    }
}

val sharedReadingModule: Module = module {
    single {
        ReadingsRepository(
            readingDao = get(),
            botBindingStore = get(),
            telegramChannelFeedGateway = get(),
            telegramFileStreamGateway = get(),
            readingMetadataClient = get(),
            scrobbleCoordinator = get(),
            pagesCacheRootDir = "${get<SharedPlatformPaths>().cacheDirPath}/readings_pages"
        )
    }
}

val sharedMusicModule: Module = module {
    single { MusicBrainzRepository(client = get(), musicDao = get()) }
    single<TransitionRepository> {
        TransitionRepositoryImpl(
            transitionDao = get(),
            userPreferences = get()
        )
    }
    single {
        PlaybackStatsRepository(
            statsRootDir = get<SharedPlatformPaths>().filesDirPath,
            weekLabelFormatter = { week -> "Week $week" }
        )
    }
    single {
        ListenBrainzRepository(
            client = get(),
            listenBrainzDao = get(),
            credentialStore = get(),
            flushScheduler = get()
        )
    }
    single {
        ScrobbleManager(
            musicDao = get(),
            listenBrainzDao = get(),
            listenBrainzRepository = get(),
            listenBrainzPreferences = get(),
            scope = get()
        )
    }
    single<MusicRepository> {
        CatalogMusicRepository(
            musicDao = get(),
            favoritesDao = get(),
            searchHistoryDao = get(),
            playlistPreferencesRepository = get(),
            userPreferencesRepository = get(),
            lyricsRepository = get(),
            database = getOrNull(),
            artistImageGateway = getOrNull()
        )
    }
}

val sharedAppleMusicModule: Module = module {
    single { AppleMusicTokenStore(dataStore = get()) }
    single<AppleMusicDeveloperTokenStore> { get<AppleMusicTokenStore>() }
    single { PlatformAudioCodecSupport() }
    single {
        AppleCatalogRepository(
            telegramChannelFeedGateway = get(),
            appleMusicScraper = get(),
            appleCatalogDao = get(),
            musicDao = get(),
            tokenStore = get(),
            codecSupport = get(),
            userPreferencesRepository = get(),
            localPlaylistDao = get()
        )
    }
    single {
        TelegramDownloadManager(
            telegramGateway = get(),
            appleCatalogDao = get(),
            appleCatalogRepository = get(),
            codecSupport = get(),
            userPreferencesRepository = get()
        )
    }
    single {
        TelegramProfileMusicCoordinator(
            fileStreamGateway = get(),
            profileAudioGateway = get(),
            telegramAuthGateway = get(),
            userPreferencesRepository = get()
        )
    }
    single {
        TelegramAutoDownloadCoordinator(
            userPreferencesRepository = get(),
            telegramDownloadManager = get(),
            musicRepository = get(),
            isUnmeteredNetwork = { get<SharedNetworkStatus>().isUnmetered() }
        )
    }
}

val sharedSyncModule: Module = module {
    single {
        DailyMixManager(
            engagementDao = get(),
            legacyScoresFilePath = "${get<SharedPlatformPaths>().filesDirPath}/song_scores.json"
        )
    }
    single { MusicCatalogSyncAdapter(appleCatalogRepository = get()) }
    single { VideoCatalogSyncAdapter(videoCatalogRepository = get()) }
    single { ReadingsCatalogSyncAdapter(readingsRepository = get()) }
    single<Set<CatalogSyncAdapter>>(named("catalogSyncAdapters")) {
        setOf(
            get<MusicCatalogSyncAdapter>(),
            get<VideoCatalogSyncAdapter>(),
            get<ReadingsCatalogSyncAdapter>()
        )
    }
    single {
        val workerScheduler = getOrNull<BackfillWorkerScheduler>()
        TelegramCatalogBackfillCoordinator(
            bindingStore = get(),
            syncDao = get(),
            userPreferencesRepository = get(),
            videoCatalogRepository = get(),
            readingsRepository = get(),
            appleCatalogRepository = get(),
            scheduleWorker = workerScheduler?.let { scheduler -> { forceRestart -> scheduler.schedule(forceRestart) } } ?: {},
            cancelWorker = workerScheduler?.let { scheduler -> { scheduler.cancel() } } ?: {},
            coordinatorScope = get()
        )
    }
    single {
        TelegramBotCoordinator(
            telegramBotGateway = get(),
            bindingStore = get(),
            syncAdapters = get(named("catalogSyncAdapters")),
            backfillCoordinator = get()
        )
    }
    single {
        TelegramChannelNotificationCoordinator(
            telegramAuthGateway = get(),
            telegramBotGateway = get(),
            telegramChannelFeedGateway = get(),
            bindingStore = get(),
            botCoordinator = get(),
            syncAdapters = get(named("catalogSyncAdapters")),
            backfillCoordinator = get()
        )
    }
    single {
        val bpmReader = getOrNull<AudioBpmReader>()
        NlpPlaylistGenerator(
            musicRepository = get(),
            dailyMixManager = get(),
            playlistPreferencesRepository = get(),
            mixPreferences = get(),
            conceptTableLoader = get(),
            artistGenreLoader = get(),
            readAudioBpm = bpmReader?.let { reader -> { path -> reader.readBpm(path) } } ?: { null }
        )
    }
}

val sharedBackupModule: Module = module {
    single { BackupFormatDetector() }
    single { LegacyPayloadAdapter(json = get()) }
    single { BackupHistoryRepository(dataStore = get(), json = get()) }
    single { ContentSanitizer() }
    single { ManifestValidator() }
    single { ModuleSchemaValidator(contentSanitizer = get()) }
    single {
        ValidationPipeline(
            fileValidator = get(),
            manifestValidator = get(),
            moduleSchemaValidator = get()
        )
    }
    single { BackupSongResolver(musicDao = get()) }
    single<AudioBookmarkRepository> {
        AudioBookmarkRepositoryImpl(
            audioBookmarkDao = get(),
            songResolver = get()
        )
    }
    single {
        PlaylistsModuleHandler(
            appFilesDirPath = get<SharedPlatformPaths>().filesDirPath,
            playlistPreferencesRepository = get(),
            userPreferencesRepository = get(),
            musicDao = get(),
            songResolver = get(),
            json = get(),
            syncProgressFlow = emptyFlow(),
            appScope = get()
        )
    }
    single { GlobalSettingsModuleHandler(userPreferencesRepository = get(), json = get()) }
    single { FavoritesModuleHandler(favoritesDao = get(), json = get()) }
    single { LyricsModuleHandler(lyricsDao = get(), json = get()) }
    single { SearchHistoryModuleHandler(searchHistoryDao = get(), json = get()) }
    single { TransitionsModuleHandler(transitionDao = get(), songResolver = get(), json = get()) }
    single { EngagementStatsModuleHandler(engagementDao = get(), json = get()) }
    single { PlaybackHistoryModuleHandler(playbackStatsRepository = get(), json = get()) }
    single { QuickFillModuleHandler(userPreferencesRepository = get(), json = get()) }
    single {
        ArtistImagesModuleHandler(
            artistImagesDirPath = get<SharedPlatformPaths>().filesDirPath,
            musicDao = get(),
            json = get()
        )
    }
    single { EqualizerModuleHandler(userPreferencesRepository = get(), json = get()) }
    single { AudioBookmarksModuleHandler(audioBookmarkDao = get(), songResolver = get(), json = get()) }
    single<Map<BackupSection, BackupModuleHandler>>(named("backupHandlers")) {
        mapOf(
            BackupSection.PLAYLISTS to get<PlaylistsModuleHandler>(),
            BackupSection.GLOBAL_SETTINGS to get<GlobalSettingsModuleHandler>(),
            BackupSection.FAVORITES to get<FavoritesModuleHandler>(),
            BackupSection.LYRICS to get<LyricsModuleHandler>(),
            BackupSection.SEARCH_HISTORY to get<SearchHistoryModuleHandler>(),
            BackupSection.TRANSITIONS to get<TransitionsModuleHandler>(),
            BackupSection.ENGAGEMENT_STATS to get<EngagementStatsModuleHandler>(),
            BackupSection.PLAYBACK_HISTORY to get<PlaybackHistoryModuleHandler>(),
            BackupSection.QUICK_FILL to get<QuickFillModuleHandler>(),
            BackupSection.ARTIST_IMAGES to get<ArtistImagesModuleHandler>(),
            BackupSection.EQUALIZER to get<EqualizerModuleHandler>(),
            BackupSection.AUDIO_BOOKMARKS to get<AudioBookmarksModuleHandler>()
        )
    }
    single { RestorePlanner(backupReader = get(), handlers = get(named("backupHandlers"))) }
    single {
        RestoreExecutor(
            backupReader = get(),
            validationPipeline = get(),
            handlers = get(named("backupHandlers"))
        )
    }
}

val sharedPlaybackModule: Module = module {}
