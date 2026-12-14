package com.hitarashi.multibox.utils

import kotlin.math.roundToInt

/**
 * Pure multiplatform playback-speed constants and hundredths-precision rounding shared by
 * preferences storage and UI controls.
 */
object PlaybackSpeedSpec {
    const val MIN_HUNDREDTHS = 25
    const val MAX_HUNDREDTHS = 300
    const val DEFAULT_HUNDREDTHS = 100
    const val FINE_STEP_HUNDREDTHS = 5

    const val MIN_SPEED = MIN_HUNDREDTHS / 100f
    const val MAX_SPEED = MAX_HUNDREDTHS / 100f
    const val DEFAULT_SPEED = DEFAULT_HUNDREDTHS / 100f

    const val SLIDER_STEPS = (MAX_HUNDREDTHS - MIN_HUNDREDTHS) / FINE_STEP_HUNDREDTHS - 1
    val PRESETS: List<Float> = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

    /**
     * Speed in hundredths, clamped to the supported range. Non-finite input falls back to the
     * default; clamping happens before scaling so [roundToInt] never sees NaN or overflows.
     */
    fun toHundredths(speed: Float): Int {
        if (!speed.isFinite()) return DEFAULT_HUNDREDTHS
        return (speed.coerceIn(MIN_SPEED, MAX_SPEED) * 100f).roundToInt()
            .coerceIn(MIN_HUNDREDTHS, MAX_HUNDREDTHS)
    }

    /** Canonical stored form: clamped and rounded to 0.01 (0.74999994f becomes 0.75f). */
    fun normalize(speed: Float): Float = toHundredths(speed) / 100f
}
