package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.MutatorMutex
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal class SheetMotionController(
    private val translationY: Animatable<Float, AnimationVector1D>,
    private val expansionFraction: Animatable<Float, AnimationVector1D>,
    private val mutex: MutatorMutex,
    private val defaultAnimationSpec: AnimationSpec<Float>,
    private val expandedY: Float = 0f
) {
    private var activeTargetExpanded: Boolean? = null
    private var activeTargetY: Float? = null

    suspend fun stop() {
        activeTargetExpanded = null
        activeTargetY = null
        mutex.mutate(MutatePriority.UserInput) {
            translationY.stop()
            expansionFraction.stop()
        }
    }

    suspend fun snapTo(
        translationYValue: Float,
        expansionFractionValue: Float
    ) {
        activeTargetExpanded = null
        activeTargetY = null
        mutex.mutate(MutatePriority.UserInput) {
            translationY.snapTo(translationYValue)
            expansionFraction.snapTo(expansionFractionValue.coerceIn(0f, 1f))
        }
    }

    suspend fun snapCollapsed(collapsedY: Float) {
        snapTo(translationYValue = collapsedY, expansionFractionValue = 0f)
    }

    suspend fun syncToExpansion(collapsedY: Float) {
        activeTargetExpanded = null
        activeTargetY = null
        mutex.mutate {
            val targetY = lerp(collapsedY, expandedY, expansionFraction.value)
            translationY.snapTo(targetY)
        }
    }

    suspend fun animateTo(
        targetExpanded: Boolean,
        canExpand: Boolean,
        collapsedY: Float,
        animationSpec: AnimationSpec<Float> = defaultAnimationSpec,
        initialVelocity: Float = 0f
    ) {
        val resolvedExpanded = canExpand && targetExpanded
        val targetY = if (resolvedExpanded) expandedY else collapsedY
        val targetFraction = if (resolvedExpanded) 1f else 0f
        val velocityScale = (collapsedY - expandedY).coerceAtLeast(1f)

        val alreadySettled =
            translationY.value == targetY &&
                expansionFraction.value == targetFraction &&
                !translationY.isRunning &&
                !expansionFraction.isRunning
        val alreadyAnimatingToSameTarget =
            activeTargetExpanded == resolvedExpanded &&
                activeTargetY == targetY &&
                (translationY.isRunning || expansionFraction.isRunning)
        if (alreadySettled || alreadyAnimatingToSameTarget) {
            return
        }

        activeTargetExpanded = resolvedExpanded
        activeTargetY = targetY

        mutex.mutate {
            coroutineScope {
                launch {
                    translationY.animateTo(
                        targetValue = targetY,
                        animationSpec = animationSpec,
                        initialVelocity = initialVelocity
                    )
                }
                launch {
                    expansionFraction.animateTo(
                        targetValue = targetFraction,
                        animationSpec = animationSpec,
                        initialVelocity = -initialVelocity / velocityScale
                    )
                }
            }
            if (activeTargetExpanded == resolvedExpanded && activeTargetY == targetY) {
                activeTargetExpanded = null
                activeTargetY = null
            }
        }
    }
}
