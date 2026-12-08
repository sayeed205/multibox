package com.hitarashi.multibox.presentation.navigation

import DelimiterConfigScreen
import com.hitarashi.multibox.presentation.screens.WordDelimiterConfigScreen
import android.annotation.SuppressLint
import androidx.annotation.OptIn
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hitarashi.multibox.R
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import android.net.Uri
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.LaunchTab
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.presentation.screens.AlbumDetailScreen
import com.hitarashi.multibox.presentation.screens.AudioBookmarkFolderScreen
import com.hitarashi.multibox.presentation.screens.AudioBookmarksScreen
import com.hitarashi.multibox.presentation.screens.UpdatesScreen
import com.hitarashi.multibox.presentation.model.SettingsCategory
import com.hitarashi.multibox.presentation.screens.AccountsScreen
import com.hitarashi.multibox.presentation.screens.SpaceComingSoonScreen
import com.hitarashi.multibox.presentation.screens.TelegramCatalogScreen
import com.hitarashi.multibox.presentation.screens.readings.ReadingDetailScreen
import com.hitarashi.multibox.presentation.screens.readings.ReadingReaderScreen
import com.hitarashi.multibox.presentation.screens.readings.ReadingsHomeScreen
import com.hitarashi.multibox.presentation.screens.readings.ReadingsLibraryScreen
import com.hitarashi.multibox.presentation.screens.readings.ReadingsSearchScreen
import com.hitarashi.multibox.presentation.screens.video.PersonDetailScreen
import com.hitarashi.multibox.presentation.screens.video.VideoDetailScreen
import com.hitarashi.multibox.presentation.screens.video.VideoEpisodeDetailScreen
import com.hitarashi.multibox.presentation.screens.video.VideoPlayerScreen
import com.hitarashi.multibox.presentation.screens.video.VideoSeasonDetailScreen
import com.hitarashi.multibox.presentation.screens.video.WatchCollectionScreen
import com.hitarashi.multibox.presentation.screens.video.WatchHomeScreen
import com.hitarashi.multibox.presentation.screens.video.WatchLibraryScreen
import com.hitarashi.multibox.presentation.screens.video.WatchSearchScreen
import com.hitarashi.multibox.presentation.screens.ArtistDetailScreen
import com.hitarashi.multibox.presentation.screens.applemusic.AppleChartsScreen
import com.hitarashi.multibox.presentation.screens.applemusic.AppleCuratorDetailScreen
import com.hitarashi.multibox.presentation.screens.applemusic.AppleLinkFallbackScreen
import com.hitarashi.multibox.presentation.screens.applemusic.ApplePlaylistDetailScreen
import com.hitarashi.multibox.presentation.screens.applemusic.AppleStationDetailScreen
import java.net.URLDecoder
import com.hitarashi.multibox.presentation.screens.ArtistSettingsScreen
import com.hitarashi.multibox.presentation.screens.DailyMixScreen
import com.hitarashi.multibox.presentation.screens.EditTransitionScreen
import com.hitarashi.multibox.presentation.screens.EasterEggScreen
import com.hitarashi.multibox.presentation.screens.ExperimentalSettingsScreen
import com.hitarashi.multibox.presentation.screens.LyricsSettingsScreen
import com.hitarashi.multibox.presentation.screens.GenreDetailScreen
import com.hitarashi.multibox.presentation.screens.HomeScreen
import com.hitarashi.multibox.presentation.screens.LibraryScreen
import com.hitarashi.multibox.presentation.screens.MashupScreen
import com.hitarashi.multibox.presentation.screens.NavBarCornerRadiusScreen
import com.hitarashi.multibox.presentation.screens.PaletteStyleSettingsScreen
import com.hitarashi.multibox.presentation.screens.PlaylistDetailScreen
import com.hitarashi.multibox.presentation.screens.RecentlyPlayedScreen

import com.hitarashi.multibox.presentation.screens.AboutScreen
import com.hitarashi.multibox.presentation.screens.LicensesScreen
import com.hitarashi.multibox.presentation.screens.SearchScreen
import com.hitarashi.multibox.presentation.screens.StatsScreen
import com.hitarashi.multibox.presentation.screens.DuplicateSongsScreen
import com.hitarashi.multibox.presentation.screens.SettingsScreen
import com.hitarashi.multibox.presentation.screens.SettingsCategoryScreen
import com.hitarashi.multibox.presentation.screens.EqualizerScreen
import com.hitarashi.multibox.presentation.viewmodel.PlayerViewModel
import com.hitarashi.multibox.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.presentation.viewmodel.RecapViewModel
import com.hitarashi.multibox.presentation.recap.RecapScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.presentation.screens.ExcludedDirectoriesScreen
import com.hitarashi.multibox.presentation.components.ScreenWrapper
import com.hitarashi.multibox.presentation.settings.search.ProvideSettingsHighlight

@OptIn(UnstableApi::class)
@SuppressLint("UnrememberedGetBackStackEntry")
@Composable
fun AppNavigation(
    playerViewModel: PlayerViewModel,
    navController: NavHostController,
    paddingValues: PaddingValues,
    userPreferencesRepository: UserPreferencesRepository,
    onSearchBarActiveChange: (Boolean) -> Unit
) {
    var startDestination by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val experience = userPreferencesRepository.activeExperienceFlow.first()
        startDestination = when (experience) {
            AppExperience.MUSIC -> userPreferencesRepository.launchTabFlow.first().toRoute()
            AppExperience.MOVIES,
            AppExperience.SHOWS,
            AppExperience.ANIME -> Screen.WatchHome.route
            AppExperience.READINGS -> Screen.ReadingsHome.route
        }
    }

    startDestination?.let { initialRoute ->
        NavHost(
            navController = navController,
            startDestination = initialRoute,
            predictivePopEnterTransition = { swipeEdge ->
                when {
                    initialState.destination.route == Screen.VideoPlayer.route -> fadeIn()
                    isMainRootRoute(initialState.destination.route) &&
                        isMainRootRoute(targetState.destination.route) ->
                        mainRootEnterTransition(
                            fromRoute = initialState.destination.route,
                            toRoute = targetState.destination.route,
                            fallback = fadeIn()
                        )
                    else -> predictivePopEnterTransition(swipeEdge)
                }
            },
            predictivePopExitTransition = { swipeEdge ->
                when {
                    initialState.destination.route == Screen.VideoPlayer.route -> fadeOut()
                    isMainRootRoute(initialState.destination.route) &&
                        isMainRootRoute(targetState.destination.route) ->
                        mainRootExitTransition(
                            fromRoute = initialState.destination.route,
                            toRoute = targetState.destination.route,
                            fallback = fadeOut()
                        )
                    else -> predictivePopExitTransition(swipeEdge)
                }
            }
        ) {
            mainRootComposable(Screen.Home.route) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    HomeScreen(
                        navController = navController,
                        paddingValuesParent = paddingValues,
                        playerViewModel = playerViewModel,
                        onSwitchExperience = { target ->
                            navigateToExperienceHome(navController, target)
                        }
                    )
                }
            }
            mainRootComposable(Screen.WatchHome.route) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    val videoVm: com.hitarashi.multibox.presentation.viewmodel.VideoHubViewModel = hiltViewModel()
                    WatchHomeScreen(
                        paddingValuesParent = paddingValues,
                        onSwitchExperience = { target ->
                            navigateToExperienceHome(navController, target)
                        },
                        onOpenAccounts = { navController.navigateSafely(Screen.Accounts.createRoute()) },
                        onOpenSettings = { navController.navigateSafely(Screen.Settings.route) },
                        onOpenTelegramCatalog = { navController.navigateSafely(Screen.TelegramCatalog.route) },
                        onOpenCollection = { kind, value, title ->
                            navController.navigateSafely(Screen.WatchCollection.createRoute(kind, value, title))
                        },
                        onOpenTitleDetail = { titleKey ->
                            navController.navigateSafely(Screen.VideoDetail.createRoute(titleKey))
                        },
                        onPlayEpisode = { titleKey, episodeKey ->
                            navController.navigateSafely(Screen.VideoPlayer.createRoute(titleKey, episodeKey))
                        },
                        viewModel = videoVm
                    )
                }
            }
            mainRootComposable(Screen.WatchSearch.route) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    WatchSearchScreen(
                        paddingValuesParent = paddingValues,
                        onOpenTitleDetail = { titleKey ->
                            navController.navigateSafely(Screen.VideoDetail.createRoute(titleKey))
                        }
                    )
                }
            }
            mainRootComposable(Screen.WatchLibrary.route) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    WatchLibraryScreen(
                        paddingValuesParent = paddingValues,
                        onOpenTitleDetail = { titleKey ->
                            navController.navigateSafely(Screen.VideoDetail.createRoute(titleKey))
                        }
                    )
                }
            }
            composable(
                route = Screen.WatchCollection.route,
                arguments = listOf(
                    navArgument("collectionKind") { type = NavType.StringType },
                    navArgument("collectionValue") { type = NavType.StringType },
                    navArgument("collectionTitle") { type = NavType.StringType }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    WatchCollectionScreen(
                        collectionKind = Uri.decode(backStackEntry.arguments?.getString("collectionKind").orEmpty()),
                        collectionValue = Uri.decode(backStackEntry.arguments?.getString("collectionValue").orEmpty()),
                        collectionTitle = Uri.decode(backStackEntry.arguments?.getString("collectionTitle").orEmpty()),
                        onBackClick = { navController.popBackStack() },
                        onOpenTitleDetail = { titleKey ->
                            navController.navigateSafely(Screen.VideoDetail.createRoute(titleKey))
                        }
                    )
                }
            }
            composable(
                Screen.MoviesHome.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                val videoVm: com.hitarashi.multibox.presentation.viewmodel.VideoHubViewModel = hiltViewModel()
                SpaceComingSoonScreen(
                    experience = AppExperience.MOVIES,
                    onSwitchExperience = { target ->
                        navigateToExperienceHome(navController, target)
                    },
                    onOpenSettings = { navController.navigateSafely(Screen.Settings.route) },
                    onOpenShowsSpace = {
                        videoVm.switchExperience(AppExperience.SHOWS)
                        navController.navigateToRootSafely(Screen.WatchHome.route, saveAndRestoreState = false)
                    },
                    onOpenAnimeSpace = {
                        videoVm.switchExperience(AppExperience.ANIME)
                        navController.navigateToRootSafely(Screen.WatchHome.route, saveAndRestoreState = false)
                    }
                )
            }
            mainRootComposable(Screen.ReadingsHome.route) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    val readingsVm: com.hitarashi.multibox.presentation.viewmodel.ReadingsHubViewModel = hiltViewModel()
                    ReadingsHomeScreen(
                        paddingValuesParent = paddingValues,
                        onSwitchExperience = { target ->
                            readingsVm.switchExperience(target)
                            navigateToExperienceHome(navController, target)
                        },
                        onOpenAccounts = { navController.navigateSafely(Screen.Accounts.createRoute()) },
                        onOpenSettings = { navController.navigateSafely(Screen.Settings.route) },
                        onOpenTelegramCatalog = { navController.navigateSafely(Screen.TelegramCatalog.route) },
                        onOpenSeriesDetail = { seriesKey ->
                            navController.navigateSafely(Screen.ReadingDetail.createRoute(seriesKey))
                        },
                        onOpenChapterReader = { seriesKey, chapterKey ->
                            navController.navigateSafely(Screen.ReadingReader.createRoute(seriesKey, chapterKey))
                        },
                        onOpenLibraryFiltered = {
                            navController.navigateToRootSafely(Screen.ReadingsLibrary.route)
                        },
                        viewModel = readingsVm
                    )
                }
            }
            mainRootComposable(
                route = Screen.ReadingsSearch.route,
                arguments = listOf(
                    navArgument("tag") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { backStackEntry ->
                val initialTag = Uri.decode(backStackEntry.arguments?.getString("tag").orEmpty())
                    .takeIf { it.isNotBlank() }
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    val readingsVm: com.hitarashi.multibox.presentation.viewmodel.ReadingsHubViewModel = hiltViewModel()
                    ReadingsSearchScreen(
                        paddingValuesParent = paddingValues,
                        initialTag = initialTag,
                        onSwitchExperience = { target ->
                            readingsVm.switchExperience(target)
                            navigateToExperienceHome(navController, target)
                        },
                        onOpenSettings = { navController.navigateSafely(Screen.Settings.route) },
                        onOpenSeriesDetail = { seriesKey ->
                            navController.navigateSafely(Screen.ReadingDetail.createRoute(seriesKey))
                        },
                        viewModel = readingsVm
                    )
                }
            }
            mainRootComposable(Screen.ReadingsLibrary.route) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    val readingsVm: com.hitarashi.multibox.presentation.viewmodel.ReadingsHubViewModel = hiltViewModel()
                    ReadingsLibraryScreen(
                        paddingValuesParent = paddingValues,
                        onSwitchExperience = { target ->
                            readingsVm.switchExperience(target)
                            navigateToExperienceHome(navController, target)
                        },
                        onOpenSettings = { navController.navigateSafely(Screen.Settings.route) },
                        onOpenSeriesDetail = { seriesKey ->
                            navController.navigateSafely(Screen.ReadingDetail.createRoute(seriesKey))
                        },
                        viewModel = readingsVm
                    )
                }
            }
            composable(
                route = Screen.ReadingDetail.route,
                arguments = listOf(
                    navArgument("seriesKey") { type = NavType.StringType }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val seriesKey = Uri.decode(backStackEntry.arguments?.getString("seriesKey").orEmpty())
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ReadingDetailScreen(
                        seriesKey = seriesKey,
                        onBackClick = { navController.popBackStack() },
                        onOpenChapterReader = { sKey, chKey ->
                            navController.navigateSafely(Screen.ReadingReader.createRoute(sKey, chKey))
                        },
                        onSearchTag = { tag ->
                            navController.navigateToRootSafely(
                                Screen.ReadingsSearch.createRoute(tag),
                                saveAndRestoreState = false
                            )
                        }
                    )
                }
            }
            composable(
                route = Screen.ReadingReader.route,
                arguments = listOf(
                    navArgument("seriesKey") { type = NavType.StringType },
                    navArgument("chapterKey") { type = NavType.StringType }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ReadingReaderScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }
            val openPerson: (MediaCreditPerson) -> Unit = { person ->
                navController.navigateSafely(
                    Screen.PersonDetail.createRoute(
                        personKey = person.personKey,
                        name = person.name,
                        headshotUrl = person.headshotUrl ?: person.characterImageUrl
                    )
                )
            }
            composable(
                route = Screen.VideoDetail.route,
                arguments = listOf(
                    navArgument("titleKey") { type = NavType.StringType },
                    navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    VideoDetailScreen(
                        onBackClick = { navController.popBackStack() },
                        onHomeClick = {
                            navController.navigateSafely(Screen.WatchHome.route) {
                                popUpTo(Screen.WatchHome.route) { inclusive = true }
                            }
                        },
                        onPlayEpisode = { titleKey, episodeKey ->
                            navController.navigateSafely(Screen.VideoPlayer.createRoute(titleKey, episodeKey))
                        },
                        onOpenSeason = { titleKey, seasonNumber, highlightKey ->
                            navController.navigateSafely(
                                Screen.VideoSeasonDetail.createRoute(titleKey, seasonNumber, highlightKey)
                            )
                        },
                        onOpenEpisode = { titleKey, episodeKey ->
                            navController.navigateSafely(Screen.VideoEpisodeDetail.createRoute(titleKey, episodeKey))
                        },
                        onOpenPerson = openPerson
                    )
                }
            }
            composable(
                route = Screen.VideoSeasonDetail.route,
                arguments = listOf(
                    navArgument("titleKey") { type = NavType.StringType },
                    navArgument("seasonNumber") { type = NavType.IntType },
                    navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    VideoSeasonDetailScreen(
                        onBackClick = { navController.popBackStack() },
                        onPlayEpisode = { titleKey, episodeKey ->
                            navController.navigateSafely(Screen.VideoPlayer.createRoute(titleKey, episodeKey))
                        },
                        onOpenEpisode = { titleKey, episodeKey ->
                            navController.navigateSafely(Screen.VideoEpisodeDetail.createRoute(titleKey, episodeKey))
                        },
                        onOpenPerson = openPerson
                    )
                }
            }
            composable(
                route = Screen.VideoEpisodeDetail.route,
                arguments = listOf(
                    navArgument("titleKey") { type = NavType.StringType },
                    navArgument("episodeKey") { type = NavType.StringType }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    VideoEpisodeDetailScreen(
                        onBackClick = { navController.popBackStack() },
                        onPlayEpisode = { titleKey, episodeKey ->
                            navController.navigateSafely(Screen.VideoPlayer.createRoute(titleKey, episodeKey))
                        },
                        onOpenPerson = openPerson
                    )
                }
            }
            composable(
                route = Screen.PersonDetail.route,
                arguments = listOf(
                    navArgument("personKey") { type = NavType.StringType },
                    navArgument("name") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("headshot") { type = NavType.StringType; nullable = true; defaultValue = null }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    PersonDetailScreen(
                        onBackClick = { navController.popBackStack() },
                        onOpenTitle = { titleKey ->
                            navController.navigateSafely(Screen.VideoDetail.createRoute(titleKey))
                        }
                    )
                }
            }
            composable(
                route = Screen.VideoPlayer.route,
                arguments = listOf(
                    navArgument("titleKey") { type = NavType.StringType },
                    navArgument("episodeKey") { type = NavType.StringType }
                ),
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() },
                popEnterTransition = { fadeIn() },
                popExitTransition = { fadeOut() },
            ) {
                VideoPlayerScreen(
                    onBackClick = { navController.popBackStack() },
                    onPauseMusic = {
                        if (playerViewModel.stablePlayerState.value.isPlaying) {
                            playerViewModel.playPause()
                        }
                    }
                )
            }
            mainRootComposable(Screen.Search.route) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    SearchScreen(
                        paddingValues = paddingValues,
                        playerViewModel = playerViewModel,
                        navController = navController,
                        onSearchBarActiveChange = onSearchBarActiveChange
                    )
                }
            }
            mainRootComposable(Screen.Library.route) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    LibraryScreen(navController = navController, playerViewModel = playerViewModel)
                }
            }
            composable(
                Screen.Settings.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    SettingsScreen(
                        navController = navController,
                        playerViewModel = playerViewModel,
                        onNavigationIconClick = {
                            navController.popBackStack()
                        }
                    )
                }
            }
            composable(
                route = Screen.Accounts.route,
                arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    AccountsScreen(
                        onBackClick = { navController.popBackStack() },
                        onOpenTelegramCatalog = {
                            navController.navigateSafely(Screen.TelegramCatalog.route)
                        }
                    )
                }
            }
            composable(
                route = Screen.TelegramCatalog.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    TelegramCatalogScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }
            composable(
                route = Screen.SettingsCategory.route,
                arguments = listOf(
                    navArgument("categoryId") { type = NavType.StringType },
                    navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    val categoryId = backStackEntry.arguments?.getString("categoryId")
                    val highlightKey = backStackEntry.arguments?.getString("highlightKey")
                    if (categoryId != null) {
                        ProvideSettingsHighlight(highlightKey) {
                            SettingsCategoryScreen(
                                categoryId = categoryId,
                                highlightKey = highlightKey,
                                navController = navController,
                                playerViewModel = playerViewModel,
                                onBackClick = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
            composable(
                route = Screen.PaletteStyle.route,
                arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    PaletteStyleSettingsScreen(
                        playerViewModel = playerViewModel,
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }
            composable(
                route = Screen.Experimental.route,
                arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ExperimentalSettingsScreen(
                        navController = navController,
                        playerViewModel = playerViewModel,
                        onNavigationIconClick = { navController.popBackStack() }
                    )
                }
            }
            composable(
                route = Screen.LyricsSettings.route,
                arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val highlightKey = backStackEntry.arguments?.getString("highlightKey")
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ProvideSettingsHighlight(highlightKey) {
                        LyricsSettingsScreen(
                            navController = navController,
                            playerViewModel = playerViewModel,
                            highlightKey = highlightKey
                        )
                    }
                }
            }
            composable(
                Screen.DailyMixScreen.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    DailyMixScreen(
                        playerViewModel = playerViewModel,
                        navController = navController
                    )
                }
            }
            composable(
                Screen.RecentlyPlayed.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    RecentlyPlayedScreen(
                        playerViewModel = playerViewModel,
                        navController = navController
                    )
                }
            }
            composable(
                Screen.Stats.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    StatsScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                route = Screen.Recap.route,
                arguments = listOf(navArgument(RecapViewModel.YEAR_ARG) { type = NavType.IntType }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    RecapScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                route = Screen.Duplicates.route,
                arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    DuplicateSongsScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                route = Screen.PlaylistDetail.route,
                arguments = listOf(navArgument("playlistId") { type = NavType.StringType }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val playlistId = backStackEntry.arguments?.getString("playlistId")
                val playlistViewModel: PlaylistViewModel = hiltViewModel()
                if (playlistId != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        PlaylistDetailScreen(
                            playlistId = playlistId,
                            playerViewModel = playerViewModel,
                            playlistViewModel = playlistViewModel,
                            onBackClick = { navController.popBackStack() },
                            onDeletePlayListClick = { navController.popBackStack() },
                            navController = navController
                        )
                    }
                }
            }

            composable(
                Screen.DJSpace.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    MashupScreen()
                }
            }
            composable(
                route = Screen.GenreDetail.route,
                arguments = listOf(navArgument("genreId") { type = NavType.StringType }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val genreId = backStackEntry.arguments?.getString("genreId")
                if (genreId != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        GenreDetailScreen(
                            navController = navController,
                            genreId = genreId,
                            playerViewModel = playerViewModel
                        )
                    }
                } else {
                    Text(stringResource(R.string.nav_error_genre_id_missing), modifier = Modifier)
                }
            }
            composable(
                route = Screen.AlbumDetail.route,
                arguments = listOf(
                    navArgument("albumId") { type = NavType.StringType },
                    navArgument("highlightTrackId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val albumId = backStackEntry.arguments?.getString("albumId")
                if (albumId != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        AlbumDetailScreen(
                            albumId = albumId,
                            navController = navController,
                            playerViewModel = playerViewModel
                        )
                    }
                }
            }
            composable(
                route = Screen.ArtistDetail.route,
                arguments = listOf(navArgument("artistId") { type = NavType.StringType }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val artistId = backStackEntry.arguments?.getString("artistId")
                if (artistId != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        ArtistDetailScreen(
                            artistId = artistId,
                            navController = navController,
                            playerViewModel = playerViewModel
                        )
                    }
                }
            }
            composable(
                route = Screen.ApplePlaylistDetail.route,
                arguments = listOf(
                    navArgument("playlistId") { type = NavType.StringType },
                    navArgument("storefront") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ApplePlaylistDetailScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                route = Screen.AppleCuratorDetail.route,
                arguments = listOf(
                    navArgument("curatorId") { type = NavType.StringType },
                    navArgument("storefront") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    AppleCuratorDetailScreen(navController = navController)
                }
            }
            composable(
                route = Screen.AppleStationDetail.route,
                arguments = listOf(
                    navArgument("stationId") { type = NavType.StringType },
                    navArgument("storefront") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    AppleStationDetailScreen(navController = navController)
                }
            }
            composable(
                route = Screen.AppleCharts.route,
                arguments = listOf(
                    navArgument("genreId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("classical") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument("storefront") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    AppleChartsScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                route = Screen.AppleLinkFallback.route,
                arguments = listOf(
                    navArgument("url") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("reason") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val rawUrl = backStackEntry.arguments?.getString("url").orEmpty()
                val rawReason = backStackEntry.arguments?.getString("reason").orEmpty()
                val decodedUrl = if ('%' in rawUrl) runCatching { URLDecoder.decode(rawUrl, "UTF-8") }.getOrDefault(rawUrl) else rawUrl
                val decodedReason = if ('%' in rawReason) runCatching { URLDecoder.decode(rawReason, "UTF-8") }.getOrDefault(rawReason) else rawReason
                AppleLinkFallbackScreen(
                    url = decodedUrl,
                    reason = decodedReason,
                    navController = navController
                )
            }
            composable(
                route = Screen.NavBarCrRad.route,
                arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    NavBarCornerRadiusScreen(navController)
                }
            }
            composable(
                route = Screen.EditTransition.route,
                arguments = listOf(navArgument("playlistId") {
                    type = NavType.StringType
                    nullable = true
                }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    EditTransitionScreen(navController = navController)
                }
            }
            composable(
                Screen.About.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    AboutScreen(
                        navController = navController,
                        viewModel = playerViewModel,
                        onNavigationIconClick = { navController.popBackStack() }
                    )
                }
            }
            composable(
                Screen.Licenses.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    LicensesScreen(
                        onNavigationIconClick = { navController.popBackStack() }
                    )
                }
            }
            composable(
                Screen.EasterEgg.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    EasterEggScreen(
                        viewModel = playerViewModel,
                        onNavigationIconClick = { navController.popBackStack() },
                    )
                }
            }
            composable(
                route = Screen.ArtistSettings.route,
                arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val highlightKey = backStackEntry.arguments?.getString("highlightKey")
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ProvideSettingsHighlight(highlightKey) {
                        ArtistSettingsScreen(
                            navController = navController,
                            highlightKey = highlightKey
                        )
                    }
                }
            }
            composable(
                Screen.DelimiterConfig.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    DelimiterConfigScreen(navController = navController)
                }
            }
            composable(
                Screen.WordDelimiterConfig.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    WordDelimiterConfigScreen(navController = navController)
                }
            }
            composable(
                Screen.ExcludedDirectories.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                val initialMiniplayerVisible = remember(playerViewModel) {
                    playerViewModel.stablePlayerState.value.currentSong != null
                }
                val isMiniplayerVisible by remember(playerViewModel) {
                    playerViewModel.stablePlayerState
                        .map { state -> state.currentSong != null }
                        .distinctUntilChanged()
                }.collectAsStateWithLifecycle(initialValue = initialMiniplayerVisible)
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ExcludedDirectoriesScreen(
                        onNavigateBack = {
                            navController.popBackStack(Screen.ExcludedDirectories.route, inclusive = true)
                        },
                        isMiniplayerVisible = isMiniplayerVisible
                    )
                }
            }
            composable(
                route = Screen.Equalizer.route,
                arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    EqualizerScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                route = Screen.DeviceCapabilities.route,
                arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.hitarashi.multibox.presentation.screens.DeviceCapabilitiesScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                Screen.Updates.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    UpdatesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenBackup = {
                            navController.navigateSafely(
                                Screen.SettingsCategory.createRoute(
                                    SettingsCategory.BACKUP_RESTORE.id,
                                    highlightKey = "item_backup_export"
                                )
                            )
                        }
                    )
                }
            }
            composable(
                Screen.AudioBookmarks.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                AudioBookmarksScreen(
                    navController = navController,
                    playerViewModel = playerViewModel
                )
            }
            composable(
                Screen.AudioBookmarkFolder.route,
                arguments = listOf(navArgument("songId") { type = NavType.StringType }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                AudioBookmarkFolderScreen(
                    songId = backStackEntry.arguments?.getString("songId").orEmpty(),
                    navController = navController,
                    playerViewModel = playerViewModel
                )
            }
        }
    }
}

private fun NavGraphBuilder.mainRootComposable(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit
) {
    composable(
        route = route,
        arguments = arguments,
        enterTransition = {
            mainRootEnterTransition(
                fromRoute = initialState.destination.route,
                toRoute = targetState.destination.route,
                fallback = enterTransition()
            )
        },
        exitTransition = {
            mainRootExitTransition(
                fromRoute = initialState.destination.route,
                toRoute = targetState.destination.route,
                fallback = exitTransition()
            )
        },
        popEnterTransition = {
            mainRootEnterTransition(
                fromRoute = initialState.destination.route,
                toRoute = targetState.destination.route,
                fallback = popEnterTransition()
            )
        },
        popExitTransition = {
            mainRootExitTransition(
                fromRoute = initialState.destination.route,
                toRoute = targetState.destination.route,
                fallback = popExitTransition()
            )
        }
    ) { backStackEntry ->
        content(backStackEntry)
    }
}

private fun navigateToExperienceHome(
    navController: NavHostController,
    target: AppExperience
) {
    val targetHome = when (target) {
        AppExperience.MUSIC -> Screen.Home.route
        AppExperience.MOVIES,
        AppExperience.SHOWS,
        AppExperience.ANIME -> Screen.WatchHome.route
        AppExperience.READINGS -> Screen.ReadingsHome.route
    }
    navController.navigateToRootSafely(targetHome, saveAndRestoreState = false)
}

private fun String.toRoute(): String = when (this) {
    LaunchTab.SEARCH -> Screen.Search.route
    LaunchTab.LIBRARY -> Screen.Library.route
    else -> Screen.Home.route
}

private enum class MainRootDirection {
    FORWARD,
    BACKWARD
}

private const val BOTTOM_NAV_TRANSITION_DURATION = 380

private val BottomNavEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private val MAIN_ROOT_TRANSITION_SPEC =
    tween<IntOffset>(durationMillis = BOTTOM_NAV_TRANSITION_DURATION, easing = BottomNavEasing)

private val MAIN_ROOT_FADE_SPEC =
    tween<Float>(durationMillis = BOTTOM_NAV_TRANSITION_DURATION / 2, easing = BottomNavEasing)

private fun mainRootDirection(
    fromRoute: String?,
    toRoute: String?
): MainRootDirection? {
    val fromIndex = mainRootRouteIndex(fromRoute) ?: return null
    val toIndex = mainRootRouteIndex(toRoute) ?: return null
    if (fromIndex == toIndex) return null
    return if (toIndex > fromIndex) MainRootDirection.FORWARD else MainRootDirection.BACKWARD
}

private fun mainRootEnterTransition(
    fromRoute: String?,
    toRoute: String?,
    fallback: EnterTransition
): EnterTransition = when (mainRootDirection(fromRoute, toRoute)) {
    MainRootDirection.FORWARD -> {
        slideInHorizontally(
            animationSpec = MAIN_ROOT_TRANSITION_SPEC,
            initialOffsetX = { (it * 0.5f).toInt() }
        ) + fadeIn(animationSpec = MAIN_ROOT_FADE_SPEC)
    }
    MainRootDirection.BACKWARD -> {
        slideInHorizontally(
            animationSpec = MAIN_ROOT_TRANSITION_SPEC,
            initialOffsetX = { -(it * 0.5f).toInt() }
        ) + fadeIn(animationSpec = MAIN_ROOT_FADE_SPEC)
    }
    null -> fallback
}

private fun mainRootExitTransition(
    fromRoute: String?,
    toRoute: String?,
    fallback: ExitTransition
): ExitTransition = when (mainRootDirection(fromRoute, toRoute)) {
    MainRootDirection.FORWARD -> {
        slideOutHorizontally(
            animationSpec = MAIN_ROOT_TRANSITION_SPEC,
            targetOffsetX = { -(it * 0.5f).toInt() }
        ) + fadeOut(animationSpec = MAIN_ROOT_FADE_SPEC)
    }
    MainRootDirection.BACKWARD -> {
        slideOutHorizontally(
            animationSpec = MAIN_ROOT_TRANSITION_SPEC,
            targetOffsetX = { (it * 0.5f).toInt() }
        ) + fadeOut(animationSpec = MAIN_ROOT_FADE_SPEC)
    }
    null -> fallback
}
