@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.settings

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import com.hitarashi.multibox.shared.presentation.viewmodel.*
import com.hitarashi.multibox.shared.ui.components.*
import com.hitarashi.multibox.shared.ui.components.player.MasterOutputGainSheet
import com.hitarashi.multibox.shared.ui.components.player.PlaybackSpeedControls
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.platform.rememberLanguageOptionsMap
import com.hitarashi.multibox.shared.ui.platform.rememberPlatformAppBridge
import com.hitarashi.multibox.shared.ui.screens.settings.search.LocalSettingsHighlightTarget
import com.hitarashi.multibox.shared.ui.screens.settings.search.ProvideSettingsHighlight
import com.hitarashi.multibox.shared.ui.screens.settings.search.settingHighlight
import com.hitarashi.multibox.shared.ui.theme.ExpTitleTypography
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.about_licenses_sheet_subtitle
import multibox.shared.generated.resources.about_licenses_title
import multibox.shared.generated.resources.licenses_cd_clear_search
import multibox.shared.generated.resources.licenses_cd_close
import multibox.shared.generated.resources.licenses_cd_copy
import multibox.shared.generated.resources.licenses_detail_license
import multibox.shared.generated.resources.licenses_detail_section
import multibox.shared.generated.resources.licenses_detail_source
import multibox.shared.generated.resources.licenses_empty_results
import multibox.shared.generated.resources.licenses_search_placeholder
import multibox.shared.generated.resources.licenses_tab_all
import multibox.shared.generated.resources.licenses_tab_contributors
import multibox.shared.generated.resources.licenses_tab_data
import multibox.shared.generated.resources.licenses_tab_fonts
import multibox.shared.generated.resources.licenses_tab_libraries
import multibox.shared.generated.resources.licenses_tab_raw_notice
import multibox.shared.generated.resources.licenses_toast_copied


import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import kotlin.math.roundToInt

private const val NoticesAssetPath = "licenses/THIRD_PARTY_NOTICES.md"

private enum class LicenseTab(
    val titleRes: StringResource,
    val icon: MaterialSymbol,
    val category: LicenseCategory?,
) {
    ALL(Res.string.licenses_tab_all, MaterialSymbols.Category, null),
    LIBRARIES(Res.string.licenses_tab_libraries, MaterialSymbols.Code, LicenseCategory.LIBRARIES),
    FONTS(Res.string.licenses_tab_fonts, MaterialSymbols.FontDownload, LicenseCategory.FONTS),
    CONTRIBUTORS(Res.string.licenses_tab_contributors, MaterialSymbols.Groups, LicenseCategory.CONTRIBUTORS),
    DATA(Res.string.licenses_tab_data, MaterialSymbols.Dataset, LicenseCategory.DATA),
    RAW_NOTICE(Res.string.licenses_tab_raw_notice, MaterialSymbols.Book, null),
}

@Immutable
private data class LicensesContent(
    val notices: List<LicenseNotice>,
    val rawParagraphs: List<String>,
    /** Full license texts keyed by [licenseTextAssetPath]. */
    val licenseTexts: Map<String, String>,
)

private fun LicenseCategory.symbol(): MaterialSymbol = when (this) {
    LicenseCategory.CONTRIBUTORS -> MaterialSymbols.Groups
    LicenseCategory.LIBRARIES -> MaterialSymbols.Code
    LicenseCategory.FONTS -> MaterialSymbols.FontDownload
    LicenseCategory.DATA -> MaterialSymbols.Dataset
}

private suspend fun readAssetText(path: String): String = runCatching {
    Res.readBytes("files/$path").decodeToString()
}.getOrDefault("")

/** Searchable, categorized third-party notices parsed from the bundled license assets. */
@Composable
fun LicensesScreen(
    onBack: () -> Unit,
) {
    val bridge = rememberPlatformAppBridge()
    val clipboardManager = LocalClipboardManager.current
    var content by remember { mutableStateOf<LicensesContent?>(null) }
    var selectedTab by remember { mutableStateOf(LicenseTab.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var activeDetailItem by remember { mutableStateOf<LicenseNotice?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        content = withContext(Dispatchers.IO) {
            val noticesMarkdown = readAssetText(NoticesAssetPath)
            val notices = parseThirdPartyNotices(noticesMarkdown)
            val contributorsNotice = readAssetText(ContributorsNoticeAssetPath)
            LicensesContent(
                notices = notices,
                rawParagraphs = (contributorsNotice.split("\n\n") + noticesMarkdown.split("\n\n"))
                    .map { it.trimEnd() }
                    .filter { it.isNotBlank() },
                licenseTexts = notices
                    .mapNotNullTo(mutableSetOf()) { it.licenseTextAssetPath() }
                    .associateWith { path -> reflowLicenseText(readAssetText(path)) },
            )
        }
    }

    val availableTabs = remember(content) {
        val categories = content?.notices.orEmpty().mapTo(mutableSetOf()) { it.category }
        LicenseTab.entries.filter { tab -> tab.category == null || tab.category in categories }
    }
    val filteredItems = remember(content, selectedTab, searchQuery) {
        content?.notices.orEmpty().filter { item ->
            val matchesTab = when (selectedTab) {
                LicenseTab.ALL -> true
                LicenseTab.RAW_NOTICE -> false
                else -> item.category == selectedTab.category
            }
            matchesTab && item.matchesQuery(searchQuery)
        }
    }

    val transitionState = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) {
        transitionState.targetState = true
    }
    val transition = rememberTransition(transitionState, label = "LicensesAppearTransition")

    val contentAlpha by transition.animateFloat(
        label = "ContentAlpha",
        transitionSpec = { tween(durationMillis = 500) },
    ) { if (it) 1f else 0f }

    val contentOffset by transition.animateDp(
        label = "ContentOffset",
        transitionSpec = { tween(durationMillis = 400, easing = FastOutSlowInEasing) },
    ) { if (it) 0.dp else 40.dp }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars
        .asPaddingValues()
        .calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 170.dp

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }

    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }

    // A hidden status bar shrinks minTopBarHeightPx; pull the bar back into range when it returns.
    LaunchedEffect(minTopBarHeightPx, maxTopBarHeightPx) {
        val clamped = topBarHeight.value.coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
        if (clamped != topBarHeight.value) topBarHeight.snapTo(clamped)
    }
    val collapseFraction by remember(minTopBarHeightPx, maxTopBarHeightPx) {
        derivedStateOf {
            1f - (
                (topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)
                ).coerceIn(0f, 1f)
        }
    }

    val nestedScrollConnection = remember(minTopBarHeightPx, maxTopBarHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0

                if (
                    !isScrollingDown &&
                    (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)
                ) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight

                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch {
                        topBarHeight.snapTo(newHeight)
                    }
                }

                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand =
                lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            val targetValue = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx

            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .nestedScroll(nestedScrollConnection)
            .fillMaxSize()
            .graphicsLayer {
                alpha = contentAlpha
                translationY = contentOffset.toPx()
            },
    ) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

        val loadedContent = content
        if (loadedContent == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = currentTopBarHeightDp),
                contentAlignment = Alignment.Center,
            ) {
                ContainedLoadingIndicator()
            }
        } else {
            LazyColumn(
                state = lazyListState,
                contentPadding = PaddingValues(
                    top = currentTopBarHeightDp + 8.dp,
                    bottom = MiniPlayerHeight +
                        WindowInsets.navigationBars
                            .asPaddingValues()
                            .calculateBottomPadding() + 24.dp,
                ),
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "licenses_hero") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = AbsoluteSmoothCornerShape(24.dp, 60),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 2.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(Res.string.about_licenses_title),
                                style = ExpTitleTypography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            SineWaveLine(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .padding(horizontal = 4.dp),
                                animate = true,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                alpha = 0.95f,
                                strokeWidth = 4.dp,
                                amplitude = 4.dp,
                                waves = 7.6f,
                                phase = 0f,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(Res.string.about_licenses_sheet_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item(key = "category_chips") {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        items(availableTabs, key = { it.name }) { tab ->
                            FilterChip(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                label = { Text(stringResource(tab.titleRes)) },
                                leadingIcon = {
                                    SymbolIcon(symbol = tab.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                shape = AbsoluteSmoothCornerShape(14.dp, 60),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            )
                        }
                    }
                }

                if (selectedTab != LicenseTab.RAW_NOTICE) {
                    item(key = "search_field") {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = stringResource(Res.string.licenses_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            leadingIcon = {
                                SymbolIcon(symbol = MaterialSymbols.Search, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        SymbolIcon(symbol = MaterialSymbols.Clear, contentDescription = stringResource(Res.string.licenses_cd_clear_search),
                                        )
                                    }
                                }
                            },
                            shape = AbsoluteSmoothCornerShape(18.dp, 60),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                unfocusedBorderColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                }

                if (selectedTab == LicenseTab.RAW_NOTICE) {
                    itemsIndexed(
                        items = loadedContent.rawParagraphs,
                        key = { index, _ -> "raw_para_$index" },
                    ) { _, paragraph ->
                        Surface(
                            shape = AbsoluteSmoothCornerShape(14.dp, 60),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = 8.dp),
                        ) {
                            Text(
                                text = paragraph,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else if (filteredItems.isEmpty()) {
                    item(key = "empty_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp, horizontal = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(Res.string.licenses_empty_results, searchQuery),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredItems,
                        key = { _, item -> item.id },
                    ) { index, item ->
                        LicenseCardRow(
                            item = item,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = if (index == 0) 10.dp else 4.dp),
                            onClick = { activeDetailItem = item },
                        )
                    }
                }
            }
        }

        CollapsibleCommonTopBar(
            title = stringResource(Res.string.about_licenses_title),
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = onBack,
            expandedTitleStartPadding = 20.dp,
            collapsedTitleStartPadding = 68.dp,
        )
    }

    activeDetailItem?.let { item ->
        LicenseDetailDialog(
            item = item,
            licenseText = item.licenseTextAssetPath()
                ?.let { content?.licenseTexts?.get(it) }
                .orEmpty(),
            onDismiss = { activeDetailItem = null },
        )
    }
}

@Composable
private fun LicenseCardRow(
    item: LicenseNotice,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = AbsoluteSmoothCornerShape(16.dp, 60)

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = modifier
            .clip(cardShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    SymbolIcon(symbol = item.category.symbol(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.source.ifBlank { item.section },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            LicenseBadge(licenseName = item.licenseName)

            Spacer(modifier = Modifier.width(6.dp))

            SymbolIcon(symbol = MaterialSymbols.ChevronRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LicenseBadge(licenseName: String) {
    val (bgColor, textColor) = when {
        licenseName.contains("Apache", ignoreCase = true) ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        licenseName.contains("MIT", ignoreCase = true) ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        licenseName.contains("GPL", ignoreCase = true) || licenseName.contains("BSD", ignoreCase = true) ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        licenseName.contains("OFL", ignoreCase = true) || licenseName.contains("Font", ignoreCase = true) ->
            MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
        else ->
            MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = AbsoluteSmoothCornerShape(10.dp, 60),
        color = bgColor,
    ) {
        Text(
            text = licenseName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .widthIn(max = 120.dp),
        )
    }
}

@Composable
private fun LicenseDetailDialog(
    item: LicenseNotice,
    licenseText: String,
    onDismiss: () -> Unit,
) {
    val bridge = rememberPlatformAppBridge()
    val clipboardManager = LocalClipboardManager.current
    val sectionLabel = stringResource(Res.string.licenses_detail_section)
    val sourceLabel = stringResource(Res.string.licenses_detail_source)
    val licenseLabel = stringResource(Res.string.licenses_detail_license)
    val copiedMessage = stringResource(Res.string.licenses_toast_copied)
    val noticeText = remember(item, licenseText, sectionLabel, sourceLabel, licenseLabel) {
        buildString {
            appendLine(item.name)
            if (item.section.isNotBlank()) appendLine("$sectionLabel: ${item.section}")
            if (item.source.isNotBlank()) appendLine("$sourceLabel: ${item.source}")
            append("$licenseLabel: ${item.licenseName}")
            if (licenseText.isNotBlank()) {
                append("\n\n")
                append(licenseText.trim())
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 2.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            SymbolIcon(symbol = MaterialSymbols.Close, contentDescription = stringResource(Res.string.licenses_cd_close),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.section,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        LicenseBadge(licenseName = item.licenseName)

                        IconButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(noticeText))
                                bridge.showToast(copiedMessage)
                            },
                        ) {
                            SymbolIcon(symbol = MaterialSymbols.ContentCopy, contentDescription = stringResource(Res.string.licenses_cd_copy),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    Surface(
                        shape = AbsoluteSmoothCornerShape(16.dp, 60),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = noticeText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(18.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}
