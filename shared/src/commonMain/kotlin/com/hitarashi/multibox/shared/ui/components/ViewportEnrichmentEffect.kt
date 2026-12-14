package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull

private const val DEFAULT_VIEWPORT_DEBOUNCE_MS = 180L
private const val DEFAULT_LOOKAHEAD_ITEMS = 12

@Composable
fun ViewportListEnrichmentEffect(
    listState: LazyListState,
    lookaheadCount: Int = DEFAULT_LOOKAHEAD_ITEMS,
    debounceMillis: Long = DEFAULT_VIEWPORT_DEBOUNCE_MS,
    onIndicesInWindow: (IntRange) -> Unit,
) {
    ViewportWindowEffect(
        stateKey = listState,
        lookaheadCount = lookaheadCount,
        debounceMillis = debounceMillis,
        readBounds = {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty() || layoutInfo.totalItemsCount <= 0) {
                null
            } else {
                Triple(visible.first().index, visible.last().index, layoutInfo.totalItemsCount)
            }
        },
        onIndicesInWindow = onIndicesInWindow,
    )
}

@Composable
fun ViewportGridEnrichmentEffect(
    gridState: LazyGridState,
    lookaheadCount: Int = DEFAULT_LOOKAHEAD_ITEMS,
    debounceMillis: Long = DEFAULT_VIEWPORT_DEBOUNCE_MS,
    onIndicesInWindow: (IntRange) -> Unit,
) {
    ViewportWindowEffect(
        stateKey = gridState,
        lookaheadCount = lookaheadCount,
        debounceMillis = debounceMillis,
        readBounds = {
            val layoutInfo = gridState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty() || layoutInfo.totalItemsCount <= 0) {
                null
            } else {
                Triple(visible.first().index, visible.last().index, layoutInfo.totalItemsCount)
            }
        },
        onIndicesInWindow = onIndicesInWindow,
    )
}

@OptIn(FlowPreview::class)
@Composable
private fun ViewportWindowEffect(
    stateKey: Any,
    lookaheadCount: Int,
    debounceMillis: Long,
    readBounds: () -> Triple<Int, Int, Int>?,
    onIndicesInWindow: (IntRange) -> Unit,
) {
    val latestCallback by rememberUpdatedState(onIndicesInWindow)
    LaunchedEffect(stateKey, lookaheadCount, debounceMillis) {
        snapshotFlow {
            val (firstVisible, lastVisible, totalCount) = readBounds() ?: return@snapshotFlow null
            val maxIndex = totalCount - 1
            if (maxIndex < 0) {
                null
            } else {
                val first = firstVisible.coerceIn(0, maxIndex)
                val last = (lastVisible + lookaheadCount).coerceIn(first, maxIndex)
                first..last
            }
        }
            .mapNotNull { it }
            .distinctUntilChanged()
            .debounce(debounceMillis)
            .collect { range ->
                latestCallback(range)
            }
    }
}

inline fun <T> collectWindowItems(
    range: IntRange,
    totalCount: Int,
    itemAt: (Int) -> T?
): List<T> {
    val maxIndex = totalCount - 1
    if (maxIndex < 0) return emptyList()
    val first = range.first.coerceAtLeast(0)
    val last = range.last.coerceAtMost(maxIndex)
    if (first > last) return emptyList()
    return buildList(last - first + 1) {
        for (index in first..last) {
            itemAt(index)?.let(::add)
        }
    }
}
