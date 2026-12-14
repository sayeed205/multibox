package com.hitarashi.multibox.di

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.extractor.metadata.Chapter
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.google.gson.Gson
import com.hitarashi.multibox.BuildConfig
import com.hitarashi.multibox.MultiboxApplication
import com.hitarashi.multibox.R
import com.hitarashi.multibox.utils.PhoneOrientationPolicy
import com.hitarashi.multibox.core.clients.AniListClientIdProvider
import com.hitarashi.multibox.core.clients.AppleMusicStorefrontProvider
import com.hitarashi.multibox.core.clients.BangumiOAuthCredentialsProvider
import com.hitarashi.multibox.core.clients.ComicVineApiKeyProvider
import com.hitarashi.multibox.core.clients.MalClientIdProvider
import com.hitarashi.multibox.core.clients.MdblistClientIdProvider
import com.hitarashi.multibox.core.clients.MetronCredentials
import com.hitarashi.multibox.core.clients.MetronCredentialsProvider
import com.hitarashi.multibox.core.clients.MusicBrainzUserAgentProvider
import com.hitarashi.multibox.core.clients.ProviderOAuthCredentials
import com.hitarashi.multibox.core.clients.ShikimoriOAuthCredentialsProvider
import com.hitarashi.multibox.core.clients.SimklClientIdProvider
import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.internal.DohDnsSupport
import com.hitarashi.multibox.core.clients.createClientsKtorHttpClient
import com.hitarashi.multibox.core.lyrics.createKtorClientFromOkHttp
import com.hitarashi.multibox.data.listenbrainz.WorkManagerScrobbleFlushScheduler
import com.hitarashi.multibox.data.network.lyrics.KtorLrcLibApiService
import com.hitarashi.multibox.data.network.lyrics.LrcLibApiService
import com.hitarashi.multibox.core.model.dsp.DspLogger
import com.hitarashi.multibox.core.model.dsp.EqualizerSettingsStore
import com.hitarashi.multibox.core.model.dsp.UsbDacPreferences
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.playback.AudioPlaybackSnapshot
import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.core.playback.PlaybackRepeatMode
import com.hitarashi.multibox.core.playback.VideoPlaybackSnapshot
import com.hitarashi.multibox.core.playback.VideoPlayerEngine
import com.hitarashi.multibox.data.applemusic.AndroidAppleMusicStorefrontProvider
import com.hitarashi.multibox.data.applemusic.TelegramAutoDownloadCoordinator
import com.hitarashi.multibox.data.applemusic.TelegramStreamCacheManager
import com.hitarashi.multibox.data.backup.AppDataBackupManager
import com.hitarashi.multibox.data.backup.BackupManager
import com.hitarashi.multibox.data.backup.validation.AndroidBackupFileValidator
import com.hitarashi.multibox.data.backup.validation.BackupFileValidator
import com.hitarashi.multibox.data.database.MultiboxDatabase
import com.hitarashi.multibox.data.database.createMultiboxDatabase
import com.hitarashi.multibox.data.diagnostics.AdvancedPerformanceDiagnosticsController
import com.hitarashi.multibox.data.diagnostics.DebugPerformanceReportCollector
import com.hitarashi.multibox.data.equalizer.ExternalAudioEffectSession
import com.hitarashi.multibox.data.image.LocalArtworkCoilFetcher
import com.hitarashi.multibox.data.listenbrainz.AndroidListenBrainzCredentialStore
import com.hitarashi.multibox.data.listenbrainz.ListenBrainzCredentialStore
import com.hitarashi.multibox.data.listenbrainz.ScrobbleFlushScheduler
import com.hitarashi.multibox.data.logging.PlayerLogBuffer
import com.hitarashi.multibox.data.media.ImageCacheManager
import com.hitarashi.multibox.data.media.MediaControllerFactory
import com.hitarashi.multibox.data.media.MediaMapper
import com.hitarashi.multibox.data.media.ReplayGainManager
import com.hitarashi.multibox.data.media.SongMetadataEditor
import com.hitarashi.multibox.data.media.TagBpmReader
import com.hitarashi.multibox.data.media.TrackBpmRepository
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.observer.MediaStoreObserver
import com.hitarashi.multibox.data.playlist.AndroidArtistGenreLoader
import com.hitarashi.multibox.data.playlist.AndroidConceptTableLoader
import com.hitarashi.multibox.data.playlist.ArtistGenreLoader
import com.hitarashi.multibox.data.playlist.ConceptTableLoader
import com.hitarashi.multibox.data.playlist.M3uManager
import com.hitarashi.multibox.data.playlist.M3uSyncCoordinator
import com.hitarashi.multibox.data.playlist.M3uSyncRepository
import com.hitarashi.multibox.data.playlist.NlpPlaylistGenerator
import com.hitarashi.multibox.data.preferences.AlbumArtColorAccuracy
import com.hitarashi.multibox.data.preferences.EqualizerPreferencesRepository
import com.hitarashi.multibox.data.preferences.MixPreferences
import com.hitarashi.multibox.data.preferences.ThemePreferencesRepository
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.preferences.dataStore
import com.hitarashi.multibox.data.preferences.smartMixDataStore
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.repository.ArtistImageRepository
import com.hitarashi.multibox.data.repository.FolderTreeBuilder
import com.hitarashi.multibox.data.repository.LyricsRepository
import com.hitarashi.multibox.data.repository.LyricsRepositoryImpl
import com.hitarashi.multibox.data.repository.MediaStoreSongRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.repository.MusicRepositoryImpl
import com.hitarashi.multibox.data.repository.SongRepository
import com.hitarashi.multibox.data.service.MusicService
import com.hitarashi.multibox.data.service.SleepTimerSession
import com.hitarashi.multibox.data.service.player.DualPlayerEngine
import com.hitarashi.multibox.data.service.player.TransitionController
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillCoordinator
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillWorker
import com.hitarashi.multibox.data.update.AppReleaseSource
import com.hitarashi.multibox.data.update.AppUpdateManager
import com.hitarashi.multibox.data.update.UpdateCheckScheduler
import com.hitarashi.multibox.data.usb.UsbDirectDacManager
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.worker.LocalLibraryChangeTracker
import com.hitarashi.multibox.data.worker.SyncManager
import com.hitarashi.multibox.presentation.navigation.MainIntentRouter
import com.hitarashi.multibox.presentation.viewmodel.AndroidBackupGateway
import com.hitarashi.multibox.presentation.viewmodel.AndroidBackupTransferTextProvider
import com.hitarashi.multibox.presentation.viewmodel.AndroidPlaybackSessionCoordinator
import com.hitarashi.multibox.presentation.viewmodel.AndroidPlaylistPlatformGateway
import com.hitarashi.multibox.presentation.viewmodel.AndroidSettingsPlatformGateway
import com.hitarashi.multibox.presentation.viewmodel.AndroidSetupPermissionsGateway
import com.hitarashi.multibox.presentation.viewmodel.AndroidVideoMediaSourceBuilder
import com.hitarashi.multibox.presentation.viewmodel.ArtworkColorSchemeProvider
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputStateHolder
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemeProcessor
import com.hitarashi.multibox.presentation.viewmodel.ConnectivityStateHolder
import com.hitarashi.multibox.presentation.viewmodel.ExternalMediaStateHolder
import com.hitarashi.multibox.presentation.viewmodel.PlaybackStateHolder
import com.hitarashi.multibox.presentation.viewmodel.SleepTimerStateHolder
import com.hitarashi.multibox.presentation.viewmodel.ThemeStateHolder
import com.hitarashi.multibox.presentation.viewmodel.VideoPlayerUiState
import com.hitarashi.multibox.presentation.viewmodel.exts.DeckController
import com.hitarashi.multibox.shared.di.AndroidPlatformGatewayHolder
import com.hitarashi.multibox.shared.di.AndroidPlaybackDelegateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.MashupDeckControllerFactory
import com.hitarashi.multibox.shared.presentation.viewmodel.SystemVolumeGateway
import com.hitarashi.multibox.shared.ui.platform.PlatformLocaleBridge
import com.hitarashi.multibox.utils.AppLocaleManager
import com.hitarashi.multibox.utils.AppShortcutManager
import com.hitarashi.multibox.utils.FolderArtworkSettingsCoordinator
import com.hitarashi.multibox.utils.MediaItemBuilder
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.kt.withAssSupport
import io.github.peerless2012.ass.media.type.AssRenderType
import io.ktor.client.HttpClient
import java.io.File
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.core.Koin
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module

private const val ANDROID_USER_AGENT = "Multibox/1.0 (Android; Music Player)"

/**
 * Pure Koin Android application module providing Android-specific DataStore/Room, OkHttp/Coil,
 * MediaStore library/sync, Media3 playback/service, WorkManager workers, and BuildConfig keys.
 */
@OptIn(UnstableApi::class)
fun androidAppKoinModule(application: Application): Module = module {
    val appContext: Context = application.applicationContext

    single<Context> { appContext }
    single { application }
    single { application as MultiboxApplication }
    single<DispatcherProvider> { DefaultDispatcherProvider() }
    single { Gson() }
    single {
        Json {
            isLenient = true
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    }
    single { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
    single { WorkManager.getInstance(appContext) }
    single {
        SessionToken(
            appContext,
            ComponentName(appContext, MusicService::class.java)
        )
    }

    // DataStore & Room
    single<DataStore<Preferences>> { appContext.dataStore }
    single { MixPreferences(dataStore = appContext.smartMixDataStore) }
    single<MultiboxDatabase> {
        createMultiboxDatabase(
            context = appContext,
            name = "multibox_database",
            fallbackToDestructiveMigration = BuildConfig.DEBUG
        )
    }

    // Networking & Coil
    single<OkHttpClient> { createStandardOkHttpClient(appContext) }
    single<OkHttpClient>(named("fast")) { createFastOkHttpClient() }
    single<HttpClient>(named("clientsKtor")) { createClientsKtorHttpClient(get()) }
    single { LocalArtworkCoilFetcher.Factory() }
    single {
        ImageLoader.Builder(appContext)
            .okHttpClient(get<OkHttpClient>())
            .dispatcher(Dispatchers.Default)
            .allowHardware(true)
            .memoryCache { MemoryCache.Builder(appContext).maxSizeBytes(40 * 1024 * 1024).build() }
            .diskCache { DiskCache.Builder().directory(appContext.cacheDir.resolve("image_cache")).maxSizeBytes(100L * 1024 * 1024).build() }
            .respectCacheHeaders(false)
            .build()
    }
    single<LrcLibApiService> { KtorLrcLibApiService(createKtorClientFromOkHttp(get(named("fast")))) }
    single<LyricsRepository> {
        LyricsRepositoryImpl(
            lyricsStorageRootDir = File(appContext.filesDir, "lyrics").absolutePath,
            lrcLibApiService = get(),
            lyricsDao = get(),
            appleCatalogDao = get(),
            httpClient = createKtorClientFromOkHttp(get(named("fast"))),
            userPreferencesRepository = get(),
            remoteDisabledMessage = appContext.getString(R.string.lyrics_remote_disabled),
            networkErrorMessage = appContext.getString(R.string.lyrics_network_error)
        )
    }

    // BuildConfig / Android API Client Providers
    single<AppleMusicStorefrontProvider> { AndroidAppleMusicStorefrontProvider(appContext) }
    single { MusicBrainzUserAgentProvider { "Multibox/${BuildConfig.VERSION_NAME} (https://github.com/sayeed205/multibox)" } }
    single { TraktClientIdProvider { BuildConfig.TRAKT_CLIENT_ID } }
    single { SimklClientIdProvider { BuildConfig.SIMKL_CLIENT_ID } }
    single { MdblistClientIdProvider { BuildConfig.MDBLIST_CLIENT_ID } }
    single { AniListClientIdProvider { BuildConfig.ANILIST_CLIENT_ID } }
    single { MalClientIdProvider { BuildConfig.MAL_CLIENT_ID } }
    single {
        ShikimoriOAuthCredentialsProvider {
            ProviderOAuthCredentials(BuildConfig.SHIKIMORI_CLIENT_ID, BuildConfig.SHIKIMORI_CLIENT_SECRET)
        }
    }
    single {
        BangumiOAuthCredentialsProvider {
            ProviderOAuthCredentials(BuildConfig.BANGUMI_CLIENT_ID, BuildConfig.BANGUMI_CLIENT_SECRET)
        }
    }
    single { ComicVineApiKeyProvider { BuildConfig.COMICVINE_API_KEY } }
    single {
        MetronCredentialsProvider {
            MetronCredentials(BuildConfig.METRON_USERNAME, BuildConfig.METRON_PASSWORD)
        }
    }
    single<ListenBrainzCredentialStore> { AndroidListenBrainzCredentialStore(appContext) }
    single<ScrobbleFlushScheduler> { WorkManagerScrobbleFlushScheduler(get()) }

    // Android DSP
    single { PlayerLogBuffer() }
    single { DspLogger { message -> get<PlayerLogBuffer>().logDac(message) } }
    single<UsbDacPreferences> {
        val prefs: UserPreferencesRepository = get()
        object : UsbDacPreferences {
            override val exclusiveUsbAudioEnabledFlow: Flow<Boolean> = prefs.exclusiveUsbAudioEnabledFlow
        }
    }
    single<EqualizerSettingsStore> {
        val repo: EqualizerPreferencesRepository = get()
        object : EqualizerSettingsStore {
            override val equalizerEnabledFlow: Flow<Boolean> = repo.equalizerEnabledFlow
            override val equalizerPresetFlow: Flow<String> = repo.equalizerPresetFlow
            override val equalizerCustomBandsFlow: Flow<List<Int>> = repo.equalizerCustomBandsFlow
            override val bassBoostEnabledFlow: Flow<Boolean> = repo.bassBoostEnabledFlow
            override val bassBoostStrengthFlow: Flow<Int> = repo.bassBoostStrengthFlow
            override val virtualizerEnabledFlow: Flow<Boolean> = repo.virtualizerEnabledFlow
            override val virtualizerStrengthFlow: Flow<Int> = repo.virtualizerStrengthFlow
            override val loudnessEnhancerEnabledFlow: Flow<Boolean> = repo.loudnessEnhancerEnabledFlow
            override val loudnessEnhancerStrengthFlow: Flow<Int> = repo.loudnessEnhancerStrengthFlow
            override suspend fun findCustomPresetBandLevels(presetName: String): List<Int>? =
                repo.customPresetsFlow.first().find { it.name == presetName }?.bandLevels
        }
    }
    single { UsbDirectDacManager(context = get(), preferences = get(), scope = get(), logBuffer = get()) }
    single { ExternalAudioEffectSession(context = get()) }

    // Android Music & MediaStore
    single { MediaStoreObserver(appContext) }
    single { LocalLibraryChangeTracker() }
    single { FolderTreeBuilder() }
    single<SongRepository> {
        MediaStoreSongRepository(
            context = appContext,
            mediaStoreObserver = get(),
            favoritesDao = get(),
            musicDao = get(),
            userPreferencesRepository = get()
        )
    }
    single {
        ArtistImageRepository(
            musicDao = get(),
            userPreferencesRepository = get(),
            context = appContext
        )
    }
    single<MusicRepository> {
        MusicRepositoryImpl(
            context = appContext,
            userPreferencesRepository = get(),
            playlistPreferencesRepository = get(),
            searchHistoryDao = get(),
            musicDao = get(),
            database = get(),
            lyricsRepository = get(),
            songRepository = get(),
            favoritesDao = get(),
            artistImageRepository = get(),
            folderTreeBuilder = get()
        )
    }
    single { SongMetadataEditor(appContext, get(), get()) }
    single { ReplayGainManager() }
    single { TrackBpmRepository() }
    single { MediaControllerFactory() }
    single { MediaMapper(appContext) }
    single { ImageCacheManager(appContext) }
    single { TelegramStreamCacheManager(appContext, get(), get()) }

    // Playlists / NLP / Telegram Coordinators
    single<ConceptTableLoader> { AndroidConceptTableLoader(appContext) }
    single<ArtistGenreLoader> { AndroidArtistGenreLoader(appContext) }
    single {
        NlpPlaylistGenerator(
            musicRepository = get(),
            dailyMixManager = get(),
            playlistPreferencesRepository = get(),
            mixPreferences = get(),
            conceptTableLoader = get(),
            artistGenreLoader = get(),
            readAudioBpm = TagBpmReader::readBpm
        )
    }
    single {
        TelegramAutoDownloadCoordinator(
            userPreferencesRepository = get(),
            telegramDownloadManager = get(),
            musicRepository = get(),
            isUnmeteredNetwork = { hasUnmeteredInternet(appContext) }
        )
    }
    single {
        TelegramCatalogBackfillCoordinator(
            bindingStore = get(),
            syncDao = get(),
            userPreferencesRepository = get(),
            videoCatalogRepository = get(),
            readingsRepository = get(),
            appleCatalogRepository = get(),
            scheduleWorker = { forceRestart ->
                val request = OneTimeWorkRequestBuilder<TelegramCatalogBackfillWorker>()
                    .setConstraints(
                        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                    )
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
                get<WorkManager>().enqueueUniqueWork(
                    TelegramCatalogBackfillWorker.WORK_NAME,
                    if (forceRestart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                    request
                )
            },
            cancelWorker = {
                get<WorkManager>().cancelUniqueWork(TelegramCatalogBackfillWorker.WORK_NAME)
            }
        )
    }

    // Playback Engine & State Holders
    single { DualPlayerEngine(appContext, get(), get(), get(), get()) }
    single { TransitionController(get(), get(), get(), get()) }
    single { SleepTimerSession() }
    single { PlaybackStateHolder(get(), get(), get(), appContext) }
    single { AudioOutputStateHolder(appContext, get()) }
    single { ColorSchemeProcessor(appContext, get()) }
    single {
        val processor: ColorSchemeProcessor = get()
        val themePrefs: ThemePreferencesRepository = get()
        ArtworkColorSchemeProvider { artUrl ->
            val style = themePrefs.albumArtPaletteStyleFlow.first()
            val accuracy = AlbumArtColorAccuracy.clamp(themePrefs.albumArtColorAccuracyFlow.first())
            processor.getOrGenerateColorScheme(
                albumArtUri = artUrl,
                paletteStyle = style,
                colorAccuracyLevel = accuracy
            )
        }
    }
    single { ThemeStateHolder(get(), get()) }
    single { ConnectivityStateHolder(appContext) }
    single { SleepTimerStateHolder(appContext, get()) }
    single { ExternalMediaStateHolder(appContext) }

    // Sync, M3U, Updates, Backup & Diagnostics
    single { SyncManager(appContext, get(), get(), get()) }
    single { M3uManager(appContext, get()) }
    single { M3uSyncRepository(appContext, get(), get(), get(), get(), get()) }
    single { M3uSyncCoordinator(get(), get(), get(), get()) }
    single { AppReleaseSource(get()) }
    single { AppUpdateManager(appContext, get(), get(), get(), get()) }
    single { UpdateCheckScheduler(get(), get(), get()) }
    single<BackupFileValidator> { AndroidBackupFileValidator(appContext, get()) }
    single {
        BackupManager(
            context = appContext,
            backupWriter = get(),
            backupReader = get(),
            restorePlanner = get(),
            restoreExecutor = get(),
            validationPipeline = get(),
            backupHistoryRepository = get(),
            handlers = get(named("backupHandlers"))
        )
    }
    single { AppDataBackupManager(appContext, get(), get(), get(), get(), get(), get(), get()) }
    single { DebugPerformanceReportCollector(appContext, get(), get(), get(), get()) }
    single { AdvancedPerformanceDiagnosticsController(get()) }
    single {
        FolderArtworkSettingsCoordinator(
            context = appContext,
            preferences = get(),
            imageCacheManager = get(),
            artistImageRepository = get(),
            syncManager = get(),
            colorSchemeProcessorProvider = { get() }
        )
    }
    single { AppShortcutManager(appContext, get()) }
    single { MainIntentRouter() }
    single<PlatformLocaleBridge> {
        object : PlatformLocaleBridge {
            override fun currentLanguageTag(): String = AppLocaleManager.currentLanguageTag(appContext)
            override fun applyLanguage(languageTag: String) {
                AppLocaleManager.applyLanguage(appContext, languageTag)
            }
        }
    }

    single {
        AndroidPlaybackSessionCoordinator(
            context = appContext,
            musicRepository = get(),
            userPreferencesRepository = get(),
            syncManager = get(),
            dualPlayerEngine = get(),
            listeningStatsTracker = get(),
            dailyMixStateHolder = get(),
            playbackStateHolder = get(),
            connectivityStateHolder = get(),
            sleepTimerStateHolder = get(),
            searchStateHolder = get(),
            libraryStateHolder = get(),
            externalMediaStateHolder = get(),
            themeStateHolder = get(),
            usbDirectDacManager = get(),
            audioPlayerEngine = get(),
            sessionToken = get(),
            mediaControllerFactory = get(),
            dispatchers = get(),
            mediaMapper = get()
        )
    }
}

@OptIn(UnstableApi::class)
fun wireAndroidKoinGateways(koin: Koin, application: Application) {
    val appContext: Context = application.applicationContext
    val gatewayHolder = koin.get<AndroidPlatformGatewayHolder>()
    gatewayHolder.librarySyncDelegate = koin.get<SyncManager>()
    gatewayHolder.artistImageDelegate = koin.get<ArtistImageRepository>()
    gatewayHolder.appUpdateDelegate = koin.get<AppUpdateManager>()
    gatewayHolder.systemVolumeDelegate = object : SystemVolumeGateway {
        private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        override fun getVolumePercent(): Float {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            return if (max > 0) current.toFloat() / max.toFloat() else 0.5f
        }

        override fun setVolumePercent(percent: Float) {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = (percent * max).roundToInt().coerceIn(0, max)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
    }
    gatewayHolder.audioOutputDelegate = koin.get<AudioOutputStateHolder>()
    gatewayHolder.backupDelegate = AndroidBackupGateway(koin.get<BackupManager>())
    gatewayHolder.setupPermissionsDelegate = AndroidSetupPermissionsGateway(appContext)
    gatewayHolder.backupTransferTextDelegate = AndroidBackupTransferTextProvider(appContext)
    gatewayHolder.settingsPlatformDelegate = AndroidSettingsPlatformGateway(
        context = appContext,
        colorSchemeProcessor = koin.get(),
        folderArtworkSettingsCoordinator = koin.get()
    )
    gatewayHolder.playlistPlatformDelegate = AndroidPlaylistPlatformGateway(appContext, koin.get<M3uManager>())
    gatewayHolder.m3uSyncDelegate = object : com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncGateway {
        private val repo = koin.get<M3uSyncRepository>()
        override val state: StateFlow<com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncStateSnapshot> =
            repo.state.map { s ->
                com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncStateSnapshot(
                    isEnabled = s.enabled,
                    treeDisplayName = s.treeUri?.substringAfterLast('/')?.substringAfterLast(':')?.ifBlank { s.treeUri },
                    isSyncing = s.isSyncing,
                    lastSyncedAtEpochMs = s.lastSyncEpochMillis,
                    lastError = s.error,
                    lastReportChanged = s.lastReport?.changed,
                    lastReportConflicts = s.lastReport?.conflicts?.size ?: 0,
                    lastReportUnresolved = s.lastReport?.unresolvedEntries ?: 0
                )
            }.stateIn(koin.get<CoroutineScope>(), SharingStarted.Eagerly, com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncStateSnapshot())

        override suspend fun configure(treeUri: String) {
            repo.configure(Uri.parse(treeUri))
        }

        override suspend fun syncNow() {
            repo.syncNow()
        }

        override suspend fun disable() {
            repo.disable()
        }
    }
    gatewayHolder.mashupDeckFactoryDelegate = MashupDeckControllerFactory { DeckController(application) }

    val playbackHolder = koin.get<AndroidPlaybackDelegateHolder>()
    playbackHolder.audioDelegate = AndroidAudioPlayerEngineAdapter(
        playbackStateHolder = koin.get(),
        dualPlayerEngine = koin.get(),
        musicRepository = koin.get()
    )
    val videoAdapter = AndroidVideoPlayerEngineAdapter(
        context = appContext,
        telegramGateway = koin.get<TelegramFileStreamGateway>()
    )
    playbackHolder.videoDelegate = videoAdapter
    playbackHolder.videoPlatformDelegate = videoAdapter
    playbackHolder.applyVideoOrientation = PhoneOrientationPolicy::applyVideoOrientation
    playbackHolder.exitVideoOrientation = PhoneOrientationPolicy::exitVideoOrientation
    playbackHolder.videoSurfaceRenderer = { modifier ->
        AndroidExoVideoSurface(videoAdapter = videoAdapter, modifier = modifier)
    }
}

private fun createStandardOkHttpClient(context: Context): OkHttpClient {
    val dohDns = DohDnsSupport.createFailSafeDohDns(
        cacheDir = File(context.cacheDir, "doh_cache")
    )
    return OkHttpClient.Builder()
        .dns(dohDns)
        .connectionPool(ConnectionPool(5, 30, TimeUnit.SECONDS))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(createDefaultHeadersInterceptor(false))
        .addInterceptor(createHttpLoggingInterceptor())
        .build()
}

private fun createFastOkHttpClient(): OkHttpClient {
    val dns = Dns { hostname ->
        try {
            Dns.SYSTEM.lookup(hostname)
        } catch (_: Exception) {
            InetAddress.getAllByName(hostname).toList()
        }
    }
    return OkHttpClient.Builder()
        .dns(dns)
        .connectionPool(ConnectionPool(5, 30, TimeUnit.SECONDS))
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(createDefaultHeadersInterceptor(true))
        .addInterceptor(createHttpLoggingInterceptor())
        .build()
}

internal fun createDefaultHeadersInterceptor(defaultAcceptJson: Boolean): Interceptor = Interceptor { chain ->
    val originalRequest = chain.request()
    val requestBuilder = originalRequest.newBuilder()
    if (originalRequest.header("User-Agent").isNullOrBlank()) {
        requestBuilder.header("User-Agent", ANDROID_USER_AGENT)
    }
    if (defaultAcceptJson && originalRequest.header("Accept").isNullOrBlank()) {
        requestBuilder.header("Accept", "application/json")
    }
    chain.proceed(requestBuilder.build())
}

private fun createHttpLoggingInterceptor(): HttpLoggingInterceptor = HttpLoggingInterceptor().apply {
    level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.HEADERS else HttpLoggingInterceptor.Level.NONE
    redactHeader("Authorization")
    redactHeader("Proxy-Authorization")
    redactHeader("Cookie")
    redactHeader("Set-Cookie")
    redactHeader("X-Emby-Token")
    redactHeader("X-Emby-Authorization")
    redactHeader("X-MediaBrowser-Token")
}

private fun hasUnmeteredInternet(context: Context): Boolean {
    val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
        as? ConnectivityManager ?: return false
    val network = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}

private class AndroidAudioPlayerEngineAdapter(
    private val playbackStateHolder: PlaybackStateHolder,
    private val dualPlayerEngine: DualPlayerEngine,
    private val musicRepository: com.hitarashi.multibox.data.repository.MusicRepository
) : AudioPlayerEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queueFlow = MutableStateFlow<List<Song>>(emptyList())
    private var playRequestToken: Long = 0L
    private var pendingQueueAttachJob: Job? = null
    private var restoredQueueJob: Job? = null

    init {
        scope.launch {
            dualPlayerEngine.activeMediaItem.collect { snapshot ->
                if (snapshot?.mediaItem == null) return@collect
                if (queueFlow.value.isNotEmpty() || restoredQueueJob?.isActive == true) return@collect
                val master = dualPlayerEngine.masterPlayer
                val mediaIds = if (dualPlayerEngine.isUsingWindowedQueue()) {
                    dualPlayerEngine.getFullQueue().map { it.mediaId }
                } else {
                    (0 until master.mediaItemCount).map { master.getMediaItemAt(it).mediaId }
                }
                if (mediaIds.isEmpty()) return@collect
                restoredQueueJob = launch {
                    val songsById = withContext(Dispatchers.IO) {
                        musicRepository.getSongsByIdsOnce(mediaIds).associateBy { it.id }
                    }
                    val restoredSongs = mediaIds.mapNotNull { songsById[it] }
                    if (queueFlow.value.isEmpty() && restoredSongs.isNotEmpty()) {
                        queueFlow.value = restoredSongs
                    }
                }
            }
        }
    }

    private fun pcmEncodingToBitDepth(pcmEncoding: Int): Int? = when (pcmEncoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT,
        C.ENCODING_PCM_32BIT_BIG_ENDIAN,
        C.ENCODING_PCM_FLOAT,
        C.ENCODING_PCM_FLOAT_BIG_ENDIAN -> 32
        else -> null
    }

    private fun isLocalSong(song: Song): Boolean {
        if (song.isOfflineDownloaded) return true
        val scheme = MediaItemBuilder.playbackUri(song).scheme?.lowercase()
        return scheme != "tg" && scheme != "http" && scheme != "https"
    }

    override val currentPositionMs: StateFlow<Long>
        get() = playbackStateHolder.currentPosition

    override val state: StateFlow<AudioPlaybackSnapshot> = combine(
        playbackStateHolder.stablePlayerState,
        queueFlow,
        dualPlayerEngine.activeAudioFormat
    ) { stable, queue, formatSnapshot ->
        val matchingFormat = formatSnapshot?.takeIf {
            it.mediaId == null || it.mediaId == stable.currentSong?.id
        }
        AudioPlaybackSnapshot(
            currentSong = stable.currentSong,
            currentQueueIndex = stable.currentMediaItemIndex,
            queue = queue,
            isPlaying = stable.isPlaying,
            playWhenReady = stable.playWhenReady,
            totalDurationMs = stable.totalDuration,
            isShuffleEnabled = stable.isShuffleEnabled,
            repeatMode = PlaybackRepeatMode.fromCode(stable.repeatMode),
            isBuffering = stable.isBuffering,
            audioMimeType = matchingFormat?.sampleMimeType?.takeIf { it.isNotBlank() },
            audioBitrate = matchingFormat?.bitrate?.takeIf { it > 0 },
            audioSampleRate = matchingFormat?.sampleRate?.takeIf { it > 0 },
            audioBitDepth = matchingFormat?.pcmEncoding?.let(::pcmEncodingToBitDepth)
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AudioPlaybackSnapshot()
    )

    override fun playSongs(songs: List<Song>, startIndex: Int, playImmediately: Boolean) {
        val requestToken = ++playRequestToken
        pendingQueueAttachJob?.cancel()

        if (songs.isEmpty()) {
            queueFlow.value = emptyList()
            stop()
            return
        }

        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        val selected = songs[safeIndex]
        val isBufferingNow = playImmediately && !isLocalSong(selected)

        // Update UI state immediately before queueFlow emits so stale playback never lingers
        // while MediaController/ExoPlayer replaces the current item or resolves a slow stream.
        playbackStateHolder.clearCurrentPositionHints(selected.id)
        playbackStateHolder.setCurrentPosition(0L)
        playbackStateHolder.updateStablePlayerState { current ->
            val songChanged = current.currentSong?.id != selected.id
            current.copy(
                currentSong = selected,
                currentMediaItemIndex = safeIndex,
                isPlaying = false,
                playWhenReady = playImmediately,
                isBuffering = isBufferingNow,
                totalDuration = selected.duration.coerceAtLeast(0L),
                lyrics = if (songChanged) null else current.lyrics,
                isLoadingLyrics = if (songChanged) true else current.isLoadingLyrics
            )
        }
        queueFlow.value = songs

        val controller = playbackStateHolder.mediaController ?: return
        if (controller.isPlaying || controller.playWhenReady) {
            controller.pause()
        }
        val startMediaItem = MediaItemBuilder.build(selected)
        controller.setMediaItem(startMediaItem, 0L)
        controller.prepare()
        if (playImmediately) {
            controller.play()
        }

        if (songs.size > 1) {
            pendingQueueAttachJob = scope.launch {
                val (before, after) = withContext(Dispatchers.Default) {
                    val beforeItems = if (safeIndex > 0) {
                        songs.subList(0, safeIndex).map(MediaItemBuilder::build)
                    } else {
                        emptyList()
                    }
                    val afterItems = if (safeIndex < songs.lastIndex) {
                        songs.subList(safeIndex + 1, songs.size).map(MediaItemBuilder::build)
                    } else {
                        emptyList()
                    }
                    beforeItems to afterItems
                }
                delay(120L)
                if (requestToken != playRequestToken) return@launch
                val activeController = playbackStateHolder.mediaController ?: return@launch
                if (activeController.currentMediaItem?.mediaId != selected.id ||
                    activeController.mediaItemCount != 1
                ) {
                    return@launch
                }
                if (after.isNotEmpty()) {
                    activeController.addMediaItems(1, after)
                }
                if (before.isNotEmpty()) {
                    activeController.addMediaItems(0, before)
                }
            }
        }
    }

    override fun playPause() { scope.launch { playbackStateHolder.playPause() } }
    override fun play() { scope.launch { playbackStateHolder.mediaController?.play() } }
    override fun pause() { scope.launch { playbackStateHolder.mediaController?.pause() } }
    override fun next() { scope.launch { playbackStateHolder.nextSong() } }
    override fun previous() { scope.launch { playbackStateHolder.previousSong() } }
    override fun seekTo(positionMs: Long) { scope.launch { playbackStateHolder.seekTo(positionMs) } }

    override fun skipToQueueItem(index: Int) {
        val selected = queueFlow.value.getOrNull(index)
        if (selected != null) {
            val isBufferingNow = !isLocalSong(selected)
            playbackStateHolder.clearCurrentPositionHints(selected.id)
            playbackStateHolder.setCurrentPosition(0L)
            playbackStateHolder.updateStablePlayerState { current ->
                val songChanged = current.currentSong?.id != selected.id
                current.copy(
                    currentSong = selected,
                    currentMediaItemIndex = index,
                    isPlaying = false,
                    playWhenReady = true,
                    isBuffering = isBufferingNow,
                    totalDuration = selected.duration.coerceAtLeast(0L),
                    lyrics = if (songChanged) null else current.lyrics,
                    isLoadingLyrics = if (songChanged) true else current.isLoadingLyrics
                )
            }
        }
        scope.launch {
            val controller = playbackStateHolder.mediaController ?: return@launch
            if (index in 0 until controller.mediaItemCount) {
                if (controller.isPlaying || controller.playWhenReady) {
                    controller.pause()
                }
                controller.seekToDefaultPosition(index)
                controller.prepare()
                controller.play()
            }
        }
    }

    override fun setRepeatMode(mode: PlaybackRepeatMode) {
        scope.launch { playbackStateHolder.setRepeatMode(mode.code) }
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        scope.launch {
            val stable = playbackStateHolder.stablePlayerState.value
            if (stable.isShuffleEnabled != enabled && queueFlow.value.isNotEmpty()) {
                playbackStateHolder.toggleShuffle(
                    currentSongs = queueFlow.value,
                    currentSong = stable.currentSong,
                    updateQueueCallback = { queueFlow.value = it }
                )
            }
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        scope.launch { playbackStateHolder.mediaController?.setPlaybackSpeed(speed) }
    }

    override fun setFastProgressUpdatesEnabled(enabled: Boolean) {
        playbackStateHolder.setSliderUiMounted(enabled)
    }

    override fun setQueue(songs: List<Song>) {
        queueFlow.value = songs
    }

    override fun removeQueueItem(index: Int) {
        scope.launch {
            playbackStateHolder.mediaController?.removeMediaItem(index)
            val updated = queueFlow.value.toMutableList()
            if (index in updated.indices) {
                updated.removeAt(index)
                queueFlow.value = updated
            }
        }
    }

    override fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        scope.launch {
            playbackStateHolder.mediaController?.moveMediaItem(fromIndex, toIndex)
            val updated = queueFlow.value.toMutableList()
            if (fromIndex in updated.indices && toIndex in updated.indices) {
                val item = updated.removeAt(fromIndex)
                updated.add(toIndex, item)
                queueFlow.value = updated
            }
        }
    }

    override fun stop() { scope.launch { playbackStateHolder.mediaController?.stop() } }
    override fun release() = Unit
}

@OptIn(UnstableApi::class)
private class AndroidVideoPlayerEngineAdapter(
    private val context: Context,
    telegramGateway: TelegramFileStreamGateway
) : VideoPlayerEngine, com.hitarashi.multibox.shared.di.AndroidVideoPlatformDelegate {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mediaSourceBuilder = AndroidVideoMediaSourceBuilder(context, telegramGateway)
    private val _state = MutableStateFlow(VideoPlaybackSnapshot())
    override val state: StateFlow<VideoPlaybackSnapshot> = _state.asStateFlow()

    private val _chapters = MutableStateFlow<List<com.hitarashi.multibox.shared.ui.platform.VideoChapter>>(emptyList())
    override val chapters: StateFlow<List<com.hitarashi.multibox.shared.ui.platform.VideoChapter>> = _chapters.asStateFlow()

    private val _embeddedSubtitleTracks = MutableStateFlow<List<com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack>>(emptyList())
    override val embeddedSubtitleTracks: StateFlow<List<com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack>> = _embeddedSubtitleTracks.asStateFlow()

    internal var assHandler: AssHandler? = null
        private set
    private var exoPlayer: ExoPlayer? = null
    internal var attachedPlayerView: PlayerView? = null
    internal var currentResizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT
    internal var currentSubtitleFraction: Float = 0.056f
    private val _activePlayer = MutableStateFlow<ExoPlayer?>(null)
    val activePlayer: StateFlow<ExoPlayer?> = _activePlayer.asStateFlow()
    private var positionJob: Job? = null

    private fun ensurePlayerOnMain(): ExoPlayer {
        exoPlayer?.let { return it }
        val handler = AssHandler(AssRenderType.OVERLAY_OPEN_GL).also { assHandler = it }
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .withAssSupport(handler)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(30_000, 90_000, 2_500, 4_000)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        return ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.EXACT)
            .build()
            .apply {
                setAudioAttributes(audioAttributes, true)
                setHandleAudioBecomingNoisy(true)
                handler.init(this)
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        attachedPlayerView?.keepScreenOn = isPlaying
                        syncSnapshot(this@apply)
                    }
                    override fun onPlaybackStateChanged(playbackState: Int) = syncSnapshot(this@apply)
                    override fun onTracksChanged(tracks: Tracks) {
                        val extracted = extractChapters(tracks)
                        if (extracted.isNotEmpty()) _chapters.value = extracted
                        val subs = extractSubs(tracks)
                        _embeddedSubtitleTracks.value = subs
                        val wantsSub = _state.value.bundle?.subtitleStream != null &&
                            !trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
                        if (wantsSub && subs.isNotEmpty() && subs.none { it.isSelected }) {
                            val firstTextGroup = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT }
                            if (firstTextGroup != null) {
                                trackSelectionParameters = trackSelectionParameters.buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(firstTextGroup.mediaTrackGroup, subs.first().trackIndex))
                                    .build()
                            }
                        }
                    }
                    override fun onPlayerError(error: PlaybackException) {
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = false,
                                errorMessage = error.cause?.localizedMessage ?: error.localizedMessage ?: error.errorCodeName
                            )
                        }
                    }
                })
                exoPlayer = this
                _activePlayer.value = this
            }
    }

    private fun syncSnapshot(player: ExoPlayer) {
        val duration = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: _state.value.durationMs
        _state.update {
            it.copy(
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                errorMessage = if (player.playerError == null) null else it.errorMessage
            )
        }
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                exoPlayer?.let(::syncSnapshot)
                delay(250L)
            }
        }
    }

    override suspend fun load(
        media: MediaTitleWithStreams,
        episode: MediaEpisodeGroup,
        bundle: ResolvedPlaybackBundle,
        startPositionMs: Long
    ) = withContext(Dispatchers.Main.immediate) {
        val player = ensurePlayerOnMain()
        val handler = assHandler ?: return@withContext
        _state.value = VideoPlaybackSnapshot(
            media = media,
            episode = episode,
            bundle = bundle,
            positionMs = startPositionMs.coerceAtLeast(0L),
            isBuffering = true
        )
        val uiState = VideoPlayerUiState(
            titleKey = media.title.titleKey,
            episodeKey = episode.episode.episodeKey,
            media = media,
            episode = episode,
            bundle = bundle,
            initialPositionMs = startPositionMs
        )
        val source = mediaSourceBuilder.buildMediaSource(bundle, handler, uiState)
        if (startPositionMs > 0L) player.setMediaSource(source, startPositionMs) else player.setMediaSource(source)
        player.prepare()
        player.playWhenReady = true
        startPositionTicker()
    }

    override fun playPause() {
        scope.launch {
            val player = exoPlayer ?: return@launch
            if (player.isPlaying) player.pause() else player.play()
        }
    }

    override fun play() { scope.launch { exoPlayer?.play() } }
    override fun pause() { scope.launch { exoPlayer?.pause() } }
    override fun seekTo(positionMs: Long) { scope.launch { exoPlayer?.seekTo(positionMs.coerceAtLeast(0L)) } }

    override fun setPlaybackSpeed(speed: Float) {
        scope.launch {
            val clamped = speed.coerceIn(0.25f, 3f)
            exoPlayer?.setPlaybackSpeed(clamped)
            _state.update { it.copy(playbackSpeed = clamped) }
        }
    }

    override fun setVolume(volume: Float) {
        scope.launch {
            val clamped = volume.coerceIn(0f, 1f)
            exoPlayer?.volume = clamped
            _state.update { it.copy(volume = clamped) }
        }
    }

    override fun stop() {
        scope.launch {
            positionJob?.cancel()
            exoPlayer?.stop()
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
        }
    }

    override fun applyResizeMode(mode: com.hitarashi.multibox.shared.ui.platform.VideoResizeMode) {
        val mapped = when (mode) {
            com.hitarashi.multibox.shared.ui.platform.VideoResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            com.hitarashi.multibox.shared.ui.platform.VideoResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            com.hitarashi.multibox.shared.ui.platform.VideoResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
        currentResizeMode = mapped
        attachedPlayerView?.resizeMode = mapped
    }

    override fun applySubtitleScale(scale: Float, fractionalTextSize: Float) {
        currentSubtitleFraction = fractionalTextSize
        assHandler?.render?.setFontScale(scale)
        attachedPlayerView?.subtitleView?.setFractionalTextSize(fractionalTextSize)
    }

    override fun preparePreferredSubtitleLanguages(bundleHasSubtitle: Boolean, preferredLangs: List<String>) {
        scope.launch {
            val player = ensurePlayerOnMain()
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !bundleHasSubtitle)
                .setPreferredTextLanguages(*preferredLangs.toTypedArray())
                .setSelectUndeterminedTextLanguage(bundleHasSubtitle)
                .build()
        }
    }

    override fun selectEmbeddedSubtitleTrack(track: com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack) {
        scope.launch {
            val player = exoPlayer ?: return@launch
            val textGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            val targetGroup = textGroups.getOrNull(track.groupIndex) ?: return@launch
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(targetGroup.mediaTrackGroup, track.trackIndex))
                .build()
        }
    }

    override fun setEmbeddedSubtitlesDisabled(disabled: Boolean) {
        scope.launch {
            val player = exoPlayer ?: return@launch
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled)
                .build()
        }
    }

    override fun retryPlayback() {
        scope.launch {
            val player = exoPlayer ?: return@launch
            _state.update { it.copy(errorMessage = null, isBuffering = true) }
            player.prepare()
            player.playWhenReady = true
        }
    }

    override fun release() {
        scope.launch {
            positionJob?.cancel()
            exoPlayer?.release()
            exoPlayer = null
            attachedPlayerView = null
            _activePlayer.value = null
            assHandler?.release()
            assHandler = null
            _chapters.value = emptyList()
            _embeddedSubtitleTracks.value = emptyList()
            _state.value = VideoPlaybackSnapshot()
        }
    }

    private fun extractChapters(tracks: Tracks): List<com.hitarashi.multibox.shared.ui.platform.VideoChapter> {
        val chapters = ArrayList<com.hitarashi.multibox.shared.ui.platform.VideoChapter>()
        val seen = HashSet<Pair<Long, String>>()
        for (group in tracks.groups) {
            for (trackIndex in 0 until group.length) {
                val metadata = group.getTrackFormat(trackIndex).metadata ?: continue
                for (entryIndex in 0 until metadata.length()) {
                    val chapter = metadata.get(entryIndex) as? Chapter ?: continue
                    if (chapter.isHidden) continue
                    val title = chapter.title?.value?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val startMs = chapter.startTimeMs.coerceAtLeast(0L)
                    if (seen.add(startMs to title)) {
                        chapters.add(
                            com.hitarashi.multibox.shared.ui.platform.VideoChapter(
                                title = title,
                                startTimeMs = startMs,
                                endTimeMs = chapter.endTimeMs.coerceAtLeast(startMs)
                            )
                        )
                    }
                }
            }
        }
        return chapters.sortedBy { it.startTimeMs }
    }

    private fun extractSubs(tracks: Tracks): List<com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack> {
        val result = ArrayList<com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack>()
        val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        textGroups.forEachIndexed { groupIdx, group ->
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val lang = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
                val title = format.label?.takeIf { it.isNotBlank() }
                    ?: format.labels.firstOrNull()?.value?.takeIf { it.isNotBlank() }
                val label = when {
                    title != null && lang != null && !title.contains(lang, ignoreCase = true) ->
                        "${lang.uppercase()} · $title"
                    title != null -> title
                    lang != null -> lang.uppercase()
                    else -> "Track ${result.size + 1}"
                }
                result += com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack(
                    groupIndex = groupIdx,
                    trackIndex = i,
                    label = label,
                    language = lang,
                    isSelected = group.isTrackSelected(i)
                )
            }
        }
        return result
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun AndroidExoVideoSurface(
    videoAdapter: AndroidVideoPlayerEngineAdapter,
    modifier: Modifier = Modifier
) {
    val player by videoAdapter.activePlayer.collectAsStateWithLifecycle()
    val transparentSubtitleStyle = CaptionStyleCompat(
        AndroidColor.WHITE,
        AndroidColor.TRANSPARENT,
        AndroidColor.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
        AndroidColor.BLACK,
        null
    )
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = videoAdapter.currentResizeMode
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                subtitleView?.apply {
                    setViewType(SubtitleView.VIEW_TYPE_CANVAS)
                    setStyle(transparentSubtitleStyle)
                    setApplyEmbeddedStyles(false)
                    setApplyEmbeddedFontSizes(false)
                    setBottomPaddingFraction(SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION)
                    videoAdapter.assHandler?.let { withAssSupport(it) }
                }
                videoAdapter.attachedPlayerView = this
            }
        },
        update = { playerView ->
            videoAdapter.attachedPlayerView = playerView
            if (playerView.player !== player) {
                playerView.player = player
            }
            playerView.resizeMode = videoAdapter.currentResizeMode
            playerView.subtitleView?.apply {
                setStyle(transparentSubtitleStyle)
                setApplyEmbeddedStyles(false)
                setApplyEmbeddedFontSizes(false)
                setFractionalTextSize(videoAdapter.currentSubtitleFraction)
            }
        }
    )
}
