@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.data.model.Genre
import com.hitarashi.multibox.data.model.LibraryTabId
import com.hitarashi.multibox.data.model.StorageFilter
import com.hitarashi.multibox.shared.presentation.viewmodel.LibraryGenresState
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.screens.search.components.GenreCategoriesGrid
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight

@Composable
fun LibraryGenresTab(
    state: LibraryGenresState?,
    playerViewModel: SharedPlayerViewModel,
    bottomBarHeight: Dp,
    onGenreClick: (Genre) -> Unit,
    isSelectionMode: Boolean = false,
    selectedGenreIds: Set<String> = emptySet(),
    onGenreLongPress: (Genre) -> Unit = {},
    onGenreSelectionToggle: (Genre) -> Unit = {},
    getSelectionIndex: (String) -> Int? = { null }
) {
    val gridState = rememberLazyGridState()

    val sortKey = state?.sortOption?.storageKey
    var handledSortKey by remember { mutableStateOf(sortKey) }
    LaunchedEffect(sortKey) {
        if (sortKey == null || sortKey == handledSortKey) return@LaunchedEffect
        val isFirstLoad = handledSortKey == null
        handledSortKey = sortKey
        if (!isFirstLoad) gridState.scrollToItem(0)
    }

    when {
        state == null -> Box(modifier = Modifier.fillMaxSize())

        state.genres.isEmpty() -> LibraryExpressiveEmptyState(
            tabId = LibraryTabId.GENRES,
            storageFilter = StorageFilter.ALL,
            bottomBarHeight = bottomBarHeight
        )

        else -> {
            GenreCategoriesGrid(
                genres = state.genres,
                onGenreClick = onGenreClick,
                playerViewModel = playerViewModel,
                isSelectionMode = isSelectionMode,
                selectedGenreIds = selectedGenreIds,
                onGenreLongPress = onGenreLongPress,
                onGenreSelectionToggle = onGenreSelectionToggle,
                getSelectionIndex = getSelectionIndex,
                showHeader = false,
                showSongCount = true,
                horizontalPadding = 12.dp,
                contentPadding = PaddingValues(
                    bottom = bottomBarHeight + MiniPlayerHeight + 30.dp
                ),
                gridState = gridState
            )
        }
    }
}
