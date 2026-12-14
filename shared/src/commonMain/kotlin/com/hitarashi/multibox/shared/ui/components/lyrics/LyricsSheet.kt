@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components.lyrics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import com.hitarashi.multibox.shared.ui.platform.rememberCopyTextAction
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.DEFAULT_LYRICS_DUET_LAYOUT_ENABLED
import com.hitarashi.multibox.data.preferences.DEFAULT_LYRICS_FONT_SIZE_SP
import com.hitarashi.multibox.data.preferences.DEFAULT_SHOW_LYRICS_BACKGROUND_VOCALS
import com.hitarashi.multibox.data.preferences.LyricsWordHighlightStyle
import com.hitarashi.multibox.data.preferences.SupplementaryLyricsScale
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.LyricsSearchResult
import com.hitarashi.multibox.lyrics.LyricsTranslationLanguages
import com.hitarashi.multibox.presentation.viewmodel.LyricsSearchUiState
import com.hitarashi.multibox.presentation.viewmodel.StablePlayerState
import com.hitarashi.multibox.shared.ui.components.ArtistLineWithOfflineBadge
import com.hitarashi.multibox.shared.ui.components.PlayingEqIcon
import com.hitarashi.multibox.shared.ui.components.ProviderText
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.player.MorphingPlayPauseIcon
import com.hitarashi.multibox.shared.ui.components.player.PlayerSeekBar
import com.hitarashi.multibox.shared.ui.components.player.scoped.LyricsPredictiveBackHandler
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformKeepScreenOnEffect
import com.hitarashi.multibox.utils.MultiLangRomanizer
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.cd_cover_art
import multibox.shared.generated.resources.cd_show_controls
import multibox.shared.generated.resources.lyrics
import multibox.shared.generated.resources.lyrics_copied
import multibox.shared.generated.resources.lyrics_copy_line_action
import multibox.shared.generated.resources.lyrics_line_copied
import multibox.shared.generated.resources.lyrics_provided_by
import multibox.shared.generated.resources.save_lyrics_dialog_message
import multibox.shared.generated.resources.save_lyrics_dialog_title
import multibox.shared.generated.resources.save_plain_lyrics
import multibox.shared.generated.resources.save_synced_lyrics
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.math.abs

private val lyricsSheetLogger = Logger.withTag("LyricsSheet")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LyricsSheet(
    stablePlayerStateFlow: StateFlow<StablePlayerState>,
    playbackPositionFlow: StateFlow<Long>,
    lyricsSearchUiState: LyricsSearchUiState,
    resetLyricsForCurrentSong: () -> Unit,
    onSearchLyrics: (Boolean) -> Unit,
    onPickResult: (LyricsSearchResult) -> Unit,
    onManualSearch: (String, String?) -> Unit,
    onImportLyrics: () -> Unit,
    onDismissLyricsSearch: () -> Unit,
    lyricsSyncOffset: Int,
    onLyricsSyncOffsetChange: (Int) -> Unit,
    lyricsTextStyle: TextStyle,
    colorScheme: ColorScheme,
    onBackClick: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    immersiveLyricsEnabled: Boolean,
    immersiveLyricsTimeout: Long,
    isImmersiveTemporarilyDisabled: Boolean,
    onSetImmersiveTemporarilyDisabled: (Boolean) -> Unit,
    onSaveLyricsToFile: (Song, Lyrics, Boolean) -> Unit,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    isFavoriteProvider: () -> Boolean,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    isPreparingPlayback: Boolean = false,
    modifier: Modifier = Modifier,
    swipeThreshold: Dp = 100.dp,
    highlightZoneFraction: Float = 0.08f,
    highlightOffsetDp: Dp = 32.dp,
    autoscrollAnimationSpec: AnimationSpec<Float>? = null,
    liveSpectrumFlow: StateFlow<FloatArray>? = null,
    isTranslatingLyrics: Boolean = false,
    onTranslateLyrics: ((String) -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    userPreferencesRepository: UserPreferencesRepository = koinInject()
) {
    var backProgress by remember { mutableFloatStateOf(1f) }
    val backProgressProvider = rememberUpdatedState(backProgress)

    LaunchedEffect(Unit) {
        val anim = Animatable(1f)
        anim.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = Spring.DampingRatioLowBouncy
            )
        ) { backProgress = value }
    }

    LyricsPredictiveBackHandler(
        enabled = true,
        onProgressChanged = { backProgress = it },
        onBack = onBackClick
    )

    val stablePlayerState by stablePlayerStateFlow.collectAsStateWithLifecycle()
    val sheetColors = remember(colorScheme) { lyricsSheetColors(colorScheme) }
    val backgroundColor = sheetColors.controlContainer
    val onBackgroundColor = sheetColors.controlContent
    val containerColor = sheetColors.container
    val contentColor = sheetColors.content
    val accentColor = sheetColors.accent
    val onAccentColor = sheetColors.accentContent
    val lyricHighlightColor = sheetColors.lyricHighlight
    val playPauseColor = sheetColors.playPauseContainer
    val onPlayPauseColor = sheetColors.playPauseContent

    val isLoadingLyrics by remember(stablePlayerState) { derivedStateOf { stablePlayerState.isLoadingLyrics } }
    val lyrics by remember(stablePlayerState) { derivedStateOf { stablePlayerState.lyrics } }
    val isPlaying by remember(stablePlayerState) { derivedStateOf { stablePlayerState.isPlaying } }
    val isBuffering by remember(stablePlayerState) { derivedStateOf { stablePlayerState.isBuffering } }
    val isLoadingPlayback = !isPlaying && (isBuffering || isPreparingPlayback)
    val currentSong by remember(stablePlayerState) { derivedStateOf { stablePlayerState.currentSong } }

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

    val lyricsAlignment by userPreferencesRepository.lyricsAlignmentFlow
        .collectAsStateWithLifecycle(initialValue = "left")
    val showLyricsTranslation by userPreferencesRepository.showLyricsTranslationFlow
        .collectAsStateWithLifecycle(initialValue = true)
    val defaultTranslationLanguageCode = remember { LyricsTranslationLanguages.defaultTargetCode() }
    val translationTargetLanguageCode by userPreferencesRepository.lyricsTranslationTargetLanguageFlow
        .collectAsStateWithLifecycle(initialValue = defaultTranslationLanguageCode)
    val autoTranslateLyrics by userPreferencesRepository.autoTranslateLyricsEnabledFlow
        .collectAsStateWithLifecycle(initialValue = false)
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

    val canCopyLyrics = remember(lyrics, showLyricsBackgroundVocals) {
        LyricsClipboardText.hasCopyableText(lyrics, includeBackground = showLyricsBackgroundVocals)
    }

    val lyricsFontSizeSp by userPreferencesRepository.lyricsFontSizeFlow
        .collectAsStateWithLifecycle(initialValue = DEFAULT_LYRICS_FONT_SIZE_SP)
    val sizedLyricsTextStyle = remember(lyricsTextStyle, lyricsFontSizeSp) {
        lyricsTextStyle.withLyricsFontSize(lyricsFontSizeSp)
    }
    val supplementaryLyricsScale by userPreferencesRepository.supplementaryLyricsScaleFlow
        .collectAsStateWithLifecycle(initialValue = SupplementaryLyricsScale.STANDARD)

    val shouldRomanizePlainLyrics = showLyricsRomanization && hasRomanizedLyrics
    val plainLyricsRomanization by produceState<List<String?>?>(
        initialValue = null,
        lyrics?.plain,
        shouldRomanizePlainLyrics
    ) {
        val plainLines = lyrics?.plain
        value = if (!shouldRomanizePlainLyrics || plainLines.isNullOrEmpty()) {
            null
        } else {
            withContext(Dispatchers.Default) { romanizePlainLyrics(plainLines) }
        }
    }

    var keepScreenOn by remember { mutableStateOf(false) }
    LaunchedEffect(userPreferencesRepository) {
        userPreferencesRepository.keepScreenOnLyricsFlow.collect { keepScreenOn = it }
    }
    val coroutineScope = rememberCoroutineScope()

    val copyToClipboard = rememberCopyTextAction()
    val lyricsCopiedMessage = stringResource(Res.string.lyrics_copied)
    val lineCopiedMessage = stringResource(Res.string.lyrics_line_copied)
    val copyLineActionLabel = stringResource(Res.string.lyrics_copy_line_action)
    val providedByText = stringResource(Res.string.lyrics_provided_by)

    fun copyLyricsToClipboard(text: String, confirmation: String) {
        if (text.isBlank()) return
        try {
            copyToClipboard(text)
            onShowMessage?.invoke(confirmation)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lyricsSheetLogger.w(e) { "Failed to copy lyrics to the clipboard" }
        }
    }

    PlatformKeepScreenOnEffect(requester = "LyricsSheet", enabled = keepScreenOn)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(keepScreenOn, lifecycleOwner) {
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

    val resolvedAutoscrollSpec = autoscrollAnimationSpec ?: if (useAnimatedLyrics) {
        spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioLowBouncy
        )
    } else {
        tween(durationMillis = 450, easing = FastOutSlowInEasing)
    }

    var showFetchLyricsDialog by remember { mutableStateOf(false) }
    var wasResetTriggered by remember { mutableStateOf(false) }
    var showSaveLyricsDialog by remember { mutableStateOf(false) }
    var showSyncControls by remember { mutableStateOf(false) }
    var previewSeekPositionMs by remember(currentSong?.id) { mutableStateOf<Long?>(null) }

    var showSyncedLyrics by remember(lyrics) {
        mutableStateOf(
            when {
                !lyrics?.synced.isNullOrEmpty() -> true
                !lyrics?.plain.isNullOrEmpty() -> false
                else -> null
            }
        )
    }

    val hasSyncedLyrics = remember(lyrics) {
        !lyrics?.synced.isNullOrEmpty()
    }

    var immersiveMode by remember { mutableStateOf(false) }
    var interactionCounter by remember { mutableIntStateOf(0) }
    var showMoreSheet by remember { mutableStateOf(false) }
    val moreSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

    val hapticFeedback = LocalHapticFeedback.current
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var isSwipeActive by remember { mutableStateOf(false) }
    var hasTriggeredAction by remember { mutableStateOf(false) }
    val swipeThresholdPx = with(LocalDensity.current) { swipeThreshold.toPx() }
    val swipeProgress = remember { Animatable(0f) }

    LaunchedEffect(immersiveLyricsEnabled, interactionCounter, showSyncedLyrics, isImmersiveTemporarilyDisabled) {
        if (immersiveLyricsEnabled && showSyncedLyrics == true && !isImmersiveTemporarilyDisabled) {
            delay(immersiveLyricsTimeout)
            immersiveMode = true
        } else {
            immersiveMode = false
        }
    }

    val fontScale by animateFloatAsState(
        targetValue = if (immersiveMode) 1.4f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "fontScale"
    )

    val scaledTextStyle = sizedLyricsTextStyle.copy(
        fontSize = sizedLyricsTextStyle.fontSize * fontScale,
        lineHeight = sizedLyricsTextStyle.lineHeight * fontScale
    )

    fun resetImmersiveTimer() {
        interactionCounter += 1
        immersiveMode = false
    }

    LaunchedEffect(currentSong, lyrics, isLoadingLyrics, lyricsSearchUiState) {
        val searchInProgressOrShowingResults =
            lyricsSearchUiState !is LyricsSearchUiState.Idle &&
                lyricsSearchUiState !is LyricsSearchUiState.Success
        if (currentSong != null && lyrics == null && !isLoadingLyrics) {
            if (!wasResetTriggered) {
                showFetchLyricsDialog = true
            }
        } else if (!searchInProgressOrShowingResults && (lyrics != null || isLoadingLyrics)) {
            showFetchLyricsDialog = false
            wasResetTriggered = false
        }
    }

    if (showFetchLyricsDialog) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            FetchLyricsDialog(
                uiState = lyricsSearchUiState,
                currentSong = currentSong,
                onConfirm = onSearchLyrics,
                onPickResult = onPickResult,
                onManualSearch = onManualSearch,
                onDismiss = {
                    showFetchLyricsDialog = false
                    onDismissLyricsSearch()
                    if (lyrics == null && !isLoadingLyrics) {
                        onBackClick()
                    }
                },
                onImport = onImportLyrics
            )
        }
    }

    if (showSaveLyricsDialog && lyrics != null && currentSong != null) {
        val currentLyrics = lyrics
        val songToSave = currentSong
        if (currentLyrics != null && songToSave != null) {
            val hasSynced = !currentLyrics.synced.isNullOrEmpty()
            val hasPlain = !currentLyrics.plain.isNullOrEmpty()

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
                                    onSaveLyricsToFile(songToSave, currentLyrics, true)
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
                                    onSaveLyricsToFile(songToSave, currentLyrics, false)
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

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = backProgressProvider.value
                val scale = lerp(1f, 0.92f, p)
                scaleX = scale
                scaleY = scale
                translationY = lerp(0f, size.height * 0.08f, p)
                lyricsSheetCornerRadius(p)?.let { radius ->
                    clip = true
                    shape = RoundedCornerShape(radius)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        isSwipeActive = true
                        hasTriggeredAction = false
                        dragOffset = 0f
                        resetImmersiveTimer()
                        coroutineScope.launch {
                            swipeProgress.snapTo(0f)
                        }
                    },
                    onDragEnd = {
                        isSwipeActive = false
                        val committed = abs(dragOffset) > swipeThresholdPx && !hasTriggeredAction

                        if (committed) {
                            if (dragOffset > 0) onPrev() else onNext()
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        }

                        coroutineScope.launch {
                            swipeProgress.animateTo(0f, tween(200))
                            dragOffset = 0f
                        }
                    },
                    onDragCancel = {
                        isSwipeActive = false
                        dragOffset = 0f
                        coroutineScope.launch {
                            swipeProgress.animateTo(0f, tween(200))
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        resetImmersiveTimer()

                        if (!hasTriggeredAction) {
                            dragOffset += dragAmount.x
                            val progress = (abs(dragOffset) / swipeThresholdPx).coerceIn(0f, 1f)

                            coroutineScope.launch {
                                swipeProgress.snapTo(progress)
                            }
                        }
                    }
                )
            },
        containerColor = containerColor,
        contentColor = contentColor,
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = paddingValues.calculateTopPadding())
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        resetImmersiveTimer()
                    }
            ) {
                val initialSyncedLineIndex = remember(lyrics, playbackPositionFlow, lyricsSyncOffset) {
                    resolveCurrentLineIndex(
                        lines = lyrics?.synced.orEmpty(),
                        position = (playbackPositionFlow.value + lyricsSyncOffset).coerceAtLeast(0L)
                    ).coerceAtLeast(0)
                }
                val syncedListState = rememberLazyListState(
                    initialFirstVisibleItemIndex = initialSyncedLineIndex
                )
                val staticListState = rememberLazyListState()

                Box(
                    modifier = Modifier
                        .align(Alignment.Start)
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AnimatedContent(
                        targetState = currentSong,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(300)) +
                                scaleIn(initialScale = 0.9f, animationSpec = tween(300)))
                                .togetherWith(fadeOut(animationSpec = tween(300)))
                        },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .zIndex(2f)
                            .wrapContentWidth(),
                        label = "headerAnimation"
                    ) { song ->
                        LyricsTrackInfo(
                            song = song,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(top = 4.dp, bottom = 24.dp, start = 18.dp, end = 18.dp)
                                .background(
                                    color = backgroundColor,
                                    shape = CircleShape
                                )
                                .pointerInput(Unit) {
                                    detectTapGestures { resetImmersiveTimer() }
                                }
                                .wrapContentWidth()
                                .animateContentSize(),
                            contentColor = onBackgroundColor,
                            isPlaying = isPlaying
                        )
                    }

                    when (showSyncedLyrics) {
                        null -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = 110.dp, bottom = 24.dp, start = 24.dp, end = 24.dp)
                            ) {
                                item(key = "loader_or_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillParentMaxSize()
                                            .padding(top = 48.dp),
                                        contentAlignment = when (lyricsAlignment) {
                                            "center" -> Alignment.TopCenter
                                            "right" -> Alignment.TopEnd
                                            else -> Alignment.TopStart
                                        }
                                    ) {
                                        if (isLoadingLyrics) {
                                            LyricsLoadingPlaceholder(
                                                contentColor = contentColor,
                                                accentColor = lyricHighlightColor,
                                                horizontalAlignment = when (lyricsAlignment) {
                                                    "center" -> Alignment.CenterHorizontally
                                                    "right" -> Alignment.End
                                                    else -> Alignment.Start
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        true -> {
                            lyrics?.synced?.let { synced ->
                                val syncedLines = remember(synced) { synced.toImmutableList() }
                                CompositionLocalProvider(
                                    LocalSupplementaryLyricsScale provides supplementaryLyricsScale
                                ) {
                                    SyncedLyricsList(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 24.dp),
                                        contentPadding = PaddingValues(top = 130.dp, bottom = 100.dp),
                                        lines = syncedLines,
                                        listState = syncedListState,
                                        playbackPositionFlow = playbackPositionFlow,
                                        isPlaying = isPlaying,
                                        playbackSpeed = playbackSpeed,
                                        lyricsSyncOffset = lyricsSyncOffset,
                                        positionOverrideMs = previewSeekPositionMs,
                                        accentColor = lyricHighlightColor,
                                        textStyle = scaledTextStyle,
                                        onLineClick = { syncedLine ->
                                            onSeekTo(
                                                resolveSeekPositionMs(
                                                    lineTimeMs = syncedLine.time.toLong(),
                                                    lyricsSyncOffsetMs = lyricsSyncOffset
                                                )
                                            )
                                            resetImmersiveTimer()
                                        },
                                        onLineLongClick = { syncedLine ->
                                            resetImmersiveTimer()
                                            copyLyricsToClipboard(
                                                LyricsClipboardText.syncedLine(
                                                    syncedLine,
                                                    includeBackground = showLyricsBackgroundVocals
                                                ),
                                                lineCopiedMessage
                                            )
                                        },
                                        lineLongClickLabel = copyLineActionLabel,
                                        highlightZoneFraction = highlightZoneFraction,
                                        highlightOffsetDp = highlightOffsetDp,
                                        autoscrollAnimationSpec = resolvedAutoscrollSpec,
                                        useAnimatedLyrics = useAnimatedLyrics,
                                        animatedLyricsBlurEnabled = animatedLyricsBlurEnabled,
                                        animatedLyricsBlurStrength = animatedLyricsBlurStrength,
                                        immersiveMode = immersiveMode,
                                        lyricsAlignment = lyricsAlignment,
                                        showTranslation = showLyricsTranslation,
                                        showRomanization = showLyricsRomanization,
                                        wordHighlightStyle = lyricsWordHighlightStyle,
                                        duetLayoutEnabled = lyricsDuetLayoutEnabled,
                                        showBackgroundVocals = showLyricsBackgroundVocals,
                                        liveSpectrumFlow = liveSpectrumFlow,
                                        footer = {
                                            if (lyrics?.areFromRemote == true) {
                                                item(key = "provider_text") {
                                                    ProviderText(
                                                        providerText = providedByText,
                                                        uri = lyrics?.providerUrl.orEmpty(),
                                                        providerName = lyrics?.providerName ?: "Online",
                                                        author = lyrics?.author,
                                                        authorUrl = lyrics?.authorUrl,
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
                            }
                        }

                        false -> {
                            lyrics?.plain?.let { plain ->
                                CompositionLocalProvider(
                                    LocalSupplementaryLyricsScale provides supplementaryLyricsScale
                                ) {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        state = staticListState,
                                        contentPadding = PaddingValues(
                                            start = 24.dp,
                                            end = 24.dp,
                                            top = 130.dp,
                                            bottom = 24.dp
                                        )
                                    ) {
                                        itemsIndexed(
                                            items = plain,
                                            key = { index, line -> "$index-$line" }
                                        ) { index, line ->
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
                                                        LyricsClipboardText.plainLine(line),
                                                        lineCopiedMessage
                                                    )
                                                },
                                                onLongClickLabel = copyLineActionLabel
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                        }

                                        if (lyrics?.areFromRemote == true) {
                                            item(key = "plain_provider_text") {
                                                ProviderText(
                                                    providerText = providedByText,
                                                    uri = lyrics?.providerUrl.orEmpty(),
                                                    providerName = lyrics?.providerName ?: "Online",
                                                    author = lyrics?.author,
                                                    authorUrl = lyrics?.authorUrl,
                                                    textAlign = TextAlign.Center,
                                                    accentColor = lyricHighlightColor,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 16.dp)
                                                )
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
                            .height(130.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(containerColor, Color.Transparent)
                                )
                            )
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, containerColor)
                                )
                            )
                    )
                }

                AnimatedVisibility(
                    visible = !immersiveMode,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(containerColor)
                            .padding(
                                bottom = paddingValues.calculateBottomPadding() + 10.dp,
                                end = 16.dp,
                                start = 16.dp
                            )
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.changes.any { it.pressed }) {
                                            resetImmersiveTimer()
                                        }
                                    }
                                }
                            }
                    ) {
                        AnimatedVisibility(
                            visible = showSyncedLyrics == true && lyrics?.synced != null && showSyncControls,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            LyricsSyncControls(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                offsetMillis = lyricsSyncOffset,
                                onOffsetChange = onLyricsSyncOffsetChange,
                                backgroundColor = backgroundColor,
                                accentColor = sheetColors.syncButtonContainer,
                                onAccentColor = sheetColors.syncButtonContent,
                                onBackgroundColor = onBackgroundColor
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val playPauseCornerRadius by animateDpAsState(
                                targetValue = if (isPlaying && !isLoadingPlayback) 18.dp else 50.dp,
                                animationSpec = spring(stiffness = Spring.StiffnessLow),
                                label = "playPauseShape"
                            )

                            Box(
                                modifier = Modifier
                                    .size(78.dp)
                                    .clip(RoundedCornerShape(playPauseCornerRadius))
                                    .background(playPauseColor)
                                    .clickable(enabled = !isLoadingPlayback) {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPlayPause()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = isLoadingPlayback,
                                    label = "playPauseIconAnimation"
                                ) { loading ->
                                    if (loading) {
                                        CircularWavyProgressIndicator(
                                            color = onPlayPauseColor,
                                            trackColor = onPlayPauseColor.copy(alpha = 0.24f),
                                            modifier = Modifier.size(32.dp)
                                        )
                                    } else {
                                        MorphingPlayPauseIcon(
                                            isPlaying = isPlaying,
                                            tint = onPlayPauseColor,
                                            size = 32.dp
                                        )
                                    }
                                }
                            }

                            LyricsPlaybackSeekBar(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                playbackPositionFlow = playbackPositionFlow,
                                backgroundColor = backgroundColor,
                                onBackgroundColor = onBackgroundColor,
                                accentColor = accentColor,
                                totalDuration = stablePlayerState.totalDuration,
                                onSeekTo = onSeekTo,
                                onSeekPreviewChange = { previewSeekPositionMs = it },
                                isPlaying = isPlaying
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        LyricsFloatingToolbar(
                            modifier = Modifier.padding(horizontal = 0.dp),
                            showSyncedLyrics = showSyncedLyrics,
                            hasSyncedLyrics = hasSyncedLyrics,
                            onShowSyncedLyricsChange = { showSyncedLyrics = it },
                            onNavigateBack = onBackClick,
                            onMoreClick = { showMoreSheet = true },
                            backgroundColor = backgroundColor,
                            onBackgroundColor = onBackgroundColor,
                            accentColor = accentColor,
                            onAccentColor = onAccentColor,
                            backProgressProvider = { backProgressProvider.value }
                        )
                    }
                }
            }

            if (showMoreSheet) {
                MaterialTheme(
                    colorScheme = colorScheme,
                    typography = MaterialTheme.typography,
                    shapes = MaterialTheme.shapes
                ) {
                    LyricsMoreBottomSheet(
                        onDismissRequest = { showMoreSheet = false },
                        sheetState = moreSheetState,
                        lyrics = lyrics,
                        showSyncedLyrics = showSyncedLyrics == true,
                        isSyncControlsVisible = showSyncControls,
                        onSaveLyricsAsLrc = { showSaveLyricsDialog = true },
                        canCopyLyrics = canCopyLyrics,
                        onCopyLyrics = {
                            copyLyricsToClipboard(
                                LyricsClipboardText.fullLyrics(
                                    lyrics,
                                    includeBackground = showLyricsBackgroundVocals
                                ),
                                lyricsCopiedMessage
                            )
                        },
                        onSwitchLyrics = {
                            showFetchLyricsDialog = true
                            onSearchLyrics(true)
                        },
                        onResetImportedLyrics = {
                            wasResetTriggered = true
                            resetLyricsForCurrentSong()
                        },
                        onToggleSyncControls = {
                            resetImmersiveTimer()
                            showSyncControls = !showSyncControls
                        },
                        isImmersiveTemporarilyDisabled = isImmersiveTemporarilyDisabled,
                        onSetImmersiveTemporarilyDisabled = {
                            resetImmersiveTimer()
                            onSetImmersiveTemporarilyDisabled(it)
                        },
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
                            resetImmersiveTimer()
                            coroutineScope.launch {
                                userPreferencesRepository.setShowLyricsTranslation(enabled)
                            }
                        },
                        onShowRomanizationChange = { enabled ->
                            resetImmersiveTimer()
                            coroutineScope.launch {
                                userPreferencesRepository.setShowLyricsRomanization(enabled)
                            }
                        },
                        translationTargetLanguageCode = translationTargetLanguageCode,
                        isTranslatingLyrics = isTranslatingLyrics,
                        onTranslateLyrics = onTranslateLyrics?.let { translate ->
                            { code ->
                                resetImmersiveTimer()
                                translate(code)
                            }
                        },
                        autoTranslateLyrics = autoTranslateLyrics,
                        onAutoTranslateLyricsChange = { enabled ->
                            resetImmersiveTimer()
                            coroutineScope.launch {
                                userPreferencesRepository.setAutoTranslateLyricsEnabled(enabled)
                            }
                        },
                        immersiveLyricsEnabled = immersiveLyricsEnabled,
                        isShuffleEnabled = isShuffleEnabled,
                        repeatMode = repeatMode,
                        isFavoriteProvider = isFavoriteProvider,
                        onShuffleToggle = {
                            resetImmersiveTimer()
                            onShuffleToggle()
                        },
                        onRepeatToggle = {
                            resetImmersiveTimer()
                            onRepeatToggle()
                        },
                        onFavoriteToggle = {
                            resetImmersiveTimer()
                            onFavoriteToggle()
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = immersiveMode,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp)
            ) {
                FilledIconButton(
                    onClick = { resetImmersiveTimer() },
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = accentColor,
                        contentColor = onAccentColor
                    )
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.KeyboardArrowUp,
                        contentDescription = stringResource(Res.string.cd_show_controls),
                        tint = onAccentColor
                    )
                }
            }

            if (isSwipeActive || swipeProgress.value > 0f) {
                val isNext = dragOffset < 0
                val overlayAlignment = if (isNext) Alignment.CenterEnd else Alignment.CenterStart
                val symbol = if (isNext) MaterialSymbols.SkipNext else MaterialSymbols.SkipPrevious

                Box(
                    modifier = Modifier
                        .align(overlayAlignment)
                        .size(100.dp)
                        .padding(
                            start = if (isNext) 0.dp else 6.dp,
                            end = if (isNext) 6.dp else 0.dp
                        )
                        .graphicsLayer {
                            val widthPx = size.width
                            val initialOffset = if (isNext) widthPx else -widthPx
                            translationX = initialOffset * (1f - swipeProgress.value)

                            scaleX = 0.8f + (swipeProgress.value * 0.2f)
                            scaleY = 0.8f + (swipeProgress.value * 0.2f)
                        }
                        .background(
                            color = accentColor,
                            shape = RoundedCornerShape(
                                topStart = if (isNext) 360.dp else 8.dp,
                                bottomStart = if (isNext) 360.dp else 8.dp,
                                topEnd = if (isNext) 8.dp else 360.dp,
                                bottomEnd = if (isNext) 8.dp else 360.dp
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    SymbolIcon(
                        symbol = symbol,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = onAccentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsPlaybackSeekBar(
    playbackPositionFlow: StateFlow<Long>,
    backgroundColor: Color,
    onBackgroundColor: Color,
    accentColor: Color,
    totalDuration: Long,
    onSeekTo: (Long) -> Unit,
    onSeekPreviewChange: (Long?) -> Unit,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val playbackPosition by playbackPositionFlow.collectAsStateWithLifecycle()

    PlayerSeekBar(
        backgroundColor = backgroundColor,
        onBackgroundColor = onBackgroundColor,
        primaryColor = accentColor,
        currentPosition = playbackPosition,
        totalDuration = totalDuration,
        onSeek = onSeekTo,
        onSeekPreview = onSeekPreviewChange,
        isPlaying = isPlaying,
        modifier = modifier
    )
}

@Composable
private fun LyricsTrackInfo(
    song: Song?,
    modifier: Modifier = Modifier,
    contentColor: Color,
    isPlaying: Boolean
) {
    if (song == null) return

    val albumShape = CircleShape
    val currentRotation = remember { Animatable(0f) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                currentRotation.animateTo(
                    targetValue = currentRotation.value + 360f,
                    animationSpec = tween(8000, easing = LinearEasing)
                )
            }
        } else {
            currentRotation.stop()
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SmartImage(
            model = song.albumArtUriString,
            placeholderSymbol = MaterialSymbols.Album,
            shape = albumShape,
            contentDescription = stringResource(Res.string.cd_cover_art),
            modifier = Modifier
                .size(66.dp)
                .padding(6.dp)
                .graphicsLayer {
                    rotationZ = currentRotation.value % 360f
                }
                .clip(albumShape),
            contentScale = ContentScale.Crop
        )

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(vertical = 6.dp)
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            ArtistLineWithOfflineBadge(
                text = song.displayArtist,
                isDownloaded = song.isOfflineDownloaded,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor.copy(alpha = 0.7f),
                badgeTint = contentColor.copy(alpha = 0.9f),
                iconSize = 14.dp
            )
        }

        PlayingEqIcon(
            modifier = Modifier
                .padding(start = 8.dp, end = 18.dp)
                .size(width = 18.dp, height = 16.dp),
            color = contentColor,
            isPlaying = isPlaying
        )
    }
}
