@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.readings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBarsPadding
import com.hitarashi.multibox.data.telegram.TelegramBackfillScope
import com.hitarashi.multibox.shared.ui.components.TelegramBackfillStatusBanner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.readings.ReadingSeriesUiModel
import com.hitarashi.multibox.shared.ui.components.ExpressivePullToRefreshBox
import androidx.compose.material3.SnackbarHost
import com.hitarashi.multibox.shared.ui.components.MultiboxSpaceTopBar
import com.hitarashi.multibox.shared.ui.components.rememberArtworkColorScheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import com.hitarashi.multibox.shared.ui.screens.video.EpisodicPinnedHeroBackdrop
import com.hitarashi.multibox.shared.ui.screens.video.ReefinPillCtaButton
import com.hitarashi.multibox.shared.ui.screens.video.episodicHeroPullRevealBrush
import com.hitarashi.multibox.shared.presentation.viewmodel.ContinueReadingEntry
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingsHubViewModel
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import kotlinx.coroutines.delay

@Composable
fun ReadingsHomeScreen(
    paddingValuesParent: PaddingValues = PaddingValues(),
    onSwitchExperience: (AppExperience) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTelegramCatalog: () -> Unit,
    onOpenSeriesDetail: (seriesKey: String) -> Unit,
    onOpenChapterReader: (seriesKey: String, chapterKey: String) -> Unit,
    onOpenLibraryFiltered: () -> Unit = {},
    viewModel: ReadingsHubViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSourcesSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    val bottomPadding = paddingValuesParent.calculateBottomPadding() + 132.dp
    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    val heroItems = uiState.heroItems
    val hasHeroBackdrop = uiState.allSeries.isNotEmpty() && heroItems.isNotEmpty()
    val heroPagerState = rememberPagerState(pageCount = { heroItems.size.coerceAtLeast(1) })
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
    val heroPullScrimBrush = remember(bgColor) { episodicHeroPullRevealBrush(bgColor) }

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
                        val current = heroItems.getOrNull(heroPagerState.currentPage)
                        EpisodicPinnedHeroBackdrop(
                            artworkUrl = current?.entity?.bannerUrl ?: current?.entity?.coverUrl,
                            baseHeight = 390.dp,
                            pullOffsetPx = offsetPx,
                            pullFraction = pullFrac,
                            scrollUpPx = heroScrollUpPx,
                            topScrimAlpha = 0.25f,
                            midScrimStop = 0.50f,
                            midScrimAlpha = 0.45f,
                            endScrimStop = 0.90f,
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
                    if (uiState.allSeries.isEmpty()) {
                        item(key = "empty_readings") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(top = 80.dp, start = 16.dp, end = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TelegramBackfillStatusBanner(
                                    scope = TelegramBackfillScope.READINGS
                                )
                                ReadingsOnboardingCard(
                                    hasChannels = uiState.hasReadingChannels,
                                    isSyncing = uiState.isSyncing,
                                    onSync = { viewModel.syncCatalog() },
                                    onOpenSources = { showSourcesSheet = true },
                                    onOpenAccounts = onOpenAccounts
                                )
                            }
                        }
                    } else {
                        item(key = "hero_pager") {
                            ReadingsHeroPager(
                                items = heroItems,
                                pagerState = heroPagerState,
                                showArtwork = pullFraction <= 0.005f,
                                onReadClick = { series ->
                                    val ch = series.continueChapter
                                    if (ch != null) {
                                        onOpenChapterReader(series.entity.seriesKey, ch.entity.chapterKey)
                                    } else {
                                        onOpenSeriesDetail(series.entity.seriesKey)
                                    }
                                },
                                onDetailClick = { onOpenSeriesDetail(it.entity.seriesKey) }
                            )
                        }

                        item(key = "telegram_backfill_banner") {
                            TelegramBackfillStatusBanner(
                                scope = TelegramBackfillScope.READINGS,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }

                        if (uiState.continueReading.isNotEmpty()) {
                            item(key = "continue_reading") {
                                ContinueReadingRail(
                                    entries = uiState.continueReading,
                                    onEntryClick = { entry ->
                                        onOpenChapterReader(
                                            entry.series.entity.seriesKey,
                                            entry.chapter.entity.chapterKey
                                        )
                                    },
                                    onSeriesClick = { onOpenSeriesDetail(it.entity.seriesKey) }
                                )
                            }
                        }

                        if (uiState.librarySeries.isNotEmpty()) {
                            item(key = "library_rail") {
                                ReadingsPosterRail(
                                    title = "Reading List",
                                    items = uiState.librarySeries,
                                    onItemClick = { onOpenSeriesDetail(it.entity.seriesKey) },
                                    onSeeAllClick = onOpenLibraryFiltered
                                )
                            }
                        }

                        if (uiState.favoriteSeries.isNotEmpty()) {
                            item(key = "favorites_rail") {
                                ReadingsPosterRail(
                                    title = "Favorites",
                                    items = uiState.favoriteSeries,
                                    onItemClick = { onOpenSeriesDetail(it.entity.seriesKey) },
                                    onSeeAllClick = onOpenLibraryFiltered
                                )
                            }
                        }

                        if (uiState.latestSeries.isNotEmpty()) {
                            item(key = "latest_rail") {
                                LaunchedEffect(heroItems, uiState.latestSeries, uiState.typeSections) {
                                    val keys = buildList {
                                        addAll(heroItems)
                                        addAll(uiState.latestSeries.take(15))
                                        uiState.typeSections.take(3).forEach { sec ->
                                            addAll(sec.items.take(8))
                                        }
                                    }
                                        .filter { it.entity.metadataFetchedAt == 0L || it.entity.coverUrl.isNullOrBlank() }
                                        .map { it.entity.seriesKey }
                                        .distinct()
                                    if (keys.isNotEmpty()) {
                                        viewModel.enrichSeriesOnDemand(keys)
                                    }
                                }
                                ReadingsPosterRail(
                                    title = "Recently Added",
                                    items = uiState.latestSeries.take(15),
                                    onItemClick = { onOpenSeriesDetail(it.entity.seriesKey) }
                                )
                            }
                        }

                        items(uiState.typeSections, key = { "type_${it.title}" }) { section ->
                            ReadingsPosterRail(
                                title = section.title,
                                items = section.items.take(15),
                                onItemClick = { onOpenSeriesDetail(it.entity.seriesKey) }
                            )
                        }
                    }
                }
            }

            MultiboxSpaceTopBar(
                experience = uiState.activeExperience,
                onSwitchExperience = onSwitchExperience,
                onOpenSettings = onOpenSettings,
                scrimAlpha = if (hasHeroBackdrop) (1f - (pullFraction / 0.25f)).coerceIn(0f, 1f) else 1f,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (showSourcesSheet) {
        ReadingsSourcesBottomSheet(
            botHandle = uiState.botHandle,
            assignedChannels = uiState.assignedChannels,
            isRefreshing = uiState.isResyncingBot || uiState.isSyncing,
            onRefreshSources = { viewModel.resyncBotAndFolder() },
            onScanCatalog = { viewModel.syncCatalog() },
            onOpenAccounts = {
                showSourcesSheet = false
                onOpenAccounts()
            },
            onOpenMusicCatalog = {
                showSourcesSheet = false
                onOpenTelegramCatalog()
            },
            onDismiss = { showSourcesSheet = false }
        )
    }
}

@Composable
private fun ReadingsHeroPager(
    items: List<ReadingSeriesUiModel>,
    pagerState: PagerState,
    showArtwork: Boolean,
    onReadClick: (ReadingSeriesUiModel) -> Unit,
    onDetailClick: (ReadingSeriesUiModel) -> Unit
) {
    if (items.isEmpty()) return
    val backgroundColor = MaterialTheme.colorScheme.background
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()

    if (!isDragged && items.size > 1) {
        LaunchedEffect(pagerState, items.size) {
            while (true) {
                delay(6_000L)
                val next = if (pagerState.canScrollForward) pagerState.currentPage + 1 else 0
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(390.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val series = items.getOrNull(page) ?: return@HorizontalPager
            val artwork = series.entity.bannerUrl ?: series.entity.coverUrl
            val artScheme = rememberArtworkColorScheme(series.entity.coverUrl ?: artwork)
            val ctaContainer by animateColorAsState(
                targetValue = artScheme.primary,
                animationSpec = tween(durationMillis = 320),
                label = "readingsHeroCtaContainer"
            )
            val ctaContent by animateColorAsState(
                targetValue = artScheme.onPrimary,
                animationSpec = tween(durationMillis = 320),
                label = "readingsHeroCtaContent"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onDetailClick(series) }
            ) {
                if (showArtwork) {
                    if (!artwork.isNullOrBlank()) {
                        AsyncImage(
                            model = artwork,
                            contentDescription = series.entity.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.25f),
                                0.5f to backgroundColor.copy(alpha = 0.45f),
                                0.9f to backgroundColor.copy(alpha = 0.94f),
                                1.0f to backgroundColor
                            )
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 14.dp)
                ) {
                    Text(
                        text = series.entity.title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val creatorLine = (series.authors + series.artists).distinct().take(2).joinToString(" · ")
                    if (creatorLine.isNotBlank()) {
                        Text(
                            text = creatorLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val resumeCh = series.continueChapter
                        val ctaLabel = when {
                            resumeCh == null -> "Explore"
                            series.latestProgress != null -> "Resume ${resumeCh.compactCodeLabel}"
                            else -> "Start ${resumeCh.compactCodeLabel}"
                        }
                        ReefinPillCtaButton(
                            label = ctaLabel,
                            onClick = { onReadClick(series) },
                            containerColor = ctaContainer,
                            contentColor = ctaContent
                        )

                        if (items.size > 1) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(items.size) { idx ->
                                    val active = pagerState.currentPage == idx
                                    Box(
                                        modifier = Modifier
                                            .height(6.dp)
                                            .width(if (active) 20.dp else 6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (active) ctaContainer
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueReadingRail(
    entries: List<ContinueReadingEntry>,
    onEntryClick: (ContinueReadingEntry) -> Unit,
    onSeriesClick: (ReadingSeriesUiModel) -> Unit
) {
    val isDark = LocalMultiboxDarkTheme.current
    val coverOutline = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Continue Reading",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(entries, key = { it.series.entity.seriesKey }) { entry ->
                val artScheme = rememberArtworkColorScheme(entry.series.entity.coverUrl)
                val progressColor by animateColorAsState(
                    targetValue = artScheme.primary,
                    animationSpec = tween(durationMillis = 280),
                    label = "continueReadProgressColor"
                )
                Card(
                    shape = AbsoluteSmoothCornerShape(20.dp, 60),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .width(256.dp)
                        .clickable { onEntryClick(entry) }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .aspectRatio(0.68f)
                                .clip(AbsoluteSmoothCornerShape(10.dp, 60))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .border(0.8.dp, coverOutline, AbsoluteSmoothCornerShape(10.dp, 60))
                                .clickable { onSeriesClick(entry.series) }
                        ) {
                            AsyncImage(
                                model = entry.series.entity.coverUrl,
                                contentDescription = entry.series.entity.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = entry.series.entity.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.chapter.compactCodeLabel} · ${entry.pageLabel}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            LinearProgressIndicator(
                                progress = { entry.progressFraction },
                                color = progressColor,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReadingsPosterRail(
    title: String,
    items: List<ReadingSeriesUiModel>,
    onItemClick: (ReadingSeriesUiModel) -> Unit,
    onSeeAllClick: (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (onSeeAllClick != null) {
                Surface(
                    onClick = onSeeAllClick,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        SymbolIcon(
                            symbol = MaterialSymbols.ChevronRight,
                            contentDescription = "See all $title",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.entity.seriesKey }) { series ->
                ReadingPosterCard(series = series, onClick = { onItemClick(series) })
            }
        }
    }
}

@Composable
internal fun ReadingPosterCard(
    series: ReadingSeriesUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalMultiboxDarkTheme.current
    val coverOutline = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f)
    val posterUrl = series.entity.coverUrl ?: series.entity.bannerUrl
    val unread = (series.totalChaptersCount - series.readChaptersCount).coerceAtLeast(0)
    val badgeScheme = rememberArtworkColorScheme(posterUrl)
    val badgeBg by animateColorAsState(
        targetValue = badgeScheme.primaryContainer,
        animationSpec = tween(durationMillis = 280),
        label = "readingBadgeBg"
    )
    val badgeFg by animateColorAsState(
        targetValue = badgeScheme.onPrimaryContainer,
        animationSpec = tween(durationMillis = 280),
        label = "readingBadgeFg"
    )

    Column(
        modifier = modifier
            .width(134.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(AbsoluteSmoothCornerShape(16.dp, 60))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(0.8.dp, coverOutline, AbsoluteSmoothCornerShape(16.dp, 60))
        ) {
            val hasProgress = series.readChaptersCount in 1 until series.totalChaptersCount
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = series.entity.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.48f to Color.Black.copy(alpha = 0.56f),
                                1.0f to Color.Black.copy(alpha = 0.90f)
                            )
                        )
                )
                Text(
                    text = series.entity.title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.65f),
                            blurRadius = 4f
                        )
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(
                            start = 10.dp,
                            end = 10.dp,
                            bottom = if (hasProgress) 16.dp else 9.dp
                        )
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                    Text(
                        text = series.entity.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(
                            start = 10.dp,
                            end = 10.dp,
                            bottom = if (hasProgress) 16.dp else 10.dp
                        )
                    )
                }
            }

            if (unread > 0) {
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "$unread",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            if (series.entity.isInLibrary) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Bookmark,
                        contentDescription = "In Reading List",
                        tint = badgeScheme.primary,
                        modifier = Modifier.padding(4.dp).size(13.dp)
                    )
                }
            }

            if (hasProgress) {
                val frac = (series.readChaptersCount.toFloat() / series.totalChaptersCount.coerceAtLeast(1).toFloat()).coerceIn(0.03f, 1f)
                LinearProgressIndicator(
                    progress = { frac },
                    color = badgeScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.28f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }
        }

        val subLine = buildList {
            series.entity.releaseYear?.let { add(it.toString()) }
            series.entity.rating?.let { add("★ ${(it * 10f).toInt() / 10}.${kotlin.math.abs((it * 10f).toInt() % 10)}") }
        }.joinToString(" · ")
        Text(
            text = subLine.ifEmpty { " " },
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReadingsOnboardingCard(
    hasChannels: Boolean,
    isSyncing: Boolean,
    onSync: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenAccounts: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = AbsoluteSmoothCornerShape(28.dp, 60),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, ShapeCache.expressiveHero),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = "Your Readings library is ready",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (hasChannels) {
                    "Pull down or refresh to load chapters with AniList, MAL, MangaDex & MangaUpdates metadata."
                } else {
                    "Connect your account in Settings or Accounts to populate your reading library."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onSync,
                enabled = !isSyncing,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isSyncing) {
                    LoadingIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Refreshing Library…")
                } else {
                    SymbolIcon(MaterialSymbols.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Refresh Library")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenSources,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Text("Sources", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenAccounts,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Text("Trackers", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ReadingsSourcesBottomSheet(
    botHandle: String?,
    assignedChannels: List<TelegramAssignedChannel>,
    isRefreshing: Boolean,
    onRefreshSources: () -> Unit,
    onScanCatalog: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenMusicCatalog: () -> Unit,
    onDismiss: () -> Unit
) {
    val ordered = remember(assignedChannels) {
        assignedChannels.sortedWith(
            compareBy<TelegramAssignedChannel> { if (it.purpose == TelegramChannelPurpose.READINGS) 0 else 1 }
                .thenBy { it.purpose.displayLabel }
                .thenBy { it.title }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Library Sources",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = botHandle?.let {
                            "$it · ${ordered.size} source(s) configured"
                        } ?: "Connect an account to manage reading sources.",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onRefreshSources,
                        enabled = !isRefreshing,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        if (isRefreshing) {
                            LoadingIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Updating…", maxLines = 1)
                        } else {
                            SymbolIcon(MaterialSymbols.FolderShared, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh Sources", maxLines = 1)
                        }
                    }
                    FilledTonalButton(
                        onClick = onScanCatalog,
                        enabled = !isRefreshing,
                        shape = CircleShape,
                        modifier = Modifier.height(46.dp)
                    ) {
                        SymbolIcon(MaterialSymbols.Sync, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scan", maxLines = 1)
                    }
                }
            }

            if (ordered.isNotEmpty()) {
                item(key = "channels_group") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ordered.forEachIndexed { index, channel ->
                            val isReading = channel.purpose == TelegramChannelPurpose.READINGS
                            SegmentedListItem(
                                selected = isReading,
                                onClick = {
                                    if (channel.purpose.isMusicCatalog) {
                                        onOpenMusicCatalog()
                                    } else if (isReading) {
                                        onScanCatalog()
                                        onDismiss()
                                    }
                                },
                                shapes = ListItemDefaults.segmentedShapes(index = index, count = ordered.size),
                                colors = ListItemDefaults.segmentedColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                ),
                                leadingContent = {
                                    SymbolIcon(
                                        symbol = if (isReading) MaterialSymbols.MenuBook else MaterialSymbols.Hub,
                                        contentDescription = null,
                                        tint = if (isReading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = channel.purpose.displayLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                content = {
                                    Text(
                                        text = channel.title,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }

            item(key = "manage_accounts") {
                OutlinedButton(
                    onClick = onOpenAccounts,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 20.dp)
                        .height(46.dp)
                ) {
                    SymbolIcon(MaterialSymbols.Settings, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Manage Trackers & Accounts")
                }
            }
        }
    }
}
