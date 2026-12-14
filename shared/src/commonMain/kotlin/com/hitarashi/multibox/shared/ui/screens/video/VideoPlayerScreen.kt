@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.hitarashi.multibox.shared.ui.components.MultiboxVideoSurface
import com.hitarashi.multibox.shared.ui.components.player.LocalMaterialTheme
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformKeepScreenOnEffect
import com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack
import com.hitarashi.multibox.shared.ui.platform.VideoChapter
import com.hitarashi.multibox.shared.ui.platform.VideoResizeMode
import com.hitarashi.multibox.shared.ui.platform.rememberVideoPlayerPlatformController
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.core.model.media.MediaSegment
import com.hitarashi.multibox.data.video.VideoStreamPresenter
import com.hitarashi.multibox.shared.ui.components.player.WavySliderExpressive
import com.hitarashi.multibox.shared.ui.components.player.AnimatedPlaybackControls
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoPlayerViewModel
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun VideoPlayerScreen(
    titleKey: String,
    episodeKey: String,
    onBackClick: () -> Unit,
    onPauseMusic: () -> Unit = {},
    viewModel: VideoPlayerViewModel = koinViewModel(key = "$titleKey/$episodeKey") {
        parametersOf(titleKey, episodeKey)
    }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val engineState by viewModel.videoPlayerEngine.state.collectAsStateWithLifecycle()
    val platformController = rememberVideoPlayerPlatformController()
    val chapters by platformController.chapters.collectAsStateWithLifecycle()
    val embeddedSubTracks by platformController.embeddedSubtitleTracks.collectAsStateWithLifecycle()

    val isPlaying = engineState.isPlaying
    val isBuffering = engineState.isBuffering
    val durationMs = engineState.durationMs.coerceAtLeast(0L)
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var showLockedPrompt by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableStateOf(VideoResizeMode.FIT) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isSpeedBoostActive by remember { mutableStateOf(false) }
    var subtitleScaleIndex by remember { mutableIntStateOf(1) }
    var isLandscape by remember { mutableStateOf(true) }
    var subtitlesManuallyDisabled by remember { mutableStateOf(false) }
    var transientStatusText by remember { mutableStateOf<String?>(null) }

    var doubleTapSeekDeltaMs by remember { mutableLongStateOf(0L) }
    var doubleTapPulseId by remember { mutableIntStateOf(0) }
    var isScrubbingGesture by remember { mutableStateOf(false) }
    var scrubTargetMs by remember { mutableLongStateOf(0L) }
    var scrubDeltaMs by remember { mutableLongStateOf(0L) }

    var brightnessFraction by remember { mutableFloatStateOf(platformController.initialBrightnessFraction) }
    var showBrightnessHud by remember { mutableStateOf(false) }
    var brightnessEventTick by remember { mutableIntStateOf(0) }

    var volumeAccumulator by remember { mutableFloatStateOf(platformController.initialVolumeFraction) }
    var showVolumeHud by remember { mutableStateOf(false) }
    var volumeEventTick by remember { mutableIntStateOf(0) }

    PlatformKeepScreenOnEffect(requester = "video_player", enabled = isPlaying)

    LaunchedEffect(Unit) {
        onPauseMusic()
    }

    DisposableEffect(platformController) {
        platformController.enterPlayerMode(isLandscape)
        onDispose {
            val latest = viewModel.videoPlayerEngine.state.value
            viewModel.persistProgress(latest.positionMs, latest.durationMs)
            viewModel.videoPlayerEngine.stop()
            platformController.exitPlayerMode()
        }
    }

    LaunchedEffect(isLandscape) {
        platformController.updateOrientation(isLandscape)
    }

    LaunchedEffect(brightnessEventTick) {
        if (brightnessEventTick > 0) {
            delay(1500L)
            showBrightnessHud = false
        }
    }

    LaunchedEffect(volumeEventTick) {
        if (volumeEventTick > 0) {
            delay(1500L)
            showVolumeHud = false
        }
    }

    LaunchedEffect(doubleTapPulseId) {
        if (doubleTapPulseId > 0) {
            delay(850L)
            doubleTapSeekDeltaMs = 0L
        }
    }

    LaunchedEffect(showLockedPrompt) {
        if (showLockedPrompt) {
            delay(2000L)
            showLockedPrompt = false
        }
    }

    LaunchedEffect(transientStatusText) {
        if (transientStatusText != null) {
            delay(1500L)
            transientStatusText = null
        }
    }

    val assFontScales = remember { floatArrayOf(0.85f, 1.0f, 1.15f) }
    val subtitleTextFractions = remember { floatArrayOf(0.044f, 0.056f, 0.070f) }
    LaunchedEffect(subtitleScaleIndex, embeddedSubTracks) {
        val scale = assFontScales[subtitleScaleIndex.coerceIn(0, assFontScales.lastIndex)]
        val fraction = subtitleTextFractions[subtitleScaleIndex.coerceIn(0, subtitleTextFractions.lastIndex)]
        platformController.applySubtitleScale(scale, fraction)
    }

    LaunchedEffect(resizeMode) {
        platformController.applyResizeMode(resizeMode)
    }

    LaunchedEffect(uiState.bundle) {
        val bundle = uiState.bundle ?: return@LaunchedEffect
        subtitlesManuallyDisabled = false
        val preferredSubLangs = buildList {
            bundle.subtitleStream?.lang?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                add(raw)
                when (raw.lowercase()) {
                    "eng", "en" -> { add("en"); add("eng") }
                    "fra", "fre", "fr" -> { add("fr"); add("fre"); add("fra") }
                    "deu", "ger", "de" -> { add("de"); add("ger"); add("deu") }
                    "spa", "es" -> { add("es"); add("spa") }
                    "por", "pt" -> { add("pt"); add("por") }
                    "hin", "hi" -> { add("hi"); add("hin") }
                }
            }
        }.distinct()
        platformController.preparePreferredSubtitleLanguages(bundle.subtitleStream != null, preferredSubLangs)
        viewModel.loadCurrentBundleIntoEngine()
    }

    LaunchedEffect(playbackSpeed, isSpeedBoostActive) {
        viewModel.videoPlayerEngine.setPlaybackSpeed(if (isSpeedBoostActive) 2.0f else playbackSpeed)
    }

    LaunchedEffect(engineState.positionMs, isDraggingSlider) {
        if (!isDraggingSlider) {
            currentPosMs = engineState.positionMs
        }
    }

    LaunchedEffect(isPlaying, durationMs) {
        var tick = 0
        while (isPlaying) {
            if (tick > 0 && tick % 20 == 0 && durationMs > 0L) {
                viewModel.persistProgress(viewModel.videoPlayerEngine.state.value.positionMs, durationMs)
            }
            tick++
            delay(500L)
        }
    }

    LaunchedEffect(
        showControls,
        isPlaying,
        showQualitySheet,
        showSpeedSheet,
        showAudioSheet,
        showSubtitleSheet,
        showChaptersSheet,
        isDraggingSlider
    ) {
        val anySheetOpen = showQualitySheet || showSpeedSheet || showAudioSheet || showSubtitleSheet || showChaptersSheet
        if (showControls && isPlaying && !anySheetOpen && !isDraggingSlider) {
            delay(4_000L)
            showControls = false
        }
    }

    val captionSegments = remember(uiState.bundle?.videoStream?.segmentsJson) {
        MediaSegment.decodeList(uiState.bundle?.videoStream?.segmentsJson)
    }
    val effectiveChapters = remember(chapters, captionSegments) {
        mergeChaptersAndSegments(chapters, captionSegments)
    }
    val activeChapter = remember(effectiveChapters, currentPosMs) {
        effectiveChapters.lastOrNull { chapter ->
            currentPosMs >= chapter.startTimeMs &&
                (chapter.endTimeMs <= chapter.startTimeMs || currentPosMs < chapter.endTimeMs)
        }
    }
    val activeChapterEndMs = remember(effectiveChapters, activeChapter, durationMs) {
        val current = activeChapter ?: return@remember 0L
        if (current.endTimeMs > current.startTimeMs) {
            current.endTimeMs
        } else {
            val idx = effectiveChapters.indexOf(current)
            effectiveChapters.getOrNull(idx + 1)?.startTimeMs ?: durationMs
        }
    }
    val skipAction = remember(
        captionSegments,
        activeChapter,
        activeChapterEndMs,
        currentPosMs,
        durationMs,
        uiState.nextEpisode
    ) {
        resolveVideoSkipAction(
            segments = captionSegments,
            activeChapter = activeChapter,
            activeChapterEndMs = activeChapterEndMs,
            currentPosMs = currentPosMs,
            durationMs = durationMs,
            hasNextEpisode = uiState.nextEpisode != null
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        MultiboxVideoSurface(
            modifier = Modifier.fillMaxSize(),
            title = uiState.media?.title?.title,
            artworkUrl = uiState.episode?.episode?.stillUrl
                ?: uiState.media?.title?.backdropUrl
                ?: uiState.media?.title?.posterUrl,
            isPlaying = isPlaying,
            playbackSpeed = playbackSpeed
        )

        VideoPlayerGestureSurface(
            isLocked = isLocked,
            durationMs = durationMs,
            currentPositionProvider = { viewModel.videoPlayerEngine.state.value.positionMs.coerceAtLeast(0L) },
            onSingleTap = {
                if (isLocked) {
                    showLockedPrompt = !showLockedPrompt
                } else {
                    showControls = !showControls
                }
            },
            onDoubleTapSeek = { deltaMs ->
                val snap = viewModel.videoPlayerEngine.state.value
                val maxDur = snap.durationMs.coerceAtLeast(0L)
                val target = (snap.positionMs + deltaMs).coerceIn(0L, maxDur)
                viewModel.videoPlayerEngine.seekTo(target)
                currentPosMs = target
                doubleTapSeekDeltaMs += deltaMs
                doubleTapPulseId++
            },
            onDoubleTapTogglePlay = {
                viewModel.videoPlayerEngine.playPause()
            },
            onLongPressSpeedChange = { active ->
                isSpeedBoostActive = active
            },
            onHorizontalScrubStart = { startPosMs ->
                isScrubbingGesture = true
                scrubTargetMs = startPosMs
                scrubDeltaMs = 0L
            },
            onHorizontalScrubUpdate = { targetPosMs, deltaMs ->
                scrubTargetMs = targetPosMs
                scrubDeltaMs = deltaMs
            },
            onHorizontalScrubEnd = { targetPosMs ->
                isScrubbingGesture = false
                if (abs(scrubDeltaMs) >= 1000L) {
                    viewModel.videoPlayerEngine.seekTo(targetPosMs)
                    currentPosMs = targetPosMs
                }
            },
            onBrightnessDragDelta = { delta ->
                val next = (brightnessFraction + delta).coerceIn(0.02f, 1f)
                brightnessFraction = next
                platformController.setBrightness(next)
                showBrightnessHud = true
                brightnessEventTick++
            },
            onVolumeDragDelta = { delta ->
                val next = (volumeAccumulator + delta).coerceIn(0f, 1f)
                volumeAccumulator = next
                platformController.setVolume(next)
                showVolumeHud = true
                volumeEventTick++
            }
        )

        if (isBuffering || uiState.isLoading) {
            LoadingIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        val displayError = uiState.errorMessage ?: engineState.errorMessage
        displayError?.let { error ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(error, color = Color.White, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (engineState.errorMessage != null) {
                        FilledTonalButton(
                            onClick = { platformController.retryPlayback() },
                            shape = CircleShape
                        ) {
                            Text("Retry")
                        }
                    }
                    FilledTonalButton(onClick = onBackClick, shape = CircleShape) {
                        Text("Go Back")
                    }
                }
            }
        }

        VerticalMeterPill(
            visible = showBrightnessHud,
            fraction = brightnessFraction,
            icon = brightnessIconFor(brightnessFraction),
            label = formatBrightnessPercent(brightnessFraction),
            alignStart = true,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 24.dp)
        )

        VerticalMeterPill(
            visible = showVolumeHud,
            fraction = volumeAccumulator,
            icon = volumeIconFor(volumeAccumulator),
            label = formatBrightnessPercent(volumeAccumulator),
            alignStart = false,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 24.dp)
        )

        AnimatedVisibility(
            visible = isSpeedBoostActive || transientStatusText != null || isScrubbingGesture,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp)
        ) {
            when {
                isSpeedBoostActive -> PlayerTransientBadge(
                    text = "2.0× Speed",
                    icon = MaterialSymbols.FastForward
                )
                isScrubbingGesture -> {
                    val sign = if (scrubDeltaMs >= 0L) "+" else "-"
                    val deltaSec = abs(scrubDeltaMs / 1000L)
                    PlayerTransientBadge(
                        text = "${formatVideoDuration(scrubTargetMs)}  ($sign${deltaSec}s)"
                    )
                }
                transientStatusText != null -> PlayerTransientBadge(
                    text = transientStatusText.orEmpty()
                )
            }
        }

        AnimatedVisibility(
            visible = doubleTapSeekDeltaMs != 0L,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (doubleTapSeekDeltaMs >= 0L) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 44.dp)
        ) {
            DoubleTapSeekIndicator(deltaMs = doubleTapSeekDeltaMs)
        }

        AnimatedVisibility(
            visible = isLocked && showLockedPrompt,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
        ) {
            PlayerHudPill(
                label = "Unlock Controls",
                icon = MaterialSymbols.Lock,
                highlighted = true,
                onClick = {
                    isLocked = false
                    showLockedPrompt = false
                    showControls = true
                }
            )
        }

        val pillContainerColor = Color.Black.copy(alpha = 0.64f)
        val epGroup = uiState.episode
        val activeBundle = uiState.bundle
        val embeddedSelectedSub = embeddedSubTracks.firstOrNull { it.isSelected }
        val isSubActive = !subtitlesManuallyDisabled && activeBundle?.subtitleStream != null &&
            (embeddedSubTracks.isEmpty() || embeddedSelectedSub != null)

        AnimatedVisibility(
            visible = showControls && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                            )
                        )
                        .safeDrawingPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        onClick = onBackClick,
                        shape = CircleShape,
                        color = pillContainerColor,
                        contentColor = Color.White,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            SymbolIcon(
                                MaterialSymbols.ArrowBack,
                                contentDescription = "Back",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        val titleText = buildString {
                            append(uiState.media?.title?.title.orEmpty())
                            val ep = uiState.episode?.episode
                            if (ep != null) {
                                if (ep.isExtra) {
                                    val catLabel = MediaExtraCategory.fromWire(ep.extraCategory)?.displayLabel
                                        ?: "Extra"
                                    append(" · ")
                                    if (uiState.media?.title?.mediaType != "movie" && ep.seasonNumber > 0) {
                                        append("S${ep.seasonNumber.toString().padStart(2, '0')} · ")
                                    }
                                    append(catLabel)
                                    ep.episodeTitle?.takeIf { it.isNotBlank() }?.let { append(" - $it") }
                                } else if (uiState.media?.title?.mediaType != "movie") {
                                    append(" S${ep.seasonNumber.toString().padStart(2, '0')}:E${ep.episodeNumber.toString().padStart(2, '0')}")
                                    ep.episodeTitle?.takeIf { it.isNotBlank() }?.let { append(" - $it") }
                                } else {
                                    val movieTitle = uiState.media?.title?.title
                                    val cutTitle = ep.episodeTitle?.takeIf {
                                        it.isNotBlank() && !it.equals(movieTitle, ignoreCase = true)
                                    }
                                    if (cutTitle != null) {
                                        append(" · $cutTitle")
                                    }
                                }
                            }
                        }
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val endsAtText = remember(currentPosMs / 15_000L, durationMs, playbackSpeed) {
                            formatEndsAtLabel(platformController.is24HourClock, currentPosMs, durationMs, playbackSpeed)
                        }
                        if (endsAtText != null) {
                            Text(
                                text = endsAtText,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = pillContainerColor,
                        contentColor = Color.White
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (effectiveChapters.isNotEmpty()) {
                                IconButton(
                                    onClick = { showChaptersSheet = true },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    SymbolIcon(
                                        MaterialSymbols.MenuBook,
                                        contentDescription = "Chapters",
                                        tint = Color.White
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    resizeMode = when (resizeMode) {
                                        VideoResizeMode.FIT -> VideoResizeMode.ZOOM
                                        VideoResizeMode.ZOOM -> VideoResizeMode.FILL
                                        VideoResizeMode.FILL -> VideoResizeMode.FIT
                                    }
                                    transientStatusText = when (resizeMode) {
                                        VideoResizeMode.FIT -> "Fit"
                                        VideoResizeMode.ZOOM -> "Zoom"
                                        VideoResizeMode.FILL -> "Stretch"
                                    }
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                SymbolIcon(MaterialSymbols.AspectRatio, contentDescription = "Aspect Ratio", tint = Color.White)
                            }
                            IconButton(
                                onClick = { isLandscape = !isLandscape },
                                modifier = Modifier.size(40.dp)
                            ) {
                                SymbolIcon(MaterialSymbols.ScreenRotation, contentDescription = "Rotate screen", tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    isLocked = true
                                    showControls = false
                                    showLockedPrompt = true
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                SymbolIcon(MaterialSymbols.LockOpen, contentDescription = "Lock controls", tint = Color.White)
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                            )
                        )
                        .safeDrawingPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val safeDurationFloat = durationMs.coerceAtLeast(1L).toFloat()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        WavySliderExpressive(
                            value = { currentPosMs.toFloat().coerceIn(0f, safeDurationFloat) },
                            onValueChange = { pos ->
                                isDraggingSlider = true
                                currentPosMs = pos.toLong()
                            },
                            onValueCommit = { finalPos ->
                                val target = finalPos.toLong()
                                currentPosMs = target
                                isDraggingSlider = false
                                viewModel.videoPlayerEngine.seekTo(target)
                            },
                            valueRange = 0f..safeDurationFloat,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.34f),
                            thumbColor = Color.White,
                            isPlaying = isPlaying && !isBuffering,
                            strokeWidth = 3.dp,
                            thumbRadius = 6.dp,
                            wavelength = 28.dp,
                            waveAmplitudeWhenPlaying = 3.5.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ChapterSeekBarTicks(
                            chapters = effectiveChapters,
                            durationMs = durationMs,
                            segments = captionSegments,
                            modifier = Modifier.matchParentSize()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = pillContainerColor,
                            contentColor = Color.White
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val timeText = if (showRemainingTime && durationMs > 0L) {
                                    "-${formatVideoDuration((durationMs - currentPosMs).coerceAtLeast(0L))} / ${formatVideoDuration(durationMs)}"
                                } else {
                                    "${formatVideoDuration(currentPosMs)} / ${formatVideoDuration(durationMs)}"
                                }
                                Text(
                                    text = timeText,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clickable { showRemainingTime = !showRemainingTime }
                                        .padding(end = 6.dp)
                                )
                                IconButton(
                                    onClick = {
                                        val target = (viewModel.videoPlayerEngine.state.value.positionMs - 10_000L).coerceAtLeast(0L)
                                        viewModel.videoPlayerEngine.seekTo(target)
                                        currentPosMs = target
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    SymbolIcon(MaterialSymbols.Replay10, contentDescription = "Rewind 10s", tint = Color.White)
                                }
                                IconButton(
                                    onClick = {
                                        val snap = viewModel.videoPlayerEngine.state.value
                                        val target = (snap.positionMs + 10_000L)
                                            .coerceAtMost(snap.durationMs.coerceAtLeast(0L))
                                        viewModel.videoPlayerEngine.seekTo(target)
                                        currentPosMs = target
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    SymbolIcon(MaterialSymbols.Forward10, contentDescription = "Forward 10s", tint = Color.White)
                                }
                            }
                        }

                        val prevEp = uiState.previousEpisode
                        val nextEp = uiState.nextEpisode
                        val transportAnimationSpec = remember {
                            tween<Float>(durationMillis = 240, easing = FastOutSlowInEasing)
                        }
                        val colorScheme = MaterialTheme.colorScheme
                        val skipContainer = colorScheme.secondaryFixedDim
                        val skipContent = colorScheme.onSecondaryFixed
                        Box(modifier = Modifier.width(176.dp)) {
                            CompositionLocalProvider(LocalMaterialTheme provides colorScheme) {
                                AnimatedPlaybackControls(
                                    isPlayingProvider = { isPlaying },
                                    isLoadingProvider = { isBuffering && !isPlaying },
                                    onPrevious = {
                                        if (prevEp != null) {
                                            viewModel.persistProgress(currentPosMs, durationMs)
                                            viewModel.loadEpisode(prevEp.episode.episodeKey)
                                        }
                                    },
                                    onPlayPause = {
                                        viewModel.videoPlayerEngine.playPause()
                                    },
                                    onNext = {
                                        if (nextEp != null) {
                                            viewModel.persistProgress(currentPosMs, durationMs)
                                            viewModel.loadEpisode(nextEp.episode.episodeKey)
                                        }
                                    },
                                    height = 46.dp,
                                    pressAnimationSpec = transportAnimationSpec,
                                    releaseDelay = 220L,
                                    playPauseCornerPlaying = 28.dp,
                                    playPauseCornerPaused = 14.dp,
                                    colorOtherButtons = skipContainer,
                                    colorPlayPause = colorScheme.tertiaryFixedDim,
                                    tintPlayPauseIcon = colorScheme.onTertiaryFixed,
                                    tintOtherIcons = skipContent,
                                    colorPreviousButton = skipContainer.copy(
                                        alpha = if (prevEp != null) 1f else 0.38f
                                    ),
                                    tintPreviousIcon = skipContent.copy(
                                        alpha = if (prevEp != null) 1f else 0.45f
                                    ),
                                    colorNextButton = skipContainer.copy(
                                        alpha = if (nextEp != null) 1f else 0.38f
                                    ),
                                    tintNextIcon = skipContent.copy(
                                        alpha = if (nextEp != null) 1f else 0.45f
                                    ),
                                    playPauseIconSize = 24.dp,
                                    iconSize = 22.dp,
                                    previousEnabled = prevEp != null,
                                    nextEnabled = nextEp != null
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = pillContainerColor,
                            contentColor = Color.White
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { showQualitySheet = true },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    SymbolIcon(
                                        MaterialSymbols.HighQuality,
                                        contentDescription = "Video quality",
                                        tint = Color.White
                                    )
                                }
                                IconButton(
                                    onClick = { showSpeedSheet = true },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    SymbolIcon(
                                        MaterialSymbols.Speed,
                                        contentDescription = "Playback speed",
                                        tint = if (abs(playbackSpeed - 1.0f) > 0.01f) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.White
                                        }
                                    )
                                }
                                IconButton(
                                    onClick = { showAudioSheet = true },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    SymbolIcon(
                                        MaterialSymbols.MusicNote,
                                        contentDescription = "Audio track",
                                        tint = if (activeBundle?.audioStream != null) Color.White else Color.White.copy(alpha = 0.45f)
                                    )
                                }
                                IconButton(
                                    onClick = { showSubtitleSheet = true },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    SymbolIcon(
                                        symbol = if (isSubActive) MaterialSymbols.ClosedCaption else MaterialSymbols.SubtitlesOff,
                                        contentDescription = "Subtitles",
                                        tint = if (isSubActive) MaterialTheme.colorScheme.primary else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val anySheetOpen = showQualitySheet || showSpeedSheet || showAudioSheet || showSubtitleSheet || showChaptersSheet
        val skipBottomPadding by animateDpAsState(
            targetValue = if (showControls) 128.dp else 24.dp,
            label = "skipPillBottom"
        )
        AnimatedVisibility(
            visible = !isLocked && !anySheetOpen && skipAction != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .safeDrawingPadding()
                .padding(end = 20.dp, bottom = skipBottomPadding)
        ) {
            skipAction?.let { action ->
                PlayerHudPill(
                    label = action.label,
                    icon = MaterialSymbols.FastForward,
                    highlighted = true,
                    onClick = {
                        val nextEp = uiState.nextEpisode
                        if (action.advanceToNextEpisode && nextEp != null) {
                            viewModel.persistProgress(durationMs, durationMs)
                            viewModel.loadEpisode(nextEp.episode.episodeKey)
                        } else if (action.seekToMs != null) {
                            val dur = durationMs.coerceAtLeast(action.seekToMs)
                            val target = action.seekToMs.coerceAtMost(dur)
                            viewModel.videoPlayerEngine.seekTo(target)
                            currentPosMs = target
                        }
                    }
                )
            }
        }

        if (showQualitySheet && epGroup != null && activeBundle != null) {
            VideoQualityPickerSheet(
                streams = epGroup.videoStreams,
                activeMessageId = activeBundle.videoStream.telegramMessageId,
                onSelectQuality = { stream ->
                    viewModel.selectVideoQuality(stream.qualityLabel, currentPosMs, durationMs)
                    showQualitySheet = false
                },
                onDismiss = { showQualitySheet = false }
            )
        }

        if (showSpeedSheet) {
            VideoSpeedPickerSheet(
                currentSpeed = playbackSpeed,
                onSelectSpeed = { speed ->
                    playbackSpeed = speed
                    showSpeedSheet = false
                },
                onDismiss = { showSpeedSheet = false }
            )
        }

        if (showAudioSheet && epGroup != null && activeBundle != null) {
            VideoAudioPickerSheet(
                streams = epGroup.audioStreams,
                activeMessageId = activeBundle.audioStream?.telegramMessageId,
                onSelectAudio = { stream ->
                    viewModel.selectAudioLang(
                        VideoStreamPresenter.trackPreferenceKey(stream),
                        currentPosMs,
                        durationMs
                    )
                    showAudioSheet = false
                },
                onDismiss = { showAudioSheet = false }
            )
        }

        if (showSubtitleSheet && epGroup != null && activeBundle != null) {
            VideoSubtitlePickerSheet(
                subtitleSources = epGroup.subtitleStreams,
                activeSourceMessageId = activeBundle.subtitleStream?.telegramMessageId,
                embeddedTracks = embeddedSubTracks,
                subtitleScaleIndex = subtitleScaleIndex,
                onSelectSource = { stream ->
                    subtitlesManuallyDisabled = false
                    platformController.setEmbeddedSubtitlesDisabled(false)
                    viewModel.selectSubtitleLang(
                        VideoStreamPresenter.trackPreferenceKey(stream),
                        currentPosMs,
                        durationMs
                    )
                    showSubtitleSheet = false
                },
                onDisableSubtitles = {
                    subtitlesManuallyDisabled = true
                    if (embeddedSubTracks.isNotEmpty()) {
                        platformController.setEmbeddedSubtitlesDisabled(true)
                        viewModel.persistSubtitleOffPreference(currentPosMs, durationMs)
                    } else {
                        viewModel.selectSubtitleLang(
                            VideoStreamPresenter.SUB_OFF_SENTINEL,
                            currentPosMs,
                            durationMs
                        )
                    }
                    showSubtitleSheet = false
                },
                onSelectEmbeddedTrack = { subTrack ->
                    subtitlesManuallyDisabled = false
                    platformController.selectEmbeddedSubtitleTrack(subTrack)
                    showSubtitleSheet = false
                },
                onSelectSubtitleScale = { idx -> subtitleScaleIndex = idx },
                onDismiss = { showSubtitleSheet = false }
            )
        }

        if (showChaptersSheet && effectiveChapters.isNotEmpty()) {
            VideoChaptersSheet(
                chapters = effectiveChapters,
                activeChapter = activeChapter,
                onSelectChapter = { chapter ->
                    viewModel.videoPlayerEngine.seekTo(chapter.startTimeMs)
                    currentPosMs = chapter.startTimeMs
                    showChaptersSheet = false
                },
                onDismiss = { showChaptersSheet = false }
            )
        }
    }
}
