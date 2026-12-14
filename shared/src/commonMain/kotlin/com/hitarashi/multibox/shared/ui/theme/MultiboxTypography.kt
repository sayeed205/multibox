package com.hitarashi.multibox.shared.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.gflex_variable
import multibox.shared.generated.resources.material_symbols_rounded
import org.jetbrains.compose.resources.Font

val LocalUseSystemFont = compositionLocalOf { false }
val LocalMultiboxDarkTheme = compositionLocalOf { false }
val LocalShowScrollbar = compositionLocalOf { true }
val LocalMiniPlayerBottomClearance = compositionLocalOf { 0.dp }
val LocalBundledFonts = staticCompositionLocalOf<BundledFonts?> { null }
val LocalSymbolTextMeasurer = staticCompositionLocalOf<TextMeasurer?> { null }
val MiniPlayerHeight = 64.dp

@Immutable
data class BundledFonts(
    val roundedSans: FontFamily,
    val expTitleTypography: Typography,
    val materialSymbols: FontFamily,
    val homeYourMixDisplay: FontFamily,
    val dailyMixCardDisplay: FontFamily,
    val dailyMixHeaderDisplay: FontFamily,
    val recentlyPlayedHeaderDisplay: FontFamily,
    val topBarExpandedDisplay: FontFamily,
    val topBarCompressedDisplay: FontFamily,
)

private const val RoundedSansFlexRond = 100f

@OptIn(ExperimentalTextApi::class)
@Composable
fun rememberMontserratFamily(): FontFamily {
    val black = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.Black,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.Black.weight))
    )
    val extraBold = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.ExtraBold.weight))
    )
    val bold = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.Bold.weight))
    )
    val semiBold = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.SemiBold.weight))
    )
    val medium = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.Medium.weight))
    )
    val normal = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.Normal.weight))
    )
    val light = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.Light,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.Light.weight))
    )
    return remember(black, extraBold, bold, semiBold, medium, normal, light) {
        FontFamily(black, extraBold, bold, semiBold, medium, normal, light)
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
fun rememberBundledRoundedSans(): FontFamily {
    val light = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.Light,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.Light.weight),
            FontVariation.Setting("ROND", RoundedSansFlexRond)
        )
    )
    val normal = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.Normal.weight),
            FontVariation.Setting("ROND", RoundedSansFlexRond)
        )
    )
    val medium = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.Medium.weight),
            FontVariation.Setting("ROND", RoundedSansFlexRond)
        )
    )
    val semiBold = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.SemiBold.weight),
            FontVariation.Setting("ROND", RoundedSansFlexRond)
        )
    )
    val bold = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.Bold.weight),
            FontVariation.Setting("ROND", RoundedSansFlexRond)
        )
    )
    return remember(light, normal, medium, semiBold, bold) {
        FontFamily(light, normal, medium, semiBold, bold)
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
fun rememberBundledFonts(): BundledFonts {
    val roundedSans = rememberBundledRoundedSans()
    val montserrat = rememberMontserratFamily()
    val expTitleTypography = remember(montserrat) { expressTitleTypography(montserrat) }
    val symbolsFont = Font(resource = Res.font.material_symbols_rounded)
    val materialSymbols = remember(symbolsFont) { FontFamily(symbolsFont) }
    val homeYourMixFont = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight(760),
        variationSettings = FontVariation.Settings(
            FontVariation.weight(636),
            FontVariation.width(152f),
            FontVariation.Setting("ROND", 50f),
            FontVariation.Setting("XTRA", 520f),
            FontVariation.Setting("YOPQ", 90f),
            FontVariation.Setting("YTLC", 505f)
        )
    )
    val dailyMixCardFont = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight(630),
        variationSettings = FontVariation.Settings(
            FontVariation.weight(630),
            FontVariation.width(136f),
            FontVariation.grade(40),
            FontVariation.Setting("ROND", 100f),
            FontVariation.Setting("XTRA", 520f),
            FontVariation.Setting("YOPQ", 90f),
            FontVariation.Setting("YTLC", 505f)
        )
    )
    val dailyMixHeaderFont = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight(760),
        variationSettings = FontVariation.Settings(
            FontVariation.weight(436),
            FontVariation.width(102f),
            FontVariation.Setting("ROND", 100f),
            FontVariation.Setting("XTRA", 520f),
            FontVariation.Setting("YOPQ", 90f),
            FontVariation.Setting("YTLC", 505f)
        )
    )
    val recentlyPlayedHeaderFont = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight(560),
        variationSettings = FontVariation.Settings(
            FontVariation.weight(560),
            FontVariation.width(122f),
            FontVariation.grade(40),
            FontVariation.Setting("ROND", 100f),
            FontVariation.Setting("XTRA", 520f),
            FontVariation.Setting("YOPQ", 90f),
            FontVariation.Setting("YTLC", 505f)
        )
    )
    val topBarExpandedFont = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.SemiBold.weight),
            FontVariation.width(100f),
            FontVariation.Setting("ROND", 100f),
            FontVariation.Setting("XTRA", 520f),
            FontVariation.Setting("YOPQ", 90f),
            FontVariation.Setting("YTLC", 505f)
        )
    )
    val topBarCompressedFont = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.SemiBold.weight),
            FontVariation.width(78f),
            FontVariation.Setting("ROND", 100f),
            FontVariation.Setting("XTRA", 520f),
            FontVariation.Setting("YOPQ", 90f),
            FontVariation.Setting("YTLC", 505f)
        )
    )
    return remember(
        roundedSans,
        expTitleTypography,
        materialSymbols,
        homeYourMixFont,
        dailyMixCardFont,
        dailyMixHeaderFont,
        recentlyPlayedHeaderFont,
        topBarExpandedFont,
        topBarCompressedFont
    ) {
        BundledFonts(
            roundedSans = roundedSans,
            expTitleTypography = expTitleTypography,
            materialSymbols = materialSymbols,
            homeYourMixDisplay = FontFamily(homeYourMixFont),
            dailyMixCardDisplay = FontFamily(dailyMixCardFont),
            dailyMixHeaderDisplay = FontFamily(dailyMixHeaderFont),
            recentlyPlayedHeaderDisplay = FontFamily(recentlyPlayedHeaderFont),
            topBarExpandedDisplay = FontFamily(topBarExpandedFont),
            topBarCompressedDisplay = FontFamily(topBarCompressedFont)
        )
    }
}

private val SystemExpTitleTypography by lazy { expressTitleTypography(FontFamily.Default) }

val RoundedSans: FontFamily
    @Composable
    get() = if (LocalUseSystemFont.current) {
        FontFamily.Default
    } else {
        LocalBundledFonts.current?.roundedSans ?: rememberBundledRoundedSans()
    }

val ExpTitleTypography: Typography
    @Composable
    get() = if (LocalUseSystemFont.current) {
        SystemExpTitleTypography
    } else {
        LocalBundledFonts.current?.expTitleTypography ?: remember { expressTitleTypography(FontFamily.Default) }.let {
            val family = rememberMontserratFamily()
            remember(family) { expressTitleTypography(family) }
        }
    }

@Composable
fun rememberDisplayFont(vararg keys: Any, bundledFont: @Composable () -> FontFamily): FontFamily =
    if (LocalUseSystemFont.current) FontFamily.Default else bundledFont()

private fun expressTitleTypography(fontFamily: FontFamily) = Typography(
    displayLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 60.sp,
        textGeometricTransform = TextGeometricTransform(scaleX = 1.5f),
        letterSpacing = (-0.02).em,
        lineHeight = 0.95.em
    ),
    displayMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 50.sp,
        letterSpacing = (-0.02).em,
        lineHeight = 0.95.em
    ),
    titleMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        textGeometricTransform = TextGeometricTransform(scaleX = 1.3f),
        letterSpacing = (-0.02).em,
        lineHeight = 0.95.em
    )
)

fun Modifier.tactilePressScale(): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "TactileScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun TextStyle.withInterfaceFont(): TextStyle =
    if (LocalUseSystemFont.current) copy(fontFamily = FontFamily.Default) else this
