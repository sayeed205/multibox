package com.hitarashi.multibox.di

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.SessionToken
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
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
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.playback.AudioPlaybackSnapshot
import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.core.playback.PlaybackRepeatMode
import com.hitarashi.multibox.core.playback.VideoPlaybackSnapshot
import com.hitarashi.multibox.core.playback.VideoPlayerEngine
import com.hitarashi.multibox.data.applemusic.AndroidAppleMusicStorefrontProvider
import com.hitarashi.multibox.data.applemusic.TelegramStreamCacheManager
import com.hitarashi.multibox.data.backup.BackupManager
import com.hitarashi.multibox.data.backup.validation.AndroidBackupFileValidator
import com.hitarashi.multibox.data.backup.validation.BackupFileValidator
import com.hitarashi.multibox.data.database.MultiboxDatabase
import com.hitarashi.multibox.data.database.createMultiboxDatabase
import com.hitarashi.multibox.data.diagnostics.AdvancedPerformanceDiagnosticsController
import com.hitarashi.multibox.data.diagnostics.DebugPerformanceReportCollector
import com.hitarashi.multibox.data.equalizer.ExternalAudioEffectSession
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
import com.hitarashi.multibox.data.repository.ArtistImageGateway
import com.hitarashi.multibox.data.repository.ArtistImageRepository
import com.hitarashi.multibox.data.repository.LyricsRepository
import com.hitarashi.multibox.data.repository.LyricsRepositoryImpl
import com.hitarashi.multibox.data.service.MusicService
import com.hitarashi.multibox.data.service.SleepTimerSession
import com.hitarashi.multibox.data.service.player.DualPlayerEngine
import com.hitarashi.multibox.data.service.player.TransitionController
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillCoordinator
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillWorker
import com.hitarashi.multibox.data.update.AppReleaseSource
import com.hitarashi.multibox.data.update.AppUpdateGateway
import com.hitarashi.multibox.data.update.AppUpdateManager
import com.hitarashi.multibox.data.update.UpdateCheckScheduler
import com.hitarashi.multibox.data.usb.UsbDirectDacManager
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.worker.LibrarySyncGateway
import com.hitarashi.multibox.data.worker.LocalLibraryChangeTracker
import com.hitarashi.multibox.data.worker.SyncManager
import com.hitarashi.multibox.presentation.navigation.MainIntentRouter
import com.hitarashi.multibox.presentation.viewmodel.AndroidAudioPlayerEngine
import com.hitarashi.multibox.presentation.viewmodel.AndroidBackupGateway
import com.hitarashi.multibox.presentation.viewmodel.AndroidBackupTransferTextProvider
import com.hitarashi.multibox.presentation.viewmodel.AndroidExoVideoSurface
import com.hitarashi.multibox.presentation.viewmodel.AndroidPlaybackSessionCoordinator
import com.hitarashi.multibox.presentation.viewmodel.AndroidPlaylistPlatformGateway
import com.hitarashi.multibox.presentation.viewmodel.AndroidSettingsPlatformGateway
import com.hitarashi.multibox.presentation.viewmodel.AndroidSetupPermissionsGateway
import com.hitarashi.multibox.presentation.viewmodel.AndroidUsbDacGateway
import com.hitarashi.multibox.presentation.viewmodel.AndroidVideoPlayerEngine
import com.hitarashi.multibox.presentation.viewmodel.ArtworkColorSchemeProvider
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputGateway
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputStateHolder
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemeProcessor
import com.hitarashi.multibox.presentation.viewmodel.ConnectivityStateHolder
import com.hitarashi.multibox.presentation.viewmodel.ExternalMediaStateHolder
import com.hitarashi.multibox.presentation.viewmodel.PlaybackStateHolder
import com.hitarashi.multibox.presentation.viewmodel.SleepTimerStateHolder
import com.hitarashi.multibox.presentation.viewmodel.ThemeStateHolder
import com.hitarashi.multibox.presentation.viewmodel.UsbDacGateway
import com.hitarashi.multibox.presentation.viewmodel.exts.DeckController
import com.hitarashi.multibox.shared.di.AndroidVideoPlatformDelegate
import com.hitarashi.multibox.shared.di.AudioBpmReader
import com.hitarashi.multibox.shared.di.BackfillWorkerScheduler
import com.hitarashi.multibox.shared.di.VideoOrientationController
import com.hitarashi.multibox.shared.di.VideoSurfaceRenderer
import com.hitarashi.multibox.shared.di.sharedFoundationModules
import com.hitarashi.multibox.shared.presentation.viewmodel.BackupTransferTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.DefaultSmartMixTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncStateSnapshot
import com.hitarashi.multibox.shared.presentation.viewmodel.MashupDeckControllerFactory
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupPermissionsGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SmartMixTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.SystemVolumeGateway
import com.hitarashi.multibox.shared.ui.platform.PlatformLocaleBridge
import com.hitarashi.multibox.utils.AppLocaleManager
import com.hitarashi.multibox.utils.AppShortcutManager
import com.hitarashi.multibox.utils.FolderArtworkSettingsCoordinator
import io.ktor.client.HttpClient
import java.io.File
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module

private const val ANDROID_USER_AGENT = "Multibox/0.0.1 (Android; Music Player)"

/**
 * Builds the full Koin module graph for the Android app with explicit platform modules and no
 * runtime overrides or mutable delegate holders.
 */
@OptIn(UnstableApi::class)
fun androidKoinModules(application: Application): List<Module> {
    val appContext: Context = application.applicationContext

    val databaseModule = module {
        single<MultiboxDatabase> {
            createMultiboxDatabase(
                context = appContext,
                name = "multibox_database",
                fallbackToDestructiveMigration = BuildConfig.DEBUG
            )
        }
    }

    val preferencesModule = module {
        single<DataStore<Preferences>> { appContext.dataStore }
        single { MixPreferences(dataStore = appContext.smartMixDataStore) }
    }

    val clientsCredentialsModule = module {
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
    }

    val lyricsPlatformModule = module {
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
    }

    val musicPlatformModule = module {
        single<ListenBrainzCredentialStore> { AndroidListenBrainzCredentialStore(appContext) }
        single<ScrobbleFlushScheduler> { WorkManagerScrobbleFlushScheduler(get()) }
    }

    val syncPlatformModule = module {
        single<ConceptTableLoader> { AndroidConceptTableLoader(appContext) }
        single<ArtistGenreLoader> { AndroidArtistGenreLoader(appContext) }
        single {
            val workManager: WorkManager = get()
            object : BackfillWorkerScheduler {
                override fun schedule(forceRestart: Boolean) {
                    val request = OneTimeWorkRequestBuilder<TelegramCatalogBackfillWorker>()
                        .setConstraints(
                            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                        )
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .build()
                    workManager.enqueueUniqueWork(
                        TelegramCatalogBackfillWorker.WORK_NAME,
                        if (forceRestart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                        request
                    )
                }

                override fun cancel() {
                    workManager.cancelUniqueWork(TelegramCatalogBackfillWorker.WORK_NAME)
                }
            }
        }
        single { AudioBpmReader { path -> TagBpmReader.readBpm(path) } }
    }

    val playbackModule = module {
        single<AudioPlayerEngine> {
            AndroidAudioPlayerEngine(
                playbackStateHolder = get(),
                dualPlayerEngine = get(),
                musicRepository = get()
            )
        }
        single {
            AndroidVideoPlayerEngine(
                context = appContext,
                telegramGateway = get<TelegramFileStreamGateway>()
            )
        }
        single<VideoPlayerEngine> { get<AndroidVideoPlayerEngine>() }
        single<AndroidVideoPlatformDelegate> { get<AndroidVideoPlayerEngine>() }
        single {
            VideoSurfaceRenderer { modifier ->
                AndroidExoVideoSurface(videoEngine = get(), modifier = modifier)
            }
        }
        single<VideoOrientationController> {
            object : VideoOrientationController {
                override fun applyVideoOrientation(activity: Activity, landscape: Boolean) =
                    PhoneOrientationPolicy.applyVideoOrientation(activity, landscape)

                override fun exitVideoOrientation(activity: Activity) =
                    PhoneOrientationPolicy.exitVideoOrientation(activity)
            }
        }
    }

    val gatewaysModule = module {
        single<LibrarySyncGateway> { get<SyncManager>() }
        single<ArtistImageGateway> { get<ArtistImageRepository>() }
        single<AppUpdateGateway> { get<AppUpdateManager>() }
        single<SystemVolumeGateway> {
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            object : SystemVolumeGateway {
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
        }
        single<SmartMixTextProvider> { DefaultSmartMixTextProvider }
        single<AudioOutputGateway> { get<AudioOutputStateHolder>() }
        single<com.hitarashi.multibox.data.backup.BackupGateway> { AndroidBackupGateway(get()) }
        single<SetupPermissionsGateway> { AndroidSetupPermissionsGateway(appContext) }
        single<BackupTransferTextProvider> { AndroidBackupTransferTextProvider(appContext) }
        single<SettingsPlatformGateway> {
            AndroidSettingsPlatformGateway(
                context = appContext,
                colorSchemeProcessor = get(),
                folderArtworkSettingsCoordinator = get()
            )
        }
        single<PlaylistPlatformGateway> { AndroidPlaylistPlatformGateway(appContext, get<M3uManager>()) }
        single<M3uSyncGateway> {
            val repo: M3uSyncRepository = get()
            val scope: CoroutineScope = get()
            object : M3uSyncGateway {
                override val state: StateFlow<M3uSyncStateSnapshot> =
                    repo.state.map { s ->
                        M3uSyncStateSnapshot(
                            isEnabled = s.enabled,
                            treeDisplayName = s.treeUri?.substringAfterLast('/')?.substringAfterLast(':')?.ifBlank { s.treeUri },
                            isSyncing = s.isSyncing,
                            lastSyncedAtEpochMs = s.lastSyncEpochMillis,
                            lastError = s.error,
                            lastReportChanged = s.lastReport?.changed,
                            lastReportConflicts = s.lastReport?.conflicts?.size ?: 0,
                            lastReportUnresolved = s.lastReport?.unresolvedEntries ?: 0
                        )
                    }.stateIn(scope, SharingStarted.Eagerly, M3uSyncStateSnapshot())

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
        }
        single { MashupDeckControllerFactory { DeckController(application) } }
        single<UsbDacGateway> { AndroidUsbDacGateway(usbDirectDacManager = get(), scope = get()) }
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
    }

    val androidSupportModule = module {
        single<Context> { appContext }
        single { application }
        single { application as MultiboxApplication }
        single { WorkManager.getInstance(appContext) }
        single {
            SessionToken(
                appContext,
                ComponentName(appContext, MusicService::class.java)
            )
        }

        // Networking (OkHttp + DoH shared across Ktor, Coil 3, and Android update/stream callers)
        single<OkHttpClient> { createStandardOkHttpClient(appContext) }
        single<OkHttpClient>(named("fast")) { createFastOkHttpClient() }

        // Android DSP
        single { PlayerLogBuffer() }
        single { DspLogger { message -> get<PlayerLogBuffer>().logDac(message) } }
        single { UsbDirectDacManager(context = get(), preferences = get(), scope = get(), logBuffer = get()) }
        single { ExternalAudioEffectSession(context = get()) }

        // Artist Images & Track Metadata
        single { LocalLibraryChangeTracker() }
        single {
            ArtistImageRepository(
                musicDao = get(),
                userPreferencesRepository = get(),
                context = appContext
            )
        }
        single { SongMetadataEditor(appContext, get(), get()) }
        single { ReplayGainManager() }
        single { TrackBpmRepository() }
        single { MediaControllerFactory() }
        single { MediaMapper(appContext) }
        single { ImageCacheManager(appContext) }
        single { TelegramStreamCacheManager(appContext, get(), get()) }

        // Playback Engine & State Holders
        single { DualPlayerEngine(appContext, get(), get(), get(), get()) }
        single { TransitionController(get(), get(), get(), get()) }
        single { SleepTimerSession() }
        single { PlaybackStateHolder(get(), get(), get(), appContext) }
        single { AudioOutputStateHolder(appContext, get()) }
        single { ColorSchemeProcessor(appContext, get()) }
        single { ThemeStateHolder(get(), get()) }
        single { ConnectivityStateHolder(appContext) }
        single { SleepTimerStateHolder(appContext, get()) }
        single { ExternalMediaStateHolder(appContext) }

        // Sync, M3U, Updates, Backup & Diagnostics
        single { SyncManager(appContext, get(), get()) }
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
                playbackStateHolder = get(),
                connectivityStateHolder = get(),
                sleepTimerStateHolder = get(),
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

    val networkModule = module {
        single<HttpClient> { createClientsKtorHttpClient(get()) }
    }

    return sharedFoundationModules(
        databaseModule = databaseModule,
        preferencesModule = preferencesModule,
        clientsCredentialsModule = clientsCredentialsModule,
        lyricsPlatformModule = lyricsPlatformModule,
        musicPlatformModule = musicPlatformModule,
        syncPlatformModule = syncPlatformModule,
        playbackModule = playbackModule,
        gatewaysModule = gatewaysModule,
        networkModule = networkModule,
        extraModules = listOf(androidSupportModule)
    )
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
