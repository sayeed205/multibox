package com.hitarashi.multibox.shared.ui.screens.settings

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.hitarashi.multibox.shared.presentation.viewmodel.ArtistSettingsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.DeviceCapabilitiesViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.StatsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SmartMixViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.UpdatesUiState
import com.hitarashi.multibox.shared.presentation.viewmodel.UpdatesViewModel
import com.hitarashi.multibox.shared.ui.components.BetaInfoBottomSheet
import com.hitarashi.multibox.shared.ui.components.ChangelogBottomSheet
import com.hitarashi.multibox.shared.ui.components.CollapsibleCommonTopBar
import com.hitarashi.multibox.shared.ui.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.shared.ui.components.MultiboxArtwork
import com.hitarashi.multibox.shared.ui.components.PlayerInternalNavigationBar
import com.hitarashi.multibox.shared.ui.components.MultiboxNavDestination
import com.hitarashi.multibox.shared.ui.components.rememberSyncedSliderState
import com.hitarashi.multibox.shared.ui.components.player.PlaybackSpeedControls
import com.hitarashi.multibox.shared.ui.components.player.MasterOutputGainSheet
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.platform.rememberPlatformAppBridge
import com.hitarashi.multibox.shared.ui.platform.rememberLanguageOptionsMap
import com.hitarashi.multibox.shared.ui.screens.settings.search.ProvideSettingsHighlight
import com.hitarashi.multibox.shared.ui.screens.settings.search.settingHighlight
import com.hitarashi.multibox.shared.ui.screens.settings.search.LocalSettingsHighlightTarget
import com.hitarashi.multibox.shared.ui.theme.ExpTitleTypography
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.generateColorSchemeFromSeed
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.presentation_batch_f_album_art_quality_high_line
import multibox.shared.generated.resources.presentation_batch_f_album_art_quality_low_line
import multibox.shared.generated.resources.presentation_batch_f_album_art_quality_medium_line
import multibox.shared.generated.resources.presentation_batch_f_album_art_quality_original_line
import multibox.shared.generated.resources.presentation_batch_f_cd_selected
import multibox.shared.generated.resources.presentation_batch_f_exp_album_art_resolution
import multibox.shared.generated.resources.presentation_batch_f_exp_album_carousel_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_album_carousel_title
import multibox.shared.generated.resources.presentation_batch_f_exp_animated_lyrics_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_animated_lyrics_title
import multibox.shared.generated.resources.presentation_batch_f_exp_apply_on_close_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_apply_on_close_title
import multibox.shared.generated.resources.presentation_batch_f_exp_close_threshold_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_close_threshold_title
import multibox.shared.generated.resources.presentation_batch_f_exp_content_appears_at
import multibox.shared.generated.resources.presentation_batch_f_exp_delay_all_active_hint
import multibox.shared.generated.resources.presentation_batch_f_exp_delay_everything_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_delay_everything_title
import multibox.shared.generated.resources.presentation_batch_f_exp_drag_release_bypass
import multibox.shared.generated.resources.presentation_batch_f_exp_drag_release_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_drag_release_title
import multibox.shared.generated.resources.presentation_batch_f_exp_expand_threshold_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_expand_threshold_title
import multibox.shared.generated.resources.presentation_batch_f_exp_placeholders_after_collapse
import multibox.shared.generated.resources.presentation_batch_f_exp_playback_controls_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_playback_controls_title
import multibox.shared.generated.resources.presentation_batch_f_exp_player_ui_tweaks_section
import multibox.shared.generated.resources.presentation_batch_f_exp_progress_bar_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_progress_bar_title
import multibox.shared.generated.resources.presentation_batch_f_exp_screen_title
import multibox.shared.generated.resources.presentation_batch_f_exp_song_metadata_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_song_metadata_title
import multibox.shared.generated.resources.presentation_batch_f_exp_step1_delay_header
import multibox.shared.generated.resources.presentation_batch_f_exp_step2_placeholders_header
import multibox.shared.generated.resources.presentation_batch_f_exp_step3_trigger_header
import multibox.shared.generated.resources.presentation_batch_f_exp_threshold_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_threshold_title
import multibox.shared.generated.resources.presentation_batch_f_exp_transparent_placeholders_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_transparent_placeholders_title
import multibox.shared.generated.resources.presentation_batch_f_exp_trigger_mode_locked
import multibox.shared.generated.resources.presentation_batch_f_exp_trigger_mode_unlocked
import multibox.shared.generated.resources.presentation_batch_f_exp_use_placeholders_subtitle
import multibox.shared.generated.resources.presentation_batch_f_exp_use_placeholders_title
import multibox.shared.generated.resources.presentation_batch_f_exp_visual_quality


import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.hitarashi.multibox.data.preferences.AlbumArtQuality

@Composable
fun ExperimentalSettingsScreen(
    playerViewModel: SharedPlayerViewModel,
    onNavigationIconClick: () -> Unit,
    settingsViewModel: SettingsViewModel = koinViewModel()
) {
    val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()

    val transitionState = remember { MutableTransitionState(false) }
    LaunchedEffect(true) { transitionState.targetState = true }

    val transition = rememberTransition(transitionState, label = "ExperimentalSettingsAppearTransition")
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

    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    var collapseFraction by remember { mutableStateOf(0f) }

    LaunchedEffect(topBarHeight.value) {
        collapseFraction = 1f - ((topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)).coerceIn(0f, 1f)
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
            val canExpand = lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0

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
            }
    ) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(top = currentTopBarHeightDp + 8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "player_ui_tweaks_section") {
                SettingsSection(
                    title = stringResource(Res.string.presentation_batch_f_exp_player_ui_tweaks_section),
                    icon = {
                        SymbolIcon(symbol = MaterialSymbols.Style,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Transparent,
                        modifier = Modifier.padding(horizontal = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val loadingTweaks = uiState.fullPlayerLoadingTweaks
                            val delayAllEnabled = loadingTweaks.delayAll
                            val appearThresholdPercent = loadingTweaks.contentAppearThresholdPercent
                            val closeThresholdPercent = loadingTweaks.contentCloseThresholdPercent
                            val switchOnDragRelease = loadingTweaks.switchOnDragRelease
                            val placeholdersEnabled = loadingTweaks.showPlaceholders
                            val isAnyDelayEnabled = loadingTweaks.let {
                                it.delayAll || it.delayAlbumCarousel || it.delaySongMetadata || it.delayProgressBar || it.delayControls
                            }
                            val canUseTriggerMode = isAnyDelayEnabled && placeholdersEnabled

                            SwitchSettingItem(
                                title = stringResource(Res.string.presentation_batch_f_exp_animated_lyrics_title),
                                subtitle = stringResource(Res.string.presentation_batch_f_exp_animated_lyrics_subtitle),
                                checked = uiState.useAnimatedLyrics,
                                onCheckedChange = settingsViewModel::setUseAnimatedLyrics,
                                leadingIcon = {
                                    SymbolIcon(symbol = MaterialSymbols.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            )

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                            ) {
                                Text(
                                    text = stringResource(Res.string.presentation_batch_f_exp_step1_delay_header),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }

                            SwitchSettingItem(
                                title = stringResource(Res.string.presentation_batch_f_exp_delay_everything_title),
                                subtitle = stringResource(Res.string.presentation_batch_f_exp_delay_everything_subtitle),
                                checked = delayAllEnabled,
                                onCheckedChange = settingsViewModel::setDelayAllFullPlayerContent,
                                leadingIcon = {
                                    SymbolIcon(symbol = MaterialSymbols.Visibility,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            )

                            AnimatedVisibility(
                                visible = !delayAllEnabled,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    SwitchSettingItem(
                                        title = stringResource(Res.string.presentation_batch_f_exp_album_carousel_title),
                                        subtitle = stringResource(Res.string.presentation_batch_f_exp_album_carousel_subtitle),
                                        checked = loadingTweaks.delayAlbumCarousel,
                                        onCheckedChange = settingsViewModel::setDelayAlbumCarousel,
                                        leadingIcon = {
                                            SymbolIcon(symbol = MaterialSymbols.ViewCarousel,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    )

                                    SwitchSettingItem(
                                        title = stringResource(Res.string.presentation_batch_f_exp_song_metadata_title),
                                        subtitle = stringResource(Res.string.presentation_batch_f_exp_song_metadata_subtitle),
                                        checked = loadingTweaks.delaySongMetadata,
                                        onCheckedChange = settingsViewModel::setDelaySongMetadata,
                                        leadingIcon = {
                                            SymbolIcon(symbol = MaterialSymbols.Tune,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    )

                                    SwitchSettingItem(
                                        title = stringResource(Res.string.presentation_batch_f_exp_progress_bar_title),
                                        subtitle = stringResource(Res.string.presentation_batch_f_exp_progress_bar_subtitle),
                                        checked = loadingTweaks.delayProgressBar,
                                        onCheckedChange = settingsViewModel::setDelayProgressBar,
                                        leadingIcon = {
                                            SymbolIcon(symbol = MaterialSymbols.Tune,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    )

                                    SwitchSettingItem(
                                        title = stringResource(Res.string.presentation_batch_f_exp_playback_controls_title),
                                        subtitle = stringResource(Res.string.presentation_batch_f_exp_playback_controls_subtitle),
                                        checked = loadingTweaks.delayControls,
                                        onCheckedChange = settingsViewModel::setDelayControls,
                                        leadingIcon = {
                                            SymbolIcon(symbol = MaterialSymbols.PlayCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = delayAllEnabled,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                ) {
                                    Text(
                                        text = stringResource(Res.string.presentation_batch_f_exp_delay_all_active_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    )
                                }
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                            ) {
                                Text(
                                    text = stringResource(Res.string.presentation_batch_f_exp_step2_placeholders_header),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }

                            SwitchSettingItem(
                                title = stringResource(Res.string.presentation_batch_f_exp_use_placeholders_title),
                                subtitle = stringResource(Res.string.presentation_batch_f_exp_use_placeholders_subtitle),
                                checked = placeholdersEnabled,
                                onCheckedChange = settingsViewModel::setFullPlayerPlaceholders,
                                leadingIcon = {
                                    SymbolIcon(symbol = MaterialSymbols.Rectangle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            )

                            AnimatedVisibility(
                                visible = placeholdersEnabled,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = stringResource(Res.string.presentation_batch_f_exp_step3_trigger_header),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (canUseTriggerMode) {
                                                    stringResource(Res.string.presentation_batch_f_exp_trigger_mode_unlocked)
                                                } else {
                                                    stringResource(Res.string.presentation_batch_f_exp_trigger_mode_locked)
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                TriggerModeOptionCard(
                                                    title = stringResource(Res.string.presentation_batch_f_exp_threshold_title),
                                                    subtitle = stringResource(Res.string.presentation_batch_f_exp_threshold_subtitle),
                                                    selected = !switchOnDragRelease,
                                                    enabled = canUseTriggerMode,
                                                    onClick = { settingsViewModel.setFullPlayerSwitchOnDragRelease(false) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TriggerModeOptionCard(
                                                    title = stringResource(Res.string.presentation_batch_f_exp_drag_release_title),
                                                    subtitle = stringResource(Res.string.presentation_batch_f_exp_drag_release_subtitle),
                                                    selected = switchOnDragRelease,
                                                    enabled = canUseTriggerMode,
                                                    onClick = { settingsViewModel.setFullPlayerSwitchOnDragRelease(true) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = canUseTriggerMode && !switchOnDragRelease,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(16.dp),
                                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                    ) {
                                                        SymbolIcon(symbol = MaterialSymbols.Tune,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.secondary
                                                        )

                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = stringResource(Res.string.presentation_batch_f_exp_expand_threshold_title),
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = MaterialTheme.colorScheme.onSurface
                                                            )
                                                            Text(
                                                                text = stringResource(Res.string.presentation_batch_f_exp_expand_threshold_subtitle),
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }

                                                    Slider(
                                                        state = rememberSyncedSliderState(
                                                            value = appearThresholdPercent.toFloat(),
                                                            steps = 99,
                                                            valueRange = 0f..100f
                                                        ),
                                                        onValueChange = { settingsViewModel.setFullPlayerAppearThreshold(it.roundToInt()) },
                                                        enabled = isAnyDelayEnabled
                                                    )

                                                    Text(
                                                        text = stringResource(
                                                            Res.string.presentation_batch_f_exp_content_appears_at,
                                                            appearThresholdPercent
                                                        ),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }

                                            SwitchSettingItem(
                                                title = stringResource(Res.string.presentation_batch_f_exp_apply_on_close_title),
                                                subtitle = stringResource(Res.string.presentation_batch_f_exp_apply_on_close_subtitle),
                                                checked = loadingTweaks.applyPlaceholdersOnClose,
                                                onCheckedChange = settingsViewModel::setFullPlayerPlaceholdersOnClose,
                                                enabled = isAnyDelayEnabled,
                                                leadingIcon = {
                                                    SymbolIcon(symbol = MaterialSymbols.Rectangle,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.secondary
                                                    )
                                                }
                                            )

                                            AnimatedVisibility(
                                                visible = loadingTweaks.applyPlaceholdersOnClose,
                                                enter = fadeIn() + expandVertically(),
                                                exit = fadeOut() + shrinkVertically()
                                            ) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(16.dp),
                                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                        ) {
                                                            SymbolIcon(symbol = MaterialSymbols.Tune,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.secondary
                                                            )

                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = stringResource(Res.string.presentation_batch_f_exp_close_threshold_title),
                                                                    style = MaterialTheme.typography.titleMedium,
                                                                    color = MaterialTheme.colorScheme.onSurface
                                                                )
                                                                Text(
                                                                    text = stringResource(Res.string.presentation_batch_f_exp_close_threshold_subtitle),
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            }
                                                        }

                                                        Slider(
                                                            state = rememberSyncedSliderState(
                                                                value = closeThresholdPercent.toFloat(),
                                                                steps = 99,
                                                                valueRange = 0f..100f
                                                            ),
                                                            onValueChange = { settingsViewModel.setFullPlayerCloseThreshold(it.roundToInt()) },
                                                            enabled = isAnyDelayEnabled
                                                        )

                                                        Text(
                                                            text = stringResource(
                                                                Res.string.presentation_batch_f_exp_placeholders_after_collapse,
                                                                closeThresholdPercent
                                                            ),
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = canUseTriggerMode && switchOnDragRelease,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                        ) {
                                            Text(
                                                text = stringResource(Res.string.presentation_batch_f_exp_drag_release_bypass),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                            )
                                        }
                                    }

                                    SwitchSettingItem(
                                        title = stringResource(Res.string.presentation_batch_f_exp_transparent_placeholders_title),
                                        subtitle = stringResource(Res.string.presentation_batch_f_exp_transparent_placeholders_subtitle),
                                        checked = loadingTweaks.transparentPlaceholders,
                                        onCheckedChange = settingsViewModel::setTransparentPlaceholders,
                                        leadingIcon = {
                                            SymbolIcon(symbol = MaterialSymbols.Visibility,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            
            item(key = "divider_visuals") { 
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                ) {
                     Text(
                        text = stringResource(Res.string.presentation_batch_f_exp_visual_quality),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                     androidx.compose.material3.HorizontalDivider(
                        modifier = Modifier
                            .weight(3f)
                            .padding(start = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }

            item(key = "visual_tweaks_section") {
                val albumArtQuality = uiState.albumArtQuality
                
                 SettingsSection(
                    title = stringResource(Res.string.presentation_batch_f_exp_album_art_resolution),
                    icon = {
                        SymbolIcon(symbol = MaterialSymbols.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Transparent,
                        modifier = Modifier.padding(horizontal = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                           
                           AlbumArtQuality.entries.forEach { quality ->
                               val isSelected = quality == albumArtQuality
                               val qualityLine = albumArtQualityLine(quality)
                               
                               Surface(
                                   color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                   shape = RoundedCornerShape(12.dp),
                                   modifier = Modifier.fillMaxWidth(),
                                   onClick = { settingsViewModel.setAlbumArtQuality(quality) }
                               ) {
                                   Row(
                                       modifier = Modifier
                                           .padding(horizontal = 16.dp, vertical = 12.dp)
                                           .fillMaxWidth(),
                                       verticalAlignment = Alignment.CenterVertically,
                                       horizontalArrangement = Arrangement.SpaceBetween
                                   ) {
                                       Column(modifier = Modifier.weight(1f)) {
                                           Text(
                                               text = qualityLine.substringBefore(" - "),
                                               style = MaterialTheme.typography.bodyLarge,
                                               color = MaterialTheme.colorScheme.onSurface,
                                               fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal
                                           )
                                           qualityLine.substringAfter(" - ", "").takeIf { it.isNotEmpty() }?.let { desc ->
                                                Text(
                                                   text = desc,
                                                   style = MaterialTheme.typography.bodySmall,
                                                   color = MaterialTheme.colorScheme.onSurfaceVariant
                                               )
                                           }
                                       }
                                       
                                       if (isSelected) {
                                            SymbolIcon(symbol = MaterialSymbols.Tune,
                                                contentDescription = stringResource(Res.string.presentation_batch_f_cd_selected),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                       }
                                   }
                               }
                           }
                        }
                    }
                }
            }

            item(key = "experimental_bottom_spacer") {
                Spacer(modifier = Modifier.height(MiniPlayerHeight + 36.dp))
            }
        }

        CollapsibleCommonTopBar(
            title = stringResource(Res.string.presentation_batch_f_exp_screen_title),
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = onNavigationIconClick
        )
    }
}

@Composable
private fun albumArtQualityLine(quality: AlbumArtQuality): String =
    stringResource(
        when (quality) {
            AlbumArtQuality.LOW -> Res.string.presentation_batch_f_album_art_quality_low_line
            AlbumArtQuality.MEDIUM -> Res.string.presentation_batch_f_album_art_quality_medium_line
            AlbumArtQuality.HIGH -> Res.string.presentation_batch_f_album_art_quality_high_line
            AlbumArtQuality.ORIGINAL -> Res.string.presentation_batch_f_album_art_quality_original_line
        }
    )

@Composable
private fun TriggerModeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val titleColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 94.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = titleColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor
            )
        }
    }
}
