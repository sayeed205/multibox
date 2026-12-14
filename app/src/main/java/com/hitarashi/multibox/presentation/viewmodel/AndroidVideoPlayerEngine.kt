package com.hitarashi.multibox.presentation.viewmodel

import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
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
import androidx.media3.extractor.metadata.Chapter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.playback.VideoPlaybackSnapshot
import com.hitarashi.multibox.core.playback.VideoPlayerEngine
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import com.hitarashi.multibox.shared.di.AndroidVideoPlatformDelegate
import com.hitarashi.multibox.shared.ui.platform.PlayerSubtitleTrack
import com.hitarashi.multibox.shared.ui.platform.VideoChapter
import com.hitarashi.multibox.shared.ui.platform.VideoResizeMode
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.kt.withAssSupport
import io.github.peerless2012.ass.media.type.AssRenderType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
internal class AndroidVideoPlayerEngine(
    private val context: Context,
    telegramGateway: TelegramFileStreamGateway
) : VideoPlayerEngine, AndroidVideoPlatformDelegate {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mediaSourceBuilder = AndroidVideoMediaSourceBuilder(context, telegramGateway)
    private val _state = MutableStateFlow(VideoPlaybackSnapshot())
    override val state: StateFlow<VideoPlaybackSnapshot> = _state.asStateFlow()

    private val _chapters = MutableStateFlow<List<VideoChapter>>(emptyList())
    override val chapters: StateFlow<List<VideoChapter>> = _chapters.asStateFlow()

    private val _embeddedSubtitleTracks = MutableStateFlow<List<PlayerSubtitleTrack>>(emptyList())
    override val embeddedSubtitleTracks: StateFlow<List<PlayerSubtitleTrack>> = _embeddedSubtitleTracks.asStateFlow()

    internal var assHandler: AssHandler? = null
        private set
    private var exoPlayer: ExoPlayer? = null
    internal var attachedPlayerView: PlayerView? = null
    internal var currentResizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT
    internal var currentSubtitleFraction: Float = 0.056f
    private val _activePlayer = MutableStateFlow<ExoPlayer?>(null)
    val activePlayer: StateFlow<ExoPlayer?> = _activePlayer.asStateFlow()
    private var positionJob: Job? = null

    private fun ensurePlayerOnMain(): ExoPlayer {
        exoPlayer?.let { return it }
        val handler = AssHandler(AssRenderType.OVERLAY_OPEN_GL).also { assHandler = it }
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .withAssSupport(handler)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(30_000, 90_000, 2_500, 4_000)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        return ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.EXACT)
            .build()
            .apply {
                setAudioAttributes(audioAttributes, true)
                setHandleAudioBecomingNoisy(true)
                handler.init(this)
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        attachedPlayerView?.keepScreenOn = isPlaying
                        syncSnapshot(this@apply)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) = syncSnapshot(this@apply)

                    override fun onTracksChanged(tracks: Tracks) {
                        val extracted = extractChapters(tracks)
                        if (extracted.isNotEmpty()) _chapters.value = extracted
                        val subs = extractSubs(tracks)
                        _embeddedSubtitleTracks.value = subs
                        val wantsSub = _state.value.bundle?.subtitleStream != null &&
                            !trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
                        if (wantsSub && subs.isNotEmpty() && subs.none { it.isSelected }) {
                            val firstTextGroup = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT }
                            if (firstTextGroup != null) {
                                trackSelectionParameters = trackSelectionParameters.buildUpon()
                                    .setOverrideForType(
                                        TrackSelectionOverride(firstTextGroup.mediaTrackGroup, subs.first().trackIndex)
                                    )
                                    .build()
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = false,
                                errorMessage = error.cause?.localizedMessage ?: error.localizedMessage ?: error.errorCodeName
                            )
                        }
                    }
                })
                exoPlayer = this
                _activePlayer.value = this
            }
    }

    private fun syncSnapshot(player: ExoPlayer) {
        val duration = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: _state.value.durationMs
        _state.update {
            it.copy(
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                errorMessage = if (player.playerError == null) null else it.errorMessage
            )
        }
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                exoPlayer?.let(::syncSnapshot)
                delay(250L)
            }
        }
    }

    override suspend fun load(
        media: MediaTitleWithStreams,
        episode: MediaEpisodeGroup,
        bundle: ResolvedPlaybackBundle,
        startPositionMs: Long
    ) = withContext(Dispatchers.Main.immediate) {
        val player = ensurePlayerOnMain()
        val handler = assHandler ?: return@withContext
        _state.value = VideoPlaybackSnapshot(
            media = media,
            episode = episode,
            bundle = bundle,
            positionMs = startPositionMs.coerceAtLeast(0L),
            isBuffering = true
        )
        val uiState = VideoPlayerUiState(
            titleKey = media.title.titleKey,
            episodeKey = episode.episode.episodeKey,
            media = media,
            episode = episode,
            bundle = bundle,
            initialPositionMs = startPositionMs
        )
        val source = mediaSourceBuilder.buildMediaSource(bundle, handler, uiState)
        if (startPositionMs > 0L) player.setMediaSource(source, startPositionMs) else player.setMediaSource(source)
        player.prepare()
        player.playWhenReady = true
        startPositionTicker()
    }

    override fun playPause() {
        scope.launch {
            val player = exoPlayer ?: return@launch
            if (player.isPlaying) player.pause() else player.play()
        }
    }

    override fun play() { scope.launch { exoPlayer?.play() } }
    override fun pause() { scope.launch { exoPlayer?.pause() } }
    override fun seekTo(positionMs: Long) { scope.launch { exoPlayer?.seekTo(positionMs.coerceAtLeast(0L)) } }

    override fun setPlaybackSpeed(speed: Float) {
        scope.launch {
            val clamped = speed.coerceIn(0.25f, 3f)
            exoPlayer?.setPlaybackSpeed(clamped)
            _state.update { it.copy(playbackSpeed = clamped) }
        }
    }

    override fun setVolume(volume: Float) {
        scope.launch {
            val clamped = volume.coerceIn(0f, 1f)
            exoPlayer?.volume = clamped
            _state.update { it.copy(volume = clamped) }
        }
    }

    override fun stop() {
        scope.launch {
            positionJob?.cancel()
            exoPlayer?.stop()
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
        }
    }

    override fun applyResizeMode(mode: VideoResizeMode) {
        val mapped = when (mode) {
            VideoResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            VideoResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            VideoResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
        currentResizeMode = mapped
        attachedPlayerView?.resizeMode = mapped
    }

    override fun applySubtitleScale(scale: Float, fractionalTextSize: Float) {
        currentSubtitleFraction = fractionalTextSize
        assHandler?.render?.setFontScale(scale)
        attachedPlayerView?.subtitleView?.setFractionalTextSize(fractionalTextSize)
    }

    override fun preparePreferredSubtitleLanguages(bundleHasSubtitle: Boolean, preferredLangs: List<String>) {
        scope.launch {
            val player = ensurePlayerOnMain()
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !bundleHasSubtitle)
                .setPreferredTextLanguages(*preferredLangs.toTypedArray())
                .setSelectUndeterminedTextLanguage(bundleHasSubtitle)
                .build()
        }
    }

    override fun selectEmbeddedSubtitleTrack(track: PlayerSubtitleTrack) {
        scope.launch {
            val player = exoPlayer ?: return@launch
            val textGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            val targetGroup = textGroups.getOrNull(track.groupIndex) ?: return@launch
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(targetGroup.mediaTrackGroup, track.trackIndex))
                .build()
        }
    }

    override fun setEmbeddedSubtitlesDisabled(disabled: Boolean) {
        scope.launch {
            val player = exoPlayer ?: return@launch
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled)
                .build()
        }
    }

    override fun retryPlayback() {
        scope.launch {
            val player = exoPlayer ?: return@launch
            _state.update { it.copy(errorMessage = null, isBuffering = true) }
            player.prepare()
            player.playWhenReady = true
        }
    }

    override fun release() {
        scope.launch {
            positionJob?.cancel()
            exoPlayer?.release()
            exoPlayer = null
            attachedPlayerView = null
            _activePlayer.value = null
            assHandler?.release()
            assHandler = null
            _chapters.value = emptyList()
            _embeddedSubtitleTracks.value = emptyList()
            _state.value = VideoPlaybackSnapshot()
        }
    }

    private fun extractChapters(tracks: Tracks): List<VideoChapter> {
        val chapters = ArrayList<VideoChapter>()
        val seen = HashSet<Pair<Long, String>>()
        for (group in tracks.groups) {
            for (trackIndex in 0 until group.length) {
                val metadata = group.getTrackFormat(trackIndex).metadata ?: continue
                for (entryIndex in 0 until metadata.length()) {
                    val chapter = metadata.get(entryIndex) as? Chapter ?: continue
                    if (chapter.isHidden) continue
                    val title = chapter.title?.value?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val startMs = chapter.startTimeMs.coerceAtLeast(0L)
                    if (seen.add(startMs to title)) {
                        chapters.add(
                            VideoChapter(
                                title = title,
                                startTimeMs = startMs,
                                endTimeMs = chapter.endTimeMs.coerceAtLeast(startMs)
                            )
                        )
                    }
                }
            }
        }
        return chapters.sortedBy { it.startTimeMs }
    }

    private fun extractSubs(tracks: Tracks): List<PlayerSubtitleTrack> {
        val result = ArrayList<PlayerSubtitleTrack>()
        val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        textGroups.forEachIndexed { groupIdx, group ->
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val lang = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
                val title = format.label?.takeIf { it.isNotBlank() }
                    ?: format.labels.firstOrNull()?.value?.takeIf { it.isNotBlank() }
                val label = when {
                    title != null && lang != null && !title.contains(lang, ignoreCase = true) ->
                        "${lang.uppercase()} · $title"
                    title != null -> title
                    lang != null -> lang.uppercase()
                    else -> "Track ${result.size + 1}"
                }
                result += PlayerSubtitleTrack(
                    groupIndex = groupIdx,
                    trackIndex = i,
                    label = label,
                    language = lang,
                    isSelected = group.isTrackSelected(i)
                )
            }
        }
        return result
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun AndroidExoVideoSurface(
    videoEngine: AndroidVideoPlayerEngine,
    modifier: Modifier = Modifier
) {
    val player by videoEngine.activePlayer.collectAsStateWithLifecycle()
    val transparentSubtitleStyle = CaptionStyleCompat(
        AndroidColor.WHITE,
        AndroidColor.TRANSPARENT,
        AndroidColor.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
        AndroidColor.BLACK,
        null
    )
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = videoEngine.currentResizeMode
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
                    videoEngine.assHandler?.let { withAssSupport(it) }
                }
                videoEngine.attachedPlayerView = this
            }
        },
        update = { playerView ->
            videoEngine.attachedPlayerView = playerView
            if (playerView.player !== player) {
                playerView.player = player
            }
            playerView.resizeMode = videoEngine.currentResizeMode
            playerView.subtitleView?.apply {
                setStyle(transparentSubtitleStyle)
                setApplyEmbeddedStyles(false)
                setApplyEmbeddedFontSizes(false)
                setFractionalTextSize(videoEngine.currentSubtitleFraction)
            }
        }
    )
}
