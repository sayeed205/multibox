package com.hitarashi.multibox.presentation.navigation

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.graphics.TransformOrigin

private val EmphasizedDecelerateEasing = CubicBezierEasing(0.2f, 0.85f, 0.7f, 1f)

private val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

const val TRANSITION_DURATION = 340
private const val PREDICTIVE_BACK_DURATION = 300
private const val SWIPE_EDGE_RIGHT = 1

fun enterTransition() = slideInHorizontally(
    animationSpec = tween(TRANSITION_DURATION, easing = EmphasizedDecelerateEasing),
    initialOffsetX = { (it * 0.45f).toInt() }
) + scaleIn(
    animationSpec = tween(TRANSITION_DURATION, easing = EmphasizedDecelerateEasing),
    initialScale = 0.94f,
    transformOrigin = TransformOrigin(0.5f, 0.5f)
) + fadeIn(
    animationSpec = tween(TRANSITION_DURATION, easing = EmphasizedAccelerateEasing)
)

fun exitTransition() = slideOutHorizontally(
    animationSpec = tween(TRANSITION_DURATION, easing = EmphasizedAccelerateEasing),
    targetOffsetX = { -(it * 0.22f).toInt() }
) + fadeOut(
    animationSpec = tween(TRANSITION_DURATION / 2, easing = EmphasizedAccelerateEasing)
)

fun popEnterTransition() = slideInHorizontally(
    animationSpec = tween(TRANSITION_DURATION, easing = EmphasizedDecelerateEasing),
    initialOffsetX = { -(it * 0.22f).toInt() }
) + scaleIn(
    animationSpec = tween(TRANSITION_DURATION, easing = EmphasizedDecelerateEasing),
    initialScale = 0.96f
) + fadeIn(
    animationSpec = tween(TRANSITION_DURATION / 2, easing = EmphasizedDecelerateEasing)
)

fun popExitTransition() = slideOutHorizontally(
    animationSpec = tween(TRANSITION_DURATION, easing = EmphasizedAccelerateEasing),
    targetOffsetX = { (it * 0.45f).toInt() }
) + scaleOut(
    animationSpec = tween(TRANSITION_DURATION, easing = EmphasizedAccelerateEasing),
    targetScale = 0.92f,
    transformOrigin = TransformOrigin(1f, 0.5f)
) + fadeOut(
    animationSpec = tween(TRANSITION_DURATION / 2, easing = EmphasizedAccelerateEasing)
)

/**
 * Predictive back enter transition for the destination revealed underneath.
 * Uses [LinearEasing] because Navigation's SeekableTransitionState tracks the already-curved
 * system BackEvent progress directly, avoiding double-easing lag.
 */
fun predictivePopEnterTransition(swipeEdge: Int) = slideInHorizontally(
    animationSpec = tween(PREDICTIVE_BACK_DURATION, easing = LinearEasing),
    initialOffsetX = { width ->
        val factor = if (swipeEdge == SWIPE_EDGE_RIGHT) 0.08f else -0.08f
        (width * factor).toInt()
    }
) + scaleIn(
    animationSpec = tween(PREDICTIVE_BACK_DURATION, easing = LinearEasing),
    initialScale = 0.96f,
    transformOrigin = TransformOrigin(0.5f, 0.5f)
) + fadeIn(
    animationSpec = tween(PREDICTIVE_BACK_DURATION, easing = LinearEasing),
    initialAlpha = 0.85f
)

/**
 * Predictive back exit transition oriented by gesture origin ([swipeEdge]):
 * a left-edge swipe shifts right and pivots toward the right edge, and a right-edge swipe
 * shifts left and pivots toward the left edge.
 */
fun predictivePopExitTransition(swipeEdge: Int) = slideOutHorizontally(
    animationSpec = tween(PREDICTIVE_BACK_DURATION, easing = LinearEasing),
    targetOffsetX = { width ->
        val factor = if (swipeEdge == SWIPE_EDGE_RIGHT) -0.15f else 0.15f
        (width * factor).toInt()
    }
) + scaleOut(
    animationSpec = tween(PREDICTIVE_BACK_DURATION, easing = LinearEasing),
    targetScale = 0.90f,
    transformOrigin = if (swipeEdge == SWIPE_EDGE_RIGHT) {
        TransformOrigin(0f, 0.5f)
    } else {
        TransformOrigin(1f, 0.5f)
    }
) + fadeOut(
    animationSpec = tween(PREDICTIVE_BACK_DURATION, easing = LinearEasing),
    targetAlpha = 0.88f
)
