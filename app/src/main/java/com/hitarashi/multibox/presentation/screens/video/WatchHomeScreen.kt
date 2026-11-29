@file:OptIn(ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.presentation.screens.video

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.hitarashi.multibox.presentation.components.ExpressivePullToRefreshBox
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.presentation.viewmodel.VideoHubViewModel
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/**
 * Reefin-inspired Material 3 Expressive Episodic Home screen for Series & Anime.
 * Uses the user's wallpaper/Material You theme on Home while matching Reefin's visual hierarchy.
 */
@Composable
fun WatchHomeScreen(
    paddingValuesParent: PaddingValues,
    onOpenSidebar: () -> Unit,
    onSwitchExperience: (AppExperience) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenTelegramCatalog: () -> Unit,
    onOpenCollection: (collectionKind: String, collectionValue: String, title: String) -> Unit,
    onOpenTitleDetail: (titleKey: String) -> Unit,
    onPlayEpisode: (titleKey: String, episodeKey: String) -> Unit,
    viewModel: VideoHubViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSpaceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    val experience = uiState.activeExperience
    val isAnime = experience == AppExperience.ANIME
    val bottomPadding = paddingValuesParent.calculateBottomPadding() + 132.dp
    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    val heroItems = uiState.heroCarouselItems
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
        containerColor = bgColor
    ) { _ ->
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
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    if (uiState.spaceTitles.isEmpty()) {
                        item(key = "empty_space") {
                            EpisodicOnboardingCard(
                                isAnime = isAnime,
                                hasBotChannels = uiState.hasBotChannels,
                                isSyncing = uiState.isSyncing,
                                onSync = { viewModel.syncCatalog() },
                                onOpenTelegramCatalog = onOpenTelegramCatalog,
                                onOpenAccounts = onOpenAccounts,
                                modifier = Modifier
                                    .padding(top = 112.dp)
                                    .padding(horizontal = 16.dp)
                            )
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
                            val latestTitle = if (isAnime) "Latest Anime" else "Latest Shows"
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

                EpisodicTopBar(
                    experience = experience,
                    isSyncing = uiState.isSyncing,
                    onMenuClick = onOpenSidebar,
                    onSpacePillClick = { showSpaceSheet = true },
                    onSyncClick = { viewModel.syncCatalog() },
                    onAccountsClick = onOpenAccounts,
                    scrimAlpha = if (hasHeroBackdrop) (1f - (pullFraction / 0.25f)).coerceIn(0f, 1f) else 1f,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }

    if (showSpaceSheet) {
        ModalBottomSheet(onDismissRequest = { showSpaceSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Switch Space",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
                listOf(
                    Triple(AppExperience.MUSIC, "Music", Icons.Rounded.MusicNote),
                    Triple(AppExperience.MOVIES, "Movies", Icons.Rounded.Movie),
                    Triple(AppExperience.SHOWS, "Series", Icons.Rounded.Tv),
                    Triple(AppExperience.ANIME, "Anime", Icons.Rounded.AutoAwesome),
                    Triple(AppExperience.COMICS, "Comics", Icons.AutoMirrored.Rounded.MenuBook)
                ).forEach { (target, title, icon) ->
                    val selected = target == experience
                    ListItem(
                        content = {
                            Text(
                                text = title,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingContent = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingContent = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else null,
                        modifier = Modifier.clickable {
                            showSpaceSheet = false
                            onSwitchExperience(target)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodicOnboardingCard(
    isAnime: Boolean,
    hasBotChannels: Boolean,
    isSyncing: Boolean,
    onSync: () -> Unit,
    onOpenTelegramCatalog: () -> Unit,
    onOpenAccounts: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (isAnime) "Anime" else "Series"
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
                text = "Assign Telegram channels for $label, match metadata via Sonarr/AniList/Trakt, and pick up every episode right where you left off.",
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
