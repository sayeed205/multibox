@file:OptIn(ExperimentalTextApi::class)

package com.hitarashi.multibox.shared.ui.screens.search.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.hitarashi.multibox.shared.ui.theme.LocalUseSystemFont
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.gflex_variable
import org.jetbrains.compose.resources.Font

object GenreTypography {

    @Composable
    fun getGenreStyle(genreId: String, genreName: String): TextStyle =
        resolveTitlePresentationFast(genreId, genreName, isGridView = false).style

    data class TitlePresentation(
        val text: String,
        val style: TextStyle,
        val maxLines: Int,
        val autoSize: GenreTitleAutoSize
    )

    @Composable
    fun resolveTitlePresentationFast(
        genreId: String,
        genreName: String,
        isGridView: Boolean
    ): TitlePresentation {
        val normalizedName = remember(genreName) { normalize(genreName) }
        val profile = remember(normalizedName) { GenreTitleProfile.from(normalizedName) }
        val hash = remember(genreId) { genreId.hashCode().toLong().absoluteValue }

        val baseFontSize = when {
            isGridView && profile.isVeryDense -> 24f
            isGridView && profile.isDense -> 26f
            isGridView && profile.isCompact -> 30f
            isGridView -> 28f
            profile.isVeryDense -> 24f
            profile.isDense -> 27f
            else -> 30f
        }

        val (targetSize, targetWeight, targetWidth, targetSlant, targetGrade, targetRond, targetXtra, targetYopq, targetYtlc) =
            resolveVariationParams(hash, profile, baseFontSize)

        val style = expressiveStyle(
            fontSize = targetSize,
            weight = targetWeight,
            width = targetWidth,
            slant = targetSlant,
            grade = targetGrade,
            rond = targetRond,
            xtra = targetXtra,
            yopq = targetYopq,
            ytlc = targetYtlc
        )
        val maxFontSizeSp = style.fontSize.value
        val maxLines = if (isGridView && computeLineBreakOffsets(normalizedName).isNotEmpty()) {
            GRID_TITLE_MAX_LINES
        } else {
            SINGLE_TITLE_LINE
        }
        return TitlePresentation(
            text = normalizedName,
            style = style.scalingWithFontSize(),
            maxLines = maxLines,
            autoSize = GenreTitleAutoSize(
                maxFontSizeSp = maxFontSizeSp,
                minFontSizeSp = (maxFontSizeSp * MIN_TITLE_SCALE)
                    .coerceAtLeast(MIN_TITLE_FONT_SIZE_SP)
                    .coerceAtMost(maxFontSizeSp),
                singleLineMinFontSizeSp = maxFontSizeSp * SINGLE_LINE_MIN_TITLE_SCALE
            )
        )
    }

    private data class VariationParams(
        val fontSize: Float,
        val weight: Int,
        val width: Float,
        val slant: Float,
        val grade: Int,
        val rond: Float,
        val xtra: Float,
        val yopq: Float,
        val ytlc: Float
    )

    private fun resolveVariationParams(
        hash: Long,
        profile: GenreTitleProfile,
        baseFontSize: Float
    ): VariationParams {
        val expressiveWidth = (when {
            profile.isCompact -> 146f
            profile.isDense -> 126f
            else -> 136f
        } + axisJitter(hash, 5L, 32f)).coerceIn(102f, 166f)

        val balancedWidth = (when {
            profile.isVeryDense -> 104f
            profile.isDense -> 114f
            else -> 124f
        } + axisJitter(hash, 7L, 24f)).coerceIn(92f, 144f)

        val compactWidth = (when {
            profile.longestWord >= 14 -> 84f
            profile.isVeryDense -> 90f
            else -> 98f
        } + axisJitter(hash, 11L, 18f)).coerceIn(72f, 120f)

        val heavyWeight = (650 + axisJitter(hash, 13L, 180f).roundToInt()).coerceIn(560, 820)
        val compactWeight = (580 + axisJitter(hash, 19L, 120f).roundToInt()).coerceIn(500, 740)

        val slantExpr = slantVariant(hash, 23L, floatArrayOf(0f, -4f, -8f, -12f))
        val slantBal = slantVariant(hash, 29L, floatArrayOf(0f, -3f, -6f, -9f))
        val slantComp = slantVariant(hash, 31L, floatArrayOf(0f, -2f, -4f, -6f))

        val rondExpr = (58f + axisJitter(hash, 37L, 72f)).coerceIn(18f, 120f)
        val rondBal = (44f + axisJitter(hash, 41L, 54f)).coerceIn(18f, 108f)
        val rondComp = (36f + axisJitter(hash, 43L, 44f)).coerceIn(18f, 96f)

        val gradeExpr = axisJitter(hash, 47L, 120f).roundToInt().coerceIn(-60, 120)
        val gradeBal = axisJitter(hash, 53L, 90f).roundToInt().coerceIn(-50, 90)
        val gradeComp = axisJitter(hash, 59L, 70f).roundToInt().coerceIn(-35, 65)

        val xtraBase = 510f + axisJitter(hash, 61L, 42f)
        val yopqBase = 88f + axisJitter(hash, 67L, 22f)
        val ytlcBase = 500f + axisJitter(hash, 71L, 34f)

        return when {
            profile.isVeryDense -> VariationParams(
                fontSize = baseFontSize - 4f,
                weight = compactWeight,
                width = (compactWidth - 12f).coerceIn(72f, 108f),
                slant = slantComp,
                grade = gradeComp / 2,
                rond = (rondComp + 8f).coerceIn(24f, 102f),
                xtra = (xtraBase - 12f).coerceIn(490f, 560f),
                yopq = (yopqBase - 6f).coerceIn(76f, 110f),
                ytlc = (ytlcBase - 10f).coerceIn(474f, 528f)
            )
            profile.isDense -> VariationParams(
                fontSize = baseFontSize,
                weight = heavyWeight,
                width = (balancedWidth + 10f).coerceIn(96f, 152f),
                slant = slantBal,
                grade = gradeBal,
                rond = rondBal,
                xtra = (xtraBase + 4f).coerceIn(490f, 560f),
                yopq = (yopqBase + 2f).coerceIn(76f, 110f),
                ytlc = ytlcBase.coerceIn(474f, 528f)
            )
            else -> VariationParams(
                fontSize = baseFontSize + if (profile.isCompact) 1.5f else 0.5f,
                weight = heavyWeight,
                width = expressiveWidth,
                slant = slantExpr,
                grade = gradeExpr,
                rond = rondExpr,
                xtra = (xtraBase + 10f).coerceIn(490f, 560f),
                yopq = (yopqBase + 4f).coerceIn(76f, 110f),
                ytlc = (ytlcBase + 8f).coerceIn(474f, 528f)
            )
        }
    }

    private val whitespace = Regex("\\s+")
    private fun normalize(genreName: String): String = genreName.trim().replace(whitespace, " ")

    private fun TextStyle.scalingWithFontSize(): TextStyle = copy(
        lineHeight = TITLE_LINE_HEIGHT_EM.em,
        letterSpacing = (letterSpacing.value / fontSize.value).em,
        lineBreak = LineBreak.Simple,
        hyphens = Hyphens.None
    )

    private const val GRID_TITLE_MAX_LINES = 2
    private const val SINGLE_TITLE_LINE = 1
    private const val TITLE_LINE_HEIGHT_EM = 0.92f
    private const val SINGLE_LINE_MIN_TITLE_SCALE = 0.8f
    private const val MIN_TITLE_SCALE = 0.6f
    private const val MIN_TITLE_FONT_SIZE_SP = 14f

    @Composable
    private fun expressiveStyle(
        fontSize: Float,
        weight: Int,
        width: Float,
        slant: Float,
        grade: Int,
        rond: Float,
        xtra: Float,
        yopq: Float,
        ytlc: Float
    ): TextStyle {
        val fontFamily = if (LocalUseSystemFont.current) {
            FontFamily.Default
        } else {
            val font = Font(
                resource = Res.font.gflex_variable,
                weight = FontWeight(weight.coerceIn(100, 1000)),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(weight),
                    FontVariation.width(width),
                    FontVariation.slant(slant),
                    FontVariation.grade(grade),
                    FontVariation.Setting("ROND", rond),
                    FontVariation.Setting("XTRA", xtra),
                    FontVariation.Setting("YOPQ", yopq),
                    FontVariation.Setting("YTLC", ytlc)
                )
            )
            remember(font) { FontFamily(font) }
        }
        return TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight(weight),
            fontSize = fontSize.sp,
            lineHeight = (fontSize * 0.92f).sp,
            letterSpacing = when {
                width >= 136f -> (-0.7).sp
                width >= 118f -> (-0.45).sp
                else -> (-0.18).sp
            }
        )
    }

    private fun slantVariant(hash: Long, divisor: Long, options: FloatArray): Float {
        val index = ((hash / divisor) % options.size).toInt()
        return options[index]
    }

    private fun axisJitter(hash: Long, divisor: Long, span: Float): Float {
        val normalized = ((hash / divisor) % 1000).toFloat() / 999f
        return (normalized - 0.5f) * span
    }

    private data class GenreTitleProfile(
        val totalChars: Int,
        val wordCount: Int,
        val longestWord: Int
    ) {
        val isCompact: Boolean = totalChars <= 8 && wordCount <= 2 && longestWord <= 8
        val isDense: Boolean = totalChars >= 14 || wordCount >= 3 || longestWord >= 10
        val isVeryDense: Boolean = totalChars >= 18 || wordCount >= 4 || longestWord >= 13

        companion object {
            fun from(text: String): GenreTitleProfile {
                val words = text.split(" ").filter { it.isNotBlank() }
                return GenreTitleProfile(
                    totalChars = text.length,
                    wordCount = words.size,
                    longestWord = words.maxOfOrNull { it.length } ?: text.length
                )
            }
        }
    }
}
