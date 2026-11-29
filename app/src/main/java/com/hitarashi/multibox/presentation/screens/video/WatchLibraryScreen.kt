@file:OptIn(ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.presentation.screens.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.presentation.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.presentation.viewmodel.VideoHubViewModel
import java.io.File

private enum class EpisodicLibraryFilter(val label: String) {
    ALL("All"),
    WATCHLIST("Watchlist"),
    FAVORITES("Favorites"),
    WATCHING("Watching"),
    UNWATCHED("Unwatched"),
    COMPLETED("Completed"),
    DOWNLOADS("Downloaded")
}

private enum class EpisodicSortOption(val label: String) {
    ADDED("Recently Added"),
    TITLE("Title (A-Z)"),
    YEAR("Release Year"),
    RATING("Rating")
}

@Composable
fun WatchLibraryScreen(
    paddingValuesParent: PaddingValues,
    onOpenSidebar: () -> Unit,
    onOpenTitleDetail: (titleKey: String) -> Unit,
    viewModel: VideoHubViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(EpisodicLibraryFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(EpisodicSortOption.ADDED) }
    var showSortDialog by remember { mutableStateOf(false) }

    val spaceLabel = if (uiState.activeExperience == AppExperience.ANIME) "Anime" else "Shows"
    val bottomPadding = paddingValuesParent.calculateBottomPadding() + 132.dp

    val filteredAndSorted = remember(uiState.spaceTitles, filter, sort) {
        val base = when (filter) {
            EpisodicLibraryFilter.ALL -> uiState.spaceTitles
            EpisodicLibraryFilter.WATCHLIST -> uiState.spaceTitles.filter { it.title.isWatchlist }
            EpisodicLibraryFilter.FAVORITES -> uiState.spaceTitles.filter { it.title.isFavorite }
            EpisodicLibraryFilter.WATCHING -> uiState.spaceTitles.filter { media ->
                media.episodes.any { it.progress != null && !it.progress.isWatched && it.progress.positionMs > 0L } ||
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
                        !local.isNullOrBlank() && File(local).exists()
                    }
                }
            }
        }
        when (sort) {
            EpisodicSortOption.ADDED -> base.sortedByDescending { it.title.updatedAt }
            EpisodicSortOption.TITLE -> base.sortedBy { it.title.title.lowercase() }
            EpisodicSortOption.YEAR -> base.sortedByDescending { it.title.releaseYear ?: 0 }
            EpisodicSortOption.RATING -> base.sortedByDescending { it.title.rating ?: 0f }
        }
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
            Surface(
                onClick = onOpenSidebar,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Open menu")
                }
            }
            Surface(
                onClick = { showSortDialog = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SortByAlpha, contentDescription = "Sort library")
                }
            }
        }

        Text(
            text = spaceLabel,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            items(EpisodicLibraryFilter.entries, key = { it.name }) { entry ->
                val selected = filter == entry
                FilterChip(
                    selected = selected,
                    onClick = { filter = entry },
                    leadingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    label = { Text(entry.label) },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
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
            LazyVerticalGrid(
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

    if (showSortDialog) {
        SortDialog(
            currentSort = sort,
            onSelect = {
                sort = it
                showSortDialog = false
            },
            onDismiss = { showSortDialog = false }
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
    viewModel: VideoHubViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var sortOption by rememberSaveable { mutableStateOf(EpisodicSortOption.ADDED) }
    var showSortDialog by remember { mutableStateOf(false) }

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

    val sortedItems = remember(baseItems, sortOption) {
        when (sortOption) {
            EpisodicSortOption.ADDED -> baseItems.sortedByDescending { it.title.updatedAt }
            EpisodicSortOption.TITLE -> baseItems.sortedBy { it.title.title.lowercase() }
            EpisodicSortOption.YEAR -> baseItems.sortedByDescending { it.title.releaseYear ?: 0 }
            EpisodicSortOption.RATING -> baseItems.sortedByDescending { it.title.rating ?: 0f }
        }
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
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSortDialog = true }) {
                            Icon(Icons.Rounded.SortByAlpha, contentDescription = "Sort")
                        }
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

    if (showSortDialog) {
        SortDialog(
            currentSort = sortOption,
            onSelect = {
                sortOption = it
                showSortDialog = false
            },
            onDismiss = { showSortDialog = false }
        )
    }
}

@Composable
private fun SortDialog(
    currentSort: EpisodicSortOption,
    onSelect: (EpisodicSortOption) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sort By") },
        text = {
            Column {
                EpisodicSortOption.entries.forEach { opt ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(opt) }
                            .padding(vertical = 8.dp)
                    ) {
                        RadioButton(
                            selected = currentSort == opt,
                            onClick = { onSelect(opt) }
                        )
                        Text(text = opt.label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
