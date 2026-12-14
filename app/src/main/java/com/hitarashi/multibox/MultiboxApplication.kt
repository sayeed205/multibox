package com.hitarashi.multibox

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Build
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache as Coil3DiskCache
import coil3.memory.MemoryCache as Coil3MemoryCache
import com.hitarashi.multibox.data.diagnostics.AdvancedPerformanceDiagnosticsController
import com.hitarashi.multibox.data.image.LocalArtworkCoil3Fetcher
import okio.Path.Companion.toOkioPath
import com.hitarashi.multibox.data.media.SongMetadataEditor
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.playlist.M3uSyncCoordinator
import com.hitarashi.multibox.data.repository.ArtistImageRepository
import com.hitarashi.multibox.di.MultiboxKoinWorkerFactory
import com.hitarashi.multibox.di.androidAppKoinModule
import com.hitarashi.multibox.di.wireAndroidKoinGateways
import com.hitarashi.multibox.presentation.viewmodel.LibraryStateHolder
import com.hitarashi.multibox.presentation.viewmodel.ThemeStateHolder
import com.hitarashi.multibox.shared.di.sharedFoundationModules
import com.hitarashi.multibox.utils.AlbumArtCacheManager
import com.hitarashi.multibox.utils.FolderArtworkSettingsCoordinator
import com.hitarashi.multibox.utils.AppLocaleManager
import com.hitarashi.multibox.utils.CrashHandler
import com.hitarashi.multibox.utils.MediaMetadataRetrieverPool
import com.hitarashi.multibox.utils.PhoneOrientationPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import timber.log.Timber

class MultiboxApplication : Application(), ImageLoaderFactory, SingletonImageLoader.Factory, Configuration.Provider, KoinComponent {

    private val imageLoader: ImageLoader by inject()
    private val localArtworkCoilFetcherFactory: com.hitarashi.multibox.data.image.LocalArtworkCoilFetcher.Factory by inject()
    private val themeStateHolder: ThemeStateHolder by inject()
    private val artistImageRepository: ArtistImageRepository by inject()
    private val libraryStateHolder: LibraryStateHolder by inject()
    private val userPreferencesRepository: UserPreferencesRepository by inject()
    private val folderArtworkSettingsCoordinator: FolderArtworkSettingsCoordinator by inject()
    private val syncManager: com.hitarashi.multibox.data.worker.SyncManager by inject()
    private val advancedPerformanceDiagnosticsController: AdvancedPerformanceDiagnosticsController by inject()
    private val m3uSyncCoordinator: M3uSyncCoordinator by inject()
    private val updateCheckScheduler: com.hitarashi.multibox.data.update.UpdateCheckScheduler by inject()
    private val songMetadataEditor: SongMetadataEditor by inject()
    private val telegramChannelNotificationCoordinator: com.hitarashi.multibox.data.telegram.TelegramChannelNotificationCoordinator by inject()

    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "multibox_music_channel"
    }

    private val appLifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            libraryStateHolder.restoreAfterTrimIfNeeded()
            m3uSyncCoordinator.onAppForeground()
            advancedPerformanceDiagnosticsController.onAppForeground()
            telegramChannelNotificationCoordinator.onAppForeground()
            startupScope.launch { songMetadataEditor.resumeInterruptedWriteBacks() }
        }

        override fun onResume(owner: LifecycleOwner) {
            startupScope.launch { folderArtworkSettingsCoordinator.reconcile() }
        }

        override fun onStop(owner: LifecycleOwner) {
            advancedPerformanceDiagnosticsController.onAppBackground()
            telegramChannelNotificationCoordinator.onAppBackground()
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(base))
    }

    override fun onCreate() {
        super.onCreate()

        val koinApp = GlobalContext.getOrNull()?.let { existing ->
            existing
        } ?: startKoin {
            allowOverride(true)
            modules(sharedFoundationModules() + androidAppKoinModule(this@MultiboxApplication))
        }.koin
        wireAndroidKoinGateways(koinApp, this@MultiboxApplication)

        if (BuildConfig.BUILD_TYPE != "benchmark") {
            CrashHandler.install(this)
        }

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(ReleaseTree())
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Multibox Music Playback",
                NotificationManager.IMPORTANCE_LOW
            )
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }

        ProcessLifecycleOwner.get().lifecycle.addObserver(appLifecycleObserver)

        registerActivityLifecycleCallbacks(PhoneOrientationPolicy)

        syncManager.start()

        m3uSyncCoordinator.start()

        updateCheckScheduler.start()

        telegramChannelNotificationCoordinator.start(startupScope)

        advancedPerformanceDiagnosticsController.start(startupScope)

        startupScope.launch {
            val savedLimit = runCatching {
                userPreferencesRepository.albumArtCacheLimitMbFlow.first()
            }.getOrNull()
            if (savedLimit != null) {
                AlbumArtCacheManager.configuredCacheLimitMb = savedLimit.toLong()
            }
        }

        startupScope.launch {
            userPreferencesRepository.useFolderAlbumArtFlow.collect {
                folderArtworkSettingsCoordinator.reconcile()
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return imageLoader.newBuilder()
            .components {
                add(localArtworkCoilFetcherFactory)
            }
            .build()
    }

    override fun newImageLoader(context: PlatformContext): coil3.ImageLoader {
        return coil3.ImageLoader.Builder(context)
            .components {
                add(LocalArtworkCoil3Fetcher.Factory())
            }
            .memoryCache {
                Coil3MemoryCache.Builder()
                    .maxSizeBytes(40L * 1024 * 1024)
                    .build()
            }
            .diskCache {
                Coil3DiskCache.Builder()
                    .directory(cacheDir.resolve("coil3_image_cache").toOkioPath())
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)

        imageLoader.memoryCache?.trimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            SingletonImageLoader.get(this).memoryCache?.clear()
        }

        if (
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            themeStateHolder.trimMemory(level)
        }

        if (
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            artistImageRepository.clearCache()
            MediaMetadataRetrieverPool.clear()
        }

        libraryStateHolder.trimMemory(level)

        if (
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        ) {
            imageLoader.memoryCache?.clear()
            SingletonImageLoader.get(this).memoryCache?.clear()
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(MultiboxKoinWorkerFactory(getKoin()))
            .build()

}
