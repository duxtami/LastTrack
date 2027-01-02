package LasTrack.duxtami.app.ui.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp

/**
 * Local convex rim illumination over sampled glass pixels, adapted from LastWave-Native.
 * Geometry and brushes are cached; press intensity is read strictly during draw.
 */
internal fun Modifier.liquidBubbleHighlight(
    isDark: Boolean,
    cornerFraction: Float = 0.5f,
    intensity: () -> Float,
): Modifier = drawWithCache {
    if (size.width <= 0f || size.height <= 0f) {
        onDrawWithContent { drawContent() }
    } else {
        val radius = size.minDimension * cornerFraction.coerceIn(0f, 0.5f)
        val silhouette = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius)))
        }
        val rimWidth = 0.75.dp.toPx().coerceAtMost(radius)
        val rimInset = rimWidth / 2f
        val rim = Path().apply {
            addRoundRect(
                RoundRect(
                    rimInset,
                    rimInset,
                    size.width - rimInset,
                    size.height - rimInset,
                    CornerRadius((radius - rimInset).coerceAtLeast(0f)),
                ),
            )
        }
        val rimStroke = Stroke(rimWidth)
        val oppositeStroke = Stroke(0.45.dp.toPx().coerceAtMost(radius))
        val broadShade = Stroke(6.dp.toPx().coerceAtMost(radius))
        val middleShade = Stroke(3.5.dp.toPx().coerceAtMost(radius))
        val narrowShade = Stroke(1.5.dp.toPx().coerceAtMost(radius))

        val upperReflection = Brush.linearGradient(
            0f to Color.White.copy(alpha = if (isDark) 0.72f else 0.85f),
            0.24f to Color.White.copy(alpha = 0.30f),
            0.52f to Color.Transparent,
            1f to Color.Transparent,
            start = Offset.Zero,
            end = Offset(size.width * 0.78f, size.height),
        )
        val oppositeReflection = Brush.linearGradient(
            0f to Color.Transparent,
            0.62f to Color.Transparent,
            0.84f to Color.White.copy(alpha = 0.08f),
            1f to Color.White.copy(alpha = if (isDark) 0.30f else 0.36f),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        val lowerShade = Brush.verticalGradient(
            0f to Color.Transparent,
            0.50f to Color.Transparent,
            0.74f to Color.Black.copy(alpha = 0.03f),
            1f to Color.Black.copy(alpha = if (isDark) 0.14f else 0.10f),
            endY = size.height,
        )
        val surfaceReflection = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (isDark) 0.06f else 0.05f),
            0.38f to Color.White.copy(alpha = 0.008f),
            0.64f to Color.Transparent,
            1f to Color.White.copy(alpha = 0.015f),
            endY = size.height,
        )

        onDrawWithContent {
            drawContent()
            val strength = intensity().coerceIn(0f, 1f)
            if (strength > 0f) {
                clipPath(silhouette) {
                    drawRect(surfaceReflection, alpha = strength)
                    drawPath(silhouette, lowerShade, alpha = strength * 0.40f, style = broadShade)
                    drawPath(silhouette, lowerShade, alpha = strength * 0.50f, style = middleShade)
                    drawPath(silhouette, lowerShade, alpha = strength * 0.65f, style = narrowShade)
                    drawPath(rim, upperReflection, alpha = strength, style = rimStroke)
                    drawPath(rim, oppositeReflection, alpha = strength, style = oppositeStroke)
                }
            }
        }
    }
}
