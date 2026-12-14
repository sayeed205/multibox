package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.ui.components.AutoScrollingText
import com.hitarashi.multibox.shared.ui.components.OfflineSongIcon
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.player.scoped.LocalPlayerArtworkMorphState
import com.hitarashi.multibox.shared.ui.components.player.scoped.PlayerArtworkMorphSize
import com.hitarashi.multibox.shared.ui.components.sanitizeNavigationBarBottomInset
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_album_art_for_title
import multibox.shared.generated.resources.mini_player_connecting_device
import multibox.shared.generated.resources.mini_player_loading_audio
import org.jetbrains.compose.resources.stringResource

internal val LocalMaterialTheme = staticCompositionLocalOf<ColorScheme> { error("No ColorScheme provided") }

const val ANIMATION_DURATION_MS = 255
val MiniPlayerBottomSpacer = 8.dp

@Composable
fun getNavigationBarHeight(): Dp {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    return sanitizeNavigationBarBottomInset(insets.calculateBottomPadding())
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MiniPlayerContentInternal(
    song: Song,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    isOutputConnecting: Boolean,
    isPreparingPlayback: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    canScroll: Boolean = true,
    expansionFractionProvider: () -> Float = { 0f }
) {
    val morphState = LocalPlayerArtworkMorphState.current
    var miniRowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val hapticFeedback = LocalHapticFeedback.current
    val isLoadingPlayback = !isPlaying && (isBuffering || isPreparingPlayback)
    val controlsEnabled = !isOutputConnecting && !isPreparingPlayback
    val colorScheme = LocalMaterialTheme.current
    val playPauseColors = expressivePlayPauseButtonColors(colorScheme)
    val skipColors = expressiveSkipButtonColors(colorScheme)
    val controlAnimSpec = remember {
        tween<Float>(durationMillis = 240, easing = FastOutSlowInEasing)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPlayerHeight)
            .onPlaced { coords -> miniRowCoords = coords }
            .padding(start = 10.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val albumArtModel = song.albumArtUriString?.takeIf { it.isNotBlank() }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .onPlaced { artCoords ->
                    morphState?.updateMiniArtBounds(miniRowCoords, artCoords)
                }
                .graphicsLayer {
                    val f = expansionFractionProvider()
                    alpha = if (morphState?.isMorphVisible(f) == true) 0f else 1f
                }
        ) {
            key(song.id) {
                SmartImage(
                    model = albumArtModel,
                    contentDescription = stringResource(Res.string.cd_album_art_for_title, song.title),
                    shape = CircleShape,
                    targetSize = PlayerArtworkMorphSize,
                    modifier = Modifier.size(44.dp)
                )
            }
            if (isOutputConnecting) {
                LoadingIndicator(
                    modifier = Modifier.size(24.dp),
                    color = LocalMaterialTheme.current.onPrimaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .onPlaced { metaCoords ->
                    morphState?.updateMiniMetaBounds(miniRowCoords, metaCoords)
                }
                .graphicsLayer {
                    val f = expansionFractionProvider()
                    alpha = if (morphState?.isMetaMorphVisible(f) == true) 0f else 1f
                },
            verticalArrangement = Arrangement.Center
        ) {
            val titleStyle = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                fontFamily = RoundedSans,
                color = LocalMaterialTheme.current.onPrimaryContainer
            )
            val artistStyle = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                letterSpacing = 0.sp,
                fontFamily = RoundedSans,
                color = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.7f)
            )

            AutoScrollingText(
                text = if (isOutputConnecting) {
                    stringResource(Res.string.mini_player_connecting_device)
                } else {
                    song.title
                },
                style = titleStyle,
                gradientEdgeColor = LocalMaterialTheme.current.primaryContainer,
                canScroll = canScroll
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!isPreparingPlayback && song.isOfflineDownloaded) {
                    OfflineSongIcon(
                        isDownloaded = true,
                        size = 13.dp,
                        tint = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                AutoScrollingText(
                    text = if (isPreparingPlayback) {
                        stringResource(Res.string.mini_player_loading_audio)
                    } else {
                        song.displayArtist
                    },
                    style = artistStyle,
                    gradientEdgeColor = LocalMaterialTheme.current.primaryContainer,
                    canScroll = canScroll,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .onPlaced { controlsCoords ->
                        morphState?.updateMiniControlsBounds(miniRowCoords, controlsCoords)
                    }
                    .graphicsLayer {
                        val f = expansionFractionProvider()
                        alpha = if (morphState?.isControlsMorphVisible(f) == true) 0f else 1f
                    }
            ) {
                AnimatedPlaybackControls(
                    modifier = Modifier.width(128.dp),
                    isPlayingProvider = { isPlaying },
                    isLoadingProvider = { isLoadingPlayback || isOutputConnecting },
                    onPrevious = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPrevious()
                    },
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    height = 40.dp,
                    pressAnimationSpec = controlAnimSpec,
                    releaseDelay = 220L,
                    playPauseCornerPlaying = 20.dp,
                    playPauseCornerPaused = 10.dp,
                    colorOtherButtons = skipColors.container,
                    colorPlayPause = playPauseColors.container,
                    tintPlayPauseIcon = playPauseColors.content,
                    tintOtherIcons = skipColors.content,
                    colorPreviousButton = skipColors.container,
                    colorNextButton = skipColors.container,
                    tintPreviousIcon = skipColors.content,
                    tintNextIcon = skipColors.content,
                    playPauseIconSize = 22.dp,
                    iconSize = 20.dp,
                    buttonGap = 4.dp,
                    previousEnabled = controlsEnabled,
                    nextEnabled = controlsEnabled
                )
            }
        }
    }
}
