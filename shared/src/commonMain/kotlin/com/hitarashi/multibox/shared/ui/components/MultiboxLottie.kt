package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import io.github.alexzhirkevich.compottie.Compottie
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.animateLottieCompositionAsState
import io.github.alexzhirkevich.compottie.dynamic.rememberLottieDynamicProperties
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import multibox.shared.generated.resources.Res

@Immutable
data class LottieColorOverride(
    val layerPattern: String,
    val color: Color
)

/**
 * Pure Compose Multiplatform Lottie animation player backed by Compottie 2.x.
 * Loads animations from `composeResources/files/<assetFileName>` and applies
 * dynamic Material color overrides cleanly across Android and Desktop.
 */
@Composable
fun MultiboxLottieAnimation(
    assetFileName: String,
    modifier: Modifier = Modifier,
    iterations: Int = Compottie.IterateForever,
    contentScale: ContentScale = ContentScale.Fit,
    colorOverrides: List<LottieColorOverride> = emptyList()
) {
    val composition by rememberLottieComposition(assetFileName) {
        LottieCompositionSpec.JsonString(
            Res.readBytes("files/$assetFileName").decodeToString()
        )
    }
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = iterations
    )
    // Compottie's DynamicCompositionProvider matches only the first matching layer pattern,
    // so register all specific layer patterns first and keep a single fallback shapeLayer("**").
    val dynamicProperties = if (colorOverrides.isEmpty()) {
        null
    } else {
        rememberLottieDynamicProperties(colorOverrides) {
            colorOverrides.forEach { override ->
                shapeLayer("**", override.layerPattern) {
                    fill("**") {
                        color { _ -> override.color }
                    }
                    stroke("**") {
                        color { _ -> override.color }
                    }
                }
            }
            shapeLayer("**") {
                colorOverrides.forEach { override ->
                    group("**", override.layerPattern) {
                        fill("**") {
                            color { _ -> override.color }
                        }
                        stroke("**") {
                            color { _ -> override.color }
                        }
                    }
                    fill("**", override.layerPattern) {
                        color { _ -> override.color }
                    }
                    stroke("**", override.layerPattern) {
                        color { _ -> override.color }
                    }
                }
            }
        }
    }

    Image(
        painter = rememberLottiePainter(
            composition = composition,
            progress = { progress },
            dynamicProperties = dynamicProperties
        ),
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier
    )
}
