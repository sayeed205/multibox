@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.screens.video

import android.app.Activity
import android.content.Context
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.provider.Settings
import android.view.ViewGroup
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.util.EventLogger
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.core.model.media.MediaSegment
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.presentation.components.LocalMaterialTheme
import com.hitarashi.multibox.presentation.components.WavySliderExpressive
import com.hitarashi.multibox.presentation.components.player.AnimatedPlaybackControls
import com.hitarashi.multibox.presentation.viewmodel.VideoPlayerViewModel
import com.hitarashi.multibox.utils.PhoneOrientationPolicy
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.kt.withAssSupport
import io.github.peerless2012.ass.media.type.AssRenderType
import kotlinx.coroutines.delay
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import kotlin.math.abs
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    onBackClick: () -> Unit,
    onPauseMusic: () -> Unit,
    viewModel: VideoPlayerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val assHandler = remember(context) {
        AssHandler(AssRenderType.OVERLAY_OPEN_GL)
    }

    val exoPlayer = remember(context, assHandler) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .withAssSupport(assHandler)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(30_000, 90_000, 2_500, 4_000)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.EXACT)
            .build()
            .apply {
                setAudioAttributes(audioAttributes, true)
                setHandleAudioBecomingNoisy(true)
                addAnalyticsListener(EventLogger("VideoPlayerExo"))
                assHandler.init(this)
            }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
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
    var chapters by remember { mutableStateOf<List<VideoChapter>>(emptyList()) }
    var embeddedSubTracks by remember { mutableStateOf<List<PlayerSubtitleTrack>>(emptyList()) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isSpeedBoostActive by remember { mutableStateOf(false) }
    var subtitleScaleIndex by remember { mutableIntStateOf(1) }
    var isLandscape by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var transientStatusText by remember { mutableStateOf<String?>(null) }

    // Gesture overlay state
    var doubleTapSeekDeltaMs by remember { mutableLongStateOf(0L) }
    var doubleTapPulseId by remember { mutableIntStateOf(0) }
    var isScrubbingGesture by remember { mutableStateOf(false) }
    var scrubTargetMs by remember { mutableLongStateOf(0L) }
    var scrubDeltaMs by remember { mutableLongStateOf(0L) }

    val initialBrightness = remember(activity) {
        val attr = activity?.window?.attributes?.screenBrightness ?: -1f
        if (attr in 0f..1f) attr else runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
        }.getOrDefault(0.5f).coerceIn(0.05f, 1f)
    }
    var brightnessFraction by remember { mutableFloatStateOf(initialBrightness) }
    var showBrightnessHud by remember { mutableStateOf(false) }
    var brightnessEventTick by remember { mutableIntStateOf(0) }

    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volumeAccumulator by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
    }
    var showVolumeHud by remember { mutableStateOf(false) }
    var volumeEventTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        onPauseMusic()
    }

    // Default video playback to immersive sensor-landscape & restore phone portrait lock cleanly.
    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            activity?.let { PhoneOrientationPolicy.exitVideoOrientation(it) }
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(isLandscape, activity) {
        activity?.let { PhoneOrientationPolicy.applyVideoOrientation(it, isLandscape) }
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

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    playbackError = null
                } else if (playbackState == Player.STATE_ENDED) {
                    val dur = exoPlayer.duration.coerceAtLeast(0L)
                    viewModel.persistProgress(dur, dur)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val extracted = extractChaptersFromTracks(tracks)
                if (extracted.isNotEmpty()) {
                    chapters = extracted
                }
                val subs = extractSubtitleTracks(tracks)
                embeddedSubTracks = subs
                val wantsSubtitleActive = uiState.bundle?.subtitleStream != null &&
                    !exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
                if (wantsSubtitleActive && subs.isNotEmpty() && subs.none { it.isSelected }) {
                    val target = subs.first()
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setOverrideForType(TrackSelectionOverride(target.trackGroup, target.trackIndex))
                        .build()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playbackError = error.cause?.localizedMessage ?: error.localizedMessage ?: error.errorCodeName
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
                viewModel.persistProgress(
                    exoPlayer.currentPosition.coerceAtLeast(0L),
                    exoPlayer.duration.coerceAtLeast(0L)
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            viewModel.persistProgress(
                exoPlayer.currentPosition.coerceAtLeast(0L),
                exoPlayer.duration.coerceAtLeast(0L)
            )
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            assHandler.release()
            exoPlayer.release()
        }
    }

    LaunchedEffect(uiState.episode?.episode?.episodeKey) {
        chapters = emptyList()
        embeddedSubTracks = emptyList()
    }

    val assFontScales = remember { floatArrayOf(0.85f, 1.0f, 1.15f) }
    LaunchedEffect(subtitleScaleIndex, embeddedSubTracks) {
        val scale = assFontScales[subtitleScaleIndex.coerceIn(0, assFontScales.lastIndex)]
        assHandler.render?.setFontScale(scale)
    }

    LaunchedEffect(uiState.bundle) {
        val bundle = uiState.bundle ?: return@LaunchedEffect
        playbackError = null
        isBuffering = true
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
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, bundle.subtitleStream == null)
            .setPreferredTextLanguages(*preferredSubLangs.toTypedArray())
            .setSelectUndeterminedTextLanguage(bundle.subtitleStream != null)
            .build()
        val mediaSource = viewModel.buildMediaSource(bundle, assHandler)
        if (uiState.initialPositionMs > 0L) {
            exoPlayer.setMediaSource(mediaSource, uiState.initialPositionMs)
        } else {
            exoPlayer.setMediaSource(mediaSource)
        }
        exoPlayer.setPlaybackSpeed(if (isSpeedBoostActive) 2.0f else playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    LaunchedEffect(playbackSpeed, isSpeedBoostActive) {
        exoPlayer.setPlaybackSpeed(if (isSpeedBoostActive) 2.0f else playbackSpeed)
    }

    LaunchedEffect(isPlaying, isDraggingSlider) {
        var tick = 0
        while (true) {
            if (!isDraggingSlider) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
            }
            if (isPlaying && tick % 20 == 0 && durationMs > 0L) {
                viewModel.persistProgress(currentPosMs, durationMs)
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

    val subtitleTextFractions = remember { floatArrayOf(0.044f, 0.056f, 0.070f) }
    val transparentSubtitleStyle = remember {
        CaptionStyleCompat(
            AndroidColor.WHITE,
            AndroidColor.TRANSPARENT,
            AndroidColor.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            AndroidColor.BLACK,
            null
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    subtitleView?.apply {
                        setViewType(SubtitleView.VIEW_TYPE_CANVAS)
                        setStyle(transparentSubtitleStyle)
                        setApplyEmbeddedStyles(false)
                        setApplyEmbeddedFontSizes(false)
                        setBottomPaddingFraction(SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION)
                        withAssSupport(assHandler)
                    }
                }
            },
            update = { playerView ->
                playerView.resizeMode = resizeMode
                playerView.keepScreenOn = isPlaying
                playerView.subtitleView?.apply {
                    setStyle(transparentSubtitleStyle)
                    setApplyEmbeddedStyles(false)
                    setApplyEmbeddedFontSizes(false)
                    setFractionalTextSize(
                        subtitleTextFractions[subtitleScaleIndex.coerceIn(0, subtitleTextFractions.lastIndex)]
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Gesture capture layer beneath HUD controls
        VideoPlayerGestureSurface(
            isLocked = isLocked,
            durationMs = durationMs,
            currentPositionProvider = { exoPlayer.currentPosition.coerceAtLeast(0L) },
            onSingleTap = {
                if (isLocked) {
                    showLockedPrompt = !showLockedPrompt
                } else {
                    showControls = !showControls
                }
            },
            onDoubleTapSeek = { deltaMs ->
                val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, maxDur)
                exoPlayer.seekTo(target)
                currentPosMs = target
                doubleTapSeekDeltaMs += deltaMs
                doubleTapPulseId++
            },
            onDoubleTapTogglePlay = {
                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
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
                    exoPlayer.seekTo(targetPosMs)
                    currentPosMs = targetPosMs
                }
            },
            onBrightnessDragDelta = { delta ->
                val next = (brightnessFraction + delta).coerceIn(0.02f, 1f)
                brightnessFraction = next
                activity?.window?.let { win ->
                    val params = win.attributes
                    params.screenBrightness = next
                    win.attributes = params
                }
                showBrightnessHud = true
                brightnessEventTick++
            },
            onVolumeDragDelta = { delta ->
                val next = (volumeAccumulator + delta).coerceIn(0f, 1f)
                volumeAccumulator = next
                val targetStep = (next * maxVolume).roundToInt().coerceIn(0, maxVolume)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                showVolumeHud = true
                volumeEventTick++
            }
        )

        if (isBuffering || uiState.isLoading) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        val displayError = uiState.errorMessage ?: playbackError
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
                    if (playbackError != null) {
                        FilledTonalButton(
                            onClick = {
                                playbackError = null
                                isBuffering = true
                                exoPlayer.prepare()
                                exoPlayer.playWhenReady = true
                            },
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

        // Brightness & Volume vertical gesture HUDs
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

        // Transient feedback badges (2x hold speed, double-tap seek, horizontal scrub preview, aspect ratio)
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
                    icon = Icons.Rounded.FastForward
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

        // Lock-mode minimal unlock pill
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
                icon = Icons.Rounded.Lock,
                highlighted = true,
                onClick = {
                    isLocked = false
                    showLockedPrompt = false
                    showControls = true
                }
            )
        }

        // Reefin-style player HUD overlay
        val pillContainerColor = Color.Black.copy(alpha = 0.64f)
        val epGroup = uiState.episode
        val activeBundle = uiState.bundle
        val embeddedSelectedSub = embeddedSubTracks.firstOrNull { it.isSelected }
        val isSubActive = activeBundle?.subtitleStream != null &&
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
                // Top Bar: Back button + Title / Ends at timer on left; grouped controls pill on right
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
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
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
                                        append("S%02d · ".format(ep.seasonNumber))
                                    }
                                    append(catLabel)
                                    ep.episodeTitle?.takeIf { it.isNotBlank() }?.let { append(" - $it") }
                                } else if (uiState.media?.title?.mediaType != "movie") {
                                    append(" S%02d:E%02d".format(ep.seasonNumber, ep.episodeNumber))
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
                            formatEndsAtLabel(context, currentPosMs, durationMs, playbackSpeed)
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
                                    Icon(
                                        Icons.AutoMirrored.Rounded.List,
                                        contentDescription = "Chapters",
                                        tint = Color.White
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    resizeMode = when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    transientStatusText = when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Fit"
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                                        else -> "Fit"
                                    }
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = "Aspect Ratio", tint = Color.White)
                            }
                            IconButton(
                                onClick = { isLandscape = !isLandscape },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate screen", tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    isLocked = true
                                    showControls = false
                                    showLockedPrompt = true
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.LockOpen, contentDescription = "Lock controls", tint = Color.White)
                            }
                        }
                    }
                }

                // Bottom Reefin Dock: Wavy Seekbar -> [Time & ±10s] | [Prev | Play/Pause | Next] | [Video | Speed | Audio | Sub]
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
                    // Full-width Reefin wavy progress bar with chapter ticks & segment highlights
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
                                exoPlayer.seekTo(target)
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

                    // Three-group Reefin bottom toolbar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left Pill: Elapsed / Total + ±10s seek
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
                                        val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                        exoPlayer.seekTo(target)
                                        currentPosMs = target
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(Icons.Rounded.Replay10, contentDescription = "Rewind 10s", tint = Color.White)
                                }
                                IconButton(
                                    onClick = {
                                        val target = (exoPlayer.currentPosition + 10_000L)
                                            .coerceAtMost(exoPlayer.duration.coerceAtLeast(0L))
                                        exoPlayer.seekTo(target)
                                        currentPosMs = target
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = Color.White)
                                }
                            }
                        }

                        // Center Transport: Expressive Music-Player Morphing Controls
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
                                    onPrevious = {
                                        if (prevEp != null) {
                                            viewModel.persistProgress(currentPosMs, durationMs)
                                            viewModel.loadEpisode(prevEp.episode.episodeKey)
                                        }
                                    },
                                    onPlayPause = {
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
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

                        // Right Pill: Separate Video, Speed, Audio, Subtitles pickers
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
                                    Icon(
                                        Icons.Rounded.HighQuality,
                                        contentDescription = "Video quality",
                                        tint = Color.White
                                    )
                                }
                                IconButton(
                                    onClick = { showSpeedSheet = true },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Speed,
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
                                    Icon(
                                        Icons.Rounded.Audiotrack,
                                        contentDescription = "Audio track",
                                        tint = if (activeBundle?.audioStream != null) Color.White else Color.White.copy(alpha = 0.45f)
                                    )
                                }
                                IconButton(
                                    onClick = { showSubtitleSheet = true },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSubActive) Icons.Rounded.ClosedCaption else Icons.Rounded.SubtitlesOff,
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

        // Always-accessible floating Skip Segment / Skip Chapter pill (glides above bottom dock when HUD is shown)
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
                    icon = Icons.Rounded.FastForward,
                    highlighted = true,
                    onClick = {
                        val nextEp = uiState.nextEpisode
                        if (action.advanceToNextEpisode && nextEp != null) {
                            viewModel.persistProgress(durationMs, durationMs)
                            viewModel.loadEpisode(nextEp.episode.episodeKey)
                        } else if (action.seekToMs != null) {
                            val dur = exoPlayer.duration.coerceAtLeast(action.seekToMs)
                            val target = action.seekToMs.coerceAtMost(dur)
                            exoPlayer.seekTo(target)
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
                    viewModel.selectVideoQuality(stream.qualityLabel, exoPlayer.currentPosition, exoPlayer.duration)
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
                        VideoCatalogRepository.trackPreferenceKey(stream),
                        exoPlayer.currentPosition,
                        exoPlayer.duration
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
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .build()
                    viewModel.selectSubtitleLang(
                        VideoCatalogRepository.trackPreferenceKey(stream),
                        exoPlayer.currentPosition,
                        exoPlayer.duration
                    )
                    showSubtitleSheet = false
                },
                onDisableSubtitles = {
                    if (embeddedSubTracks.isNotEmpty()) {
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .build()
                        viewModel.persistSubtitleOffPreference(
                            exoPlayer.currentPosition,
                            exoPlayer.duration
                        )
                    } else {
                        viewModel.selectSubtitleLang(
                            VideoCatalogRepository.SUB_OFF_SENTINEL,
                            exoPlayer.currentPosition,
                            exoPlayer.duration
                        )
                    }
                    showSubtitleSheet = false
                },
                onSelectEmbeddedTrack = { subTrack ->
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(
                            TrackSelectionOverride(subTrack.trackGroup, subTrack.trackIndex)
                        )
                        .build()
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
                    exoPlayer.seekTo(chapter.startTimeMs)
                    currentPosMs = chapter.startTimeMs
                    showChaptersSheet = false
                },
                onDismiss = { showChaptersSheet = false }
            )
        }
    }
}
