@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.video

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import com.hitarashi.multibox.shared.ui.components.ViewportGridEnrichmentEffect
import com.hitarashi.multibox.shared.ui.components.collectWindowItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExpandedFullScreenContainedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberContainedSearchBarState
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
import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.lookupTokens
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoHubViewModel
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@Composable
fun WatchSearchScreen(
    paddingValuesParent: PaddingValues = PaddingValues(),
    onOpenTitleDetail: (titleKey: String) -> Unit,
    searchFocusRequests: Flow<Unit> = emptyFlow(),
    consumePendingSearchFocus: () -> Boolean = { false },
    viewModel: VideoHubViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val onlineHits by viewModel.onlineSearchResults.collectAsStateWithLifecycle()
    val isSearchingOnline by viewModel.isSearchingOnline.collectAsStateWithLifecycle()
    val query = uiState.searchQuery
    var selectedGenre by rememberSaveable { mutableStateOf<String?>(null) }

    val label = when (uiState.activeExperience) {
        AppExperience.ANIME -> "Anime"
        AppExperience.MOVIES -> "Movies"
        else -> "Shows"
    }
    val bottomPadding = paddingValuesParent.calculateBottomPadding() + 132.dp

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

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .distinctUntilChanged()
            .collect { current -> viewModel.setSearchQuery(current) }
    }

    val visibleItems = remember(uiState.filteredTitles, selectedGenre) {
        val g = selectedGenre
        if (g == null) {
            uiState.filteredTitles
        } else {
            uiState.filteredTitles.filter { item ->
                item.genres.any { it.equals(g, ignoreCase = true) }
            }
        }
    }

    val popularSuggestions = remember(uiState.spaceTitles) {
        uiState.spaceTitles
            .sortedByDescending { it.title.rating ?: 0f }
            .take(6)
    }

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
                    text = "Search $label & genres...",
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
        WatchExpandedSearchSuggestions(
            query = query,
            genres = uiState.genreSections.map { it.genre to it.items.size },
            popularTitles = popularSuggestions,
            matchingTitles = visibleItems,
            allSpaceTitles = uiState.spaceTitles,
            onlineHits = onlineHits,
            isSearchingOnline = isSearchingOnline,
            onSelectGenre = { genre ->
                selectedGenre = genre
                scope.launch { searchBarState.animateToCollapsed() }
            },
            onOpenTitle = { titleKey ->
                scope.launch { searchBarState.animateToCollapsed() }
                onOpenTitleDetail(titleKey)
            },
            onOpenOnlineHit = { hit, localMatch ->
                scope.launch { searchBarState.animateToCollapsed() }
                val targetKey = localMatch?.title?.titleKey ?: viewModel.openOnlineSearchHit(hit)
                onOpenTitleDetail(targetKey)
            }
        )
    }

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
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )

        if (uiState.genreSections.isNotEmpty()) {
            val genreOptions = remember(uiState.genreSections) {
                listOf<String?>(null) + uiState.genreSections.map { it.genre }
            }
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = genreOptions,
                    key = { it ?: "__all__" }
                ) { genre ->
                    val optionLabel = genre ?: "All"
                    val selected = selectedGenre.equals(genre, ignoreCase = true) ||
                        (genre == null && selectedGenre == null)
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = {
                            selectedGenre = if (genre != null && selected) null else genre
                        },
                        modifier = Modifier.height(36.dp),
                        shapes = ToggleButtonDefaults.shapesFor(36.dp),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        elevation = null
                    ) {
                        if (selected) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Check,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            text = optionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (visibleItems.isEmpty() && onlineHits.isEmpty() && !isSearchingOnline) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (query.isBlank()) "No $label in catalog yet" else "No results for \"$query\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val gridState = rememberLazyGridState()
            ViewportGridEnrichmentEffect(gridState = gridState) { range ->
                val keys = collectWindowItems(range, visibleItems.size) { index ->
                    visibleItems.getOrNull(index)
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
                items(visibleItems, key = { it.title.titleKey }) { item ->
                    EpisodicPosterCard(
                        media = item,
                        onClick = { onOpenTitleDetail(item.title.titleKey) }
                    )
                }

                if (query.trim().length >= 2 && (isSearchingOnline || onlineHits.isNotEmpty())) {
                    item(
                        key = "watch_online_header",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = if (visibleItems.isNotEmpty()) 8.dp else 0.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Online Results",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isSearchingOnline) {
                                CircularWavyProgressIndicator(
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (onlineHits.isNotEmpty()) {
                        item(
                            key = "watch_online_list",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                onlineHits.forEachIndexed { idx, hit ->
                                    val localMatch = findLocalVideoMatch(uiState.spaceTitles, hit)
                                    WatchOnlineSearchResultRow(
                                        hit = hit,
                                        inLibrary = localMatch != null,
                                        index = idx,
                                        totalCount = onlineHits.size,
                                        onClick = {
                                            val targetKey = localMatch?.title?.titleKey
                                                ?: viewModel.openOnlineSearchHit(hit)
                                            onOpenTitleDetail(targetKey)
                                        }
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
private fun WatchExpandedSearchSuggestions(
    query: String,
    genres: List<Pair<String, Int>>,
    popularTitles: List<MediaTitleWithStreams>,
    matchingTitles: List<MediaTitleWithStreams>,
    allSpaceTitles: List<MediaTitleWithStreams>,
    onlineHits: List<MediaSearchHit>,
    isSearchingOnline: Boolean,
    onSelectGenre: (String) -> Unit,
    onOpenTitle: (String) -> Unit,
    onOpenOnlineHit: (MediaSearchHit, MediaTitleWithStreams?) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (query.isBlank()) {
            if (genres.isNotEmpty()) {
                item(key = "genres_header") {
                    Text(
                        text = "Browse by Genre",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                item(key = "genres_group") {
                    val topGenres = genres.take(6)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        topGenres.forEachIndexed { index, (genre, count) ->
                            SegmentedListItem(
                                onClick = { onSelectGenre(genre) },
                                shapes = ListItemDefaults.segmentedShapes(index = index, count = topGenres.size),
                                colors = ListItemDefaults.segmentedColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                                leadingContent = {
                                    SymbolIcon(
                                        symbol = MaterialSymbols.Category,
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
                                    SymbolIcon(
                                        symbol = MaterialSymbols.ChevronRight,
                                        contentDescription = null
                                    )
                                },
                                content = {
                                    Text(text = genre, fontWeight = FontWeight.Medium)
                                }
                            )
                        }
                    }
                }
            }

            if (popularTitles.isNotEmpty()) {
                item(key = "popular_header") {
                    Text(
                        text = "Top Rated in Library",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                item(key = "popular_group") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        popularTitles.forEachIndexed { index, item ->
                            WatchSearchResultSegmentedRow(
                                item = item,
                                index = index,
                                totalCount = popularTitles.size,
                                onClick = { onOpenTitle(item.title.titleKey) }
                            )
                        }
                    }
                }
            }
        } else if (matchingTitles.isEmpty() && onlineHits.isEmpty() && !isSearchingOnline) {
            item(key = "search_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No results for \"$query\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            if (matchingTitles.isNotEmpty()) {
                item(key = "results_count") {
                    Text(
                        text = "In Library · ${matchingTitles.size}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                item(key = "results_group") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        matchingTitles.forEachIndexed { index, item ->
                            WatchSearchResultSegmentedRow(
                                item = item,
                                index = index,
                                totalCount = matchingTitles.size,
                                onClick = { onOpenTitle(item.title.titleKey) }
                            )
                        }
                    }
                }
            }
            if (query.trim().length >= 2 && (isSearchingOnline || onlineHits.isNotEmpty())) {
                item(key = "expanded_online_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Online Results",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isSearchingOnline) {
                            CircularWavyProgressIndicator(modifier = Modifier.size(16.dp))
                        }
                    }
                }
                if (onlineHits.isNotEmpty()) {
                    item(key = "expanded_online_group") {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            onlineHits.forEachIndexed { index, hit ->
                                val localMatch = findLocalVideoMatch(allSpaceTitles, hit)
                                WatchOnlineSearchResultRow(
                                    hit = hit,
                                    inLibrary = localMatch != null,
                                    index = index,
                                    totalCount = onlineHits.size,
                                    onClick = { onOpenOnlineHit(hit, localMatch) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun findLocalVideoMatch(
    library: List<MediaTitleWithStreams>,
    hit: MediaSearchHit
): MediaTitleWithStreams? {
    val canonicalKey = hit.ids.canonicalTitleKey(hit.type)
    library.firstOrNull { it.title.titleKey == canonicalKey }?.let { return it }
    val hitTokens = hit.ids.lookupTokens(hit.type).toSet()
    if (hitTokens.isNotEmpty()) {
        library.firstOrNull { item ->
            item.title.lookupTokens().any { token -> token in hitTokens }
        }?.let { return it }
    }
    return library.firstOrNull { item ->
        item.title.mediaType == hit.type.wireValue &&
            item.title.title.equals(hit.title, ignoreCase = true) &&
            (hit.releaseYear == null || item.title.releaseYear == null || item.title.releaseYear == hit.releaseYear)
    }
}

@Composable
private fun WatchOnlineSearchResultRow(
    hit: MediaSearchHit,
    inLibrary: Boolean,
    index: Int,
    totalCount: Int,
    onClick: () -> Unit
) {
    val isDark = LocalMultiboxDarkTheme.current
    val imageOutline = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f)
    val poster = hit.posterUrl

    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = totalCount),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = {
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .aspectRatio(0.67f)
                    .clip(AbsoluteSmoothCornerShape(8.dp, 60))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .border(0.8.dp, imageOutline, AbsoluteSmoothCornerShape(8.dp, 60)),
                contentAlignment = Alignment.Center
            ) {
                var failed by remember(poster) { mutableStateOf(false) }
                if (!poster.isNullOrBlank() && !failed) {
                    AsyncImage(
                        model = poster,
                        contentDescription = hit.title,
                        contentScale = ContentScale.Crop,
                        onError = { failed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val icon = when (hit.type) {
                        VideoMediaType.MOVIE -> MaterialSymbols.Movie
                        VideoMediaType.ANIME -> MaterialSymbols.AutoAwesome
                        VideoMediaType.SHOW -> MaterialSymbols.Tv
                    }
                    SymbolIcon(
                        symbol = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        supportingContent = {
            val parts = buildList {
                add(hit.type.displayLabel)
                hit.releaseYear?.let { add(it.toString()) }
                add(if (inLibrary) "In Library" else "Not available yet")
            }
            Text(
                text = parts.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = if (inLibrary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingContent = {
            SymbolIcon(
                symbol = MaterialSymbols.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        },
        content = {
            Text(
                text = hit.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}

@Composable
private fun WatchSearchResultSegmentedRow(
    item: MediaTitleWithStreams,
    index: Int,
    totalCount: Int,
    onClick: () -> Unit
) {
    val isDark = LocalMultiboxDarkTheme.current
    val imageOutline = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f)
    val poster = item.title.posterUrl ?: item.title.backdropUrl
    val mediaType = VideoMediaType.fromWire(item.title.mediaType) ?: VideoMediaType.SHOW

    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = totalCount),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = {
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .aspectRatio(0.67f)
                    .clip(AbsoluteSmoothCornerShape(8.dp, 60))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .border(0.8.dp, imageOutline, AbsoluteSmoothCornerShape(8.dp, 60)),
                contentAlignment = Alignment.Center
            ) {
                var failed by remember(poster) { mutableStateOf(false) }
                if (!poster.isNullOrBlank() && !failed) {
                    AsyncImage(
                        model = poster,
                        contentDescription = item.title.title,
                        contentScale = ContentScale.Crop,
                        onError = { failed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val icon = when (mediaType) {
                        VideoMediaType.MOVIE -> MaterialSymbols.Movie
                        VideoMediaType.ANIME -> MaterialSymbols.AutoAwesome
                        VideoMediaType.SHOW -> MaterialSymbols.Tv
                    }
                    SymbolIcon(
                        symbol = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        supportingContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item.title.releaseYear?.let { yr ->
                    Text(
                        text = yr.toString(),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                    )
                }
                item.title.rating?.takeIf { it > 0f }?.let { r ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFD54F),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${(r * 10f).toInt() / 10}.${kotlin.math.abs((r * 10f).toInt() % 10)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
                if (item.genres.isNotEmpty()) {
                    Text(
                        text = item.genres.take(2).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        trailingContent = {
            SymbolIcon(
                symbol = MaterialSymbols.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        },
        content = {
            Text(
                text = item.title.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}
