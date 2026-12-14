package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.paging.compose.LazyPagingItems
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val RESTORE_TIMEOUT_MS = 5_000L

@Composable
internal fun rememberRestoredLazyListState(items: LazyPagingItems<*>): LazyListState {
    val state = remember { LazyListState() }
    RestoreScroll(
        items = items,
        index = { state.firstVisibleItemIndex },
        offset = { state.firstVisibleItemScrollOffset },
        scrollTo = { index, offset -> state.scrollToItem(index, offset) }
    )
    return state
}

@Composable
internal fun rememberRestoredLazyGridState(items: LazyPagingItems<*>): LazyGridState {
    val state = remember { LazyGridState() }
    RestoreScroll(
        items = items,
        index = { state.firstVisibleItemIndex },
        offset = { state.firstVisibleItemScrollOffset },
        scrollTo = { index, offset -> state.scrollToItem(index, offset) }
    )
    return state
}

@Composable
private fun RestoreScroll(
    items: LazyPagingItems<*>,
    index: () -> Int,
    offset: () -> Int,
    scrollTo: suspend (Int, Int) -> Unit
) {
    var savedIndex by rememberSaveable { mutableIntStateOf(0) }
    var savedOffset by rememberSaveable { mutableIntStateOf(0) }
    var restored by remember { mutableStateOf(savedIndex == 0 && savedOffset == 0) }

    LaunchedEffect(Unit) {
        if (restored) return@LaunchedEffect
        val ready = withTimeoutOrNull(RESTORE_TIMEOUT_MS) { snapshotFlow { items.itemCount }.first { it > savedIndex } }
        if (ready != null && index() == 0 && offset() == 0) scrollTo(savedIndex, savedOffset)
        restored = true
    }

    LaunchedEffect(restored) {
        if (!restored) return@LaunchedEffect
        snapshotFlow { index() to offset() }.collect { (i, o) ->
            savedIndex = i
            savedOffset = o
        }
    }
}
