@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3AdaptiveApi::class
)

package com.hitarashi.multibox.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.AppThemeMode
import com.hitarashi.multibox.data.preferences.NavBarStyle
import com.hitarashi.multibox.data.preferences.ThemePreferencesRepository
import com.hitarashi.multibox.data.preferences.ThemePreset
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.preferences.sanitizeNavBarCornerRadius
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupPermissionsGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.DismissUndoBar
import com.hitarashi.multibox.shared.ui.components.MultiboxLoadingView
import com.hitarashi.multibox.shared.ui.components.MultiboxNavDestination
import com.hitarashi.multibox.shared.ui.components.PlayerInternalNavigationBar
import com.hitarashi.multibox.shared.ui.components.calculatePlayerSheetCollapsedTargetY
import com.hitarashi.multibox.shared.ui.components.player.DacVolumeHud
import com.hitarashi.multibox.shared.ui.components.player.MiniPlayerBottomSpacer
import com.hitarashi.multibox.shared.ui.components.player.UnifiedPlayerSheet
import com.hitarashi.multibox.shared.ui.components.resolveNavBarOccupiedHeight
import com.hitarashi.multibox.shared.ui.components.resolveNavBarSurfaceHeight
import com.hitarashi.multibox.shared.ui.components.sanitizeNavigationBarBottomInset
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.navigation.MultiboxDeepLinkBus
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import com.hitarashi.multibox.shared.ui.navigation.launchTabToNavKey
import com.hitarashi.multibox.shared.ui.navigation.rootNavKey
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.presentation.recap.RecapScreen
import com.hitarashi.multibox.shared.ui.screens.accounts.AccountsScreen
import com.hitarashi.multibox.shared.ui.screens.music.AlbumDetailScreen
import com.hitarashi.multibox.shared.ui.screens.music.AppleChartsScreen
import com.hitarashi.multibox.shared.ui.screens.music.AppleCuratorDetailScreen
import com.hitarashi.multibox.shared.ui.screens.music.AppleLinkFallbackScreen
import com.hitarashi.multibox.shared.ui.screens.music.ApplePlaylistDetailScreen
import com.hitarashi.multibox.shared.ui.screens.music.AppleStationDetailScreen
import com.hitarashi.multibox.shared.ui.screens.music.ArtistDetailScreen
import com.hitarashi.multibox.shared.ui.screens.music.DailyMixScreen
import com.hitarashi.multibox.shared.ui.screens.music.GenreDetailScreen
import com.hitarashi.multibox.shared.ui.screens.music.HomeScreen
import com.hitarashi.multibox.shared.ui.screens.music.LibraryScreen
import com.hitarashi.multibox.shared.ui.screens.music.PlaylistDetailScreen
import com.hitarashi.multibox.shared.ui.screens.music.RecentlyPlayedScreen
import com.hitarashi.multibox.shared.ui.screens.readings.ReadingDetailScreen
import com.hitarashi.multibox.shared.ui.screens.readings.ReadingReaderScreen
import com.hitarashi.multibox.shared.ui.screens.readings.ReadingsHomeScreen
import com.hitarashi.multibox.shared.ui.screens.readings.ReadingsLibraryScreen
import com.hitarashi.multibox.shared.ui.screens.readings.ReadingsSearchScreen
import com.hitarashi.multibox.shared.ui.screens.search.SearchScreen
import com.hitarashi.multibox.shared.ui.screens.settings.AboutScreen
import com.hitarashi.multibox.shared.ui.screens.settings.ArtistSettingsScreen
import com.hitarashi.multibox.shared.ui.screens.settings.DelimiterConfigScreen
import com.hitarashi.multibox.shared.ui.screens.settings.DeviceCapabilitiesScreen
import com.hitarashi.multibox.shared.ui.screens.settings.EasterEggScreen
import com.hitarashi.multibox.shared.ui.screens.settings.ExcludedDirectoriesScreen
import com.hitarashi.multibox.shared.ui.screens.settings.ExperimentalSettingsScreen
import com.hitarashi.multibox.shared.ui.screens.settings.LicensesScreen
import com.hitarashi.multibox.shared.ui.screens.settings.LyricsSettingsScreen
import com.hitarashi.multibox.shared.ui.screens.settings.NavBarCornerRadiusScreen
import com.hitarashi.multibox.shared.ui.screens.settings.PaletteStyleSettingsScreen
import com.hitarashi.multibox.shared.ui.screens.settings.SettingsCategory
import com.hitarashi.multibox.shared.ui.screens.settings.SettingsCategoryScreen
import com.hitarashi.multibox.shared.ui.screens.settings.SettingsScreen
import com.hitarashi.multibox.shared.ui.screens.settings.UpdatesScreen
import com.hitarashi.multibox.shared.ui.screens.settings.WordDelimiterConfigScreen
import com.hitarashi.multibox.shared.ui.screens.setup.SetupScreen
import com.hitarashi.multibox.shared.ui.screens.telegram.TelegramCatalogScreen
import com.hitarashi.multibox.shared.ui.screens.tools.AudioBookmarkFolderScreen
import com.hitarashi.multibox.shared.ui.screens.tools.AudioBookmarksScreen
import com.hitarashi.multibox.shared.ui.screens.tools.DuplicateSongsScreen
import com.hitarashi.multibox.shared.ui.screens.tools.EditTransitionScreen
import com.hitarashi.multibox.shared.ui.screens.tools.EqualizerScreen
import com.hitarashi.multibox.shared.ui.screens.tools.MashupScreen
import com.hitarashi.multibox.shared.ui.screens.tools.StatsScreen
import com.hitarashi.multibox.shared.ui.screens.video.PersonDetailScreen
import com.hitarashi.multibox.shared.ui.screens.video.VideoDetailScreen
import com.hitarashi.multibox.shared.ui.screens.video.VideoEpisodeDetailScreen
import com.hitarashi.multibox.shared.ui.screens.video.VideoPlayerScreen
import com.hitarashi.multibox.shared.ui.screens.video.VideoSeasonDetailScreen
import com.hitarashi.multibox.shared.ui.screens.video.WatchCollectionScreen
import com.hitarashi.multibox.shared.ui.screens.video.WatchHomeScreen
import com.hitarashi.multibox.shared.ui.screens.video.WatchLibraryScreen
import com.hitarashi.multibox.shared.ui.screens.video.WatchSearchScreen
import com.hitarashi.multibox.shared.ui.shapes.NavBarShapeCache
import com.hitarashi.multibox.shared.ui.theme.LocalShowScrollbar
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.MultiboxExpressiveTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.search
import multibox.shared.generated.resources.tab_home
import multibox.shared.generated.resources.tab_library
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private data class DismissUndoBarSlice(
    val isVisible: Boolean = false,
    val durationMillis: Long = 4000L
)

@Composable
fun MultiboxSharedRoot(
    useAmbientColorScheme: Boolean = false
) {
    val userPreferencesRepository: UserPreferencesRepository = koinInject()
    val themePreferencesRepository: ThemePreferencesRepository = koinInject()
    val setupPermissionsGateway: SetupPermissionsGateway = koinInject()
    val themeMode by themePreferencesRepository.appThemeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.DARK)
    val themePreset by themePreferencesRepository.themePresetFlow.collectAsStateWithLifecycle(initialValue = ThemePreset.DEFAULT)
    val darkTheme = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        else -> isSystemInDarkTheme()
    }
    val isAmoledTheme = themePreset == ThemePreset.AMOLED

    var startKey by remember { mutableStateOf<MultiboxNavKey?>(null) }

    LaunchedEffect(Unit) {
        val setupDone = userPreferencesRepository.initialSetupDoneFlow.first()
        val permissions = setupPermissionsGateway.checkPermissions()
        val permissionsGranted = permissions.mediaPermissionGranted &&
            (!permissions.requiresNotificationPermission || permissions.notificationsPermissionGranted)
        if (!setupDone || !permissionsGranted) {
            startKey = MultiboxNavKey.Setup
        } else {
            val exp = userPreferencesRepository.activeExperienceFlow.first()
            startKey = when (exp) {
                AppExperience.MUSIC -> userPreferencesRepository.launchTabFlow.first().launchTabToNavKey()
                AppExperience.MOVIES, AppExperience.SHOWS, AppExperience.ANIME -> MultiboxNavKey.WatchHome
                AppExperience.READINGS -> MultiboxNavKey.ReadingsHome
            }
        }
    }

    MultiboxExpressiveTheme(
        darkTheme = darkTheme,
        isAmoledTheme = isAmoledTheme,
        useAmbientColorScheme = useAmbientColorScheme
    ) {
        val initial = startKey
        if (initial == null) {
            MultiboxLoadingView(label = "Starting Multibox…")
        } else {
            MultiboxMainContainer(
                initialKey = initial,
                userPreferencesRepository = userPreferencesRepository
            )
        }
    }
}

@Composable
private fun MultiboxMainContainer(
    initialKey: MultiboxNavKey,
    userPreferencesRepository: UserPreferencesRepository
) {
    val playerViewModel: SharedPlayerViewModel = koinViewModel()
    val activeExperience by userPreferencesRepository.activeExperienceFlow.collectAsStateWithLifecycle(initialValue = AppExperience.MUSIC)
    val showScrollbar by userPreferencesRepository.showScrollbarFlow.collectAsStateWithLifecycle(initialValue = true)
    val navBarStyle by playerViewModel.navBarStyle.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val navBarCornerRadiusRaw by playerViewModel.navBarCornerRadius.collectAsStateWithLifecycle()
    val navBarCornerRadius = sanitizeNavBarCornerRadius(navBarCornerRadiusRaw)
    val playerConfig by playerViewModel.playerConfigSlice.collectAsStateWithLifecycle()
    val useSmoothCorners = playerConfig.useSmoothCorners
    val isMiniPlayerDismissing by playerViewModel.isMiniPlayerDismissing.collectAsStateWithLifecycle()

    val backStack = remember(initialKey) { mutableStateListOf<NavKey>(initialKey) }
    val sceneStrategy = rememberListDetailSceneStrategy<NavKey>()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(playerViewModel) {
        playerViewModel.toastEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    fun navigate(key: MultiboxNavKey) {
        if (backStack.lastOrNull() != key) {
            backStack.add(key)
        }
    }

    fun switchRoot(key: MultiboxNavKey) {
        backStack.clear()
        backStack.add(key)
    }

    fun popBack() {
        if (backStack.size > 1) {
            backStack.removeLast()
        }
    }

    fun switchExperience(experience: AppExperience) {
        scope.launch {
            userPreferencesRepository.setActiveExperience(experience)
        }
        switchRoot(experience.rootNavKey())
    }

    LaunchedEffect(Unit) {
        MultiboxDeepLinkBus.commands.collect { cmd ->
            when (cmd) {
                is MultiboxDeepLinkBus.Command.Navigate -> {
                    playerViewModel.collapsePlayerSheet()
                    navigate(cmd.key)
                }
                MultiboxDeepLinkBus.Command.ExpandPlayer -> {
                    playerViewModel.expandPlayerSheet()
                }
            }
        }
    }

    val currentKey = backStack.lastOrNull()
    val homeRootKey = activeExperience.rootNavKey()
    PlatformBackHandler(
        enabled = backStack.size == 1 &&
            currentKey != null &&
            currentKey != homeRootKey &&
            currentKey != MultiboxNavKey.Setup
    ) {
        switchRoot(homeRootKey)
    }
    val isPrimaryDestination = currentKey is MultiboxNavKey.Home ||
        currentKey is MultiboxNavKey.Search ||
        currentKey is MultiboxNavKey.Library ||
        currentKey is MultiboxNavKey.WatchHome ||
        currentKey is MultiboxNavKey.WatchSearch ||
        currentKey is MultiboxNavKey.WatchLibrary ||
        currentKey is MultiboxNavKey.ReadingsHome ||
        currentKey is MultiboxNavKey.ReadingsSearch ||
        currentKey is MultiboxNavKey.ReadingsLibrary
    val shouldHideNavigationBar = !isPrimaryDestination

    val homeLabel = stringResource(Res.string.tab_home)
    val searchLabel = stringResource(Res.string.search)
    val libraryLabel = stringResource(Res.string.tab_library)
    val navDestinations = remember(activeExperience, homeLabel, searchLabel, libraryLabel) {
        when (activeExperience) {
            AppExperience.MUSIC -> listOf(
                MultiboxNavDestination("home", homeLabel, MaterialSymbols.Home),
                MultiboxNavDestination("search", searchLabel, MaterialSymbols.Search),
                MultiboxNavDestination("library", libraryLabel, MaterialSymbols.LibraryMusic)
            )
            AppExperience.MOVIES, AppExperience.SHOWS, AppExperience.ANIME -> listOf(
                MultiboxNavDestination("watch_home", homeLabel, MaterialSymbols.Home),
                MultiboxNavDestination("watch_search", searchLabel, MaterialSymbols.Search),
                MultiboxNavDestination("watch_library", libraryLabel, MaterialSymbols.VideoLibrary)
            )
            AppExperience.READINGS -> listOf(
                MultiboxNavDestination("readings_home", homeLabel, MaterialSymbols.Home),
                MultiboxNavDestination("readings_search", searchLabel, MaterialSymbols.Search),
                MultiboxNavDestination("readings_library", libraryLabel, MaterialSymbols.MenuBook)
            )
        }
    }

    val searchDestId = when (activeExperience) {
        AppExperience.MUSIC -> "search"
        AppExperience.MOVIES, AppExperience.SHOWS, AppExperience.ANIME -> "watch_search"
        AppExperience.READINGS -> "readings_search"
    }

    val selectedDestId = when (currentKey) {
        is MultiboxNavKey.Home -> "home"
        is MultiboxNavKey.Search -> "search"
        is MultiboxNavKey.Library -> "library"
        is MultiboxNavKey.WatchHome -> "watch_home"
        is MultiboxNavKey.WatchSearch -> "watch_search"
        is MultiboxNavKey.WatchLibrary -> "watch_library"
        is MultiboxNavKey.ReadingsHome -> "readings_home"
        is MultiboxNavKey.ReadingsSearch -> "readings_search"
        is MultiboxNavKey.ReadingsLibrary -> "readings_library"
        else -> null
    }

    val onSelectDestination: (String) -> Unit = { destId ->
        when (destId) {
            "home" -> switchRoot(MultiboxNavKey.Home)
            "search" -> switchRoot(MultiboxNavKey.Search)
            "library" -> switchRoot(MultiboxNavKey.Library)
            "watch_home" -> switchRoot(MultiboxNavKey.WatchHome)
            "watch_search" -> switchRoot(MultiboxNavKey.WatchSearch)
            "watch_library" -> switchRoot(MultiboxNavKey.WatchLibrary)
            "readings_home" -> switchRoot(MultiboxNavKey.ReadingsHome)
            "readings_search" -> switchRoot(MultiboxNavKey.ReadingsSearch())
            "readings_library" -> switchRoot(MultiboxNavKey.ReadingsLibrary)
        }
    }

    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val useNavigationRail = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)

    val systemNavBarInset = sanitizeNavigationBarBottomInset(
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    )
    val horizontalPadding = if (navBarStyle == NavBarStyle.DEFAULT) {
        if (systemNavBarInset > 30.dp) 14.dp else systemNavBarInset
    } else {
        0.dp
    }
    val bottomBarPadding by animateDpAsState(
        targetValue = if (navBarStyle == NavBarStyle.FULL_WIDTH) 0.dp else systemNavBarInset,
        animationSpec = tween(400),
        label = "BottomBarPadding"
    )
    val navBarHeight = resolveNavBarSurfaceHeight(navBarStyle, systemNavBarInset, navBarCompactMode)
    val navBarOccupiedHeight by remember(systemNavBarInset, navBarCompactMode, useNavigationRail) {
        derivedStateOf {
            resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
        }
    }
    val navBarVisibilityProgressState = animateFloatAsState(
        targetValue = if (shouldHideNavigationBar) 0f else 1f,
        animationSpec = tween(durationMillis = 220, easing = LinearOutSlowInEasing),
        label = "NavBarVisibilityProgress"
    )
    val navBarVisibilityProgress by navBarVisibilityProgressState
    val visibleNavBarOccupiedHeight by remember(navBarOccupiedHeight, navBarVisibilityProgress) {
        derivedStateOf { navBarOccupiedHeight * navBarVisibilityProgress }
    }
    val miniPlayerBottomMargin by remember(systemNavBarInset, visibleNavBarOccupiedHeight, useNavigationRail) {
        derivedStateOf {
            if (useNavigationRail) {
                systemNavBarInset
            } else if (visibleNavBarOccupiedHeight > systemNavBarInset) {
                visibleNavBarOccupiedHeight
            } else {
                systemNavBarInset
            }
        }
    }
    val shouldRenderNavigationBar by remember(shouldHideNavigationBar, navBarVisibilityProgress) {
        derivedStateOf {
            !shouldHideNavigationBar || navBarVisibilityProgress > 0.01f
        }
    }
    val isNavBarEffectivelyHidden by remember(shouldHideNavigationBar, navBarVisibilityProgress, useNavigationRail) {
        derivedStateOf {
            useNavigationRail || (shouldHideNavigationBar && navBarVisibilityProgress <= 0.01f)
        }
    }

    val navDisplayContent: @Composable (PaddingValues) -> Unit = { scaffoldPadding ->
        NavDisplay(
            backStack = backStack,
            onBack = { popBack() },
            sceneStrategies = listOf(sceneStrategy),
            entryProvider = entryProvider {
                entry<MultiboxNavKey.Setup> {
                    SetupScreen(
                        onSetupComplete = {
                            scope.launch {
                                val exp = userPreferencesRepository.activeExperienceFlow.first()
                                val targetKey = when (exp) {
                                    AppExperience.MUSIC -> userPreferencesRepository.launchTabFlow.first().launchTabToNavKey()
                                    AppExperience.MOVIES, AppExperience.SHOWS, AppExperience.ANIME -> MultiboxNavKey.WatchHome
                                    AppExperience.READINGS -> MultiboxNavKey.ReadingsHome
                                }
                                switchRoot(targetKey)
                            }
                        }
                    )
                }

                // Music Experience
                entry<MultiboxNavKey.Home>(
                    metadata = ListDetailSceneStrategy.listPane()
                ) {
                    HomeScreen(
                        paddingValuesParent = scaffoldPadding,
                        playerViewModel = playerViewModel,
                        onSwitchExperience = ::switchExperience,
                        onOpenAlbum = { navigate(MultiboxNavKey.AlbumDetail(it)) },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) },
                        onOpenDailyMix = { navigate(MultiboxNavKey.DailyMix) },
                        onOpenRecentlyPlayed = { navigate(MultiboxNavKey.RecentlyPlayed) },
                        onOpenLibrary = { switchRoot(MultiboxNavKey.Library) },
                        onOpenStats = { navigate(MultiboxNavKey.Stats) },
                        onOpenRecap = { navigate(MultiboxNavKey.Recap(it)) },
                        onOpenDjSpace = { navigate(MultiboxNavKey.DjSpace) },
                        onOpenAppleCharts = { genreId, classical ->
                            navigate(MultiboxNavKey.AppleCharts(genreId = genreId, classical = classical))
                        },
                        onOpenApplePlaylist = { playlistId, storefront ->
                            navigate(MultiboxNavKey.ApplePlaylistDetail(playlistId = playlistId, storefront = storefront))
                        },
                        onOpenSettings = { navigate(MultiboxNavKey.Settings) }
                    )
                }
                entry<MultiboxNavKey.Search>(
                    metadata = ListDetailSceneStrategy.listPane()
                ) {
                    SearchScreen(
                        paddingValuesParent = scaffoldPadding,
                        playerViewModel = playerViewModel,
                        onOpenAlbum = { albumId, highlightTrackId ->
                            navigate(MultiboxNavKey.AlbumDetail(albumId, highlightTrackId))
                        },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenPlaylist = { navigate(MultiboxNavKey.PlaylistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) },
                        onOpenApplePlaylist = { playlistId, storefront ->
                            navigate(MultiboxNavKey.ApplePlaylistDetail(playlistId = playlistId, storefront = storefront))
                        },
                        onOpenAppleCharts = { genreId, classical ->
                            navigate(MultiboxNavKey.AppleCharts(genreId = genreId, classical = classical))
                        },
                        onOpenSettings = { navigate(MultiboxNavKey.Settings) }
                    )
                }
                entry<MultiboxNavKey.Library>(
                    metadata = ListDetailSceneStrategy.listPane()
                ) {
                    LibraryScreen(
                        playerViewModel = playerViewModel,
                        onOpenAlbum = { navigate(MultiboxNavKey.AlbumDetail(it)) },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenPlaylist = { navigate(MultiboxNavKey.PlaylistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) },
                        onOpenAudioBookmarks = { navigate(MultiboxNavKey.AudioBookmarks) },
                        onOpenSettings = { navigate(MultiboxNavKey.Settings) }
                    )
                }
                entry<MultiboxNavKey.AlbumDetail>(
                    metadata = ListDetailSceneStrategy.detailPane()
                ) { key ->
                    AlbumDetailScreen(
                        albumId = key.albumId,
                        playerViewModel = playerViewModel,
                        onBack = ::popBack,
                        onOpenAlbum = { albumId -> navigate(MultiboxNavKey.AlbumDetail(albumId)) },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.ArtistDetail>(
                    metadata = ListDetailSceneStrategy.detailPane()
                ) { key ->
                    ArtistDetailScreen(
                        artistId = key.artistId,
                        playerViewModel = playerViewModel,
                        onBack = ::popBack,
                        onOpenAlbum = { albumId, highlightTrackId ->
                            navigate(MultiboxNavKey.AlbumDetail(albumId, highlightTrackId))
                        },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.GenreDetail>(
                    metadata = ListDetailSceneStrategy.detailPane()
                ) { key ->
                    GenreDetailScreen(
                        genreId = key.genreId,
                        playerViewModel = playerViewModel,
                        onBack = ::popBack,
                        onOpenAlbum = { navigate(MultiboxNavKey.AlbumDetail(it)) },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.PlaylistDetail>(
                    metadata = ListDetailSceneStrategy.detailPane()
                ) { key ->
                    PlaylistDetailScreen(
                        playlistId = key.playlistId,
                        playerViewModel = playerViewModel,
                        onBack = ::popBack,
                        onOpenAlbum = { albumId, highlightTrackId ->
                            navigate(MultiboxNavKey.AlbumDetail(albumId, highlightTrackId))
                        },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) },
                        onEditTransition = { navigate(MultiboxNavKey.EditTransition(it)) }
                    )
                }
                entry<MultiboxNavKey.DailyMix> {
                    DailyMixScreen(
                        playerViewModel = playerViewModel,
                        onBack = ::popBack,
                        onOpenAlbum = { navigate(MultiboxNavKey.AlbumDetail(it)) },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.RecentlyPlayed> {
                    RecentlyPlayedScreen(
                        playerViewModel = playerViewModel,
                        onBack = ::popBack,
                        onOpenAlbum = { navigate(MultiboxNavKey.AlbumDetail(it)) },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.AppleCharts> { key ->
                    AppleChartsScreen(
                        genreId = key.genreId,
                        classical = key.classical,
                        storefront = key.storefront,
                        playerViewModel = playerViewModel,
                        onOpenAlbum = { albumId, highlightTrackId ->
                            navigate(MultiboxNavKey.AlbumDetail(albumId, highlightTrackId))
                        },
                        onOpenPlaylist = { pid, sf ->
                            navigate(MultiboxNavKey.ApplePlaylistDetail(playlistId = pid, storefront = sf))
                        },
                        onBack = ::popBack
                    )
                }
                entry<MultiboxNavKey.ApplePlaylistDetail> { key ->
                    ApplePlaylistDetailScreen(
                        playlistId = key.playlistId,
                        storefront = key.storefront,
                        playerViewModel = playerViewModel,
                        onBack = ::popBack,
                        onOpenAlbum = { albumId, highlightTrackId ->
                            navigate(MultiboxNavKey.AlbumDetail(albumId, highlightTrackId))
                        },
                        onOpenCurator = { curatorId, sf ->
                            navigate(MultiboxNavKey.AppleCuratorDetail(curatorId = curatorId, storefront = sf))
                        },
                        onOpenLocalPlaylist = { navigate(MultiboxNavKey.PlaylistDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.AppleCuratorDetail> { key ->
                    AppleCuratorDetailScreen(
                        curatorId = key.curatorId,
                        storefront = key.storefront,
                        onBack = ::popBack,
                        onOpenPlaylist = { pid, sf ->
                            navigate(MultiboxNavKey.ApplePlaylistDetail(playlistId = pid, storefront = sf))
                        }
                    )
                }
                entry<MultiboxNavKey.AppleStationDetail> { key ->
                    AppleStationDetailScreen(
                        stationId = key.stationId,
                        storefront = key.storefront,
                        onBack = ::popBack
                    )
                }
                entry<MultiboxNavKey.AppleLinkFallback> { key ->
                    AppleLinkFallbackScreen(
                        url = key.url,
                        reason = key.reason,
                        onBack = ::popBack
                    )
                }

                // Video Experience
                entry<MultiboxNavKey.WatchHome>(
                    metadata = ListDetailSceneStrategy.listPane()
                ) {
                    WatchHomeScreen(
                        paddingValuesParent = scaffoldPadding,
                        onSwitchExperience = ::switchExperience,
                        onOpenAccounts = { navigate(MultiboxNavKey.Accounts()) },
                        onOpenSettings = { navigate(MultiboxNavKey.Settings) },
                        onOpenTelegramCatalog = { navigate(MultiboxNavKey.TelegramCatalog) },
                        onOpenCollection = { k, v, title -> navigate(MultiboxNavKey.WatchCollection(k, v, title)) },
                        onOpenTitleDetail = { navigate(MultiboxNavKey.VideoDetail(it)) },
                        onPlayEpisode = { t, e -> navigate(MultiboxNavKey.VideoPlayer(t, e)) }
                    )
                }
                entry<MultiboxNavKey.WatchSearch>(
                    metadata = ListDetailSceneStrategy.listPane()
                ) {
                    WatchSearchScreen(
                        paddingValuesParent = scaffoldPadding,
                        onOpenTitleDetail = { navigate(MultiboxNavKey.VideoDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.WatchLibrary>(
                    metadata = ListDetailSceneStrategy.listPane()
                ) {
                    WatchLibraryScreen(
                        paddingValuesParent = scaffoldPadding,
                        onOpenTitleDetail = { navigate(MultiboxNavKey.VideoDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.WatchCollection> { key ->
                    WatchCollectionScreen(
                        collectionKind = key.collectionKind,
                        collectionValue = key.collectionValue,
                        collectionTitle = key.collectionTitle,
                        onBackClick = ::popBack,
                        onOpenTitleDetail = { navigate(MultiboxNavKey.VideoDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.VideoDetail>(
                    metadata = ListDetailSceneStrategy.detailPane()
                ) { key ->
                    VideoDetailScreen(
                        titleKey = key.titleKey,
                        highlightEpisodeKey = key.highlightEpisodeKey,
                        onBackClick = ::popBack,
                        onPlayEpisode = { t, e -> navigate(MultiboxNavKey.VideoPlayer(t, e)) },
                        onOpenSeason = { t, s, h -> navigate(MultiboxNavKey.VideoSeasonDetail(t, s, h)) },
                        onOpenEpisode = { t, e -> navigate(MultiboxNavKey.VideoEpisodeDetail(t, e)) },
                        onOpenPerson = { person ->
                            navigate(MultiboxNavKey.PersonDetail(person.personKey, person.name, person.headshotUrl))
                        }
                    )
                }
                entry<MultiboxNavKey.VideoSeasonDetail>(
                    metadata = ListDetailSceneStrategy.detailPane()
                ) { key ->
                    VideoSeasonDetailScreen(
                        titleKey = key.titleKey,
                        seasonNumber = key.seasonNumber,
                        highlightEpisodeKey = key.highlightEpisodeKey,
                        onBackClick = ::popBack,
                        onPlayEpisode = { t, e -> navigate(MultiboxNavKey.VideoPlayer(t, e)) },
                        onOpenEpisode = { t, e -> navigate(MultiboxNavKey.VideoEpisodeDetail(t, e)) },
                        onOpenPerson = { person ->
                            navigate(MultiboxNavKey.PersonDetail(person.personKey, person.name, person.headshotUrl))
                        }
                    )
                }
                entry<MultiboxNavKey.VideoEpisodeDetail>(
                    metadata = ListDetailSceneStrategy.detailPane()
                ) { key ->
                    VideoEpisodeDetailScreen(
                        titleKey = key.titleKey,
                        episodeKey = key.episodeKey,
                        onBackClick = ::popBack,
                        onPlayEpisode = { t, e -> navigate(MultiboxNavKey.VideoPlayer(t, e)) },
                        onOpenPerson = { person ->
                            navigate(MultiboxNavKey.PersonDetail(person.personKey, person.name, person.headshotUrl))
                        }
                    )
                }
                entry<MultiboxNavKey.PersonDetail>(
                    metadata = ListDetailSceneStrategy.detailPane()
                ) { key ->
                    PersonDetailScreen(
                        personKey = key.personKey,
                        name = key.name,
                        headshotUrl = key.headshotUrl,
                        onBackClick = ::popBack,
                        onOpenTitle = { navigate(MultiboxNavKey.VideoDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.VideoPlayer> { key ->
                    VideoPlayerScreen(
                        titleKey = key.titleKey,
                        episodeKey = key.episodeKey,
                        onBackClick = ::popBack,
                        onPauseMusic = { playerViewModel.pause() }
                    )
                }

                // Readings Experience
                entry<MultiboxNavKey.ReadingsHome>(
                    metadata = ListDetailSceneStrategy.listPane()
                ) {
                    ReadingsHomeScreen(
                        paddingValuesParent = scaffoldPadding,
                        onSwitchExperience = ::switchExperience,
                        onOpenAccounts = { navigate(MultiboxNavKey.Accounts()) },
                        onOpenSettings = { navigate(MultiboxNavKey.Settings) },
                        onOpenTelegramCatalog = { navigate(MultiboxNavKey.TelegramCatalog) },
                        onOpenSeriesDetail = { navigate(MultiboxNavKey.ReadingDetail(it)) },
                        onOpenChapterReader = { s, c -> navigate(MultiboxNavKey.ReadingReader(s, c)) },
                        onOpenLibraryFiltered = { navigate(MultiboxNavKey.ReadingsLibrary) }
                    )
                }
                entry<MultiboxNavKey.ReadingsSearch>(
                    metadata = ListDetailSceneStrategy.listPane()
                ) { key ->
                    ReadingsSearchScreen(
                        paddingValuesParent = scaffoldPadding,
                        initialTag = key.tag,
                        onSwitchExperience = ::switchExperience,
                        onOpenSettings = { navigate(MultiboxNavKey.Settings) },
                        onOpenSeriesDetail = { navigate(MultiboxNavKey.ReadingDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.ReadingsLibrary>(
                    metadata = ListDetailSceneStrategy.listPane()
                ) {
                    ReadingsLibraryScreen(
                        paddingValuesParent = scaffoldPadding,
                        onSwitchExperience = ::switchExperience,
                        onOpenSettings = { navigate(MultiboxNavKey.Settings) },
                        onOpenSeriesDetail = { navigate(MultiboxNavKey.ReadingDetail(it)) }
                    )
                }
                entry<MultiboxNavKey.ReadingDetail>(
                    metadata = ListDetailSceneStrategy.detailPane()
                ) { key ->
                    ReadingDetailScreen(
                        seriesKey = key.seriesKey,
                        onBackClick = ::popBack,
                        onOpenChapterReader = { s, c -> navigate(MultiboxNavKey.ReadingReader(s, c)) },
                        onSearchTag = { tag -> navigate(MultiboxNavKey.ReadingsSearch(tag)) }
                    )
                }
                entry<MultiboxNavKey.ReadingReader> { key ->
                    ReadingReaderScreen(
                        seriesKey = key.seriesKey,
                        chapterKey = key.chapterKey,
                        onBackClick = ::popBack
                    )
                }

                // Insights, Tools, Accounts & Settings
                entry<MultiboxNavKey.Stats> {
                    StatsScreen(
                        onBack = ::popBack,
                        onOpenRecap = { navigate(MultiboxNavKey.Recap(it)) },
                        onOpenAlbum = { navigate(MultiboxNavKey.AlbumDetail(it)) },
                        onOpenArtist = { navigate(MultiboxNavKey.ArtistDetail(it)) },
                        onOpenGenre = { navigate(MultiboxNavKey.GenreDetail(it)) },
                        playerViewModel = playerViewModel
                    )
                }
                entry<MultiboxNavKey.Recap> { key ->
                    RecapScreen(
                        year = key.year,
                        onBack = ::popBack,
                        playerViewModel = playerViewModel
                    )
                }
                entry<MultiboxNavKey.Equalizer> {
                    EqualizerScreen(onBack = ::popBack)
                }
                entry<MultiboxNavKey.Duplicates> {
                    DuplicateSongsScreen(
                        onBack = ::popBack,
                        playerViewModel = playerViewModel
                    )
                }
                entry<MultiboxNavKey.AudioBookmarks> {
                    AudioBookmarksScreen(
                        onBack = ::popBack,
                        onOpenFolder = { songId -> navigate(MultiboxNavKey.AudioBookmarkFolder(songId)) },
                        playerViewModel = playerViewModel
                    )
                }
                entry<MultiboxNavKey.AudioBookmarkFolder> { key ->
                    AudioBookmarkFolderScreen(
                        songId = key.songId,
                        onBack = ::popBack,
                        playerViewModel = playerViewModel
                    )
                }
                entry<MultiboxNavKey.EditTransition> { key ->
                    EditTransitionScreen(playlistId = key.playlistId, onBack = ::popBack)
                }
                entry<MultiboxNavKey.Updates> {
                    UpdatesScreen(
                        onBack = ::popBack,
                        onOpenBackup = {
                            navigate(
                                MultiboxNavKey.SettingsCategory(
                                    categoryId = SettingsCategory.BACKUP_RESTORE.id,
                                    highlightKey = null
                                )
                            )
                        }
                    )
                }
                entry<MultiboxNavKey.ArtistSettings> { key ->
                    ArtistSettingsScreen(
                        onBack = ::popBack,
                        onOpenDelimiters = { navigate(MultiboxNavKey.DelimiterConfig) },
                        onOpenWordDelimiters = { navigate(MultiboxNavKey.WordDelimiterConfig) },
                        highlightKey = key.highlightKey
                    )
                }
                entry<MultiboxNavKey.DjSpace> {
                    MashupScreen(onBack = ::popBack)
                }
                entry<MultiboxNavKey.Accounts> {
                    AccountsScreen(
                        onBackClick = ::popBack,
                        onOpenTelegramCatalog = { navigate(MultiboxNavKey.TelegramCatalog) },
                        onOpenSetup = { navigate(MultiboxNavKey.Setup) }
                    )
                }
                entry<MultiboxNavKey.TelegramCatalog> {
                    TelegramCatalogScreen(onBackClick = ::popBack)
                }
                entry<MultiboxNavKey.Settings> {
                    SettingsScreen(
                        onBack = ::popBack,
                        onNavigate = ::navigate
                    )
                }
                entry<MultiboxNavKey.SettingsCategory> { key ->
                    SettingsCategoryScreen(
                        categoryId = key.categoryId,
                        highlightKey = key.highlightKey,
                        playerViewModel = playerViewModel,
                        onBack = ::popBack,
                        onNavigate = ::navigate
                    )
                }
                entry<MultiboxNavKey.PaletteStyle> {
                    PaletteStyleSettingsScreen(
                        playerViewModel = playerViewModel,
                        onBackClick = ::popBack
                    )
                }
                entry<MultiboxNavKey.Experimental> {
                    ExperimentalSettingsScreen(
                        playerViewModel = playerViewModel,
                        onNavigationIconClick = ::popBack
                    )
                }
                entry<MultiboxNavKey.LyricsSettings> { key ->
                    LyricsSettingsScreen(
                        onBack = ::popBack,
                        playerViewModel = playerViewModel,
                        highlightKey = key.highlightKey
                    )
                }
                entry<MultiboxNavKey.NavBarCornerRadius> {
                    NavBarCornerRadiusScreen(onBack = ::popBack)
                }
                entry<MultiboxNavKey.DelimiterConfig> {
                    DelimiterConfigScreen(onBack = ::popBack)
                }
                entry<MultiboxNavKey.WordDelimiterConfig> {
                    WordDelimiterConfigScreen(onBack = ::popBack)
                }
                entry<MultiboxNavKey.ExcludedDirectories> {
                    val hasActiveSong = playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
                        .value.currentSong?.id != null
                    ExcludedDirectoriesScreen(
                        onBack = ::popBack,
                        isMiniplayerVisible = hasActiveSong
                    )
                }
                entry<MultiboxNavKey.DeviceCapabilities> {
                    DeviceCapabilitiesScreen(
                        onBack = ::popBack,
                        playerViewModel = playerViewModel
                    )
                }
                entry<MultiboxNavKey.About> {
                    AboutScreen(
                        onBack = ::popBack,
                        onOpenLicenses = { navigate(MultiboxNavKey.Licenses) },
                        onOpenEasterEgg = { navigate(MultiboxNavKey.EasterEgg) },
                        viewModel = playerViewModel
                    )
                }
                entry<MultiboxNavKey.Licenses> {
                    LicensesScreen(onBack = ::popBack)
                }
                entry<MultiboxNavKey.EasterEgg> {
                    EasterEggScreen(
                        onBack = ::popBack,
                        viewModel = playerViewModel
                    )
                }
            }
        )
    }

    CompositionLocalProvider(LocalShowScrollbar provides showScrollbar) {
        val railVisible = useNavigationRail && !shouldHideNavigationBar
        val animatedRailContentCornerRadius by animateDpAsState(
            targetValue = if (railVisible) navBarCornerRadius.dp else 0.dp,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "ScaffoldCornerRadiusForRail"
        )
        val animatedRailOffset by animateDpAsState(
            targetValue = if (railVisible) 80.dp else 0.dp,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "MiniPlayerRailOffset"
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val containerHeight = maxHeight
            val containerWidth = maxWidth
            val screenHeightPx = remember(containerHeight, density) {
                with(density) { containerHeight.toPx() }
            }

            val showPlayerContentInitially by remember(playerViewModel) {
                playerViewModel.stablePlayerState
                    .map { it.currentSong?.id != null }
                    .distinctUntilChanged()
            }.collectAsStateWithLifecycle(initialValue = false)
            val isMusicPlaying by remember(playerViewModel) {
                playerViewModel.stablePlayerState
                    .map { it.isPlaying }
                    .distinctUntilChanged()
            }.collectAsStateWithLifecycle(initialValue = false)

            val shouldHideMiniPlayer by remember(currentKey, activeExperience, isMusicPlaying) {
                derivedStateOf {
                    currentKey is MultiboxNavKey.Setup ||
                        currentKey is MultiboxNavKey.VideoPlayer ||
                        currentKey is MultiboxNavKey.ReadingReader ||
                        currentKey is MultiboxNavKey.Recap ||
                        (activeExperience != AppExperience.MUSIC && !isMusicPlaying)
                }
            }

            val miniPlayerH = with(density) { MiniPlayerHeight.toPx() }
            val totalSheetHeightWhenContentCollapsedPx =
                if (showPlayerContentInitially && !shouldHideMiniPlayer) miniPlayerH else 0f

            val spacerPx = with(density) { MiniPlayerBottomSpacer.toPx() }
            val bottomMarginPx = with(density) { miniPlayerBottomMargin.toPx() }
            val sheetCollapsedTargetY = calculatePlayerSheetCollapsedTargetY(
                containerHeightPx = screenHeightPx,
                collapsedContentHeightPx = totalSheetHeightWhenContentCollapsedPx,
                bottomMarginPx = bottomMarginPx,
                bottomSpacerPx = spacerPx
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                if (useNavigationRail) {
                    AnimatedVisibility(
                        visible = !shouldHideNavigationBar,
                        enter = expandHorizontally(
                            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(180)),
                        exit = shrinkHorizontally(
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(140))
                    ) {
                        val railState = rememberWideNavigationRailState(
                            initialValue = if (windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)) {
                                WideNavigationRailValue.Expanded
                            } else {
                                WideNavigationRailValue.Collapsed
                            }
                        )
                        val isRailExpanded = railState.targetValue == WideNavigationRailValue.Expanded
                        WideNavigationRail(
                            state = railState,
                            modifier = Modifier.fillMaxHeight(),
                            colors = WideNavigationRailDefaults.colors(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            arrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                            header = {
                                IconButton(
                                    modifier = Modifier
                                        .padding(start = 16.dp)
                                        .semantics {
                                            stateDescription = if (isRailExpanded) "Expanded" else "Collapsed"
                                        },
                                    onClick = {
                                        scope.launch {
                                            if (isRailExpanded) railState.collapse() else railState.expand()
                                        }
                                    }
                                ) {
                                    SymbolIcon(
                                        symbol = MaterialSymbols.Menu,
                                        contentDescription = if (isRailExpanded) "Collapse navigation rail" else "Expand navigation rail",
                                        filled = isRailExpanded
                                    )
                                }
                            }
                        ) {
                            navDestinations.forEach { dest ->
                                val selected = selectedDestId == dest.id
                                WideNavigationRailItem(
                                    railExpanded = isRailExpanded,
                                    selected = selected,
                                    onClick = { onSelectDestination(dest.id) },
                                    icon = {
                                        SymbolIcon(
                                            symbol = dest.symbol,
                                            contentDescription = dest.label,
                                            filled = selected
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (useNavigationRail) {
                                Modifier.clip(
                                    RoundedCornerShape(
                                        topStart = animatedRailContentCornerRadius,
                                        bottomStart = animatedRailContentCornerRadius
                                    )
                                )
                            } else {
                                Modifier
                            }
                        ),
                    bottomBar = {
                        if (!useNavigationRail && shouldRenderNavigationBar) {
                            Spacer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(navBarOccupiedHeight)
                            )
                        }
                    }
                ) { innerPadding ->
                    val miniPlayerClearance =
                        if (showPlayerContentInitially && !shouldHideMiniPlayer) {
                            MiniPlayerHeight + MiniPlayerBottomSpacer
                        } else {
                            0.dp
                        }
                    val snackbarBottomClearance =
                        innerPadding.calculateBottomPadding() + miniPlayerClearance + 8.dp

                    Box(modifier = Modifier.fillMaxSize()) {
                        navDisplayContent(innerPadding)

                        val dismissUndoBarSlice by remember(playerViewModel) {
                            playerViewModel.playerUiState
                                .map { state ->
                                    DismissUndoBarSlice(
                                        isVisible = state.showDismissUndoBar,
                                        durationMillis = state.undoBarVisibleDuration
                                    )
                                }
                                .distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = DismissUndoBarSlice())

                        androidx.compose.animation.AnimatedVisibility(
                            visible = dismissUndoBarSlice.isVisible,
                            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = innerPadding.calculateBottomPadding() + MiniPlayerBottomSpacer)
                                .padding(horizontal = horizontalPadding)
                        ) {
                            DismissUndoBar(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(MiniPlayerHeight)
                                    .padding(horizontal = 14.dp),
                                onUndo = { playerViewModel.undoDismissPlaylist() },
                                onClose = { playerViewModel.hideDismissUndoBar() },
                                durationMillis = dismissUndoBarSlice.durationMillis
                            )
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = snackbarBottomClearance)
                                .padding(horizontal = horizontalPadding)
                        )
                    }
                }
            }

            val playerContentExpansionFraction = remember { Animatable(0f) }
            val isExpandedOrExpanding by remember(playerContentExpansionFraction) {
                derivedStateOf {
                    playerContentExpansionFraction.value > 0.01f
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = isExpandedOrExpanding,
                enter = fadeIn(animationSpec = tween(durationMillis = 350)),
                exit = fadeOut(animationSpec = tween(durationMillis = 350)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.45f))
                        .pointerInput(Unit) {
                            detectTapGestures {
                                playerViewModel.collapsePlayerSheet()
                            }
                        }
                )
            }

            val miniPlayerWidth = 460.dp
            val miniPlayerPaddingStart: Dp
            val miniPlayerPaddingEnd: Dp
            if (useNavigationRail) {
                val contentWidth = (containerWidth - animatedRailOffset).coerceAtLeast(0.dp)
                val centeredPadding = maxOf(12.dp, (contentWidth - miniPlayerWidth) / 2)
                miniPlayerPaddingStart = animatedRailOffset + centeredPadding
                miniPlayerPaddingEnd = centeredPadding
            } else {
                miniPlayerPaddingStart = horizontalPadding
                miniPlayerPaddingEnd = horizontalPadding
            }

            UnifiedPlayerSheet(
                playerViewModel = playerViewModel,
                sheetCollapsedTargetY = sheetCollapsedTargetY,
                collapsedStateHorizontalPadding = miniPlayerPaddingStart,
                collapsedStateHorizontalPaddingStart = miniPlayerPaddingStart,
                collapsedStateHorizontalPaddingEnd = miniPlayerPaddingEnd,
                hideMiniPlayer = shouldHideMiniPlayer,
                containerHeight = containerHeight,
                containerWidth = containerWidth,
                onNavigateToAlbumId = { albumId, highlightTrackId ->
                    navigate(MultiboxNavKey.AlbumDetail(albumId.toString(), highlightTrackId))
                },
                onNavigateToArtistId = { artistId ->
                    navigate(MultiboxNavKey.ArtistDetail(artistId.toString()))
                },
                onNavigateToGenreId = { genreId ->
                    navigate(MultiboxNavKey.GenreDetail(genreId))
                },
                routeKey = currentKey,
                isNavBarHidden = isNavBarEffectivelyHidden,
                playerContentExpansionFraction = playerContentExpansionFraction
            )

            if (!useNavigationRail && shouldRenderNavigationBar) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    val currentSongId by remember(playerViewModel) {
                        playerViewModel.stablePlayerState
                            .map { it.currentSong?.id }
                            .distinctUntilChanged()
                    }.collectAsStateWithLifecycle(initialValue = null)
                    val showPlayerContentArea = currentSongId != null
                    val navBarElevation = 3.dp

                    val animatedNavBarCornerRadius = animateDpAsState(
                        targetValue = navBarCornerRadius.dp,
                        animationSpec = tween(400),
                        label = "NavBarCornerRadius"
                    )

                    val animatedDefaultTopCornerRadius = animateDpAsState(
                        targetValue = if (showPlayerContentArea && !isMiniPlayerDismissing) 10.dp else navBarCornerRadius.dp,
                        animationSpec = tween(400),
                        label = "NavBarDefaultTopCornerRadius"
                    )

                    var componentHeightPx by remember { mutableIntStateOf(0) }
                    val shadowOverflowPx = remember(navBarElevation, density) {
                        with(density) { (navBarElevation * 8).toPx() }
                    }
                    val bottomBarPaddingPx = remember(bottomBarPadding, density) {
                        with(density) { bottomBarPadding.toPx() }
                    }
                    val navBarElevationPx = remember(navBarElevation, density) {
                        with(density) { navBarElevation.toPx() }
                    }
                    val navBarShapeCache = remember { NavBarShapeCache() }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(navBarOccupiedHeight)
                            .clipToBounds()
                    ) {
                        val onSearchIconDoubleTap = remember(playerViewModel) {
                            { playerViewModel.onSearchNavIconDoubleTapped() }
                        }

                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(bottom = bottomBarPadding)
                                .onSizeChanged { componentHeightPx = it.height }
                                .graphicsLayer {
                                    val expansionHide = if (showPlayerContentArea) {
                                        playerContentExpansionFraction.value.coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    val routeHide = (1f - navBarVisibilityProgressState.value).coerceIn(0f, 1f)
                                    val hideFraction = maxOf(expansionHide, routeHide)
                                    translationY = (componentHeightPx + shadowOverflowPx + bottomBarPaddingPx) * hideFraction
                                    alpha = 1f
                                }
                                .height(navBarHeight)
                                .padding(horizontal = horizontalPadding)
                                .graphicsLayer {
                                    val fraction = playerContentExpansionFraction.value
                                    val topDp = when {
                                        navBarStyle == NavBarStyle.DEFAULT -> animatedDefaultTopCornerRadius.value
                                        navBarStyle == NavBarStyle.FULL_WIDTH -> lerp(navBarCornerRadius.dp, 26.dp, fraction)
                                        showPlayerContentArea -> if (fraction < 0.2f) {
                                            lerp(navBarCornerRadius.dp, 26.dp, (fraction / 0.2f).coerceIn(0f, 1f))
                                        } else {
                                            26.dp
                                        }
                                        else -> navBarCornerRadius.dp
                                    }
                                    val bottomDp = when (navBarStyle) {
                                        NavBarStyle.FULL_WIDTH -> 0.dp
                                        else -> animatedNavBarCornerRadius.value
                                    }
                                    shape = navBarShapeCache.get(this, topDp.toPx(), bottomDp.toPx(), useSmoothCorners)
                                    clip = true
                                    shadowElevation = navBarElevationPx
                                },
                            color = NavigationBarDefaults.containerColor
                        ) {
                            PlayerInternalNavigationBar(
                                destinations = navDestinations,
                                selectedDestinationId = selectedDestId,
                                onSelectDestination = onSelectDestination,
                                navBarStyle = navBarStyle,
                                compactMode = navBarCompactMode,
                                bottomBarPadding = bottomBarPadding,
                                searchDestinationId = searchDestId,
                                onSearchIconDoubleTap = onSearchIconDoubleTap,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            DacVolumeHud(
                usbDacGateway = playerViewModel.usbDacGateway,
                playerViewModel = playerViewModel,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}
