@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import com.hitarashi.multibox.shared.ui.components.ViewportGridEnrichmentEffect
import com.hitarashi.multibox.shared.ui.components.collectWindowItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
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
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.shared.ui.components.CatalogSortBottomSheet
import com.hitarashi.multibox.shared.ui.components.CatalogSortOptionSpec
import com.hitarashi.multibox.shared.ui.components.CatalogSortSplitButton
import com.hitarashi.multibox.shared.ui.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoHubViewModel

private enum class EpisodicLibraryFilter(val label: String) {
    ALL("All"),
    WATCHLIST("Watchlist"),
    FAVORITES("Favorites"),
    WATCHING("Watching"),
    UNWATCHED("Unwatched"),
    COMPLETED("Completed"),
    DOWNLOADS("Downloaded")
}

private enum class EpisodicSortOption(
    val label: String,
    val shortLabel: String,
    val icon: MaterialSymbol,
    val ascendingHint: String,
    val descendingHint: String,
    val defaultDescending: Boolean
) {
    ADDED("Recently Added", "Recent", MaterialSymbols.Schedule, "Oldest added first", "Newest added first", true),
    TITLE("Title", "Title", MaterialSymbols.SortByAlpha, "A to Z", "Z to A", false),
    YEAR("Release Year", "Year", MaterialSymbols.CalendarToday, "Oldest year first", "Newest year first", true),
    RATING("Rating", "Rating", MaterialSymbols.StarOutline, "Lowest rated first", "Highest rated first", true);

    fun toSpec(): CatalogSortOptionSpec = CatalogSortOptionSpec(
        key = name,
        label = label,
        shortLabel = shortLabel,
        symbol = icon,
        ascendingHint = ascendingHint,
        descendingHint = descendingHint,
        defaultDescending = defaultDescending
    )
}

private fun sortEpisodicTitles(
    items: List<MediaTitleWithStreams>,
    option: EpisodicSortOption,
    descending: Boolean
): List<MediaTitleWithStreams> {
    val comparator = when (option) {
        EpisodicSortOption.ADDED -> compareBy<MediaTitleWithStreams> { it.title.updatedAt }
            .thenBy { it.title.title.lowercase() }
        EpisodicSortOption.TITLE -> compareBy<MediaTitleWithStreams> { it.title.title.lowercase() }
        EpisodicSortOption.YEAR -> compareBy<MediaTitleWithStreams> { it.title.releaseYear ?: 0 }
            .thenBy { it.title.title.lowercase() }
        EpisodicSortOption.RATING -> compareBy<MediaTitleWithStreams> { it.title.rating ?: 0f }
            .thenBy { it.title.title.lowercase() }
    }
    return if (descending) items.sortedWith(comparator.reversed()) else items.sortedWith(comparator)
}

private val EpisodicSortSpecs = EpisodicSortOption.entries.map { it.toSpec() }

@Composable
fun WatchLibraryScreen(
    paddingValuesParent: PaddingValues = PaddingValues(),
    onOpenTitleDetail: (titleKey: String) -> Unit,
    viewModel: VideoHubViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(EpisodicLibraryFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(EpisodicSortOption.ADDED) }
    var sortDescending by rememberSaveable { mutableStateOf(EpisodicSortOption.ADDED.defaultDescending) }
    var showSortSheet by remember { mutableStateOf(false) }

    val spaceLabel = when (uiState.activeExperience) {
        AppExperience.ANIME -> "Anime"
        AppExperience.MOVIES -> "Movies"
        else -> "Shows"
    }
    val bottomPadding = paddingValuesParent.calculateBottomPadding() + 132.dp

    val filteredAndSorted = remember(uiState.spaceTitles, filter, sort, sortDescending) {
        val base = when (filter) {
            EpisodicLibraryFilter.ALL -> uiState.spaceTitles
            EpisodicLibraryFilter.WATCHLIST -> uiState.spaceTitles.filter { it.title.isWatchlist }
            EpisodicLibraryFilter.FAVORITES -> uiState.spaceTitles.filter { it.title.isFavorite }
            EpisodicLibraryFilter.WATCHING -> uiState.spaceTitles.filter { media ->
                media.episodes.any { ep ->
                    val prog = ep.progress
                    prog != null && !prog.isWatched && prog.positionMs > 0L
                } ||
                    (media.episodes.any { it.progress?.isWatched == true } && media.episodes.any { it.progress?.isWatched != true })
            }
            EpisodicLibraryFilter.UNWATCHED -> uiState.spaceTitles.filter { media ->
                media.episodes.isNotEmpty() && media.episodes.all { it.progress?.isWatched != true }
            }
            EpisodicLibraryFilter.COMPLETED -> uiState.spaceTitles.filter { media ->
                media.episodes.isNotEmpty() && media.episodes.all { it.progress?.isWatched == true }
            }
            EpisodicLibraryFilter.DOWNLOADS -> uiState.spaceTitles.filter { media ->
                media.episodes.any { ep ->
                    ep.videoStreams.any { stream ->
                        val local = stream.localPath
                        !local.isNullOrBlank() && runCatching { FileSystem.SYSTEM.exists(local.toPath()) }.getOrDefault(false)
                    }
                }
            }
        }
        sortEpisodicTitles(base, sort, sortDescending)
    }

    ExpressivePullToRefreshBox(
        isRefreshing = uiState.isSyncing,
        onRefresh = { viewModel.syncCatalog() },
        respectStatusBarInset = true,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = spaceLabel,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                if (filteredAndSorted.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${filteredAndSorted.size}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            CatalogSortSplitButton(
                selectedOption = sort.toSpec(),
                descending = sortDescending,
                sheetExpanded = showSortSheet,
                onToggleDirection = { sortDescending = !sortDescending },
                onOpenOptions = { showSortSheet = true }
            )
        }

        val entries = EpisodicLibraryFilter.entries
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            itemsIndexed(entries, key = { _, e -> e.name }) { index, entry ->
                val selected = filter == entry
                ToggleButton(
                    checked = selected,
                    onCheckedChange = { filter = entry },
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    if (selected) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (filteredAndSorted.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No titles in ${filter.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val gridState = rememberLazyGridState()
            ViewportGridEnrichmentEffect(gridState = gridState) { range ->
                val keys = collectWindowItems(range, filteredAndSorted.size) { index ->
                    filteredAndSorted.getOrNull(index)
                        ?.takeIf { it.title.metadataFetchedAt == 0L || it.title.posterUrl.isNullOrBlank() }
                        ?.title
                        ?.titleKey
                }
                viewModel.enrichTitlesOnDemand(keys)
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = bottomPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredAndSorted, key = { it.title.titleKey }) { item ->
                    EpisodicPosterCard(
                        media = item,
                        onClick = { onOpenTitleDetail(item.title.titleKey) }
                    )
                }
            }
        }
        }
    }

    if (showSortSheet) {
        CatalogSortBottomSheet(
            options = EpisodicSortSpecs,
            selectedKey = sort.name,
            descending = sortDescending,
            onSelect = { key, nextDesc ->
                sort = EpisodicSortOption.valueOf(key)
                sortDescending = nextDesc
            },
            onDirectionChange = { sortDescending = it },
            onDismiss = { showSortSheet = false }
        )
    }
}

@Composable
fun WatchCollectionScreen(
    collectionKind: String,
    collectionValue: String,
    collectionTitle: String,
    onBackClick: () -> Unit,
    onOpenTitleDetail: (titleKey: String) -> Unit,
    viewModel: VideoHubViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var sortOption by rememberSaveable { mutableStateOf(EpisodicSortOption.ADDED) }
    var sortDescending by rememberSaveable { mutableStateOf(EpisodicSortOption.ADDED.defaultDescending) }
    var showSortSheet by remember { mutableStateOf(false) }

    val baseItems = remember(uiState.spaceTitles, collectionKind, collectionValue) {
        when (collectionKind) {
            "watchlist" -> uiState.spaceTitles.filter { it.title.isWatchlist }
            "favorites" -> uiState.spaceTitles.filter { it.title.isFavorite }
            "genre" -> uiState.spaceTitles.filter { item ->
                item.genres.any { it.equals(collectionValue, ignoreCase = true) }
            }
            else -> uiState.spaceTitles
        }
    }

    val sortedItems = remember(baseItems, sortOption, sortDescending) {
        sortEpisodicTitles(baseItems, sortOption, sortDescending)
    }

    ExpressivePullToRefreshBox(
        isRefreshing = uiState.isSyncing,
        onRefresh = { viewModel.syncCatalog() },
        respectStatusBarInset = true,
        modifier = Modifier.fillMaxSize()
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = collectionTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            SymbolIcon(MaterialSymbols.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        CatalogSortSplitButton(
                            selectedOption = sortOption.toSpec(),
                            descending = sortDescending,
                            sheetExpanded = showSortSheet,
                            onToggleDirection = { sortDescending = !sortDescending },
                            onOpenOptions = { showSortSheet = true },
                            compact = true,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                )
            }
        ) { innerPadding ->
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(sortedItems, key = { it.title.titleKey }) { item ->
                    EpisodicPosterCard(
                        media = item,
                        onClick = { onOpenTitleDetail(item.title.titleKey) }
                    )
                }
            }
        }
    }

    if (showSortSheet) {
        CatalogSortBottomSheet(
            options = EpisodicSortSpecs,
            selectedKey = sortOption.name,
            descending = sortDescending,
            onSelect = { key, nextDesc ->
                sortOption = EpisodicSortOption.valueOf(key)
                sortDescending = nextDesc
            },
            onDirectionChange = { sortDescending = it },
            onDismiss = { showSortSheet = false }
        )
    }
}
