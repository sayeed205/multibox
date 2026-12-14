package com.hitarashi.multibox.shared.ui.screens.search.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.floor

enum class GenreTitleFit {
    SingleLine,
    Wrapped,
    Overflow
}

data class GenreTitleAutoSize(
    val maxFontSizeSp: Float,
    val minFontSizeSp: Float,
    val singleLineMinFontSizeSp: Float,
    val stepSp: Float = DEFAULT_STEP_SP
) : TextAutoSize {

    override fun TextAutoSizeLayoutScope.getFontSize(
        constraints: Constraints,
        text: AnnotatedString
    ): TextUnit {
        val breakOffsets = computeLineBreakOffsets(text.text)
        val isBreakAllowed: (Int) -> Boolean = { offset -> offset in breakOffsets }
        return chooseGenreTitleFontSize(
            maxFontSizeSp = maxFontSizeSp,
            minFontSizeSp = minFontSizeSp,
            singleLineMinFontSizeSp = singleLineMinFontSizeSp,
            stepSp = stepSp
        ) { fontSizeSp ->
            performLayout(constraints, text, fontSizeSp.sp).genreTitleFit(isBreakAllowed)
        }.sp
    }

    companion object {
        const val DEFAULT_STEP_SP = 0.5f
    }
}

internal fun computeLineBreakOffsets(text: String): Set<Int> {
    if (text.isEmpty()) return emptySet()
    val breaks = HashSet<Int>()
    for (i in 1 until text.length) {
        val prev = text[i - 1]
        if (prev.isWhitespace() || prev == '-' || prev == '/' || prev == '&' || prev == ',') {
            breaks.add(i)
        }
    }
    return breaks
}

internal fun chooseGenreTitleFontSize(
    maxFontSizeSp: Float,
    minFontSizeSp: Float,
    singleLineMinFontSizeSp: Float,
    stepSp: Float,
    fitAt: (fontSizeSp: Float) -> GenreTitleFit
): Float {
    require(stepSp > 0f) { "stepSp must be positive" }
    val lowest = minFontSizeSp.coerceAtMost(maxFontSizeSp)
    val totalSteps = stepsBetween(maxFontSizeSp, lowest, stepSp)
    val singleLineSteps = stepsBetween(
        maxFontSizeSp,
        singleLineMinFontSizeSp.coerceIn(lowest, maxFontSizeSp),
        stepSp
    )
    val fits = arrayOfNulls<GenreTitleFit>(totalSteps + 1)
    fun fitAtStep(step: Int): GenreTitleFit =
        fits[step] ?: fitAt(maxFontSizeSp - step * stepSp).also { fits[step] = it }

    val atMax = fitAtStep(0)
    if (atMax == GenreTitleFit.SingleLine) return maxFontSizeSp

    val singleLineStep = firstStepThatFits(1, singleLineSteps) {
        fitAtStep(it) == GenreTitleFit.SingleLine
    }
    if (singleLineStep != null) return maxFontSizeSp - singleLineStep * stepSp
    if (atMax == GenreTitleFit.Wrapped) return maxFontSizeSp

    val fittingStep = firstStepThatFits(1, totalSteps) {
        fitAtStep(it) != GenreTitleFit.Overflow
    } ?: totalSteps
    return maxFontSizeSp - fittingStep * stepSp
}

internal fun genreTitleFit(
    lineCount: Int,
    didOverflow: Boolean,
    isLastLineEllipsized: Boolean,
    lineEnd: (line: Int) -> Int,
    isBreakAllowed: (offset: Int) -> Boolean
): GenreTitleFit {
    if (didOverflow || isLastLineEllipsized) return GenreTitleFit.Overflow
    for (line in 0 until lineCount - 1) {
        if (!isBreakAllowed(lineEnd(line))) return GenreTitleFit.Overflow
    }
    return if (lineCount <= 1) GenreTitleFit.SingleLine else GenreTitleFit.Wrapped
}

private fun TextLayoutResult.genreTitleFit(isBreakAllowed: (Int) -> Boolean): GenreTitleFit =
    genreTitleFit(
        lineCount = lineCount,
        didOverflow = didOverflowWidth || didOverflowHeight,
        isLastLineEllipsized = lineCount > 0 && isLineEllipsized(lineCount - 1),
        lineEnd = { line -> getLineEnd(line) },
        isBreakAllowed = isBreakAllowed
    )

private fun stepsBetween(from: Float, to: Float, step: Float): Int =
    floor((from - to) / step + STEP_TOLERANCE).toInt().coerceAtLeast(0)

private inline fun firstStepThatFits(from: Int, to: Int, fits: (Int) -> Boolean): Int? {
    var low = from
    var high = to
    var found: Int? = null
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (fits(mid)) {
            found = mid
            high = mid - 1
        } else {
            low = mid + 1
        }
    }
    return found
}

private const val STEP_TOLERANCE = 1e-3f
