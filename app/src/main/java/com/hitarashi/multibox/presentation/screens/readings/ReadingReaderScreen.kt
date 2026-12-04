@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.screens.readings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.presentation.components.ConnectedToggleButtonRow
import com.hitarashi.multibox.presentation.components.rememberModalSheetState
import com.hitarashi.multibox.presentation.viewmodel.ReaderColorFilter
import com.hitarashi.multibox.presentation.viewmodel.ReadingReaderViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ReadingReaderScreen(
    onBackClick: () -> Unit,
    viewModel: ReadingReaderViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val view = LocalView.current
    var showControls by remember { mutableStateOf(true) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()

    DisposableEffect(view, uiState.keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = uiState.keepScreenOn
        onDispose {
            view.keepScreenOn = prev
        }
    }

    val pageColorFilter = remember(uiState.colorFilter) {
        when (uiState.colorFilter) {
            ReaderColorFilter.NATURAL -> null
            ReaderColorFilter.CRISP_BNW -> {
                val contrast = 1.18f
                val translate = (-0.5f * contrast + 0.5f) * 255f
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, translate,
                            0f, contrast, 0f, 0f, translate,
                            0f, 0f, contrast, 0f, translate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            ReaderColorFilter.WARM_PAPER -> {
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            1f, 0f, 0f, 0f, 4f,
                            0f, 0.96f, 0f, 0f, 0f,
                            0f, 0f, 0.86f, 0f, -6f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when {
            uiState.isLoading -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    LoadingIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Loading ${uiState.currentChapter?.displayNumberLabel ?: "chapter"}…",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val dlProgress = uiState.downloadProgress
                    if (dlProgress != null) {
                        LinearWavyProgressIndicator(
                            progress = { dlProgress },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.22f),
                            modifier = Modifier.fillMaxWidth(0.75f)
                        )
                        uiState.downloadStatusText?.let { statusText ->
                            Text(
                                text = statusText,
                                color = Color.White.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }

            uiState.errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = uiState.errorMessage!!,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(
                        onClick = {
                            uiState.currentChapter?.entity?.chapterKey?.let(viewModel::loadChapter)
                        },
                        shape = CircleShape
                    ) {
                        Text("Retry")
                    }
                }
            }

            uiState.pages.isNotEmpty() -> {
                val pages = uiState.pages
                val dir = uiState.direction

                if (dir == ReadingDirection.WEBTOON) {
                    val lazyState = rememberLazyListState(initialFirstVisibleItemIndex = uiState.initialPage)
                    LaunchedEffect(lazyState, pages.size) {
                        snapshotFlow { lazyState.firstVisibleItemIndex }
                            .distinctUntilChanged()
                            .collect { idx -> viewModel.onPageChanged(idx) }
                    }
                    LaunchedEffect(uiState.currentPage) {
                        if (!lazyState.isScrollInProgress &&
                            lazyState.firstVisibleItemIndex != uiState.currentPage &&
                            uiState.currentPage in pages.indices
                        ) {
                            lazyState.scrollToItem(uiState.currentPage)
                        }
                    }

                    LazyColumn(
                        state = lazyState,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { showControls = !showControls })
                            },
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        itemsIndexed(pages, key = { idx, f -> "$idx:${f.name}" }) { _, file ->
                            ReaderPageImage(
                                file = file,
                                colorFilter = pageColorFilter,
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    val isRtl = dir == ReadingDirection.RTL
                    val isVertical = dir == ReadingDirection.VERTICAL
                    val pagerState = rememberPagerState(
                        initialPage = uiState.initialPage,
                        pageCount = { pages.size }
                    )

                    LaunchedEffect(pagerState) {
                        snapshotFlow { pagerState.currentPage }
                            .distinctUntilChanged()
                            .collect { page ->
                                zoomScale = 1f
                                panX = 0f
                                panY = 0f
                                viewModel.onPageChanged(page)
                            }
                    }

                    LaunchedEffect(uiState.currentPage) {
                        if (!pagerState.isScrollInProgress &&
                            pagerState.currentPage != uiState.currentPage &&
                            uiState.currentPage in pages.indices
                        ) {
                            pagerState.scrollToPage(uiState.currentPage)
                        }
                    }

                    // Only intercept drag events when 2+ pointers pinch or already zoomed in so 1-finger page swiping stays smooth.
                    val pageModifier = Modifier
                        .fillMaxSize()
                        .pointerInput(isRtl, pages.size) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (zoomScale > 1.1f) {
                                        zoomScale = 1f
                                        panX = 0f
                                        panY = 0f
                                    } else {
                                        zoomScale = 2.2f
                                    }
                                },
                                onTap = { offset ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val fracX = offset.x / w
                                    when {
                                        fracX < 0.28f -> {
                                            val target = if (isRtl) pagerState.currentPage + 1 else pagerState.currentPage - 1
                                            if (target in pages.indices) scope.launch { pagerState.animateScrollToPage(target) }
                                        }
                                        fracX > 0.72f -> {
                                            val target = if (isRtl) pagerState.currentPage - 1 else pagerState.currentPage + 1
                                            if (target in pages.indices) scope.launch { pagerState.animateScrollToPage(target) }
                                        }
                                        else -> showControls = !showControls
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var zooming = false
                                do {
                                    val event = awaitPointerEvent()
                                    val pointerCount = event.changes.count { it.pressed }
                                    if (pointerCount >= 2 || zoomScale > 1.03f) {
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        if (pointerCount >= 2 || zooming || zoomScale > 1.03f) {
                                            zooming = true
                                            val nextScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                                            zoomScale = nextScale
                                            if (nextScale > 1.03f) {
                                                val maxPanX = (size.width * (nextScale - 1f)) * 0.5f
                                                val maxPanY = (size.height * (nextScale - 1f)) * 0.5f
                                                panX = (panX + panChange.x).coerceIn(-maxPanX, maxPanX)
                                                panY = (panY + panChange.y).coerceIn(-maxPanY, maxPanY)
                                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                            } else {
                                                panX = 0f
                                                panY = 0f
                                            }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }

                    if (isVertical) {
                        VerticalPager(
                            state = pagerState,
                            beyondViewportPageCount = 2,
                            userScrollEnabled = zoomScale <= 1.05f,
                            modifier = pageModifier
                        ) { index ->
                            ZoomablePageBox(
                                file = pages[index],
                                zoomScale = zoomScale,
                                panX = panX,
                                panY = panY,
                                colorFilter = pageColorFilter
                            )
                        }
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            reverseLayout = isRtl,
                            beyondViewportPageCount = 2,
                            userScrollEnabled = zoomScale <= 1.05f,
                            modifier = pageModifier
                        ) { index ->
                            ZoomablePageBox(
                                file = pages[index],
                                zoomScale = zoomScale,
                                panX = panX,
                                panY = panY,
                                colorFilter = pageColorFilter
                            )
                        }
                    }
                }
            }
        }

        // Top Scrim Bar
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.85f),
                            0.75f to Color.Black.copy(alpha = 0.55f),
                            1.0f to Color.Transparent
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = onBackClick,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.series?.entity?.title ?: "Reading",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = uiState.currentChapter?.displayNumberLabel.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { showSettingsSheet = true },
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Reader settings")
                    }
                }
            }
        }

        // M3 Expressive Floating Pill Scrubber Toolbar
        AnimatedVisibility(
            visible = showControls && uiState.pages.isNotEmpty(),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val isRtl = uiState.direction == ReadingDirection.RTL
            val total = uiState.pages.size
            val cur = uiState.currentPage + 1
            val leftChapter = if (isRtl) uiState.nextChapter else uiState.previousChapter
            val rightChapter = if (isRtl) uiState.previousChapter else uiState.nextChapter
            val leftLabel = if (isRtl) "Next chapter" else "Previous chapter"
            val rightLabel = if (isRtl) "Previous chapter" else "Next chapter"

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = AbsoluteSmoothCornerShape(28.dp, 60),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { leftChapter?.let { viewModel.loadChapter(it.entity.chapterKey) } },
                            enabled = leftChapter != null,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = leftLabel)
                        }
                        if (total > 1) {
                            CompositionLocalProvider(
                                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                            ) {
                                Slider(
                                    value = uiState.currentPage.toFloat(),
                                    onValueChange = { viewModel.onPageChanged(it.roundToInt()) },
                                    valueRange = 0f..(total - 1).toFloat(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        FilledTonalIconButton(
                            onClick = { rightChapter?.let { viewModel.loadChapter(it.entity.chapterKey) } },
                            enabled = rightChapter != null,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = rightLabel)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${uiState.direction.displayLabel} · ${uiState.colorFilter.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Page $cur / $total",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (showSettingsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSettingsSheet = false },
                sheetState = rememberModalSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                val directions = ReadingDirection.entries
                val colorFilters = ReaderColorFilter.entries
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Reader Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Reading Mode",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ConnectedToggleButtonRow(
                        labels = persistentListOf("RTL", "LTR", "Vertical", "Webtoon"),
                        selectedIndex = directions.indexOf(uiState.direction).coerceAtLeast(0),
                        onSelect = { idx -> directions.getOrNull(idx)?.let(viewModel::setDirection) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Tone & Contrast",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ConnectedToggleButtonRow(
                        labels = persistentListOf("Natural", "Crisp B&W", "Warm Paper"),
                        selectedIndex = colorFilters.indexOf(uiState.colorFilter).coerceAtLeast(0),
                        onSelect = { idx -> colorFilters.getOrNull(idx)?.let(viewModel::setColorFilter) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    SegmentedListItem(
                        onClick = { viewModel.setKeepScreenOn(!uiState.keepScreenOn) },
                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        leadingContent = {
                            Icon(Icons.Rounded.Brightness6, contentDescription = null)
                        },
                        supportingContent = {
                            Text("Prevent screen sleep while reading chapters")
                        },
                        trailingContent = {
                            Switch(
                                checked = uiState.keepScreenOn,
                                onCheckedChange = viewModel::setKeepScreenOn
                            )
                        },
                        content = { Text("Keep Screen On", fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomablePageBox(
    file: File,
    zoomScale: Float,
    panX: Float,
    panY: Float,
    colorFilter: ColorFilter?
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = zoomScale
                scaleY = zoomScale
                translationX = panX
                translationY = panY
            },
        contentAlignment = Alignment.Center
    ) {
        ReaderPageImage(
            file = file,
            colorFilter = colorFilter,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun ReaderPageImage(
    file: File,
    colorFilter: ColorFilter?,
    contentScale: ContentScale,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    AsyncImage(
        model = remember(file.absolutePath) {
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(false)
                .build()
        },
        contentDescription = file.name,
        contentScale = contentScale,
        colorFilter = colorFilter,
        modifier = modifier
    )
}
