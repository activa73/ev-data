package com.activa73.evdata.ui.dashboard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp

/** Vert utilisé pour la batterie pendant une charge en cours. */
internal val ChargingGreen = Color(0xFF34A853)

/**
 * Barre de niveau de batterie.
 * En charge : couleur verte et reflet qui balaye la partie remplie pour visualiser la charge.
 */
@Composable
internal fun BatteryChargeBar(
    progress: Float,
    charging: Boolean,
    targetSocPct: Int? = null,
    startSocPct: Int? = null,
    modifier: Modifier = Modifier,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600),
        label = "batteryProgress",
    )
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val markerColor = MaterialTheme.colorScheme.onSurface
    val fillColor = if (charging) ChargingGreen else MaterialTheme.colorScheme.primary

    val shimmerX = if (charging) {
        val transition = rememberInfiniteTransition(label = "chargingShimmer")
        val x by transition.animateFloat(
            initialValue = -0.25f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmerX",
        )
        x
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .height(10.dp),
    ) {
        val radius = CornerRadius(size.height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = radius, size = size)

        val filledWidth = size.width * animatedProgress
        if (filledWidth <= 0f) return@Canvas

        drawRoundRect(
            color = fillColor,
            cornerRadius = radius,
            size = Size(filledWidth, size.height),
        )

        if (charging) {
            val fillPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(left = 0f, top = 0f, right = filledWidth, bottom = size.height),
                        cornerRadius = radius,
                    ),
                )
            }
            clipPath(fillPath) {
                val bandHalfWidth = size.height * 2.5f
                val centerX = size.width * shimmerX
                val brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.55f),
                        Color.Transparent,
                    ),
                    startX = centerX - bandHalfWidth,
                    endX = centerX + bandHalfWidth,
                )
                drawRect(
                    brush = brush,
                    topLeft = Offset(centerX - bandHalfWidth, 0f),
                    size = Size(bandHalfWidth * 2f, size.height),
                )
            }
        }

        startSocPct?.let { start ->
            val fraction = start.coerceIn(0, 100) / 100f
            val strokeOuter = 2.5.dp.toPx()
            val startX = (size.width * fraction).coerceIn(
                strokeOuter / 2f,
                (size.width - strokeOuter / 2f).coerceAtLeast(strokeOuter / 2f),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(startX, 0f),
                end = Offset(startX, size.height),
                strokeWidth = strokeOuter,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = markerColor.copy(alpha = 0.75f),
                start = Offset(startX, 0f),
                end = Offset(startX, size.height),
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        targetSocPct?.let { target ->
            val fraction = (target.coerceIn(0, 100)) / 100f
            val strokeOuter = 4.dp.toPx()
            val targetX = (size.width * fraction).coerceIn(
                strokeOuter / 2f,
                (size.width - strokeOuter / 2f).coerceAtLeast(strokeOuter / 2f),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.95f),
                start = Offset(targetX, 0f),
                end = Offset(targetX, size.height),
                strokeWidth = strokeOuter,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = markerColor,
                start = Offset(targetX, 0f),
                end = Offset(targetX, size.height),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
