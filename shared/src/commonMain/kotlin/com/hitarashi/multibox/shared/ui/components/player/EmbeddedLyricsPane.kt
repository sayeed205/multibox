@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.hitarashi.multibox.shared.ui.platform.rememberCopyTextAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SyncedLine
import com.hitarashi.multibox.data.preferences.DEFAULT_LYRICS_DUET_LAYOUT_ENABLED
import com.hitarashi.multibox.data.preferences.DEFAULT_LYRICS_FONT_SIZE_SP
import com.hitarashi.multibox.data.preferences.DEFAULT_SHOW_LYRICS_BACKGROUND_VOCALS
import com.hitarashi.multibox.data.preferences.LyricsWordHighlightStyle
import com.hitarashi.multibox.data.preferences.SupplementaryLyricsScale
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.lyrics.LyricsTranslationLanguages
import com.hitarashi.multibox.presentation.viewmodel.StablePlayerState
import com.hitarashi.multibox.shared.ui.components.ProviderText
import com.hitarashi.multibox.shared.ui.components.lyrics.LocalSupplementaryLyricsScale
import com.hitarashi.multibox.shared.ui.components.lyrics.LyricsClipboardText
import com.hitarashi.multibox.shared.ui.components.lyrics.LyricsLoadingPlaceholder
import com.hitarashi.multibox.shared.ui.components.lyrics.LyricsMoreBottomSheet
import com.hitarashi.multibox.shared.ui.components.lyrics.LyricsSyncControls
import com.hitarashi.multibox.shared.ui.components.lyrics.PlainLyricsLine
import com.hitarashi.multibox.shared.ui.components.lyrics.SyncedLyricsList
import com.hitarashi.multibox.shared.ui.components.lyrics.hasTranslatedContent
import com.hitarashi.multibox.shared.ui.components.lyrics.lyricsSheetColors
import com.hitarashi.multibox.shared.ui.components.lyrics.resolveCurrentLineIndex
import com.hitarashi.multibox.shared.ui.components.lyrics.resolveSeekPositionMs
import com.hitarashi.multibox.shared.ui.components.lyrics.romanizePlainLyrics
import com.hitarashi.multibox.shared.ui.components.lyrics.withLyricsFontSize
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformKeepScreenOnEffect
import com.hitarashi.multibox.utils.MultiLangRomanizer
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.cd_close
import multibox.shared.generated.resources.import_file
import multibox.shared.generated.resources.lyrics
import multibox.shared.generated.resources.lyrics_copy_line_action
import multibox.shared.generated.resources.lyrics_not_found
import multibox.shared.generated.resources.lyrics_provided_by
import multibox.shared.generated.resources.presentation_batch_g_lyrics_cd_options
import multibox.shared.generated.resources.presentation_batch_g_lyrics_mode_static
import multibox.shared.generated.resources.presentation_batch_g_lyrics_mode_synced
import multibox.shared.generated.resources.save_lyrics_dialog_message
import multibox.shared.generated.resources.save_lyrics_dialog_title
import multibox.shared.generated.resources.save_plain_lyrics
import multibox.shared.generated.resources.save_synced_lyrics
import multibox.shared.generated.resources.search
import multibox.shared.generated.resources.search_lyrics_online_prompt
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmbeddedLyricsPane(
    stablePlayerStateFlow: StateFlow<StablePlayerState>,
    playbackPositionFlow: StateFlow<Long>,
    lyricsSyncOffset: Int,
    onLyricsSyncOffsetChange: ((Int) -> Unit)? = null,
    lyricsTextStyle: TextStyle,
    colorScheme: ColorScheme,
    onSeekTo: (Long) -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    onSearchLyrics: (() -> Unit)? = null,
    onImportLyrics: (() -> Unit)? = null,
    onResetLyrics: (() -> Unit)? = null,
    onSaveLyricsToFile: ((Song, Lyrics, Boolean) -> Unit)? = null,
    isShuffleEnabled: Boolean = false,
    repeatMode: Int = 0,
    isFavoriteProvider: () -> Boolean = { false },
    onShuffleToggle: () -> Unit = {},
    onRepeatToggle: () -> Unit = {},
    onFavoriteToggle: () -> Unit = {},
    onMoreClick: (() -> Unit)? = null,
    isPlayerExpanded: Boolean = true,
    modifier: Modifier = Modifier,
    highlightZoneFraction: Float = 0.08f,
    highlightOffsetDp: Dp = 32.dp,
    autoscrollAnimationSpec: AnimationSpec<Float>? = null,
    liveSpectrumFlow: StateFlow<FloatArray>? = null,
    isTranslatingLyrics: Boolean = false,
    onTranslateLyrics: ((String) -> Unit)? = null,
    userPreferencesRepository: UserPreferencesRepository = koinInject()
) {
    val stablePlayerState by stablePlayerStateFlow.collectAsStateWithLifecycle()
    val sheetColors = remember(colorScheme) { lyricsSheetColors(colorScheme) }
    val lyricHighlightColor = sheetColors.lyricHighlight
    val contentColor = sheetColors.content

    val isLoadingLyrics = stablePlayerState.isLoadingLyrics
    val lyrics: Lyrics? = stablePlayerState.lyrics
    val isPlaying = stablePlayerState.isPlaying

    val hasSyncedLyrics = lyrics?.synced?.isNotEmpty() == true
    val hasPlainLyrics = lyrics?.plain?.isNotEmpty() == true
    val hasAnyLyrics = hasSyncedLyrics || hasPlainLyrics

    val hasTranslatedLyrics = remember(lyrics) {
        lyrics.hasTranslatedContent()
    }

    val hasRomanizedLyrics = remember(lyrics) {
        val hasSynced = lyrics?.synced?.any { !it.romanization.isNullOrBlank() } == true
        val hasPlain = lyrics?.plain?.any { line ->
            MultiLangRomanizer.isScriptThatNeedsRomanization(line)
        } == true
        hasSynced || hasPlain
    }

    var showSyncedLyrics by remember(hasSyncedLyrics, hasPlainLyrics) {
        mutableStateOf(hasSyncedLyrics)
    }

    val coroutineScope = rememberCoroutineScope()

    val moreSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    var showMoreSheet by remember { mutableStateOf(false) }
    var showSyncControls by remember { mutableStateOf(false) }
    var showSaveLyricsDialog by remember { mutableStateOf(false) }
    var keepScreenOn by remember { mutableStateOf(false) }
    LaunchedEffect(userPreferencesRepository) {
        userPreferencesRepository.keepScreenOnLyricsFlow.collect { keepScreenOn = it }
    }

    val shouldKeepAwake = keepScreenOn && isPlayerExpanded
    PlatformKeepScreenOnEffect(requester = "EmbeddedLyricsPane", enabled = shouldKeepAwake)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(shouldKeepAwake, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && keepScreenOn) {
                keepScreenOn = false
                coroutineScope.launch {
                    userPreferencesRepository.setKeepScreenOnLyrics(false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val lyricsAlignment by userPreferencesRepository.lyricsAlignmentFlow
        .collectAsStateWithLifecycle(initialValue = "left")
    val showLyricsTranslation by userPreferencesRepository.showLyricsTranslationFlow
        .collectAsStateWithLifecycle(initialValue = true)
    val showLyricsRomanization by userPreferencesRepository.showLyricsRomanizationFlow
        .collectAsStateWithLifecycle(initialValue = true)
    val useAnimatedLyrics by userPreferencesRepository.useAnimatedLyricsFlow
        .collectAsStateWithLifecycle(initialValue = false)
    val playbackSpeed by userPreferencesRepository.playbackSpeedFlow
        .collectAsStateWithLifecycle(initialValue = 1f)
    val animatedLyricsBlurEnabled by userPreferencesRepository.animatedLyricsBlurEnabledFlow
        .collectAsStateWithLifecycle(initialValue = true)
    val animatedLyricsBlurStrength by userPreferencesRepository.animatedLyricsBlurStrengthFlow
        .collectAsStateWithLifecycle(initialValue = 2.5f)
    val lyricsWordHighlightStyle by userPreferencesRepository.lyricsWordHighlightStyleFlow
        .collectAsStateWithLifecycle(initialValue = LyricsWordHighlightStyle.DEFAULT)
    val lyricsDuetLayoutEnabled by userPreferencesRepository.lyricsDuetLayoutEnabledFlow
        .collectAsStateWithLifecycle(initialValue = DEFAULT_LYRICS_DUET_LAYOUT_ENABLED)
    val showLyricsBackgroundVocals by userPreferencesRepository.showLyricsBackgroundVocalsFlow
        .collectAsStateWithLifecycle(initialValue = DEFAULT_SHOW_LYRICS_BACKGROUND_VOCALS)

    val lyricsFontSizeSp by userPreferencesRepository.lyricsFontSizeFlow
        .collectAsStateWithLifecycle(initialValue = DEFAULT_LYRICS_FONT_SIZE_SP)
    val sizedLyricsTextStyle = remember(lyricsTextStyle, lyricsFontSizeSp) {
        lyricsTextStyle.withLyricsFontSize(lyricsFontSizeSp)
    }
    val supplementaryLyricsScale by userPreferencesRepository.supplementaryLyricsScaleFlow
        .collectAsStateWithLifecycle(initialValue = SupplementaryLyricsScale.STANDARD)

    val shouldRomanizePlainLyrics = showLyricsRomanization && hasRomanizedLyrics
    val plainLines = lyrics?.plain
    val plainLyricsRomanization by produceState<List<String?>?>(
        initialValue = null,
        plainLines,
        shouldRomanizePlainLyrics
    ) {
        value = if (shouldRomanizePlainLyrics && plainLines != null) {
            withContext(Dispatchers.Default) {
                romanizePlainLyrics(plainLines)
            }
        } else {
            null
        }
    }

    val currentLineIndex = remember(lyrics, playbackPositionFlow, lyricsSyncOffset) {
        resolveCurrentLineIndex(
            lines = lyrics?.synced.orEmpty(),
            position = (playbackPositionFlow.value + lyricsSyncOffset).coerceAtLeast(0L)
        ).coerceAtLeast(0)
    }

    val syncedListState = rememberLazyListState(initialFirstVisibleItemIndex = currentLineIndex)
    val staticListState = rememberLazyListState()

    val resolvedAutoscrollSpec: AnimationSpec<Float> = remember(autoscrollAnimationSpec) {
        autoscrollAnimationSpec ?: tween(durationMillis = 350, easing = FastOutSlowInEasing)
    }

    val copyToClipboard = rememberCopyTextAction()
    val copyLineActionLabel = stringResource(Res.string.lyrics_copy_line_action)
    val providedByText = stringResource(Res.string.lyrics_provided_by)

    val copyLyricsToClipboard: (String) -> Unit = remember(copyToClipboard) {
        { textToCopy ->
            if (textToCopy.isNotBlank()) {
                copyToClipboard(textToCopy)
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp)),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onExpand,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.OpenInFull,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (hasSyncedLyrics && hasPlainLyrics) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ToggleButton(
                                checked = showSyncedLyrics,
                                onCheckedChange = { showSyncedLyrics = true },
                                modifier = Modifier
                                    .height(38.dp)
                                    .semantics { role = Role.RadioButton },
                                shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                elevation = null,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.presentation_batch_g_lyrics_mode_synced),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (showSyncedLyrics) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }

                            ToggleButton(
                                checked = !showSyncedLyrics,
                                onCheckedChange = { showSyncedLyrics = false },
                                modifier = Modifier
                                    .height(38.dp)
                                    .semantics { role = Role.RadioButton },
                                shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                elevation = null,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.presentation_batch_g_lyrics_mode_static),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (!showSyncedLyrics) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(Res.string.lyrics),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hasAnyLyrics) {
                            IconButton(
                                onClick = {
                                    if (onMoreClick != null) onMoreClick() else showMoreSheet = true
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.MoreVert,
                                    contentDescription = stringResource(Res.string.presentation_batch_g_lyrics_cd_options),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Close,
                                contentDescription = stringResource(Res.string.cd_close),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showSyncedLyrics && hasSyncedLyrics && showSyncControls,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    LyricsSyncControls(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        offsetMillis = lyricsSyncOffset,
                        onOffsetChange = { onLyricsSyncOffsetChange?.invoke(it) },
                        backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        accentColor = sheetColors.syncButtonContainer,
                        onAccentColor = sheetColors.syncButtonContent,
                        onBackgroundColor = MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (isLoadingLyrics) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 40.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            LyricsLoadingPlaceholder(
                                contentColor = contentColor,
                                accentColor = lyricHighlightColor,
                                horizontalAlignment = Alignment.CenterHorizontally
                            )
                        }
                    } else if (!hasAnyLyrics) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 32.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Lyrics,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = stringResource(Res.string.lyrics_not_found),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(Res.string.search_lyrics_online_prompt),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(20.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (onSearchLyrics != null) {
                                    FilledTonalButton(
                                        onClick = onSearchLyrics,
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        SymbolIcon(
                                            symbol = MaterialSymbols.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(Res.string.search))
                                    }
                                }
                                if (onImportLyrics != null) {
                                    OutlinedButton(
                                        onClick = onImportLyrics,
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        SymbolIcon(
                                            symbol = MaterialSymbols.FileDownload,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(Res.string.import_file))
                                    }
                                }
                            }
                        }
                    } else {
                        CompositionLocalProvider(
                            LocalSupplementaryLyricsScale provides supplementaryLyricsScale
                        ) {
                            AnimatedContent(
                                targetState = showSyncedLyrics && hasSyncedLyrics,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) togetherWith
                                        fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing))
                                },
                                label = "lyricsModeSwitch"
                            ) { isSyncedMode ->
                                if (isSyncedMode) {
                                    lyrics?.synced?.let { synced: List<SyncedLine> ->
                                        val syncedLines: ImmutableList<SyncedLine> = remember(synced) { synced.toImmutableList() }
                                        SyncedLyricsList(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 20.dp),
                                            contentPadding = PaddingValues(top = 28.dp, bottom = 48.dp),
                                            lines = syncedLines,
                                            listState = syncedListState,
                                            playbackPositionFlow = playbackPositionFlow,
                                            isPlaying = isPlaying,
                                            playbackSpeed = playbackSpeed,
                                            lyricsSyncOffset = lyricsSyncOffset,
                                            accentColor = lyricHighlightColor,
                                            textStyle = sizedLyricsTextStyle,
                                            onLineClick = { syncedLine ->
                                                onSeekTo(
                                                    resolveSeekPositionMs(
                                                        lineTimeMs = syncedLine.time.toLong(),
                                                        lyricsSyncOffsetMs = lyricsSyncOffset
                                                    )
                                                )
                                            },
                                            onLineLongClick = { syncedLine ->
                                                copyLyricsToClipboard(
                                                    LyricsClipboardText.syncedLine(
                                                        syncedLine,
                                                        includeBackground = showLyricsBackgroundVocals
                                                    )
                                                )
                                            },
                                            lineLongClickLabel = copyLineActionLabel,
                                            highlightZoneFraction = highlightZoneFraction,
                                            highlightOffsetDp = highlightOffsetDp,
                                            autoscrollAnimationSpec = resolvedAutoscrollSpec,
                                            useAnimatedLyrics = useAnimatedLyrics,
                                            animatedLyricsBlurEnabled = animatedLyricsBlurEnabled,
                                            animatedLyricsBlurStrength = animatedLyricsBlurStrength,
                                            immersiveMode = false,
                                            lyricsAlignment = lyricsAlignment,
                                            showTranslation = showLyricsTranslation,
                                            showRomanization = showLyricsRomanization,
                                            wordHighlightStyle = lyricsWordHighlightStyle,
                                            duetLayoutEnabled = lyricsDuetLayoutEnabled,
                                            showBackgroundVocals = showLyricsBackgroundVocals,
                                            liveSpectrumFlow = liveSpectrumFlow,
                                            footer = {
                                                if (lyrics.areFromRemote) {
                                                    item(key = "provider_text") {
                                                        ProviderText(
                                                            providerText = providedByText,
                                                            uri = lyrics.providerUrl.orEmpty(),
                                                            providerName = lyrics.providerName ?: "Online",
                                                            author = lyrics.author,
                                                            authorUrl = lyrics.authorUrl,
                                                            textAlign = TextAlign.Center,
                                                            accentColor = lyricHighlightColor,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(vertical = 16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        )
                                    }
                                } else {
                                    lyrics?.plain?.let { plain: List<String> ->
                                        LazyColumn(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 20.dp),
                                            state = staticListState,
                                            contentPadding = PaddingValues(top = 28.dp, bottom = 48.dp)
                                        ) {
                                            itemsIndexed(
                                                items = plain,
                                                key = { index: Int, line: String -> "$index-$line" }
                                            ) { index: Int, line: String ->
                                                PlainLyricsLine(
                                                    line = line,
                                                    style = sizedLyricsTextStyle,
                                                    romanization = plainLyricsRomanization?.getOrNull(index),
                                                    lyricsAlignment = lyricsAlignment,
                                                    showTranslation = if (hasTranslatedLyrics) showLyricsTranslation else true,
                                                    showRomanization = if (hasRomanizedLyrics) showLyricsRomanization else true,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    onLongClick = {
                                                        copyLyricsToClipboard(
                                                            LyricsClipboardText.plainLine(line)
                                                        )
                                                    },
                                                    onLongClickLabel = copyLineActionLabel
                                                )
                                                Spacer(modifier = Modifier.height(14.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surfaceContainer,
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.surfaceContainer
                                    )
                                )
                            )
                    )
                }
            }
        }
    }

    if (showMoreSheet) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            val defaultTranslationLanguageCode = remember { LyricsTranslationLanguages.defaultTargetCode() }
            val translationTargetLanguageCode by userPreferencesRepository.lyricsTranslationTargetLanguageFlow
                .collectAsStateWithLifecycle(initialValue = defaultTranslationLanguageCode)
            val autoTranslateLyrics by userPreferencesRepository.autoTranslateLyricsEnabledFlow
                .collectAsStateWithLifecycle(initialValue = false)

            LyricsMoreBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                sheetState = moreSheetState,
                lyrics = lyrics,
                showSyncedLyrics = showSyncedLyrics,
                isSyncControlsVisible = showSyncControls,
                onSaveLyricsAsLrc = { showSaveLyricsDialog = true },
                canCopyLyrics = hasAnyLyrics,
                onCopyLyrics = {
                    copyLyricsToClipboard(
                        LyricsClipboardText.fullLyrics(
                            lyrics,
                            includeBackground = showLyricsBackgroundVocals
                        )
                    )
                },
                onSwitchLyrics = onSearchLyrics,
                onResetImportedLyrics = {
                    onResetLyrics?.invoke()
                },
                onToggleSyncControls = {
                    showSyncControls = !showSyncControls
                },
                isImmersiveTemporarilyDisabled = false,
                onSetImmersiveTemporarilyDisabled = {},
                keepScreenOn = keepScreenOn,
                onKeepScreenOnChange = { enabled ->
                    keepScreenOn = enabled
                    coroutineScope.launch {
                        userPreferencesRepository.setKeepScreenOnLyrics(enabled)
                    }
                },
                lyricsAlignment = lyricsAlignment,
                onLyricsAlignmentChange = { newAlignment ->
                    coroutineScope.launch {
                        userPreferencesRepository.setLyricsAlignment(newAlignment)
                    }
                },
                hasTranslatedLyrics = hasTranslatedLyrics,
                hasRomanizedLyrics = hasRomanizedLyrics,
                showTranslation = showLyricsTranslation,
                showRomanization = showLyricsRomanization,
                onShowTranslationChange = { enabled ->
                    coroutineScope.launch {
                        userPreferencesRepository.setShowLyricsTranslation(enabled)
                    }
                },
                onShowRomanizationChange = { enabled ->
                    coroutineScope.launch {
                        userPreferencesRepository.setShowLyricsRomanization(enabled)
                    }
                },
                translationTargetLanguageCode = translationTargetLanguageCode,
                isTranslatingLyrics = isTranslatingLyrics,
                onTranslateLyrics = onTranslateLyrics,
                autoTranslateLyrics = autoTranslateLyrics,
                onAutoTranslateLyricsChange = { enabled ->
                    coroutineScope.launch {
                        userPreferencesRepository.setAutoTranslateLyricsEnabled(enabled)
                    }
                },
                immersiveLyricsEnabled = false,
                isShuffleEnabled = isShuffleEnabled,
                repeatMode = repeatMode,
                isFavoriteProvider = isFavoriteProvider,
                onShuffleToggle = onShuffleToggle,
                onRepeatToggle = onRepeatToggle,
                onFavoriteToggle = onFavoriteToggle
            )
        }
    }

    if (showSaveLyricsDialog && lyrics != null && stablePlayerState.currentSong != null) {
        val hasSynced = !lyrics.synced.isNullOrEmpty()
        val hasPlain = !lyrics.plain.isNullOrEmpty()
        val songToSave = stablePlayerState.currentSong
        if (songToSave != null) {
            AlertDialog(
                onDismissRequest = { showSaveLyricsDialog = false },
                title = { Text(stringResource(Res.string.save_lyrics_dialog_title)) },
                text = {
                    Column {
                        Text(stringResource(Res.string.save_lyrics_dialog_message))
                        Spacer(modifier = Modifier.height(16.dp))
                        if (hasSynced) {
                            FilledTonalButton(
                                onClick = {
                                    showSaveLyricsDialog = false
                                    onSaveLyricsToFile?.invoke(songToSave, lyrics, true)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(Res.string.save_synced_lyrics))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        if (hasPlain) {
                            OutlinedButton(
                                onClick = {
                                    showSaveLyricsDialog = false
                                    onSaveLyricsToFile?.invoke(songToSave, lyrics, false)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(Res.string.save_plain_lyrics))
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showSaveLyricsDialog = false }) {
                        Text(stringResource(Res.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            )
        }
    }
}
