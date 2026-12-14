package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.ui.components.OfflineSongIcon
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.player.AnimatedPlaybackControls
import com.hitarashi.multibox.shared.ui.components.player.LocalMaterialTheme
import com.hitarashi.multibox.shared.ui.components.player.expressivePlayPauseButtonColors
import com.hitarashi.multibox.shared.ui.components.player.expressiveSkipButtonColors
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import kotlin.math.roundToInt
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_album_art_for_title
import multibox.shared.generated.resources.mini_player_connecting_device
import multibox.shared.generated.resources.mini_player_loading_audio
import org.jetbrains.compose.resources.stringResource

internal val PlayerArtworkMorphSize = coil3.size.Size(512, 512)

internal val LocalPlayerArtworkMorphState = staticCompositionLocalOf<PlayerArtworkMorphState?> { null }

@Stable
internal class PlayerArtworkMorphState {
    var miniArtRectInCard by mutableStateOf<Rect?>(null)
        private set

    var fullArtBaseRectInSheet by mutableStateOf<Rect?>(null)
        private set

    var fullArtVisualScale by mutableFloatStateOf(1f)
    var fullCoverVisibleAlpha by mutableFloatStateOf(1f)

    var miniControlsRectInCard by mutableStateOf<Rect?>(null)
        private set

    var fullControlsRectInSheet by mutableStateOf<Rect?>(null)
        private set

    var fullControlsVisibleAlpha by mutableFloatStateOf(1f)

    var miniMetaRectInCard by mutableStateOf<Rect?>(null)
        private set

    var fullMetaRectInSheet by mutableStateOf<Rect?>(null)
        private set

    var fullMetaVisibleAlpha by mutableFloatStateOf(1f)

    private fun computeRelativeRect(rootCoords: LayoutCoordinates?, targetCoords: LayoutCoordinates): Rect? {
        val root = rootCoords?.takeIf { it.isAttached } ?: return null
        if (!targetCoords.isAttached) return null
        val topLeft = root.localPositionOf(targetCoords, Offset.Zero)
        val rect = Rect(
            left = topLeft.x,
            top = topLeft.y,
            right = topLeft.x + targetCoords.size.width.toFloat(),
            bottom = topLeft.y + targetCoords.size.height.toFloat()
        )
        return rect.takeIf { it.width > 1f && it.height > 1f }
    }

    fun updateMiniArtBounds(rootCoords: LayoutCoordinates?, artCoords: LayoutCoordinates) {
        val rect = computeRelativeRect(rootCoords, artCoords) ?: return
        if (miniArtRectInCard != rect) {
            miniArtRectInCard = rect
        }
    }

    fun updateMiniControlsBounds(rootCoords: LayoutCoordinates?, controlsCoords: LayoutCoordinates) {
        val rect = computeRelativeRect(rootCoords, controlsCoords) ?: return
        if (miniControlsRectInCard != rect) {
            miniControlsRectInCard = rect
        }
    }

    fun updateMiniMetaBounds(rootCoords: LayoutCoordinates?, metaCoords: LayoutCoordinates) {
        val rect = computeRelativeRect(rootCoords, metaCoords) ?: return
        if (miniMetaRectInCard != rect) {
            miniMetaRectInCard = rect
        }
    }

    fun updateFullControlsBounds(rootCoords: LayoutCoordinates?, controlsCoords: LayoutCoordinates) {
        val rect = computeRelativeRect(rootCoords, controlsCoords) ?: return
        if (fullControlsRectInSheet != rect) {
            fullControlsRectInSheet = rect
        }
    }

    fun updateFullMetaBounds(rootCoords: LayoutCoordinates?, metaCoords: LayoutCoordinates) {
        val rect = computeRelativeRect(rootCoords, metaCoords) ?: return
        if (fullMetaRectInSheet != rect) {
            fullMetaRectInSheet = rect
        }
    }

    fun updateFullArtBounds(
        rootCoords: LayoutCoordinates?,
        boundsCoords: LayoutCoordinates,
        squareSidePx: Float
    ) {
        val root = rootCoords?.takeIf { it.isAttached } ?: return
        if (!boundsCoords.isAttached || squareSidePx <= 1f) return
        val topLeft = root.localPositionOf(boundsCoords, Offset.Zero)
        val w = boundsCoords.size.width.toFloat()
        val h = boundsCoords.size.height.toFloat()
        val side = squareSidePx.coerceIn(1f, minOf(w, h).coerceAtLeast(1f))
        val left = topLeft.x + (w - side) / 2f
        val top = topLeft.y + (h - side) / 2f
        val rect = Rect(left, top, left + side, top + side)
        if (fullArtBaseRectInSheet != rect) {
            fullArtBaseRectInSheet = rect
        }
    }

    fun resolveMiniRect(density: Density): Rect {
        miniArtRectInCard?.let { return it }
        val sizePx = with(density) { 44.dp.toPx() }
        val startPx = with(density) { 10.dp.toPx() }
        val topPx = with(density) { ((MiniPlayerHeight - 44.dp) / 2f).toPx() }
        return Rect(startPx, topPx, startPx + sizePx, topPx + sizePx)
    }

    fun resolveFullRect(
        fallbackContainerWidthPx: Float,
        fallbackContainerHeightPx: Float
    ): Rect {
        val base = fullArtBaseRectInSheet ?: run {
            val side = (fallbackContainerWidthPx * 0.8f).coerceAtMost(fallbackContainerHeightPx * 0.44f).coerceAtLeast(1f)
            val left = ((fallbackContainerWidthPx - side) / 2f).coerceAtLeast(0f)
            val top = (fallbackContainerHeightPx * 0.14f).coerceAtLeast(0f)
            Rect(left, top, left + side, top + side)
        }
        val scale = fullArtVisualScale.coerceIn(0.85f, 1.05f)
        if (scale == 1f) return base
        val cx = (base.left + base.right) / 2f
        val cy = (base.top + base.bottom) / 2f
        val halfW = (base.width * scale) / 2f
        val halfH = (base.height * scale) / 2f
        return Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    fun isMorphVisible(expansionFraction: Float): Boolean =
        expansionFraction > 0.005f && (expansionFraction < 0.995f || fullCoverVisibleAlpha < 0.99f)

    fun resolveMiniControlsRect(density: Density, containerWidthPx: Float): Rect {
        miniControlsRectInCard?.let { return it }
        val widthPx = with(density) { 128.dp.toPx() }
        val heightPx = with(density) { 40.dp.toPx() }
        val endMarginPx = with(density) { 12.dp.toPx() }
        val leftPx = (containerWidthPx - endMarginPx - widthPx).coerceAtLeast(0f)
        val topPx = with(density) { ((MiniPlayerHeight - 40.dp) / 2f).toPx() }
        return Rect(leftPx, topPx, leftPx + widthPx, topPx + heightPx)
    }

    fun resolveFullControlsRect(
        density: Density,
        containerWidthPx: Float,
        containerHeightPx: Float
    ): Rect {
        fullControlsRectInSheet?.let { return it }
        val horizPadPx = with(density) { (24.dp + 12.dp).toPx() }
        val heightPx = with(density) { 80.dp.toPx() }
        val widthPx = (containerWidthPx - horizPadPx * 2f).coerceAtLeast(1f)
        val topPx = (containerHeightPx - with(density) { 196.dp.toPx() }).coerceAtLeast(0f)
        return Rect(horizPadPx, topPx, horizPadPx + widthPx, topPx + heightPx)
    }

    fun isControlsMorphVisible(expansionFraction: Float): Boolean =
        expansionFraction > 0.005f && (expansionFraction < 0.995f || fullControlsVisibleAlpha < 0.99f)

    fun resolveMiniMetaRect(density: Density, containerWidthPx: Float): Rect {
        miniMetaRectInCard?.let { return it }
        val startPx = with(density) { (10.dp + 44.dp + 12.dp).toPx() }
        val rightReservedPx = with(density) { (12.dp + 128.dp + 8.dp).toPx() }
        val endPx = (containerWidthPx - rightReservedPx).coerceAtLeast(startPx + 1f)
        val heightPx = with(density) { 40.dp.toPx() }
        val topPx = with(density) { ((MiniPlayerHeight - 40.dp) / 2f).toPx() }
        return Rect(startPx, topPx, endPx, topPx + heightPx)
    }

    fun resolveFullMetaRect(
        density: Density,
        containerWidthPx: Float,
        containerHeightPx: Float
    ): Rect {
        fullMetaRectInSheet?.let { return it }
        val startPx = with(density) { 24.dp.toPx() }
        val rightReservedPx = with(density) { (24.dp + 48.dp + 12.dp).toPx() }
        val endPx = (containerWidthPx - rightReservedPx).coerceAtLeast(startPx + 1f)
        val heightPx = with(density) { 64.dp.toPx() }
        val topPx = (containerHeightPx - with(density) { 360.dp.toPx() }).coerceAtLeast(0f)
        return Rect(startPx, topPx, endPx, topPx + heightPx)
    }

    fun isMetaMorphVisible(expansionFraction: Float): Boolean =
        expansionFraction > 0.005f && (expansionFraction < 0.995f || fullMetaVisibleAlpha < 0.99f)
}

@Composable
internal fun rememberPlayerArtworkMorphState(): PlayerArtworkMorphState =
    remember { PlayerArtworkMorphState() }

private class MorphArtworkShape(
    private val startRadiusPx: Float,
    private val endRadiusPx: Float,
    private val fractionProvider: () -> Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val t = fractionProvider().coerceIn(0f, 1f)
        val maxRadius = minOf(size.width, size.height) / 2f
        val r = lerp(startRadiusPx, endRadiusPx, t).coerceIn(0f, maxRadius)
        return Outline.Rounded(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                cornerRadius = CornerRadius(r, r)
            )
        )
    }
}

@Composable
internal fun PlayerArtworkMorphOverlay(
    song: Song?,
    expansionFraction: Animatable<Float, AnimationVector1D>,
    morphState: PlayerArtworkMorphState,
    containerWidthPx: Float,
    containerHeightPx: Float,
    modifier: Modifier = Modifier
) {
    val currentSong = song ?: return
    val isVisible by remember(expansionFraction, morphState) {
        derivedStateOf { morphState.isMorphVisible(expansionFraction.value) }
    }
    if (!isVisible) return

    val density = LocalDensity.current
    val miniRadiusPx = remember(density) { with(density) { 22.dp.toPx() } }
    val fullRadiusPx = remember(density) { with(density) { 24.dp.toPx() } }
    val morphShape = remember(miniRadiusPx, fullRadiusPx, expansionFraction) {
        MorphArtworkShape(
            startRadiusPx = miniRadiusPx,
            endRadiusPx = fullRadiusPx,
            fractionProvider = { expansionFraction.value }
        )
    }
    val albumArtModel = currentSong.albumArtUriString?.takeIf { it.isNotBlank() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val rawT = expansionFraction.value.coerceIn(0f, 1f)
                val startRect = morphState.resolveMiniRect(density)
                val endRect = morphState.resolveFullRect(
                    fallbackContainerWidthPx = containerWidthPx,
                    fallbackContainerHeightPx = containerHeightPx
                )
                val left = lerp(startRect.left, endRect.left, rawT)
                val top = lerp(startRect.top, endRect.top, rawT)
                val w = lerp(startRect.width, endRect.width, rawT).roundToInt().coerceAtLeast(1)
                val h = lerp(startRect.height, endRect.height, rawT).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.placeRelative(left.roundToInt(), top.roundToInt())
                }
            }
            .graphicsLayer {
                shape = morphShape
                clip = true
            }
    ) {
        SmartImage(
            model = albumArtModel,
            contentDescription = stringResource(Res.string.cd_album_art_for_title, currentSong.title),
            contentScale = ContentScale.Crop,
            targetSize = PlayerArtworkMorphSize,
            crossfadeDurationMillis = 0,
            useDiskCache = !albumArtModel.isNullOrBlank(),
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
internal fun PlayerControlsMorphOverlay(
    expansionFraction: Animatable<Float, AnimationVector1D>,
    morphState: PlayerArtworkMorphState,
    containerWidthPx: Float,
    containerHeightPx: Float,
    isPlayingProvider: () -> Boolean,
    isLoadingProvider: () -> Boolean,
    controlsEnabled: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVisible by remember(expansionFraction, morphState) {
        derivedStateOf { morphState.isControlsMorphVisible(expansionFraction.value) }
    }
    if (!isVisible) return

    val density = LocalDensity.current
    val theme = LocalMaterialTheme.current
    val playPauseColors = expressivePlayPauseButtonColors(theme)
    val skipColors = expressiveSkipButtonColors(theme)
    val controlAnimSpec = remember {
        tween<Float>(durationMillis = 240, easing = FastOutSlowInEasing)
    }

    val rawT = expansionFraction.value.coerceIn(0f, 1f)
    val startRect = morphState.resolveMiniControlsRect(density, containerWidthPx)
    val endRect = morphState.resolveFullControlsRect(density, containerWidthPx, containerHeightPx)
    val wPx = lerp(startRect.width, endRect.width, rawT).roundToInt().coerceAtLeast(1)
    val hPx = lerp(startRect.height, endRect.height, rawT).roundToInt().coerceAtLeast(1)
    val leftPx = lerp(startRect.left, endRect.left, rawT).roundToInt()
    val topPx = lerp(startRect.top, endRect.top, rawT).roundToInt()
    val hDp = with(density) { hPx.toDp() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints.fixed(wPx, hPx))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.placeRelative(leftPx, topPx)
                }
            }
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            AnimatedPlaybackControls(
                modifier = Modifier.fillMaxSize(),
                isPlayingProvider = isPlayingProvider,
                isLoadingProvider = isLoadingProvider,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                height = hDp,
                pressAnimationSpec = controlAnimSpec,
                releaseDelay = 220L,
                playPauseCornerPlaying = lerp(20f, 60f, rawT).dp,
                playPauseCornerPaused = lerp(10f, 26f, rawT).dp,
                colorOtherButtons = skipColors.container,
                colorPlayPause = playPauseColors.container,
                tintPlayPauseIcon = playPauseColors.content,
                tintOtherIcons = skipColors.content,
                colorPreviousButton = skipColors.container,
                colorNextButton = skipColors.container,
                tintPreviousIcon = skipColors.content,
                tintNextIcon = skipColors.content,
                playPauseIconSize = lerp(22f, 36f, rawT).dp,
                iconSize = lerp(20f, 32f, rawT).dp,
                buttonGap = lerp(4f, 6f, rawT).dp,
                previousEnabled = controlsEnabled,
                nextEnabled = controlsEnabled
            )
        }
    }
}

@Composable
internal fun PlayerMetaMorphOverlay(
    song: Song?,
    isOutputConnecting: Boolean,
    isPreparingPlayback: Boolean,
    expansionFraction: Animatable<Float, AnimationVector1D>,
    morphState: PlayerArtworkMorphState,
    containerWidthPx: Float,
    containerHeightPx: Float,
    modifier: Modifier = Modifier
) {
    val currentSong = song ?: return
    val isVisible by remember(expansionFraction, morphState) {
        derivedStateOf { morphState.isMetaMorphVisible(expansionFraction.value) }
    }
    if (!isVisible) return

    val density = LocalDensity.current
    val rawT = expansionFraction.value.coerceIn(0f, 1f)
    val startRect = morphState.resolveMiniMetaRect(density, containerWidthPx)
    val endRect = morphState.resolveFullMetaRect(density, containerWidthPx, containerHeightPx)
    val wPx = lerp(startRect.width, endRect.width, rawT).roundToInt().coerceAtLeast(1)
    val leftPx = lerp(startRect.left, endRect.left, rawT).roundToInt()
    val centerYPx = lerp(startRect.center.y, endRect.center.y, rawT)

    val onBaseColor = LocalMaterialTheme.current.onPrimaryContainer
    val headlineStyle = MaterialTheme.typography.headlineSmall
    val titleMediumStyle = MaterialTheme.typography.titleMedium
    val miniTitleStyle = MaterialTheme.typography.titleSmall
    val miniArtistStyle = MaterialTheme.typography.bodySmall

    val titleLineHeight = if (miniTitleStyle.lineHeight.isSp && headlineStyle.lineHeight.isSp) {
        lerp(miniTitleStyle.lineHeight.value, headlineStyle.lineHeight.value, rawT).sp
    } else {
        TextUnit.Unspecified
    }
    val artistLineHeight = if (miniArtistStyle.lineHeight.isSp && titleMediumStyle.lineHeight.isSp) {
        lerp(miniArtistStyle.lineHeight.value, titleMediumStyle.lineHeight.value, rawT).sp
    } else {
        TextUnit.Unspecified
    }

    val titleText = if (isOutputConnecting && rawT < 0.25f) {
        stringResource(Res.string.mini_player_connecting_device)
    } else {
        currentSong.title
    }
    val artistText = if (isPreparingPlayback && rawT < 0.25f) {
        stringResource(Res.string.mini_player_loading_audio)
    } else {
        currentSong.displayArtist
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = wPx,
                        maxWidth = wPx,
                        minHeight = 0,
                        maxHeight = constraints.maxHeight.coerceAtLeast(1)
                    )
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val topPx = (centerYPx - placeable.height / 2f).roundToInt()
                    placeable.placeRelative(leftPx, topPx)
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = lerp(0f, 4f, rawT).dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = lerp(15f, headlineStyle.fontSize.value, rawT).sp,
                    lineHeight = titleLineHeight,
                    fontWeight = if (rawT < 0.5f) FontWeight.SemiBold else FontWeight.Bold,
                    letterSpacing = lerp(-0.2f, 0f, rawT).sp,
                    fontFamily = RoundedSans,
                    color = onBaseColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val gapDp = lerp(0f, 2f, rawT).dp
            if (gapDp > 0.dp) {
                Spacer(modifier = Modifier.height(gapDp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if ((!isPreparingPlayback || rawT >= 0.25f) && currentSong.isOfflineDownloaded) {
                    OfflineSongIcon(
                        isDownloaded = true,
                        size = lerp(13f, 15f, rawT).dp,
                        tint = onBaseColor.copy(alpha = lerp(0.85f, 0.7f, rawT))
                    )
                    Spacer(modifier = Modifier.width(lerp(4f, 5f, rawT).dp))
                }
                Text(
                    text = artistText,
                    style = titleMediumStyle.copy(
                        fontSize = lerp(13f, titleMediumStyle.fontSize.value, rawT).sp,
                        lineHeight = artistLineHeight,
                        letterSpacing = 0.sp,
                        fontFamily = if (rawT < 0.5f) RoundedSans else titleMediumStyle.fontFamily,
                        color = onBaseColor.copy(alpha = 0.7f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
