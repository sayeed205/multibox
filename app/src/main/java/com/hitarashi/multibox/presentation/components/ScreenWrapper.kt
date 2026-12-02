package com.hitarashi.multibox.presentation.components

import androidx.annotation.OptIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.hitarashi.multibox.presentation.navigation.isMainRootRoute
import com.hitarashi.multibox.presentation.viewmodel.PlayerViewModel

private val DepthRoundedShape = RoundedCornerShape(28.dp)

@OptIn(UnstableApi::class)
@Composable
fun ScreenWrapper(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    ScreenSurface(navController = navController, modifier = modifier, content = content)
}

@Composable
internal fun ScreenSurface(
    navController: NavController,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isResumed = true
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                isResumed = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val myEntry = lifecycleOwner as? androidx.navigation.NavBackStackEntry
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val myRoute = myEntry?.destination?.route
    val topRoute = currentBackStackEntry?.destination?.route
    val isMainRootScreen = isMainRootRoute(myRoute)
    val hasNonMainRootOnTop = topRoute != null && !isMainRootRoute(topRoute)
    val shouldRunDepthEffects = !isMainRootScreen || hasNonMainRootOnTop

    val previousEntryId = navController.previousBackStackEntry?.id.also { _ -> currentBackStackEntry }
    val shouldDim = myEntry != null && previousEntryId == myEntry.id

    val targetDim = if (shouldRunDepthEffects && shouldDim) 0.36f else 0f
    val dimAlpha by animateFloatAsState(
        targetValue = targetDim,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "dimAlpha"
    )
    val shouldClip = shouldRunDepthEffects && !isResumed

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                // Keep hardware Auto compositing instead of Offscreen FBOs to avoid predictive back frame drops.
                shape = DepthRoundedShape
                clip = shouldClip
            }
            .background(MaterialTheme.colorScheme.background)
            .drawWithContent {
                drawContent()
                if (dimAlpha > 0.005f) {
                    drawRect(Color.Black.copy(alpha = dimAlpha))
                }
            }
    ) {
        content()
    }
}
