@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalTextApi::class
)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LargeExtendedFloatingActionButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.CollagePattern
import com.hitarashi.multibox.shared.presentation.viewmodel.HomeDiscoveryViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.RecapEntryViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.StatsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.encodePercentEncoded
import com.hitarashi.multibox.shared.ui.components.AlbumArtCollage
import com.hitarashi.multibox.shared.ui.components.DailyMixSection
import com.hitarashi.multibox.shared.ui.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.shared.ui.components.HomeAppleAlbumsCarouselSection
import com.hitarashi.multibox.shared.ui.components.HomeAppleDiscoveryLoadingStrip
import com.hitarashi.multibox.shared.ui.components.HomeApplePlaylistsCarouselSection
import com.hitarashi.multibox.shared.ui.components.HomeDiscoveryQuickLinksRow
import com.hitarashi.multibox.shared.ui.components.HomeOfflineReadySection
import com.hitarashi.multibox.shared.ui.components.HomeOptionsBottomSheet
import com.hitarashi.multibox.shared.ui.components.HomeTopArtistsSection
import com.hitarashi.multibox.shared.ui.components.MultiboxSpaceTopBar
import com.hitarashi.multibox.shared.ui.components.RecapHomeCard
import com.hitarashi.multibox.shared.ui.components.RecentlyAddedSection
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSection
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSectionMinSongsToShow
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSongOptionsSheet
import com.hitarashi.multibox.shared.ui.components.StatsOverviewCard
import com.hitarashi.multibox.data.telegram.TelegramBackfillScope
import com.hitarashi.multibox.shared.ui.components.TelegramBackfillStatusBanner
import com.hitarashi.multibox.shared.ui.components.resolveMainScreenBottomGradientHeight
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.LocalUseSystemFont
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import com.hitarashi.multibox.shared.ui.util.collectRecentlyPlayedSongIds
import com.hitarashi.multibox.shared.ui.util.mapRecentlyPlayedSongs
import com.hitarashi.multibox.shared.ui.util.withUpdatedSongs
import com.hitarashi.multibox.shared.ui.util.withoutSong
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_shuffle_play
import multibox.shared.generated.resources.gflex_variable
import multibox.shared.generated.resources.home_empty_placeholder_refresh
import multibox.shared.generated.resources.home_empty_placeholder_subtitle
import multibox.shared.generated.resources.home_empty_placeholder_title
import multibox.shared.generated.resources.home_recently_added_title
import multibox.shared.generated.resources.home_your_mix_queue_name
import multibox.shared.generated.resources.home_your_mix_subtitle
import multibox.shared.generated.resources.home_your_mix_title
import multibox.shared.generated.resources.presentation_batch_b_queue_recently_played
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val HomeLoadingPlaceholderMinDurationMillis = 1200L
private const val HomeScrollRestoreGraceMillis = 1_500L

/** A Home song a long press opened options for, with the queue that playing it from there uses. */
private data class HomeSongOptions(
    val song: Song,
    val queueSongs: ImmutableList<Song>,
    val queueName: String,
    val playFromLibrary: Boolean = false
)

@Composable
fun HomeScreen(
    paddingValuesParent: PaddingValues = PaddingValues(),
    playerViewModel: SharedPlayerViewModel,
    onSwitchExperience: (AppExperience) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenGenre: (String) -> Unit,
    onOpenDailyMix: () -> Unit,
    onOpenRecentlyPlayed: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenRecap: (Int) -> Unit,
    onOpenDjSpace: () -> Unit,
    onOpenAppleCharts: (genreId: String?, classical: Boolean) -> Unit,
    onOpenApplePlaylist: (playlistId: String, storefront: String?) -> Unit,
    onOpenSettings: () -> Unit,
    homeDiscoveryViewModel: HomeDiscoveryViewModel = koinViewModel(),
    statsViewModel: StatsViewModel = koinViewModel(),
    recapEntryViewModel: RecapEntryViewModel = koinViewModel()
) {
    val discoveryState by homeDiscoveryViewModel.uiState.collectAsStateWithLifecycle()
    val isMusicSyncing by homeDiscoveryViewModel.isSyncing.collectAsStateWithLifecycle()
    val offlineModeEnabled by playerViewModel.offlineModeEnabled.collectAsStateWithLifecycle()

    val rawDailyMixSongs by playerViewModel.dailyMixSongs.collectAsStateWithLifecycle()
    val rawCuratedYourMixSongs by playerViewModel.yourMixSongs.collectAsStateWithLifecycle()
    val rawHomeMixPreviewSongs by playerViewModel.homeMixPreviewSongs.collectAsStateWithLifecycle()
    val playbackHistory by playerViewModel.playbackHistory.collectAsStateWithLifecycle()
    val dailyMixSongs = remember(rawDailyMixSongs, offlineModeEnabled) {
        if (!offlineModeEnabled) rawDailyMixSongs else rawDailyMixSongs.filter { it.isPlayableOffline }.toImmutableList()
    }
    val curatedYourMixSongs = remember(rawCuratedYourMixSongs, offlineModeEnabled) {
        if (!offlineModeEnabled) rawCuratedYourMixSongs else rawCuratedYourMixSongs.filter { it.isPlayableOffline }.toImmutableList()
    }
    val homeMixPreviewSongs = remember(rawHomeMixPreviewSongs, offlineModeEnabled) {
        if (!offlineModeEnabled) rawHomeMixPreviewSongs else rawHomeMixPreviewSongs.filter { it.isPlayableOffline }.toImmutableList()
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    val usesFallbackHomeMix = remember(curatedYourMixSongs, dailyMixSongs) {
        curatedYourMixSongs.isEmpty() && dailyMixSongs.isEmpty()
    }
    val yourMixSongs = remember(curatedYourMixSongs, dailyMixSongs, homeMixPreviewSongs) {
        when {
            curatedYourMixSongs.isNotEmpty() -> curatedYourMixSongs
            dailyMixSongs.isNotEmpty() -> dailyMixSongs
            else -> homeMixPreviewSongs
        }
    }
    var homePlaceholderRefreshGeneration by rememberSaveable { mutableIntStateOf(0) }
    var hasHomeLoadingMinimumElapsed by rememberSaveable(homePlaceholderRefreshGeneration) {
        mutableStateOf(false)
    }

    LaunchedEffect(homePlaceholderRefreshGeneration, yourMixSongs.isEmpty()) {
        if (yourMixSongs.isEmpty()) {
            hasHomeLoadingMinimumElapsed = false
            delay(HomeLoadingPlaceholderMinDurationMillis)
            hasHomeLoadingMinimumElapsed = true
        } else {
            hasHomeLoadingMinimumElapsed = true
        }
    }

    val shouldShowYourMixLoadingPlaceholder = yourMixSongs.isEmpty() && !hasHomeLoadingMinimumElapsed
    LaunchedEffect(yourMixSongs, homeMixPreviewSongs, discoveryState.offlineReadySongs) {
        val visibleHomeSongs = buildList {
            addAll(yourMixSongs.take(12))
            addAll(homeMixPreviewSongs.take(12))
            addAll(discoveryState.offlineReadySongs.take(12))
        }
        if (visibleHomeSongs.isNotEmpty()) {
            playerViewModel.enrichSongsOnDemand(visibleHomeSongs)
        }
    }
    val recentSongIds = remember(playbackHistory) {
        collectRecentlyPlayedSongIds(playbackHistory = playbackHistory, maxItems = 64)
    }
    val recentlyPlayedSourceSongsInitialValue = remember(recentSongIds) {
        if (recentSongIds.isEmpty()) emptyList<Song>() else null
    }
    val recentlyPlayedSourceSongs by remember(recentSongIds, playerViewModel) {
        playerViewModel.observeSongs(recentSongIds)
            .map<List<Song>, List<Song>?> { it }
    }.collectAsStateWithLifecycle(initialValue = recentlyPlayedSourceSongsInitialValue)
    val latestRecentlyPlayedSongs = remember(playbackHistory, recentlyPlayedSourceSongs, offlineModeEnabled) {
        val sourceSongs = recentlyPlayedSourceSongs ?: return@remember emptyList()
        val mapped = mapRecentlyPlayedSongs(
            playbackHistory = playbackHistory,
            songs = sourceSongs,
            maxItems = 64
        )
        if (!offlineModeEnabled) mapped else mapped.filter { it.song.isPlayableOffline }
    }
    var recentlyPlayedSongs by remember { mutableStateOf(latestRecentlyPlayedSongs) }
    val latestRecentlyPlayedSongsState = rememberUpdatedState(latestRecentlyPlayedSongs)

    LaunchedEffect(latestRecentlyPlayedSongs, lifecycleOwner) {
        val isHomeVisible = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        recentlyPlayedSongs = if (recentlyPlayedSongs.isEmpty() || !isHomeVisible) {
            latestRecentlyPlayedSongs
        } else {
            recentlyPlayedSongs.withUpdatedSongs(latestRecentlyPlayedSongs)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                recentlyPlayedSongs = latestRecentlyPlayedSongsState.value
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val recentlyPlayedQueue = remember(recentlyPlayedSongs) {
        recentlyPlayedSongs.map { it.song }.toImmutableList()
    }

    val yourMixSubtitle = stringResource(Res.string.home_your_mix_subtitle)
    val yourMixQueueName = stringResource(Res.string.home_your_mix_queue_name)
    val recentlyPlayedQueueName = stringResource(Res.string.presentation_batch_b_queue_recently_played)
    val recentlyAddedQueueName = stringResource(Res.string.home_recently_added_title)

    val initialCurrentSong = remember(playerViewModel) {
        playerViewModel.stablePlayerState.value.currentSong
    }
    val currentSong by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.currentSong }
    }.collectAsStateWithLifecycle(initialValue = initialCurrentSong)

    val isShuffleEnabled by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState
            .map { it.isShuffleEnabled }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    val useNavigationRail = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val bottomGradientHeight = resolveMainScreenBottomGradientHeight(navBarCompactMode, useNavigationRail)
    val bottomPadding = if (currentSong != null) MiniPlayerHeight else 0.dp

    var showOptionsBottomSheet by remember { mutableStateOf(false) }
    var songForOptions by remember { mutableStateOf<HomeSongOptions?>(null) }
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()

    val homeStatsOverviewState by statsViewModel.homeOverviewState.collectAsStateWithLifecycle()
    val recapHomeCard by recapEntryViewModel.homeCard.collectAsStateWithLifecycle()

    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val density = LocalDensity.current
    val scrollThresholdPx = remember(density) { with(density) { 180.dp.toPx() } }
    val isScrolledPastThreshold = remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > scrollThresholdPx
        }
    }

    var savedScrollIndex by rememberSaveable { mutableIntStateOf(0) }
    var savedScrollOffset by rememberSaveable { mutableIntStateOf(0) }
    var needsScrollRestore by remember { mutableStateOf(false) }
    var isHomeResumed by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    savedScrollIndex = listState.firstVisibleItemIndex
                    savedScrollOffset = listState.firstVisibleItemScrollOffset
                    needsScrollRestore = savedScrollIndex > 0 || savedScrollOffset > 0
                    isHomeResumed = false
                }
                Lifecycle.Event.ON_RESUME -> isHomeResumed = true
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(
        needsScrollRestore,
        isHomeResumed,
        yourMixSongs.isNotEmpty(),
        dailyMixSongs.isNotEmpty(),
        homeMixPreviewSongs.isNotEmpty(),
        recentlyPlayedSongs.size,
        homeStatsOverviewState,
        recapHomeCard
    ) {
        if (!needsScrollRestore || !isHomeResumed) return@LaunchedEffect
        val totalItems = listState.layoutInfo.totalItemsCount
        if (totalItems == 0) return@LaunchedEffect
        val targetIndex = savedScrollIndex.coerceIn(0, (totalItems - 1).coerceAtLeast(0))
        listState.scrollToItem(targetIndex, savedScrollOffset)
        if (listState.firstVisibleItemIndex == savedScrollIndex &&
            listState.firstVisibleItemScrollOffset == savedScrollOffset
        ) {
            needsScrollRestore = false
        }
    }

    LaunchedEffect(needsScrollRestore, isHomeResumed) {
        if (!needsScrollRestore || !isHomeResumed) return@LaunchedEffect
        launch {
            listState.interactionSource.interactions
                .filterIsInstance<DragInteraction.Start>()
                .first()
            needsScrollRestore = false
        }
        delay(HomeScrollRestoreGraceMillis)
        needsScrollRestore = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                val topBarSolidAlpha by animateFloatAsState(
                    targetValue = if (isScrolledPastThreshold.value) 1f else 0f,
                    animationSpec = tween(durationMillis = 300),
                    label = "music_topbar_alpha"
                )
                MultiboxSpaceTopBar(
                    experience = AppExperience.MUSIC,
                    onSwitchExperience = onSwitchExperience,
                    onOpenSettings = onOpenSettings,
                    scrimAlpha = 0f,
                    solidBackgroundAlpha = topBarSolidAlpha
                )
            }
        ) { innerPadding ->
            ExpressivePullToRefreshBox(
                isRefreshing = isMusicSyncing,
                onRefresh = {
                    homePlaceholderRefreshGeneration++
                    homeDiscoveryViewModel.refreshLibrary()
                    playerViewModel.forceUpdateDailyMix()
                    homeDiscoveryViewModel.refreshAppleDiscovery(forceRefresh = true)
                },
                respectStatusBarInset = true,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding(),
                        bottom = paddingValuesParent.calculateBottomPadding() + 38.dp + bottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    item(key = "telegram_backfill_banner") {
                        TelegramBackfillStatusBanner(
                            scope = TelegramBackfillScope.MUSIC,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                    if (!discoveryState.offlineModeEnabled) {
                        item(
                            key = "home_discovery_quick_links",
                            contentType = "home_discovery_quick_links"
                        ) {
                            HomeDiscoveryQuickLinksRow(
                                onOpenCharts = { onOpenAppleCharts(null, false) },
                                onOpenClassical = { onOpenAppleCharts("5", true) },
                                onOpenLibrary = onOpenLibrary
                            )
                        }
                    }

                    if (yourMixSongs.isEmpty()) {
                        item(
                            key = "your_mix_placeholder",
                            contentType = "your_mix_placeholder"
                        ) {
                            if (shouldShowYourMixLoadingPlaceholder) {
                                YourMixLoadingPlaceholder()
                            } else {
                                YourMixEmptyPlaceholder(
                                    onRefresh = {
                                        homePlaceholderRefreshGeneration++
                                        homeDiscoveryViewModel.refreshLibrary()
                                        playerViewModel.forceUpdateDailyMix()
                                    }
                                )
                            }
                        }
                    } else if (useNavigationRail) {
                        item(
                            key = "your_mix_hero_wide",
                            contentType = "your_mix_hero_wide"
                        ) {
                            val activePattern = rememberActiveCollagePattern(
                                basePattern = discoveryState.collagePattern,
                                isAutoRotate = discoveryState.collageAutoRotate
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(0.46f)) {
                                    YourMixHeader(
                                        song = yourMixSubtitle,
                                        isShuffleEnabled = isShuffleEnabled,
                                        onPlayShuffled = {
                                            playerViewModel.shuffleAllSongs(queueName = yourMixQueueName)
                                        }
                                    )
                                }
                                Box(modifier = Modifier.weight(0.54f)) {
                                    AlbumArtCollage(
                                        modifier = Modifier.fillMaxWidth(),
                                        songs = yourMixSongs,
                                        padding = 12.dp,
                                        height = 290.dp,
                                        pattern = activePattern,
                                        onSongLongClick = { song ->
                                            songForOptions = HomeSongOptions(
                                                song,
                                                yourMixSongs,
                                                yourMixQueueName,
                                                playFromLibrary = usesFallbackHomeMix
                                            )
                                        },
                                        onSongClick = { song ->
                                            if (usesFallbackHomeMix) {
                                                playerViewModel.showAndPlaySongFromLibrary(song, queueName = yourMixQueueName)
                                            } else {
                                                playerViewModel.showAndPlaySong(song, yourMixSongs, yourMixQueueName)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        item(
                            key = "your_mix_header",
                            contentType = "your_mix_header"
                        ) {
                            YourMixHeader(
                                song = yourMixSubtitle,
                                isShuffleEnabled = isShuffleEnabled,
                                onPlayShuffled = {
                                    playerViewModel.shuffleAllSongs(queueName = yourMixQueueName)
                                }
                            )
                        }
                        item(
                            key = "album_art_collage",
                            contentType = "album_art_collage"
                        ) {
                            val activePattern = rememberActiveCollagePattern(
                                basePattern = discoveryState.collagePattern,
                                isAutoRotate = discoveryState.collageAutoRotate
                            )
                            AlbumArtCollage(
                                modifier = Modifier.fillMaxWidth(),
                                songs = yourMixSongs,
                                padding = 14.dp,
                                height = 400.dp,
                                pattern = activePattern,
                                onSongLongClick = { song ->
                                    songForOptions = HomeSongOptions(
                                        song,
                                        yourMixSongs,
                                        yourMixQueueName,
                                        playFromLibrary = usesFallbackHomeMix
                                    )
                                },
                                onSongClick = { song ->
                                    if (usesFallbackHomeMix) {
                                        playerViewModel.showAndPlaySongFromLibrary(song, queueName = yourMixQueueName)
                                    } else {
                                        playerViewModel.showAndPlaySong(song, yourMixSongs, yourMixQueueName)
                                    }
                                }
                            )
                        }
                    }

                    // Seasonal: December to mid-January, until dismissed for that year.
                    recapHomeCard?.let { entry ->
                        item(
                            key = "recap_home_card",
                            contentType = "recap_home_card"
                        ) {
                            RecapHomeCard(
                                entry = entry,
                                onOpen = { onOpenRecap(entry.year) },
                                onDismiss = { recapEntryViewModel.dismissHomeCard(entry.year) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    if (useNavigationRail && dailyMixSongs.isNotEmpty()) {
                        if (recentlyPlayedSongs.size >= RecentlyPlayedSectionMinSongsToShow) {
                            item(
                                key = "recently_played_section",
                                contentType = "recently_played_section"
                            ) {
                                RecentlyPlayedSection(
                                    songs = remember(recentlyPlayedSongs) { recentlyPlayedSongs.toImmutableList() },
                                    onSongClick = { song ->
                                        if (recentlyPlayedQueue.isNotEmpty()) {
                                            val startIdx = recentlyPlayedQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                            playerViewModel.playSongs(
                                                songs = recentlyPlayedQueue,
                                                startIndex = startIdx,
                                                sourceName = recentlyPlayedQueueName
                                            )
                                        }
                                    },
                                    onSongLongClick = { song ->
                                        songForOptions = HomeSongOptions(song, recentlyPlayedQueue, recentlyPlayedQueueName)
                                    },
                                    onOpenAllClick = onOpenRecentlyPlayed,
                                    playerViewModel = playerViewModel,
                                    currentSongId = currentSong?.id,
                                    contentPadding = PaddingValues(start = 8.dp, end = 24.dp)
                                )
                            }
                        }

                        item(
                            key = "foldable_dashboard_row",
                            contentType = "foldable_dashboard_row"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    DailyMixSection(
                                        songs = dailyMixSongs,
                                        onClickOpen = onOpenDailyMix,
                                        onNavigateToAlbum = { song -> onOpenAlbum(song.albumId.toString()) },
                                        onNavigateToArtist = { song -> onOpenArtist(song.artistId.toString()) },
                                        onNavigateToGenre = { song ->
                                            song.genre?.let { onOpenGenre(encodePercentEncoded(it)) }
                                        },
                                        playerViewModel = playerViewModel,
                                        topSpacing = 0.dp
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    StatsOverviewCard(
                                        state = homeStatsOverviewState,
                                        onClick = onOpenStats
                                    )
                                }
                            }
                        }

                        if (homeMixPreviewSongs.isNotEmpty()) {
                            item(
                                key = "recently_added_section",
                                contentType = "recently_added_section"
                            ) {
                                RecentlyAddedSection(
                                    songs = homeMixPreviewSongs,
                                    onSongClick = { song ->
                                        playerViewModel.showAndPlaySong(
                                            song = song,
                                            queue = homeMixPreviewSongs,
                                            sourceName = recentlyAddedQueueName
                                        )
                                    },
                                    onSongLongClick = { song ->
                                        songForOptions = HomeSongOptions(
                                            song = song,
                                            queueSongs = homeMixPreviewSongs,
                                            queueName = recentlyAddedQueueName
                                        )
                                    },
                                    onPlayAllClick = {
                                        homeMixPreviewSongs.firstOrNull()?.let { firstSong ->
                                            playerViewModel.showAndPlaySong(
                                                song = firstSong,
                                                queue = homeMixPreviewSongs,
                                                sourceName = recentlyAddedQueueName
                                            )
                                        }
                                    },
                                    currentSongId = currentSong?.id,
                                    contentPadding = PaddingValues(start = 16.dp, end = 24.dp)
                                )
                            }
                        }
                    } else {
                        if (dailyMixSongs.isNotEmpty()) {
                            item(
                                key = "daily_mix_section",
                                contentType = "daily_mix_section"
                            ) {
                                DailyMixSection(
                                    songs = dailyMixSongs,
                                    onClickOpen = onOpenDailyMix,
                                    onNavigateToAlbum = { song -> onOpenAlbum(song.albumId.toString()) },
                                    onNavigateToArtist = { song -> onOpenArtist(song.artistId.toString()) },
                                    onNavigateToGenre = { song ->
                                        song.genre?.let { onOpenGenre(encodePercentEncoded(it)) }
                                    },
                                    playerViewModel = playerViewModel
                                )
                            }
                        }

                        if (recentlyPlayedSongs.size >= RecentlyPlayedSectionMinSongsToShow) {
                            item(
                                key = "recently_played_section",
                                contentType = "recently_played_section"
                            ) {
                                RecentlyPlayedSection(
                                    songs = remember(recentlyPlayedSongs) { recentlyPlayedSongs.toImmutableList() },
                                    onSongClick = { song ->
                                        if (recentlyPlayedQueue.isNotEmpty()) {
                                            val startIdx = recentlyPlayedQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                            playerViewModel.playSongs(
                                                songs = recentlyPlayedQueue,
                                                startIndex = startIdx,
                                                sourceName = recentlyPlayedQueueName
                                            )
                                        }
                                    },
                                    onSongLongClick = { song ->
                                        songForOptions = HomeSongOptions(song, recentlyPlayedQueue, recentlyPlayedQueueName)
                                    },
                                    onOpenAllClick = onOpenRecentlyPlayed,
                                    playerViewModel = playerViewModel,
                                    currentSongId = currentSong?.id,
                                    contentPadding = PaddingValues(start = 8.dp, end = 24.dp)
                                )
                            }
                        }

                        if (homeMixPreviewSongs.isNotEmpty()) {
                            item(
                                key = "recently_added_section",
                                contentType = "recently_added_section"
                            ) {
                                RecentlyAddedSection(
                                    songs = homeMixPreviewSongs,
                                    onSongClick = { song ->
                                        playerViewModel.showAndPlaySong(
                                            song = song,
                                            queue = homeMixPreviewSongs,
                                            sourceName = recentlyAddedQueueName
                                        )
                                    },
                                    onSongLongClick = { song ->
                                        songForOptions = HomeSongOptions(
                                            song = song,
                                            queueSongs = homeMixPreviewSongs,
                                            queueName = recentlyAddedQueueName
                                        )
                                    },
                                    onPlayAllClick = {
                                        homeMixPreviewSongs.firstOrNull()?.let { firstSong ->
                                            playerViewModel.showAndPlaySong(
                                                song = firstSong,
                                                queue = homeMixPreviewSongs,
                                                sourceName = recentlyAddedQueueName
                                            )
                                        }
                                    },
                                    currentSongId = currentSong?.id,
                                    contentPadding = PaddingValues(start = 16.dp, end = 24.dp)
                                )
                            }
                        }
                    }

                    if (discoveryState.offlineReadySongs.isNotEmpty()) {
                        item(
                            key = "home_offline_ready_section",
                            contentType = "home_offline_ready_section"
                        ) {
                            val offlineSongs = remember(discoveryState.offlineReadySongs) {
                                discoveryState.offlineReadySongs.toImmutableList()
                            }
                            HomeOfflineReadySection(
                                songs = discoveryState.offlineReadySongs,
                                currentSongId = currentSong?.id,
                                onSongClick = { song ->
                                    playerViewModel.showAndPlaySong(
                                        song = song,
                                        queue = discoveryState.offlineReadySongs,
                                        sourceName = "Offline Ready"
                                    )
                                },
                                onSongLongClick = { song ->
                                    songForOptions = HomeSongOptions(
                                        song = song,
                                        queueSongs = offlineSongs,
                                        queueName = "Offline Ready"
                                    )
                                },
                                onPlayAllClick = {
                                    discoveryState.offlineReadySongs.firstOrNull()?.let { firstSong ->
                                        playerViewModel.showAndPlaySong(
                                            song = firstSong,
                                            queue = discoveryState.offlineReadySongs,
                                            sourceName = "Offline Ready"
                                        )
                                    }
                                }
                            )
                        }
                    }

                    if (discoveryState.topArtists.isNotEmpty()) {
                        item(
                            key = "home_top_artists_section",
                            contentType = "home_top_artists_section"
                        ) {
                            HomeTopArtistsSection(
                                artists = discoveryState.topArtists,
                                onArtistClick = { artist -> onOpenArtist(artist.id.toString()) },
                                onShowAllClick = onOpenLibrary
                            )
                        }
                    }

                    if (!discoveryState.offlineModeEnabled) {
                        if (discoveryState.isLoadingAppleDiscovery && discoveryState.chartAlbums.isEmpty()) {
                            item(
                                key = "home_apple_discovery_loading",
                                contentType = "home_apple_discovery_loading"
                            ) {
                                HomeAppleDiscoveryLoadingStrip()
                            }
                        }
                        if (discoveryState.chartAlbums.isNotEmpty()) {
                            item(
                                key = "home_apple_chart_albums",
                                contentType = "home_apple_chart_albums"
                            ) {
                                HomeAppleAlbumsCarouselSection(
                                    title = "Apple Music Top Charts",
                                    subtitle = "Trending albums right now",
                                    albums = discoveryState.chartAlbums,
                                    ownedAlbumIds = discoveryState.ownedAlbumIds,
                                    onAlbumClick = { album ->
                                        onOpenAlbum(AppleCatalogRepository.APPLE_ROUTE_PREFIX + album.albumId)
                                    },
                                    onShowAllClick = { onOpenAppleCharts(null, false) }
                                )
                            }
                        }
                        if (discoveryState.chartPlaylists.isNotEmpty()) {
                            item(
                                key = "home_apple_chart_playlists",
                                contentType = "home_apple_chart_playlists"
                            ) {
                                HomeApplePlaylistsCarouselSection(
                                    title = "Featured Apple Playlists",
                                    subtitle = "Import any playlist into MultiBox",
                                    playlists = discoveryState.chartPlaylists,
                                    onPlaylistClick = { playlist ->
                                        onOpenApplePlaylist(playlist.playlistId, playlist.storefront)
                                    },
                                    onShowAllClick = { onOpenAppleCharts(null, false) }
                                )
                            }
                        }
                        if (discoveryState.classicalAlbums.isNotEmpty()) {
                            item(
                                key = "home_classical_spotlight",
                                contentType = "home_classical_spotlight"
                            ) {
                                HomeAppleAlbumsCarouselSection(
                                    title = "Classical Spotlight",
                                    subtitle = "Works, movements & recordings",
                                    albums = discoveryState.classicalAlbums,
                                    ownedAlbumIds = discoveryState.ownedAlbumIds,
                                    onAlbumClick = { album ->
                                        onOpenAlbum(AppleCatalogRepository.APPLE_ROUTE_PREFIX + album.albumId)
                                    },
                                    onShowAllClick = { onOpenAppleCharts("5", true) }
                                )
                            }
                        }
                    }

                    if (!useNavigationRail || dailyMixSongs.isEmpty()) {
                        item(
                            key = "listening_stats_preview",
                            contentType = "listening_stats_preview"
                        ) {
                            StatsOverviewCard(
                                state = homeStatsOverviewState,
                                onClick = onOpenStats
                            )
                        }
                    }
                }
            }
        }

        if (bottomGradientHeight > 0.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .height(bottomGradientHeight)
                    .background(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.2f to Color.Transparent,
                                0.8f to MaterialTheme.colorScheme.surfaceContainerLowest,
                                1.0f to MaterialTheme.colorScheme.surfaceContainerLowest
                            )
                        )
                    )
            )
        }
    }

    if (showOptionsBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOptionsBottomSheet = false },
            sheetState = sheetState
        ) {
            HomeOptionsBottomSheet(
                onNavigateToMashup = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        if (!sheetState.isVisible) {
                            showOptionsBottomSheet = false
                            onOpenDjSpace()
                        }
                    }
                }
            )
        }
    }

    songForOptions?.let { (song, queueSongs, queueName, playFromLibrary) ->
        RecentlyPlayedSongOptionsSheet(
            song = song,
            queueSongs = queueSongs,
            queueName = queueName,
            playFromLibrary = playFromLibrary,
            playerViewModel = playerViewModel,
            onDismiss = { songForOptions = null },
            onSongDeleted = { deletedSong ->
                recentlyPlayedSongs = recentlyPlayedSongs.withoutSong(deletedSong.id)
            },
            onNavigateToAlbum = { selectedSong -> onOpenAlbum(selectedSong.albumId.toString()) },
            onNavigateToArtist = onOpenArtist,
            onNavigateToGenre = { selectedSong ->
                selectedSong.genre?.let { onOpenGenre(encodePercentEncoded(it)) }
            }
        )
    }
}

@Composable
private fun rememberActiveCollagePattern(
    basePattern: CollagePattern,
    isAutoRotate: Boolean
): CollagePattern {
    if (!isAutoRotate) return basePattern
    val patterns = remember { CollagePattern.entries }
    var rotationIndex by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) { rotationIndex++ }
    return remember(rotationIndex) {
        patterns[rotationIndex.coerceAtLeast(0) % patterns.size]
    }
}

@Composable
private fun YourMixLoadingPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(256.dp)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        LoadingIndicator(
            modifier = Modifier.size(128.dp),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun YourMixEmptyPlaceholder(
    onRefresh: () -> Unit
) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 256.dp)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.size(76.dp),
                shape = ShapeCache.expressiveHero,
                color = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    SymbolIcon(
                        symbol = MaterialSymbols.MusicNote,
                        contentDescription = null,
                        size = 34.dp
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(Res.string.home_empty_placeholder_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(Res.string.home_empty_placeholder_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            FilledTonalButton(
                onClick = onRefresh,
                shape = AbsoluteSmoothCornerShape(
                    cornerRadiusTL = 22.dp,
                    smoothnessAsPercentTR = 60,
                    cornerRadiusBR = 22.dp,
                    smoothnessAsPercentTL = 60,
                    cornerRadiusBL = 22.dp,
                    smoothnessAsPercentBR = 60,
                    cornerRadiusTR = 22.dp,
                    smoothnessAsPercentBL = 60
                )
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.Refresh,
                    contentDescription = null,
                    size = 20.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(Res.string.home_empty_placeholder_refresh))
            }
        }
    }
}

@Composable
fun YourMixHeader(
    song: String,
    isShuffleEnabled: Boolean = false,
    onPlayShuffled: () -> Unit
) {
    val buttonCorners = 68.dp
    val colors = MaterialTheme.colorScheme
    val titleStyle = rememberYourMixTitleStyle()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(256.dp)
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 48.dp, start = 12.dp)
        ) {
            Text(
                text = stringResource(Res.string.home_your_mix_title),
                style = titleStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = song,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        LargeExtendedFloatingActionButton(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp),
            onClick = onPlayShuffled,
            containerColor = if (isShuffleEnabled) colors.primary else colors.tertiaryContainer,
            contentColor = if (isShuffleEnabled) colors.onPrimary else colors.onTertiaryContainer,
            shape = AbsoluteSmoothCornerShape(
                cornerRadiusTL = buttonCorners,
                smoothnessAsPercentTR = 60,
                cornerRadiusBR = buttonCorners,
                smoothnessAsPercentTL = 60,
                cornerRadiusBL = buttonCorners,
                smoothnessAsPercentBR = 60,
                cornerRadiusTR = buttonCorners,
                smoothnessAsPercentBL = 60
            )
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.Shuffle,
                contentDescription = stringResource(Res.string.cd_shuffle_play),
                size = 36.dp
            )
        }
    }
}

@Composable
private fun rememberYourMixTitleStyle(): TextStyle {
    if (LocalUseSystemFont.current) {
        return TextStyle(
            fontWeight = FontWeight(760),
            fontSize = 64.sp,
            lineHeight = 62.sp
        )
    }
    val cachedFamily = com.hitarashi.multibox.shared.ui.theme.LocalBundledFonts.current?.homeYourMixDisplay
    val fontFamily = if (cachedFamily != null) {
        cachedFamily
    } else {
        val font = Font(
            resource = Res.font.gflex_variable,
            weight = FontWeight(760),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(636),
                FontVariation.width(152f),
                FontVariation.Setting("ROND", 50f),
                FontVariation.Setting("XTRA", 520f),
                FontVariation.Setting("YOPQ", 90f),
                FontVariation.Setting("YTLC", 505f)
            )
        )
        remember(font) { FontFamily(font) }
    }
    return TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight(760),
        fontSize = 64.sp,
        lineHeight = 62.sp
    )
}
