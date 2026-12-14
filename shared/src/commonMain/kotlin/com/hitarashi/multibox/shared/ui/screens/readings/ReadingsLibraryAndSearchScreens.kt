@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.readings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.LaunchedEffect
import com.hitarashi.multibox.shared.ui.components.ViewportGridEnrichmentEffect
import com.hitarashi.multibox.shared.ui.components.collectWindowItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import com.hitarashi.multibox.shared.ui.components.CatalogSortBottomSheet
import com.hitarashi.multibox.shared.ui.components.CatalogSortOptionSpec
import com.hitarashi.multibox.shared.ui.components.CatalogSortSplitButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExpandedFullScreenContainedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberContainedSearchBarState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.readings.ReadingSeriesUiModel
import com.hitarashi.multibox.shared.ui.components.ExpressivePullToRefreshBox
import androidx.compose.material3.SnackbarHost
import com.hitarashi.multibox.shared.ui.components.rememberArtworkColorScheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingsHubViewModel
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private enum class ReadingLibraryFilter(val label: String) {
    ALL("All"),
    IN_LIBRARY("Reading List"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed"),
    DOWNLOADED("Offline")
}

private enum class ReadingLibrarySortOption(
    val label: String,
    val shortLabel: String,
    val icon: MaterialSymbol,
    val ascendingHint: String,
    val descendingHint: String,
    val defaultDescending: Boolean
) {
    UPDATED("Recently Updated", "Recent", MaterialSymbols.Schedule, "Oldest updated first", "Latest updated first", true),
    TITLE("Title", "Title", MaterialSymbols.SortByAlpha, "A to Z", "Z to A", false),
    CHAPTERS("Chapters", "Chapters", MaterialSymbols.FormatListNumbered, "Fewest chapters first", "Most chapters first", true),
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

private val ReadingSortSpecs = ReadingLibrarySortOption.entries.map { it.toSpec() }

@Composable
fun ReadingsLibraryScreen(
    paddingValuesParent: PaddingValues = PaddingValues(),
    onSwitchExperience: (AppExperience) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSeriesDetail: (seriesKey: String) -> Unit,
    viewModel: ReadingsHubViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeFilter by rememberSaveable { mutableStateOf(ReadingLibraryFilter.ALL) }
    var sortOption by rememberSaveable { mutableStateOf(ReadingLibrarySortOption.UPDATED) }
    var sortDescending by rememberSaveable { mutableStateOf(ReadingLibrarySortOption.UPDATED.defaultDescending) }
    var showSortSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    val bottomPadding = paddingValuesParent.calculateBottomPadding() + 132.dp

    val filtered = remember(uiState.allSeries, activeFilter, sortOption, sortDescending) {
        val base = when (activeFilter) {
            ReadingLibraryFilter.ALL -> uiState.allSeries
            ReadingLibraryFilter.IN_LIBRARY -> uiState.allSeries.filter { it.entity.isInLibrary }
            ReadingLibraryFilter.IN_PROGRESS -> uiState.allSeries.filter {
                it.readChaptersCount > 0 && it.readChaptersCount < it.totalChaptersCount
            }
            ReadingLibraryFilter.COMPLETED -> uiState.allSeries.filter {
                it.totalChaptersCount > 0 && it.readChaptersCount >= it.totalChaptersCount
            }
            ReadingLibraryFilter.DOWNLOADED -> uiState.allSeries.filter { it.downloadedCount > 0 }
        }
        val comparator = when (sortOption) {
            ReadingLibrarySortOption.UPDATED -> compareBy<ReadingSeriesUiModel> { it.entity.updatedAt }
                .thenBy { it.entity.title.lowercase() }
            ReadingLibrarySortOption.TITLE -> compareBy<ReadingSeriesUiModel> { it.entity.title.lowercase() }
            ReadingLibrarySortOption.CHAPTERS -> compareBy<ReadingSeriesUiModel> { it.totalChaptersCount }
                .thenBy { it.entity.title.lowercase() }
            ReadingLibrarySortOption.RATING -> compareBy<ReadingSeriesUiModel> { it.entity.rating ?: 0f }
                .thenBy { it.entity.title.lowercase() }
        }
        if (sortDescending) base.sortedWith(comparator.reversed()) else base.sortedWith(comparator)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { _ ->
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
                            text = "Library",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (filtered.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "${filtered.size}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    CatalogSortSplitButton(
                        selectedOption = sortOption.toSpec(),
                        descending = sortDescending,
                        sheetExpanded = showSortSheet,
                        onToggleDirection = { sortDescending = !sortDescending },
                        onOpenOptions = { showSortSheet = true }
                    )
                }

                val entries = ReadingLibraryFilter.entries
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    itemsIndexed(entries, key = { _, e -> e.name }) { index, filter ->
                        val selected = activeFilter == filter
                        ToggleButton(
                            checked = selected,
                            onCheckedChange = { activeFilter = filter },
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
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 28.dp)
                            .padding(bottom = bottomPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, ShapeCache.expressiveHero),
                            contentAlignment = Alignment.Center
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (activeFilter == ReadingLibraryFilter.ALL) {
                                "No titles in library yet"
                            } else {
                                "Nothing in ${activeFilter.label}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (activeFilter == ReadingLibraryFilter.ALL) {
                                "Pull down to refresh your library."
                            } else {
                                "Add titles to ${activeFilter.label.lowercase()} or switch back to All."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (activeFilter != ReadingLibraryFilter.ALL) {
                            Spacer(modifier = Modifier.height(14.dp))
                            FilledTonalButton(
                                onClick = { activeFilter = ReadingLibraryFilter.ALL },
                                shape = CircleShape
                            ) {
                                Text("Show All")
                            }
                        }
                    }
                } else {
                    val gridState = rememberLazyGridState()
                    ViewportGridEnrichmentEffect(gridState = gridState) { range ->
                        val keys = collectWindowItems(range, filtered.size) { index ->
                            filtered.getOrNull(index)
                                ?.takeIf { it.entity.metadataFetchedAt == 0L || it.entity.coverUrl.isNullOrBlank() }
                                ?.entity
                                ?.seriesKey
                        }
                        viewModel.enrichSeriesOnDemand(keys)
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
                        items(filtered, key = { it.entity.seriesKey }) { series ->
                            ReadingPosterCard(
                                series = series,
                                onClick = { onOpenSeriesDetail(series.entity.seriesKey) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        CatalogSortBottomSheet(
            options = ReadingSortSpecs,
            selectedKey = sortOption.name,
            descending = sortDescending,
            onSelect = { key, nextDesc ->
                sortOption = ReadingLibrarySortOption.valueOf(key)
                sortDescending = nextDesc
            },
            onDirectionChange = { sortDescending = it },
            onDismiss = { showSortSheet = false }
        )
    }
}

@Composable
fun ReadingsSearchScreen(
    paddingValuesParent: PaddingValues = PaddingValues(),
    initialTag: String? = null,
    onSwitchExperience: (AppExperience) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSeriesDetail: (seriesKey: String) -> Unit,
    searchFocusRequests: Flow<Unit> = emptyFlow(),
    consumePendingSearchFocus: () -> Boolean = { false },
    viewModel: ReadingsHubViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterType by viewModel.searchFilterType.collectAsStateWithLifecycle()
    val onlineHits by viewModel.onlineSearchResults.collectAsStateWithLifecycle()
    val isSearchingOnline by viewModel.isSearchingOnline.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val searchBarState = rememberContainedSearchBarState()
    val textFieldState = rememberTextFieldState(initialText = query)
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    suspend fun focusAndOpenSearch() {
        searchBarState.animateToExpanded()
        delay(60L)
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    LaunchedEffect(Unit) {
        if (consumePendingSearchFocus()) {
            focusAndOpenSearch()
        }
        searchFocusRequests.collect {
            consumePendingSearchFocus()
            focusAndOpenSearch()
        }
    }

    LaunchedEffect(initialTag) {
        val tag = initialTag?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        textFieldState.setTextAndPlaceCursorAtEnd(tag)
        viewModel.onSearchQueryChange(tag)
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .distinctUntilChanged()
            .collect { current -> viewModel.onSearchQueryChange(current) }
    }

    val localMatches = remember(uiState.allSeries, query, filterType) {
        val q = query.trim()
        uiState.allSeries.filter { s ->
            val typeOk = filterType == null || s.type == filterType
            val textOk = q.isEmpty() ||
                s.entity.title.contains(q, ignoreCase = true) ||
                s.authors.any { it.contains(q, ignoreCase = true) } ||
                s.artists.any { it.contains(q, ignoreCase = true) } ||
                s.publishers.any { it.contains(q, ignoreCase = true) } ||
                s.genres.any { it.contains(q, ignoreCase = true) } ||
                s.tags.any { it.contains(q, ignoreCase = true) }
            typeOk && textOk
        }
    }

    val typeChips = remember {
        listOf(
            null to "All",
            ReadingMediaType.MANGA to "Manga",
            ReadingMediaType.MANHWA to "Manhwa",
            ReadingMediaType.WEBTOON to "Webtoon",
            ReadingMediaType.COMIC to "Comic",
            ReadingMediaType.LIGHT_NOVEL to "Light Novel"
        )
    }

    val bottomPadding = paddingValuesParent.calculateBottomPadding() + 132.dp
    val isExpanded = searchBarState.currentValue == SearchBarValue.Expanded ||
        searchBarState.targetValue == SearchBarValue.Expanded
    val barColors = SearchBarDefaults.containedColors(searchBarState)

    val inputField = @Composable {
        SearchBarDefaults.InputField(
            textFieldState = textFieldState,
            searchBarState = searchBarState,
            modifier = Modifier.focusRequester(focusRequester),
            colors = barColors.inputFieldColors,
            onSearch = { scope.launch { searchBarState.animateToCollapsed() } },
            placeholder = {
                Text(
                    text = "Search library & AniList / MangaDex / MAL…",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                if (isExpanded) {
                    IconButton(onClick = { scope.launch { searchBarState.animateToCollapsed() } }) {
                        SymbolIcon(
                            symbol = MaterialSymbols.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                } else {
                    SymbolIcon(
                        symbol = MaterialSymbols.Search,
                        contentDescription = null
                    )
                }
            },
            trailingIcon = {
                if (textFieldState.text.isNotEmpty()) {
                    IconButton(onClick = { textFieldState.clearText() }) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Close,
                            contentDescription = "Clear search"
                        )
                    }
                }
            }
        )
    }

    ExpandedFullScreenContainedSearchBar(
        state = searchBarState,
        inputField = inputField,
        colors = barColors
    ) {
        ReadingsExpandedSearchContent(
            query = query,
            librarySeries = uiState.allSeries,
            matchingLocal = localMatches,
            onlineHits = onlineHits,
            isSearchingOnline = isSearchingOnline,
            onPickTypeFilter = { chosen ->
                viewModel.onSearchTypeFilterChange(chosen)
                scope.launch { searchBarState.animateToCollapsed() }
            },
            onOpenSeries = { seriesKey ->
                scope.launch { searchBarState.animateToCollapsed() }
                onOpenSeriesDetail(seriesKey)
            },
            onOpenOnlineHit = { hit, local ->
                scope.launch { searchBarState.animateToCollapsed() }
                val targetKey = local?.entity?.seriesKey ?: viewModel.openOnlineSearchHit(hit)
                onOpenSeriesDetail(targetKey)
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
        ) {
            SearchBar(
                state = searchBarState,
                inputField = inputField,
                colors = barColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(typeChips, key = { _, pair -> pair.first?.name ?: "__all__" }) { _, (t, label) ->
                    val selected = filterType == t
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = {
                            val next = if (t != null && selected) null else t
                            viewModel.onSearchTypeFilterChange(next)
                        },
                        modifier = Modifier.height(38.dp),
                        shapes = ToggleButtonDefaults.shapesFor(38.dp),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        elevation = null
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (localMatches.isNotEmpty()) {
                    item(key = "hdr_local") {
                        LaunchedEffect(localMatches) {
                            val keys = localMatches.take(20)
                                .filter { it.entity.metadataFetchedAt == 0L || it.entity.coverUrl.isNullOrBlank() }
                                .map { it.entity.seriesKey }
                            if (keys.isNotEmpty()) {
                                viewModel.enrichSeriesOnDemand(keys)
                            }
                        }
                        Text(
                            text = if (query.isBlank()) "In Your Library" else "Library Matches",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    item(key = "local_group") {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            localMatches.forEachIndexed { idx, s ->
                                SearchReadingSegmentedItem(
                                    title = s.entity.title,
                                    subtitle = (s.authors + listOf("${s.totalChaptersCount} ch"))
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    typeLabel = s.type.displayLabel,
                                    rating = s.entity.rating,
                                    coverUrl = s.entity.coverUrl,
                                    inLibrary = true,
                                    index = idx,
                                    totalCount = localMatches.size,
                                    onClick = { onOpenSeriesDetail(s.entity.seriesKey) }
                                )
                            }
                        }
                    }
                }

                if (isSearchingOnline) {
                    item(key = "searching_online") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                        ) {
                            LoadingIndicator(modifier = Modifier.size(22.dp))
                            Text(
                                text = "Searching AniList, MangaDex, MangaUpdates & Jikan…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (onlineHits.isNotEmpty()) {
                    item(key = "hdr_online") {
                        Text(
                            text = "Catalog Results",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                    }
                    item(key = "online_group") {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            onlineHits.forEachIndexed { idx, hit ->
                                val localMatch = findLocalSeriesMatch(uiState.allSeries, hit)
                                val subParts = buildList {
                                    hit.releaseYear?.let { add(it.toString()) }
                                    hit.chaptersCount?.let { add("$it ch") }
                                    if (localMatch != null) add("In Library")
                                }.joinToString(" · ")
                                SearchReadingSegmentedItem(
                                    title = hit.title,
                                    subtitle = subParts.ifBlank { hit.overview?.take(80).orEmpty() },
                                    typeLabel = hit.type.displayLabel,
                                    rating = hit.rating,
                                    coverUrl = hit.coverUrl,
                                    inLibrary = localMatch != null,
                                    index = idx,
                                    totalCount = onlineHits.size,
                                    onClick = {
                                        val targetKey = localMatch?.entity?.seriesKey ?: viewModel.openOnlineSearchHit(hit)
                                        onOpenSeriesDetail(targetKey)
                                    }
                                )
                            }
                        }
                    }
                }

                if (localMatches.isEmpty() && onlineHits.isEmpty() && !isSearchingOnline) {
                    item(key = "search_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, ShapeCache.expressiveHero),
                                contentAlignment = Alignment.Center
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = if (query.isBlank()) "Search manga, manhwa & novels" else "No results for \"$query\"",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Searches your library and AniList, MangaDex, MangaUpdates, Jikan & Kitsu.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingsExpandedSearchContent(
    query: String,
    librarySeries: List<ReadingSeriesUiModel>,
    matchingLocal: List<ReadingSeriesUiModel>,
    onlineHits: List<ReadingSearchHit>,
    isSearchingOnline: Boolean,
    onPickTypeFilter: (ReadingMediaType?) -> Unit,
    onOpenSeries: (String) -> Unit,
    onOpenOnlineHit: (ReadingSearchHit, ReadingSeriesUiModel?) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (query.isBlank()) {
            item(key = "quick_types_hdr") {
                Text(
                    text = "Browse by Format",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            item(key = "quick_types_group") {
                val quickTypes = listOf(
                    ReadingMediaType.MANGA,
                    ReadingMediaType.MANHWA,
                    ReadingMediaType.WEBTOON,
                    ReadingMediaType.LIGHT_NOVEL
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    quickTypes.forEachIndexed { idx, t ->
                        val count = librarySeries.count { it.type == t }
                        SegmentedListItem(
                            onClick = { onPickTypeFilter(t) },
                            shapes = ListItemDefaults.segmentedShapes(index = idx, count = quickTypes.size),
                            colors = ListItemDefaults.segmentedColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            leadingContent = {
                                SymbolIcon(
                                    symbol = MaterialSymbols.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = "$count ${if (count == 1) "title" else "titles"}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                                )
                            },
                            trailingContent = {
                                SymbolIcon(MaterialSymbols.ChevronRight, contentDescription = null)
                            },
                            content = { Text(t.displayLabel, fontWeight = FontWeight.Medium) }
                        )
                    }
                }
            }
        } else {
            if (matchingLocal.isNotEmpty()) {
                item(key = "exp_local") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        matchingLocal.forEachIndexed { idx, s ->
                            SearchReadingSegmentedItem(
                                title = s.entity.title,
                                subtitle = "${s.totalChaptersCount} ch · In Library",
                                typeLabel = s.type.displayLabel,
                                rating = s.entity.rating,
                                coverUrl = s.entity.coverUrl,
                                inLibrary = true,
                                index = idx,
                                totalCount = matchingLocal.size,
                                onClick = { onOpenSeries(s.entity.seriesKey) }
                            )
                        }
                    }
                }
            }
            if (isSearchingOnline) {
                item(key = "exp_loading") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        LoadingIndicator(modifier = Modifier.size(20.dp))
                        Text("Searching online catalogs…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (onlineHits.isNotEmpty()) {
                item(key = "exp_online") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        onlineHits.take(12).forEachIndexed { idx, hit ->
                            val localMatch = findLocalSeriesMatch(librarySeries, hit)
                            SearchReadingSegmentedItem(
                                title = hit.title,
                                subtitle = listOfNotNull(
                                    hit.releaseYear?.toString(),
                                    hit.chaptersCount?.let { "$it ch" }
                                ).joinToString(" · "),
                                typeLabel = hit.type.displayLabel,
                                rating = hit.rating,
                                coverUrl = hit.coverUrl,
                                inLibrary = localMatch != null,
                                index = idx,
                                totalCount = onlineHits.take(12).size,
                                onClick = { onOpenOnlineHit(hit, localMatch) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun findLocalSeriesMatch(
    librarySeries: List<ReadingSeriesUiModel>,
    hit: ReadingSearchHit
): ReadingSeriesUiModel? = librarySeries.firstOrNull { local ->
    (hit.ids.anilist != null && local.ids.anilist == hit.ids.anilist) ||
        (hit.ids.mal != null && local.ids.mal == hit.ids.mal) ||
        (hit.ids.md != null && local.ids.md == hit.ids.md)
}

@Composable
private fun SearchReadingSegmentedItem(
    title: String,
    subtitle: String,
    typeLabel: String,
    rating: Float?,
    coverUrl: String?,
    inLibrary: Boolean,
    index: Int,
    totalCount: Int,
    onClick: () -> Unit
) {
    val isDark = LocalMultiboxDarkTheme.current
    val outline = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f)
    val artScheme = rememberArtworkColorScheme(coverUrl)
    val typeBg by animateColorAsState(
        targetValue = artScheme.secondaryContainer,
        animationSpec = tween(260),
        label = "searchTypeBg"
    )
    val typeFg by animateColorAsState(
        targetValue = artScheme.onSecondaryContainer,
        animationSpec = tween(260),
        label = "searchTypeFg"
    )
    val ratingBg by animateColorAsState(
        targetValue = artScheme.tertiaryContainer,
        animationSpec = tween(260),
        label = "searchRatingBg"
    )
    val ratingFg by animateColorAsState(
        targetValue = artScheme.onTertiaryContainer,
        animationSpec = tween(260),
        label = "searchRatingFg"
    )

    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = totalCount),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        leadingContent = {
            Box(
                modifier = Modifier
                    .width(50.dp)
                    .aspectRatio(0.68f)
                    .clip(AbsoluteSmoothCornerShape(10.dp, 60))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .border(0.8.dp, outline, AbsoluteSmoothCornerShape(10.dp, 60))
            ) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = typeBg
                    ) {
                        Text(
                            text = typeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = typeFg,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    rating?.let { r ->
                        Surface(
                            shape = CircleShape,
                            color = ratingBg
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Star,
                                    contentDescription = null,
                                    tint = ratingFg,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "${(r * 10f).toInt() / 10}.${kotlin.math.abs((r * 10f).toInt() % 10)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = ratingFg
                                )
                            }
                        }
                    }
                }
            }
        },
        trailingContent = {
            if (inLibrary) {
                Surface(
                    shape = CircleShape,
                    color = artScheme.primaryContainer
                ) {
                    Text(
                        text = "In Library",
                        style = MaterialTheme.typography.labelSmall,
                        color = artScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            } else {
                SymbolIcon(
                    symbol = MaterialSymbols.ChevronRight,
                    contentDescription = null
                )
            }
        },
        content = {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}
