package com.hitarashi.multibox.shared.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.brickbreaker.BrickBreakerOverlay
import com.hitarashi.multibox.shared.ui.platform.rememberPlatformAppBridge
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.easter_egg_thank_you
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun EasterEggScreen(
    onBack: () -> Unit,
    viewModel: SharedPlayerViewModel = koinViewModel()
) {
    val bridge = rememberPlatformAppBridge()
    var isVisible by rememberSaveable { mutableStateOf(false) }
    var hasShownFanToast by rememberSaveable { mutableStateOf(false) }
    val thankYouMessage = stringResource(Res.string.easter_egg_thank_you)

    val stablePlayerState by viewModel.stablePlayerState.collectAsStateWithLifecycle()
    val currentSong = stablePlayerState.currentSong

    LaunchedEffect(Unit) {
        isVisible = true
    }

    LaunchedEffect(hasShownFanToast) {
        if (hasShownFanToast) return@LaunchedEffect
        bridge.showToast(thankYouMessage)
        hasShownFanToast = true
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(durationMillis = 260)) +
            scaleIn(
                initialScale = 0.97f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            ) +
            slideInVertically(
                initialOffsetY = { fullHeight -> fullHeight / 10 },
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            ),
    ) {
        BrickBreakerOverlay(
            isMiniPlayerVisible = currentSong != null,
            onPlayRandom = { viewModel.shuffleAllSongs() },
            onClose = {
                isVisible = false
                onBack()
            },
        )
    }
}
