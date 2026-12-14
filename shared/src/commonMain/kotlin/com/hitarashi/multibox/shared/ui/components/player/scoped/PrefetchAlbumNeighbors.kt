package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Size
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.utils.LocalArtworkUri
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun PrefetchAlbumNeighborsImg(
    current: Song?,
    queue: ImmutableList<Song>,
    radius: Int = 1
) {
    if (current == null) return
    val platformContext = LocalPlatformContext.current
    val loader = remember(platformContext) { SingletonImageLoader.get(platformContext) }
    val index = remember(current, queue) { queue.indexOfFirst { it.id == current.id } }
    LaunchedEffect(index, queue) {
        if (index == -1) return@LaunchedEffect
        val bounds = (maxOf(0, index - radius))..(minOf(queue.lastIndex, index + radius))
        for (i in bounds) {
            if (i == index) continue
            queue[i].albumArtUriString?.let { data ->
                val diskPolicy = if (LocalArtworkUri.isLocalArtworkUri(data)) {
                    CachePolicy.DISABLED
                } else {
                    CachePolicy.ENABLED
                }
                val req = ImageRequest.Builder(platformContext)
                    .data(data)
                    .diskCachePolicy(diskPolicy)
                    .size(Size(600, 600))
                    .build()
                loader.enqueue(req)
            }
        }
    }
}

@Composable
fun PrefetchAlbumNeighbors(
    isActive: Boolean,
    pagerState: PagerState,
    queue: ImmutableList<Song>,
    radius: Int = 1,
    targetSize: Size = Size(600, 600),
    anchorIndex: Int? = null
) {
    if (!isActive || queue.isEmpty()) return
    val platformContext = LocalPlatformContext.current
    val imageLoader = remember(platformContext) { SingletonImageLoader.get(platformContext) }

    LaunchedEffect(pagerState, queue, anchorIndex, targetSize) {
        snapshotFlow {
            if (pagerState.isScrollInProgress) pagerState.currentPage
            else anchorIndex ?: pagerState.currentPage
        }
            .distinctUntilChanged()
            .collect { page ->
                val indices = (page - radius..page + radius)
                    .filter { it in queue.indices && it != page }
                indices.forEach { idx ->
                    queue[idx].albumArtUriString?.let { uri ->
                        val diskPolicy = if (LocalArtworkUri.isLocalArtworkUri(uri)) {
                            CachePolicy.DISABLED
                        } else {
                            CachePolicy.ENABLED
                        }
                        val req = ImageRequest.Builder(platformContext)
                            .data(uri)
                            .size(targetSize)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(diskPolicy)
                            .networkCachePolicy(CachePolicy.ENABLED)
                            .build()
                        imageLoader.enqueue(req)
                    }
                }
            }
    }
}
