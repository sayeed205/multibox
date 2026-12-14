package com.hitarashi.multibox.shared.ui.icons

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hitarashi.multibox.shared.ui.theme.LocalBundledFonts
import com.hitarashi.multibox.shared.ui.theme.LocalSymbolTextMeasurer
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.material_symbols_rounded
import org.jetbrains.compose.resources.Font

@Composable
private fun rememberResolvedMaterialSymbolsFont(): FontFamily {
    LocalBundledFonts.current?.let { return it.materialSymbols }
    val font = Font(resource = Res.font.material_symbols_rounded)
    return remember(font) { FontFamily(font) }
}

/**
 * Renders a Material Symbols Rounded icon from the bundled font with zero subcomposition
 * and baseline-centered EM placement so glyphs align cleanly inside circular and pill controls.
 */
@Composable
fun SymbolIcon(
    symbol: MaterialSymbol,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    @Suppress("UNUSED_PARAMETER") filled: Boolean = false,
    weight: FontWeight = FontWeight.Normal,
    tint: Color = LocalContentColor.current
) {
    val fontFamily = rememberResolvedMaterialSymbolsFont()
    val textMeasurer = LocalSymbolTextMeasurer.current ?: rememberTextMeasurer(cacheSize = 64)

    val semanticsMod = if (contentDescription != null) {
        modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        modifier
    }

    Spacer(
        modifier = semanticsMod
            .size(size)
            .drawBehind {
                val emPx = this.size.minDimension
                if (emPx <= 0f) return@drawBehind
                val spSize = (emPx / (density * fontScale)).sp
                val layoutResult = textMeasurer.measure(
                    text = symbol.codepoint,
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = spSize,
                        fontWeight = weight
                    ),
                    softWrap = false,
                    maxLines = 1
                )
                val x = (this.size.width - layoutResult.size.width) * 0.5f
                val y = (this.size.height * 0.5f) - (layoutResult.firstBaseline - emPx * 0.5f)
                drawText(
                    textLayoutResult = layoutResult,
                    color = tint,
                    topLeft = Offset(x, y)
                )
            }
    )
}

@Composable
fun rememberSymbolPlaceholderPainter(
    symbol: MaterialSymbol,
    containerColor: Color,
    iconTint: Color,
    iconSize: Dp = 24.dp
): Painter {
    val fontFamily = rememberResolvedMaterialSymbolsFont()
    val textMeasurer: TextMeasurer = LocalSymbolTextMeasurer.current ?: rememberTextMeasurer(cacheSize = 64)
    val density = LocalDensity.current
    val spSize = with(density) { iconSize.toSp() }
    val emPx = with(density) { iconSize.toPx() }
    val layoutResult = remember(textMeasurer, symbol.codepoint, fontFamily, spSize) {
        textMeasurer.measure(
            text = symbol.codepoint,
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = spSize
            ),
            softWrap = false,
            maxLines = 1
        )
    }
    return remember(containerColor, iconTint, layoutResult, emPx) {
        SymbolPlaceholderPainter(
            containerColor = containerColor,
            iconTint = iconTint,
            layoutResult = layoutResult,
            emPx = emPx
        )
    }
}

private class SymbolPlaceholderPainter(
    private val containerColor: Color,
    private val iconTint: Color,
    private val layoutResult: TextLayoutResult,
    private val emPx: Float
) : Painter() {
    override val intrinsicSize: Size = Size.Unspecified

    override fun DrawScope.onDraw() {
        drawRect(color = containerColor)
        val x = (size.width - layoutResult.size.width) * 0.5f
        val y = (size.height * 0.5f) - (layoutResult.firstBaseline - emPx * 0.5f)
        drawText(
            textLayoutResult = layoutResult,
            color = iconTint,
            topLeft = Offset(x, y)
        )
    }
}
