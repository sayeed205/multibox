package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val SORT_REFRESH_START_TIMEOUT_MS = 1_000L
private const val SORT_REFRESH_FINISH_TIMEOUT_MS = 10_000L

@Composable
internal fun ResetScrollOnSortChange(
    sortKey: String,
    items: LazyPagingItems<*>,
    scrollToTop: suspend () -> Unit
) {
    val currentScrollToTop by rememberUpdatedState(scrollToTop)
    var handledSortKey by remember { mutableStateOf(sortKey) }

    LaunchedEffect(sortKey) {
        if (sortKey == handledSortKey) return@LaunchedEffect
        handledSortKey = sortKey

        currentScrollToTop()

        val isRefreshing = snapshotFlow { items.loadState.refresh is LoadState.Loading }
        withTimeoutOrNull(SORT_REFRESH_START_TIMEOUT_MS) { isRefreshing.first { it } }
        withTimeoutOrNull(SORT_REFRESH_FINISH_TIMEOUT_MS) { isRefreshing.first { !it } }

        currentScrollToTop()
    }
}
