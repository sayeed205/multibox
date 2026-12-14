package com.hitarashi.multibox.shared.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hitarashi.multibox.shared.ui.platform.rememberPlatformColorScheme

val LocalMultiboxAmoledTheme = compositionLocalOf { false }

/** Keep the source palette's accents and content colors, replacing only its surface hierarchy. */
fun ColorScheme.withAmoledSurfaces(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF242424),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF080808),
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF181818),
    surfaceContainerHighest = Color(0xFF242424),
    surfaceVariant = Color(0xFF242424),
)

private val MultiboxLightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF5647B8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3DFFF),
    onPrimaryContainer = Color(0xFF140067),
    secondary = Color(0xFF605B78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6DFF9),
    onSecondaryContainer = Color(0xFF1C1832),
    tertiary = Color(0xFF8B446C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8EC),
    onTertiaryContainer = Color(0xFF390126),
    surface = Color(0xFFFDF7FF),
    onSurface = Color(0xFF1C1B22),
    surfaceVariant = Color(0xFFE6E0EE),
    onSurfaceVariant = Color(0xFF474551),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F2FA),
    surfaceContainer = Color(0xFFF1ECF5),
    surfaceContainerHigh = Color(0xFFEBE6EF),
    surfaceContainerHighest = Color(0xFFE5E0E9)
)

private val MultiboxDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFC5C0FF),
    onPrimary = Color(0xFF270B88),
    primaryContainer = Color(0xFF3E2D9F),
    onPrimaryContainer = Color(0xFFE3DFFF),
    secondary = Color(0xFFCAC3E3),
    onSecondary = Color(0xFF312D47),
    secondaryContainer = Color(0xFF484360),
    onSecondaryContainer = Color(0xFFE6DFF9),
    tertiary = Color(0xFFFAACD6),
    onTertiary = Color(0xFF54143C),
    tertiaryContainer = Color(0xFF702C53),
    onTertiaryContainer = Color(0xFFFFD8EC),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE7E0EC),
    surfaceVariant = Color(0xFF484551),
    onSurfaceVariant = Color(0xFFC9C4D3),
    surfaceContainerLowest = Color(0xFF0F0D13),
    surfaceContainerLow = Color(0xFF1C1B22),
    surfaceContainer = Color(0xFF201F26),
    surfaceContainerHigh = Color(0xFF2B2931),
    surfaceContainerHighest = Color(0xFF36343C)
)

val MultiboxExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

val MultiboxExpressiveTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp
    )
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MultiboxExpressiveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isAmoledTheme: Boolean = false,
    colorSchemeOverride: ColorScheme? = null,
    useAmbientColorScheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val effectiveDark = darkTheme || isAmoledTheme
    val platformDynamic = if (!useAmbientColorScheme && colorSchemeOverride == null) {
        rememberPlatformColorScheme(effectiveDark)
    } else {
        null
    }
    val baseScheme = when {
        colorSchemeOverride != null -> colorSchemeOverride
        useAmbientColorScheme -> MaterialTheme.colorScheme
        platformDynamic != null -> platformDynamic
        effectiveDark -> MultiboxDarkColors
        else -> MultiboxLightColors
    }
    val scheme = if (isAmoledTheme) baseScheme.withAmoledSurfaces() else baseScheme
    val bundledFonts = LocalBundledFonts.current ?: rememberBundledFonts()
    val symbolTextMeasurer = LocalSymbolTextMeasurer.current ?: rememberTextMeasurer(cacheSize = 128)
    val fontFamily = if (LocalUseSystemFont.current) FontFamily.Default else bundledFonts.roundedSans
    val typography = remember(fontFamily) {
        MultiboxExpressiveTypography.copy(
            displayLarge = MultiboxExpressiveTypography.displayLarge.copy(fontFamily = fontFamily),
            displayMedium = MultiboxExpressiveTypography.displayMedium.copy(fontFamily = fontFamily),
            displaySmall = MultiboxExpressiveTypography.displaySmall.copy(fontFamily = fontFamily),
            headlineLarge = MultiboxExpressiveTypography.headlineLarge.copy(fontFamily = fontFamily),
            headlineMedium = MultiboxExpressiveTypography.headlineMedium.copy(fontFamily = fontFamily),
            headlineSmall = MultiboxExpressiveTypography.headlineSmall.copy(fontFamily = fontFamily),
            titleLarge = MultiboxExpressiveTypography.titleLarge.copy(fontFamily = fontFamily),
            titleMedium = MultiboxExpressiveTypography.titleMedium.copy(fontFamily = fontFamily),
            titleSmall = MultiboxExpressiveTypography.titleSmall.copy(fontFamily = fontFamily),
            bodyLarge = MultiboxExpressiveTypography.bodyLarge.copy(fontFamily = fontFamily),
            bodyMedium = MultiboxExpressiveTypography.bodyMedium.copy(fontFamily = fontFamily),
            bodySmall = MultiboxExpressiveTypography.bodySmall.copy(fontFamily = fontFamily),
            labelLarge = MultiboxExpressiveTypography.labelLarge.copy(fontFamily = fontFamily),
            labelMedium = MultiboxExpressiveTypography.labelMedium.copy(fontFamily = fontFamily),
            labelSmall = MultiboxExpressiveTypography.labelSmall.copy(fontFamily = fontFamily),
        )
    }
    CompositionLocalProvider(
        LocalMultiboxDarkTheme provides effectiveDark,
        LocalMultiboxAmoledTheme provides isAmoledTheme,
        LocalBundledFonts provides bundledFonts,
        LocalSymbolTextMeasurer provides symbolTextMeasurer
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            shapes = MultiboxExpressiveShapes,
            typography = typography,
            content = content
        )
    }
}
