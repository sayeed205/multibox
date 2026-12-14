@file:OptIn(ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.shared.ui.screens.video

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import com.hitarashi.multibox.data.telegram.TelegramBackfillScope
import com.hitarashi.multibox.shared.ui.components.TelegramBackfillStatusBanner
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.hitarashi.multibox.shared.ui.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.shared.ui.components.MultiboxSpaceTopBar
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoHubViewModel

@Composable
fun WatchHomeScreen(
    paddingValuesParent: PaddingValues = PaddingValues(),
    onSwitchExperience: (AppExperience) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTelegramCatalog: () -> Unit,
    onOpenCollection: (collectionKind: String, collectionValue: String, title: String) -> Unit,
    onOpenTitleDetail: (titleKey: String) -> Unit,
    onPlayEpisode: (titleKey: String, episodeKey: String) -> Unit,
    viewModel: VideoHubViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    val experience = uiState.activeExperience
    val bottomPadding = paddingValuesParent.calculateBottomPadding() + 132.dp
    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    val heroItems = uiState.heroCarouselItems
    LaunchedEffect(heroItems, uiState.latestAdded, uiState.genreSections) {
        val keys = buildList {
            heroItems.forEach { add(it) }
            uiState.latestAdded.take(15).forEach { add(it) }
            uiState.genreSections.take(3).forEach { sec ->
                sec.items.take(8).forEach { add(it) }
            }
        }
            .filter { it.title.metadataFetchedAt == 0L || it.title.posterUrl.isNullOrBlank() }
            .map { it.title.titleKey }
            .distinct()
        if (keys.isNotEmpty()) {
            viewModel.enrichTitlesOnDemand(keys)
        }
    }
    val hasHeroBackdrop = uiState.spaceTitles.isNotEmpty() && heroItems.isNotEmpty()
    val heroPagerState = rememberPagerState(pageCount = { heroItems.size })
    val heroScrollUpPx by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                Float.MAX_VALUE
            }
        }
    }
    val pullFraction = pullToRefreshState.distanceFraction.coerceAtLeast(0f)
    val bgColor = MaterialTheme.colorScheme.background
    val heroPullScrimBrush = remember(bgColor) {
        episodicHeroPullRevealBrush(bgColor)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = bgColor
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            ExpressivePullToRefreshBox(
                isRefreshing = uiState.isSyncing,
                onRefresh = { viewModel.syncCatalog() },
                respectStatusBarInset = true,
                backdropColor = if (hasHeroBackdrop) Color.Transparent else bgColor,
                backdropBrush = if (hasHeroBackdrop) heroPullScrimBrush else null,
                state = pullToRefreshState,
                pinnedBackdrop = if (hasHeroBackdrop) {
                    { offsetPx, pullFrac ->
                        val currentMedia = heroItems.getOrNull(heroPagerState.currentPage)
                        EpisodicPinnedHeroBackdrop(
                            artworkUrl = currentMedia?.title?.bannerUrl
                                ?: currentMedia?.title?.backdropUrl
                                ?: currentMedia?.title?.posterUrl,
                            baseHeight = 390.dp,
                            pullOffsetPx = offsetPx,
                            pullFraction = pullFrac,
                            scrollUpPx = heroScrollUpPx,
                            topScrimAlpha = 0.25f,
                            midScrimStop = 0.5f,
                            midScrimAlpha = 0.45f,
                            endScrimStop = 0.9f,
                            endScrimAlpha = 0.94f
                        )
                    }
                } else null,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    if (uiState.spaceTitles.isEmpty()) {
                        item(key = "empty_space") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(top = 80.dp, start = 16.dp, end = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TelegramBackfillStatusBanner(
                                    scope = TelegramBackfillScope.VIDEO
                                )
                                EpisodicOnboardingCard(
                                    experience = experience,
                                    hasBotChannels = uiState.hasBotChannels,
                                    isSyncing = uiState.isSyncing,
                                    onSync = { viewModel.syncCatalog() },
                                    onOpenTelegramCatalog = onOpenTelegramCatalog,
                                    onOpenAccounts = onOpenAccounts
                                )
                            }
                        }
                    } else {
                        item(key = "hero_pager") {
                            EpisodicReefinHeroPager(
                                items = heroItems,
                                pagerState = heroPagerState,
                                showArtwork = pullFraction <= 0.005f,
                                onPlayClick = { media ->
                                    val nextEp = media.nextUpEpisode
                                    if (nextEp != null) {
                                        onPlayEpisode(media.title.titleKey, nextEp.episode.episodeKey)
                                    } else {
                                        onOpenTitleDetail(media.title.titleKey)
                                    }
                                },
                                onDetailsClick = { onOpenTitleDetail(it.title.titleKey) }
                            )
                        }

                        item(key = "telegram_backfill_banner") {
                            TelegramBackfillStatusBanner(
                                scope = TelegramBackfillScope.VIDEO,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }

                        if (uiState.continueWatching.isNotEmpty()) {
                            item(key = "continue_watching") {
                                EpisodicContinueRail(
                                    title = "Continue Watching",
                                    entries = uiState.continueWatching,
                                    showProgressOnly = true,
                                    onEntryClick = { entry ->
                                        onPlayEpisode(
                                            entry.title.title.titleKey,
                                            entry.episode.episode.episodeKey
                                        )
                                    }
                                )
                            }
                        }

                        if (uiState.nextUp.isNotEmpty()) {
                            item(key = "next_up") {
                                EpisodicContinueRail(
                                    title = "Next Up",
                                    entries = uiState.nextUp,
                                    showProgressOnly = false,
                                    onEntryClick = { entry ->
                                        onPlayEpisode(
                                            entry.title.title.titleKey,
                                            entry.episode.episode.episodeKey
                                        )
                                    }
                                )
                            }
                        }

                        if (uiState.watchlist.isNotEmpty()) {
                            item(key = "your_watchlist") {
                                EpisodicPosterRail(
                                    title = "Your Watchlist",
                                    items = uiState.watchlist.take(15),
                                    onItemClick = { onOpenTitleDetail(it.title.titleKey) },
                                    onSeeAllClick = {
                                        onOpenCollection("watchlist", experience.id, "Your Watchlist")
                                    }
                                )
                            }
                        }

                        if (uiState.favorites.isNotEmpty()) {
                            item(key = "favorites_rail") {
                                EpisodicPosterRail(
                                    title = "Favorites",
                                    items = uiState.favorites.take(15),
                                    onItemClick = { onOpenTitleDetail(it.title.titleKey) },
                                    onSeeAllClick = {
                                        onOpenCollection("favorites", experience.id, "Favorites")
                                    }
                                )
                            }
                        }

                        if (uiState.latestAdded.isNotEmpty()) {
                            val latestTitle = when (experience) {
                                AppExperience.ANIME -> "Latest Anime"
                                AppExperience.MOVIES -> "Latest Movies"
                                else -> "Latest Shows"
                            }
                            item(key = "latest_added") {
                                EpisodicPosterRail(
                                    title = latestTitle,
                                    items = uiState.latestAdded.take(15),
                                    onItemClick = { onOpenTitleDetail(it.title.titleKey) },
                                    onSeeAllClick = {
                                        onOpenCollection("all", experience.id, latestTitle)
                                    }
                                )
                            }
                        }

                        items(uiState.genreSections, key = { "genre_${it.genre}" }) { section ->
                            EpisodicPosterRail(
                                title = "More in ${section.genre}",
                                items = section.items.take(15),
                                onItemClick = { onOpenTitleDetail(it.title.titleKey) },
                                onSeeAllClick = {
                                    onOpenCollection("genre", section.genre, section.genre)
                                }
                            )
                        }
                    }
                }
            }

            MultiboxSpaceTopBar(
                experience = experience,
                onSwitchExperience = onSwitchExperience,
                onOpenSettings = onOpenSettings,
                scrimAlpha = if (hasHeroBackdrop) (1f - (pullFraction / 0.25f)).coerceIn(0f, 1f) else 1f,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

@Composable
private fun EpisodicOnboardingCard(
    experience: AppExperience,
    hasBotChannels: Boolean,
    isSyncing: Boolean,
    onSync: () -> Unit,
    onOpenTelegramCatalog: () -> Unit,
    onOpenAccounts: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (label, subtitle) = when (experience) {
        AppExperience.ANIME -> "Anime" to
            "Assign Telegram channels for Anime, match metadata via AniList/Sonarr/Trakt, and pick up every episode right where you left off."
        AppExperience.MOVIES -> "Movies" to
            "Assign Telegram channels for Movies, match metadata via Radarr/Trakt/TMDb, and pick up every film right where you left off."
        else -> "Shows" to
            "Assign Telegram channels for Shows, match metadata via Sonarr/Trakt, and pick up every episode right where you left off."
    }
    Card(
        shape = AbsoluteSmoothCornerShape(26.dp, 60),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Your $label hub is ready",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasBotChannels) {
                    Button(
                        onClick = onSync,
                        enabled = !isSyncing,
                        shape = CircleShape
                    ) {
                        Text(if (isSyncing) "Syncing..." else "Scan Channels")
                    }
                } else {
                    Button(onClick = onOpenTelegramCatalog, shape = CircleShape) {
                        Text("Assign Channels")
                    }
                }
                OutlinedButton(onClick = onOpenAccounts, shape = CircleShape) {
                    Text("Accounts")
                }
            }
        }
    }
}
