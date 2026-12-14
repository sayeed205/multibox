package com.hitarashi.multibox.shared.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsViewModel
import com.hitarashi.multibox.shared.ui.components.CollapsibleCommonTopBar
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.screens.settings.search.SettingsFuzzySearchEngine
import com.hitarashi.multibox.shared.ui.screens.settings.search.SettingsRegistry
import com.hitarashi.multibox.shared.ui.screens.settings.search.SettingsSearchResultsContent
import com.hitarashi.multibox.shared.ui.screens.settings.search.rememberResolvedSettingsRegistry
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.cd_clear_search_query
import multibox.shared.generated.resources.search
import multibox.shared.generated.resources.settings_context_prefix
import multibox.shared.generated.resources.settings_search_hint
import multibox.shared.generated.resources.settings_show_all_spaces
import multibox.shared.generated.resources.settings_top_bar_title
import multibox.shared.generated.resources.space_anime_title
import multibox.shared.generated.resources.space_movies_title
import multibox.shared.generated.resources.space_music_title
import multibox.shared.generated.resources.space_readings_title
import multibox.shared.generated.resources.space_shows_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigate: (MultiboxNavKey) -> Unit,
    settingsViewModel: SettingsViewModel = koinViewModel()
) {
    val transitionState = remember { MutableTransitionState(false) }
    LaunchedEffect(true) { transitionState.targetState = true }

    val transition = rememberTransition(transitionState, label = "SettingsAppearTransition")

    val contentAlpha by transition.animateFloat(
        label = "ContentAlpha",
        transitionSpec = { tween(durationMillis = 500) }
    ) { if (it) 1f else 0f }

    val contentOffset by transition.animateDp(
        label = "ContentOffset",
        transitionSpec = { tween(durationMillis = 400, easing = FastOutSlowInEasing) }
    ) { if (it) 0.dp else 40.dp }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 180.dp

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }

    val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val activeExperience by settingsViewModel.activeExperience.collectAsStateWithLifecycle()
    var showAllSpaces by rememberSaveable { mutableStateOf(false) }
    val contextualEntries = remember(activeExperience, showAllSpaces) {
        settingsEntriesFor(activeExperience, showAllSpaces)
    }

    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    var collapseFraction by remember { mutableStateOf(0f) }

    LaunchedEffect(topBarHeight.value) {
        collapseFraction = 1f - (
            (topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)
            ).coerceIn(0f, 1f)
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0

                if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight

                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }

                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand = lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            val targetValue = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    var searchFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val searchQuery = searchFieldValue.text
    var isSearchActive by rememberSaveable { mutableStateOf(false) }

    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            if (searchFieldValue.selection != TextRange(searchFieldValue.text.length)) {
                searchFieldValue = searchFieldValue.copy(selection = TextRange(searchFieldValue.text.length))
            }
            delay(150)
            searchFocusRequester.requestFocus()
        }
    }

    PlatformBackHandler(enabled = isSearchActive) {
        isSearchActive = false
        searchFieldValue = TextFieldValue("")
    }

    val resolvedRegistry = rememberResolvedSettingsRegistry(SettingsRegistry.allSettings)
    val searchResults = remember(searchQuery, resolvedRegistry) {
        if (searchQuery.isNotBlank()) {
            SettingsFuzzySearchEngine.search(searchQuery, resolvedRegistry)
        } else {
            emptyList()
        }
    }

    Box(
        modifier = Modifier
            .nestedScroll(nestedScrollConnection)
            .fillMaxSize()
            .graphicsLayer {
                alpha = contentAlpha
                translationY = contentOffset.toPx()
            }
    ) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }
        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(
                top = currentTopBarHeightDp + 8.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Surface(
                    onClick = { isSearchActive = true },
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp)
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Search,
                            contentDescription = stringResource(Res.string.search),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = stringResource(Res.string.settings_search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            item {
                val spaceLabel = when (activeExperience) {
                    AppExperience.MUSIC -> stringResource(Res.string.space_music_title)
                    AppExperience.MOVIES -> stringResource(Res.string.space_movies_title)
                    AppExperience.SHOWS -> stringResource(Res.string.space_shows_title)
                    AppExperience.ANIME -> stringResource(Res.string.space_anime_title)
                    AppExperience.READINGS -> stringResource(Res.string.space_readings_title)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                ) {
                    FilterChip(
                        selected = !showAllSpaces,
                        onClick = { showAllSpaces = false },
                        label = {
                            Text(
                                text = stringResource(Res.string.settings_context_prefix, spaceLabel),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                    FilterChip(
                        selected = showAllSpaces,
                        onClick = { showAllSpaces = true },
                        label = {
                            Text(
                                text = stringResource(Res.string.settings_show_all_spaces),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
            }

            item {
                val colorScheme = MaterialTheme.colorScheme
                ExpressiveSettingsGroup {
                    contextualEntries.forEachIndexed { index, entry ->
                        val shape = settingsGroupItemShape(index, contextualEntries.size)
                        val colors = colorScheme.settingsIconColors(entry.iconTone)

                        when (entry) {
                            is MainSettingsEntry.Category -> ExpressiveCategoryItem(
                                category = entry.category,
                                customColors = colors,
                                onClick = { onNavigate(entry.navKey) },
                                shape = shape
                            )
                            is MainSettingsEntry.Destination -> ExpressiveNavigationItem(
                                title = stringResource(entry.titleRes),
                                subtitle = stringResource(entry.subtitleRes),
                                symbol = entry.symbol,
                                colors = colors,
                                onClick = { onNavigate(entry.navKey) },
                                shape = shape
                            )
                        }
                        if (index < contextualEntries.lastIndex) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }

        CollapsibleCommonTopBar(
            title = stringResource(Res.string.settings_top_bar_title),
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = onBack
        )

        AnimatedVisibility(
            visible = isSearchActive,
            enter = fadeIn(tween(250)) + slideInVertically(initialOffsetY = { -it / 4 }),
            exit = fadeOut(tween(200)) + slideOutVertically(targetOffsetY = { -it / 4 }),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(100f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .statusBarsPadding()
                                .fillMaxWidth()
                                .height(64.dp)
                                .padding(horizontal = 8.dp)
                        ) {
                            IconButton(onClick = {
                                isSearchActive = false
                                searchFieldValue = TextFieldValue("")
                            }) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.ArrowBack,
                                    contentDescription = stringResource(Res.string.auth_cd_back),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            OutlinedTextField(
                                value = searchFieldValue,
                                onValueChange = { searchFieldValue = it },
                                placeholder = {
                                    Text(
                                        text = stringResource(Res.string.settings_search_hint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                    )
                                },
                                singleLine = true,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(searchFocusRequester)
                            )

                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchFieldValue = TextFieldValue("") }) {
                                    SymbolIcon(
                                        symbol = MaterialSymbols.Close,
                                        contentDescription = stringResource(Res.string.cd_clear_search_query),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    SettingsSearchResultsContent(
                        query = searchQuery,
                        results = searchResults,
                        uiState = uiState,
                        settingsViewModel = settingsViewModel,
                        onNavigate = onNavigate,
                        contentPadding = PaddingValues(
                            top = 16.dp,
                            bottom = 16.dp + MiniPlayerHeight,
                            start = 16.dp,
                            end = 16.dp
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        var isTransitioning by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            delay(250L)
            isTransitioning = false
        }

        if (isTransitioning) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    }
            )
        }
    }
}

@Composable
fun ExpressiveNavigationItem(
    title: String,
    subtitle: String,
    symbol: MaterialSymbol,
    colors: Pair<Color, Color>,
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(24.dp)
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().height(88.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp).fillMaxSize()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.first)
            ) {
                SymbolIcon(
                    symbol = symbol,
                    contentDescription = null,
                    tint = colors.second,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
fun ExpressiveCategoryItem(
    category: SettingsCategory,
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(24.dp),
    customColors: Pair<Color, Color>? = null
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().height(88.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp).fillMaxSize()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(customColors?.first ?: MaterialTheme.colorScheme.primaryContainer)
            ) {
                SymbolIcon(
                    symbol = category.symbol,
                    contentDescription = null,
                    tint = customColors?.second ?: MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(category.titleRes),
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = stringResource(category.subtitleRes),
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.width(8.dp))
        }
    }
}
