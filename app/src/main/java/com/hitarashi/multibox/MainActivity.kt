package com.hitarashi.multibox

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.CallSuper
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.hitarashi.multibox.data.preferences.AppThemeMode
import com.hitarashi.multibox.data.preferences.InterfaceAppearance
import com.hitarashi.multibox.data.preferences.ThemePreferencesRepository
import com.hitarashi.multibox.data.preferences.ThemePreset
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.service.MusicService
import com.hitarashi.multibox.data.worker.SyncManager
import com.hitarashi.multibox.presentation.components.CrashReportDialog
import com.hitarashi.multibox.presentation.components.DacVolumeHud
import com.hitarashi.multibox.presentation.navigation.MainIntentCommand
import com.hitarashi.multibox.presentation.navigation.MainIntentRouter
import com.hitarashi.multibox.presentation.splash.MultiboxSplash
import com.hitarashi.multibox.presentation.viewmodel.MainViewModel
import com.hitarashi.multibox.presentation.viewmodel.AndroidPlaybackSessionCoordinator
import com.hitarashi.multibox.shared.MultiboxSharedRoot
import com.hitarashi.multibox.shared.ui.navigation.MultiboxDeepLinkBus
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import com.hitarashi.multibox.ui.theme.MultiboxTheme
import com.hitarashi.multibox.ui.theme.resolveAppWideNowPlayingColorSchemePair
import com.hitarashi.multibox.utils.AppLocaleManager
import com.hitarashi.multibox.utils.CrashHandler
import com.hitarashi.multibox.utils.CrashLogData
import com.hitarashi.multibox.utils.LogUtils
import com.hitarashi.multibox.utils.PhoneOrientationPolicy
import com.hitarashi.multibox.utils.shouldKeepScreenAwake
import com.hitarashi.multibox.utils.traceSection
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber

private const val SYSTEM_SPLASH_HANDOFF_MS = 150L

@androidx.annotation.OptIn(UnstableApi::class)
class MainActivity : ComponentActivity(), KoinComponent {

    private val playbackCoordinator: AndroidPlaybackSessionCoordinator by inject()
    private val mainViewModel: MainViewModel by inject()
    private val searchStateHolder: com.hitarashi.multibox.shared.presentation.viewmodel.SearchStateHolder by inject()
    private var isUIVisiblyReady = false
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private val userPreferencesRepository: UserPreferencesRepository by inject()
    private val themePreferencesRepository: ThemePreferencesRepository by inject()
    private val syncManager: SyncManager by inject()
    private val traktAuthCoordinator: com.hitarashi.multibox.data.video.TraktAuthCoordinator by inject()
    private val externalTrackerCoordinator: com.hitarashi.multibox.data.video.ExternalTrackerCoordinator by inject()
    private val telegramChannelNotificationCoordinator: com.hitarashi.multibox.data.telegram.TelegramChannelNotificationCoordinator by inject()
    private val appleCatalogRepository: com.hitarashi.multibox.data.applemusic.AppleCatalogRepository by inject()
    private val intentRouter: MainIntentRouter by inject()

    private val systemSplashGone = mutableStateOf(false)

    private val requestAllFilesAccessLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { _ ->
    }

    @CallSuper
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    @OptIn(ExperimentalPermissionsApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        LogUtils.d(this, "onCreate")
        val splashScreen = installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    combine(
                        userPreferencesRepository.keepScreenAwakeWhilePlayingFlow,
                        playbackCoordinator.stablePlayerState
                            .map { state -> state.isPlaying }
                            .distinctUntilChanged(),
                        ::shouldKeepScreenAwake,
                    ).distinctUntilChanged().collect { keepAwake ->
                        if (keepAwake) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                } finally {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        splashScreen.setKeepOnScreenCondition { false }

        val isBenchmarkMode = intent.getBooleanExtra("is_benchmark", false)

        // The animated splash plays on fresh launches only (not on recreation), and never
        // when the user has turned animations off or a benchmark is timing startup.
        val playAnimatedSplash = savedInstanceState == null &&
            !isBenchmarkMode &&
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        if (playAnimatedSplash) {
            // MultiboxSplash's first frame is the system splash's last one, so the system view
            // only needs a short fade to cover device-specific icon rendering differences.
            splashScreen.setOnExitAnimationListener { provider ->
                provider.view.animate()
                    .alpha(0f)
                    .setDuration(SYSTEM_SPLASH_HANDOFF_MS)
                    .withEndAction {
                        provider.remove()
                        systemSplashGone.value = true
                    }
                    .start()
            }
        }
        val shouldBenchmarkRebuildDatabase =
            isBenchmarkMode && intent.getBooleanExtra("benchmark_rebuild_database", false)
        Timber.tag("MultiboxBenchmark").i(
            "onCreate benchmark=$isBenchmarkMode rebuildDatabase=$shouldBenchmarkRebuildDatabase"
        )
        if (shouldBenchmarkRebuildDatabase) {
            lifecycleScope.launch {
                userPreferencesRepository.setInitialSetupDone(true)
                Timber.tag("MultiboxBenchmark").i("Enqueueing benchmark database rebuild")
                syncManager.rebuildDatabase()
                delay(1_500L)
                playbackCoordinator.prepareBenchmarkPlayerFromLibrary()
            }
        }

        setContent {
            val systemDarkTheme = isSystemInDarkTheme()
            val appThemeMode by themePreferencesRepository.appThemeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.FOLLOW_SYSTEM)
            val themePreset by themePreferencesRepository.themePresetFlow.collectAsStateWithLifecycle(initialValue = ThemePreset.DEFAULT)
            val interfaceAppearance by themePreferencesRepository.interfaceAppearanceFlow.collectAsStateWithLifecycle(initialValue = InterfaceAppearance())
            val useDarkTheme = when (appThemeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                else -> systemDarkTheme
            }
            val globalNowPlayingThemeEnabled by themePreferencesRepository
                .globalNowPlayingThemeEnabledFlow
                .collectAsStateWithLifecycle(initialValue = false)
            val activePlayerColorSchemePair by playbackCoordinator
                .activePlayerColorSchemePair
                .collectAsStateWithLifecycle()
            val themedAlbumArtUri by playbackCoordinator
                .currentThemedAlbumArtUri
                .collectAsStateWithLifecycle()
            val stablePlayerState by playbackCoordinator
                .stablePlayerState
                .collectAsStateWithLifecycle()
            val currentSongId = stablePlayerState.currentSong?.id
            val currentSongScheme = activePlayerColorSchemePair.takeIf {
                val artworkUri = stablePlayerState.currentSong?.albumArtUriString
                !artworkUri.isNullOrBlank() && artworkUri == themedAlbumArtUri
            }
            var lastValidNowPlayingSongId by remember { mutableStateOf<String?>(null) }
            var lastValidNowPlayingScheme by remember {
                mutableStateOf<com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair?>(null)
            }
            LaunchedEffect(currentSongId, currentSongScheme) {
                when {
                    currentSongId == null -> {
                        lastValidNowPlayingSongId = null
                        lastValidNowPlayingScheme = null
                    }
                    currentSongScheme != null -> {
                        lastValidNowPlayingSongId = currentSongId
                        lastValidNowPlayingScheme = currentSongScheme
                    }
                }
            }
            val appWideNowPlayingScheme = resolveAppWideNowPlayingColorSchemePair(
                enabled = globalNowPlayingThemeEnabled,
                currentSongId = currentSongId,
                isPlaying = stablePlayerState.isPlaying,
                currentSongScheme = currentSongScheme,
                lastValidSongId = lastValidNowPlayingSongId,
                lastValidScheme = lastValidNowPlayingScheme
            )
            val isSetupComplete by mainViewModel.isSetupComplete.collectAsStateWithLifecycle()
            
            var showCrashReportDialog by remember { mutableStateOf(false) }
            var crashLogData by remember { mutableStateOf<CrashLogData?>(null) }
            
            val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                listOf(
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.POST_NOTIFICATIONS
                )
            } else {
                listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            @OptIn(ExperimentalPermissionsApi::class)
            val permissionState = rememberMultiplePermissionsState(permissions = permissions)
            val permissionsValid = permissionState.allPermissionsGranted
            val showSetupScreen = remember(isSetupComplete, permissionsValid, isBenchmarkMode) {
                when {
                    isBenchmarkMode -> false
                    isSetupComplete == null -> null
                    else -> !isSetupComplete!! || !permissionsValid
                }
            }

            LaunchedEffect(showSetupScreen) {
                if (showSetupScreen == false) {
                     LogUtils.i(this, "Setup complete/skipped and permissions valid. Starting sync.")
                     mainViewModel.startSync()
                }
            }

            LaunchedEffect(Unit) {
                if (!isBenchmarkMode && CrashHandler.hasCrashLog()) {
                    crashLogData = CrashHandler.getCrashLog()
                    showCrashReportDialog = true
                }
            }

            LaunchedEffect(Unit) {
                mainViewModel.syncFailed.collect {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.sync_failed_toast),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            MultiboxTheme(
                darkTheme = useDarkTheme,
                colorSchemePairOverride = appWideNowPlayingScheme,
                themePreset = themePreset,
                interfaceAppearance = interfaceAppearance
            ) {
                var contentVisible by remember { mutableStateOf(false) }
                val contentAlpha by animateFloatAsState(
                    targetValue = if (contentVisible) 1f else 0f,
                    animationSpec = tween(600, easing = LinearOutSlowInEasing),
                    label = "AppContentAlpha"
                )

                LaunchedEffect(Unit) {
                    delay(100)
                    contentVisible = true
                }

                var showAnimatedSplash by remember { mutableStateOf(playAnimatedSplash) }

                Box(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = contentAlpha },
                        color = MaterialTheme.colorScheme.background
                    ) {
                        when {
                            showSetupScreen == null -> SetupGateLoadingScreen()
                            else -> MultiboxSharedRoot(useAmbientColorScheme = true)
                        }

                        if (showCrashReportDialog && crashLogData != null) {
                            CrashReportDialog(
                                crashLog = crashLogData!!,
                                onDismiss = {
                                    CrashHandler.clearCrashLog()
                                    crashLogData = null
                                    showCrashReportDialog = false
                                }
                            )
                        }
                    }

                    if (showAnimatedSplash) {
                        MultiboxSplash(
                            systemSplashGone = systemSplashGone.value,
                            onFinished = { showAnimatedSplash = false }
                        )
                    }

                    DacVolumeHud(
                        usbDacManager = playbackCoordinator.usbDirectDacManager,
                        activePlayerColorSchemePair = playbackCoordinator.activePlayerColorSchemePair
                    )
                }
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val command = intentRouter.routeIntent(intent) ?: return
        when (command) {
            MainIntentCommand.ShuffleAll -> {
                Timber.tag("TileDebug").d("handleIntent: ACTION_SHUFFLE_ALL received")
                playbackCoordinator.triggerShuffleAllFromTile()
                intent?.action = null
            }
            is MainIntentCommand.OpenPlaylist -> {
                MultiboxDeepLinkBus.emit(
                    MultiboxDeepLinkBus.Command.Navigate(MultiboxNavKey.PlaylistDetail(command.playlistId))
                )
                intent?.action = null
            }
            MainIntentCommand.OpenUpdates -> {
                MultiboxDeepLinkBus.emit(
                    MultiboxDeepLinkBus.Command.Navigate(MultiboxNavKey.Updates)
                )
                intent?.action = null
            }
            is MainIntentCommand.OpenDeepLink -> {
                mapLegacyRouteToNavKey(command.route)?.let { key ->
                    MultiboxDeepLinkBus.emit(MultiboxDeepLinkBus.Command.Navigate(key))
                }
                intent?.action = null
            }
            MainIntentCommand.ShowPlayer -> {
                playbackCoordinator.showPlayer()
                MultiboxDeepLinkBus.emit(MultiboxDeepLinkBus.Command.ExpandPlayer)
            }
            is MainIntentCommand.HandleViewUri -> {
                val uri = command.uri
                val uriStr = uri.toString()
                val trackerProvider = externalTrackerCoordinator.providerForRedirectUri(uriStr)
                when {
                    traktAuthCoordinator.isTraktRedirectUri(uriStr) ->
                        traktAuthCoordinator.handleOAuthCallback(uriStr)
                    trackerProvider != null ->
                        externalTrackerCoordinator.handleOAuthCallback(trackerProvider, uriStr)
                    com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkParser.isAppleMusicUrl(uriStr) -> {
                        lifecycleScope.launch {
                            userPreferencesRepository.setActiveExperience(
                                com.hitarashi.multibox.data.preferences.AppExperience.MUSIC
                            )
                            val target = com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkParser.parse(uriStr)
                            val key: MultiboxNavKey? = when (target) {
                                is com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget.Song -> {
                                    val albumId = target.albumId ?: appleCatalogRepository.resolveAlbumIdForTrack(target.trackId)
                                    if (!albumId.isNullOrBlank()) {
                                        MultiboxNavKey.AlbumDetail(
                                            albumId = com.hitarashi.multibox.data.applemusic.AppleCatalogRepository.APPLE_ROUTE_PREFIX + albumId,
                                            highlightTrackId = target.trackId
                                        )
                                    } else {
                                        MultiboxNavKey.AppleLinkFallback(
                                            url = target.rawUrl,
                                            reason = "Could not locate parent album on Apple Music."
                                        )
                                    }
                                }
                                is com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget.Album -> MultiboxNavKey.AlbumDetail(
                                    albumId = com.hitarashi.multibox.data.applemusic.AppleCatalogRepository.APPLE_ROUTE_PREFIX + target.albumId,
                                    highlightTrackId = target.highlightTrackId
                                )
                                is com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget.Artist -> MultiboxNavKey.ArtistDetail(
                                    artistId = com.hitarashi.multibox.data.applemusic.AppleCatalogRepository.APPLE_ROUTE_PREFIX + target.artistId
                                )
                                is com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget.Playlist -> MultiboxNavKey.ApplePlaylistDetail(
                                    playlistId = target.playlistId,
                                    storefront = target.storefront
                                )
                                is com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget.Curator -> MultiboxNavKey.AppleCuratorDetail(
                                    curatorId = target.curatorId,
                                    storefront = target.storefront
                                )
                                is com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget.Station -> MultiboxNavKey.AppleStationDetail(
                                    stationId = target.stationId,
                                    storefront = target.storefront
                                )
                                is com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget.Charts -> MultiboxNavKey.AppleCharts(
                                    genreId = target.genreId,
                                    classical = target.isClassical,
                                    storefront = target.storefront
                                )
                                is com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget.Search -> {
                                    if (target.query.isNotBlank()) {
                                        searchStateHolder.performSearch(target.query)
                                    }
                                    MultiboxNavKey.Search
                                }
                                is com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget.Unsupported -> MultiboxNavKey.AppleLinkFallback(
                                    url = target.rawUrl,
                                    reason = target.reason
                                )
                                null -> null
                            }
                            if (key != null) {
                                MultiboxDeepLinkBus.emit(MultiboxDeepLinkBus.Command.Navigate(key))
                            }
                        }
                    }
                    else -> {
                        if (intent != null) persistUriPermissionIfNeeded(intent, uri)
                        playbackCoordinator.playExternalUri(uri)
                    }
                }
                if (intent != null) clearExternalIntentPayload(intent)
            }
            is MainIntentCommand.PlaySharedAudio -> {
                if (intent != null) persistUriPermissionIfNeeded(intent, command.uri)
                playbackCoordinator.playExternalUri(command.uri)
                if (intent != null) clearExternalIntentPayload(intent)
            }
            is MainIntentCommand.PlaySongFromWidget -> {
                playbackCoordinator.playSongById(command.songId, showPlayerSheet = command.showPlayer)
                intent?.action = null
            }
        }
    }

    private fun persistUriPermissionIfNeeded(intent: Intent, uri: android.net.Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            val hasPersistablePermission = intent.flags and android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0
            if (hasPersistablePermission) {
                val takeFlags = intent.flags and (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                if (takeFlags != 0) {
                    try {
                        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (securityException: SecurityException) {
                        Timber.tag("MainActivity").w(securityException, "Unable to persist URI permission for $uri")
                    } catch (illegalArgumentException: IllegalArgumentException) {
                        Timber.tag("MainActivity").w(illegalArgumentException, "Persistable URI permission not granted for $uri")
                    }
                }
            }
        }
    }

    private fun clearExternalIntentPayload(intent: Intent) {
        intent.data = null
        intent.clipData = null
        intent.removeExtra(android.content.Intent.EXTRA_STREAM)
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun SetupGateLoadingScreen() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularWavyProgressIndicator()
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.setup_gate_preparing),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onStart() {
        super.onStart()
        LogUtils.d(this, "onStart")
        playbackCoordinator.onMainActivityStart()

        if (intent.getBooleanExtra("is_benchmark", false)) {
        }

        val sessionToken = SessionToken(this, ComponentName(this, MusicService::class.java))
        mediaControllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        mediaControllerFuture?.addListener({
        }, MoreExecutors.directExecutor())
    }

    override fun onStop() {
        super.onStop()
        LogUtils.d(this, "onStop")
        mediaControllerFuture?.let {
            MediaController.releaseFuture(it)
        }
    }

    override fun onResume() {
        super.onResume()
    }

    // configChanges keeps this activity alive across fold/unfold, so re-check the phone lock here.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        PhoneOrientationPolicy.apply(this)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val dacManager = playbackCoordinator.usbDirectDacManager
            if (dacManager.isExclusiveActive) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_VOLUME_UP -> {
                        dacManager.adjustVolume(2)
                        return true
                    }
                    KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        dacManager.adjustVolume(-2)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun mapLegacyRouteToNavKey(route: String): MultiboxNavKey? = when {
        route.startsWith("album_detail/") -> MultiboxNavKey.AlbumDetail(route.removePrefix("album_detail/"))
        route.startsWith("artist_detail/") -> MultiboxNavKey.ArtistDetail(route.removePrefix("artist_detail/"))
        route.startsWith("playlist_detail/") -> MultiboxNavKey.PlaylistDetail(route.removePrefix("playlist_detail/"))
        route.startsWith("genre_detail/") -> MultiboxNavKey.GenreDetail(route.removePrefix("genre_detail/"))
        route == "updates" -> MultiboxNavKey.Updates
        route == "settings" -> MultiboxNavKey.Settings
        else -> null
    }

}
