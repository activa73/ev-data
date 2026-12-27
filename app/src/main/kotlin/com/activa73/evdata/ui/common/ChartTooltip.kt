package com.activa73.evdata.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sqrt

internal enum class ChartTooltipAnchor {
    CENTERED,
    BESIDE,
}

internal data class ChartTooltipLine(
    val text: String,
    val color: Color? = null,
)

internal data class ChartTooltipContent(
    val title: String,
    val lines: List<ChartTooltipLine>,
)

internal fun chartSelectionAfterTap(current: Int?, target: Int?): Int? = when {
    target == null -> null
    current == target -> null
    else -> target
}

internal fun chartTooltipX(
    anchorX: Float,
    anchorMode: ChartTooltipAnchor,
    tooltipWidth: Float,
    minX: Float,
    maxX: Float,
    offsetPx: Float,
): Float {
    val preferredX = when (anchorMode) {
        ChartTooltipAnchor.CENTERED -> anchorX - tooltipWidth / 2f
        ChartTooltipAnchor.BESIDE ->
            if (anchorX + offsetPx + tooltipWidth <= maxX) {
                anchorX + offsetPx
            } else {
                anchorX - offsetPx - tooltipWidth
            }
    }
    return preferredX.coerceIn(minX, (maxX - tooltipWidth).coerceAtLeast(minX))
}

internal suspend fun PointerInputScope.detectChartSelectionGesture(
    currentSelection: () -> Int?,
    onSelectionChange: (Int?) -> Unit,
    targetAt: (x: Float, width: Float) -> Int?,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        val pointerId = down.id
        var dragging = false
        var totalDx = 0f
        var totalDy = 0f
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
            if (!change.pressed) {
                change.consume()
                if (dragging) {
                    onSelectionChange(null)
                } else {
                    onSelectionChange(
                        chartSelectionAfterTap(
                            current = currentSelection(),
                            target = targetAt(change.position.x, size.width.toFloat()),
                        ),
                    )
                }
                break
            }
            totalDx += change.positionChange().x
            totalDy += change.positionChange().y
            if (!dragging) {
                val absDx = abs(totalDx)
                val absDy = abs(totalDy)
                if (absDx > viewConfiguration.touchSlop && absDx > absDy) {
                    dragging = true
                } else if (absDy > viewConfiguration.touchSlop && absDy > absDx) {
                    break
                }
            }
            if (dragging) {
                change.consume()
                onSelectionChange(targetAt(change.position.x, size.width.toFloat()))
            }
        }
    }
}

internal suspend fun PointerInputScope.detectChartSelectionAndZoomGesture(
    currentSelection: () -> Int?,
    onSelectionChange: (Int?) -> Unit,
    targetAt: (x: Float, width: Float) -> Int?,
    onTransformStart: () -> Unit,
    onTransform: (
        centroidX: Float,
        distance: Float,
        previousCentroidX: Float,
        previousDistance: Float,
        width: Float,
    ) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        val primaryId = down.id
        var dragging = false
        var transforming = false
        var totalDx = 0f
        var totalDy = 0f
        var previousCentroidX = 0f
        var previousDistance = 0f
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) {
                val change = event.changes.firstOrNull { it.id == primaryId }
                    ?: event.changes.lastOrNull()
                if (change != null) {
                    change.consume()
                    if (!transforming) {
                        if (dragging) {
                            onSelectionChange(null)
                        } else {
                            onSelectionChange(
                                chartSelectionAfterTap(
                                    current = currentSelection(),
                                    target = targetAt(change.position.x, size.width.toFloat()),
                                ),
                            )
                        }
                    }
                }
                break
            }
            if (pressed.size >= 2) {
                if (!transforming) {
                    transforming = true
                    dragging = false
                    onTransformStart()
                }
                val first = pressed[0]
                val second = pressed[1]
                val centroidX = (first.position.x + second.position.x) / 2f
                val distance = pointerDistance(first.position, second.position)
                onTransform(
                    centroidX,
                    distance,
                    previousCentroidX,
                    previousDistance,
                    size.width.toFloat(),
                )
                previousCentroidX = centroidX
                previousDistance = distance
                event.changes.forEach { it.consume() }
                continue
            }
            if (transforming) {
                event.changes.forEach { it.consume() }
                continue
            }
            val change = event.changes.firstOrNull { it.id == primaryId }
                ?: event.changes.firstOrNull { it.pressed }
                ?: continue
            if (!change.pressed) {
                change.consume()
                continue
            }
            totalDx += change.positionChange().x
            totalDy += change.positionChange().y
            if (!dragging) {
                val absDx = abs(totalDx)
                val absDy = abs(totalDy)
                if (absDx > viewConfiguration.touchSlop && absDx > absDy) {
                    dragging = true
                } else if (absDy > viewConfiguration.touchSlop && absDy > absDx) {
                    break
                }
            }
            if (dragging) {
                change.consume()
                onSelectionChange(targetAt(change.position.x, size.width.toFloat()))
            }
        }
    }
}

private fun pointerDistance(first: Offset, second: Offset): Float {
    val dx = first.x - second.x
    val dy = first.y - second.y
    return sqrt(dx * dx + dy * dy)
}

@Composable
internal fun rememberChartTooltipDismissModifier(
    chartBounds: State<Rect>,
    onDismiss: () -> Unit,
): Modifier {
    val screenOrigin = remember { mutableStateOf(Offset.Zero) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    return Modifier
        .onGloballyPositioned { screenOrigin.value = it.localToRoot(Offset.Zero) }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Press) {
                        val position = event.changes.firstOrNull()?.position ?: continue
                        val rootPosition = screenOrigin.value + position
                        if (!chartBounds.value.contains(rootPosition)) {
                            currentOnDismiss()
                        }
                    }
                }
            }
        }
}

internal fun DrawScope.drawChartTooltip(
    content: ChartTooltipContent,
    textMeasurer: TextMeasurer,
    titleStyle: TextStyle,
    lineStyle: TextStyle,
    textColor: Color,
    surfaceColor: Color,
    outlineColor: Color,
    anchorX: Float,
    anchorMode: ChartTooltipAnchor,
    minX: Float,
    maxX: Float,
    topY: Float,
) {
    val titleLayout = textMeasurer.measure(content.title, titleStyle)
    val lineLayouts = content.lines.map { line ->
        textMeasurer.measure(line.text, lineStyle) to (line.color ?: textColor)
    }
    val padding = 6.dp.toPx()
    val lineGap = 1.dp.toPx()
    val offsetPx = 8.dp.toPx()
    val textWidth = maxOf(
        titleLayout.size.width.toFloat(),
        lineLayouts.maxOfOrNull { it.first.size.width.toFloat() } ?: 0f,
    )
    val lineCount = 1 + lineLayouts.size
    val textHeight = titleLayout.size.height.toFloat() +
        lineLayouts.fold(0f) { total, (layout, _) -> total + layout.size.height } +
        lineGap * (lineCount - 1).coerceAtLeast(0)
    val tooltipWidth = textWidth + padding * 2f
    val tooltipHeight = textHeight + padding * 2f
    val tooltipX = chartTooltipX(
        anchorX = anchorX,
        anchorMode = anchorMode,
        tooltipWidth = tooltipWidth,
        minX = minX,
        maxX = maxX,
        offsetPx = offsetPx,
    )
    val tooltipY = topY
    val radius = 6.dp.toPx()
    drawRoundRect(
        color = surfaceColor.copy(alpha = 0.95f),
        topLeft = Offset(tooltipX, tooltipY),
        size = Size(tooltipWidth, tooltipHeight),
        cornerRadius = CornerRadius(radius, radius),
    )
    drawRoundRect(
        color = outlineColor,
        topLeft = Offset(tooltipX, tooltipY),
        size = Size(tooltipWidth, tooltipHeight),
        cornerRadius = CornerRadius(radius, radius),
        style = Stroke(width = 1.dp.toPx()),
    )
    var lineTop = tooltipY + padding
    drawText(
        textLayoutResult = titleLayout,
        color = textColor,
        topLeft = Offset(tooltipX + padding, lineTop),
    )
    lineTop += titleLayout.size.height + lineGap
    lineLayouts.forEach { (layout, color) ->
        drawText(
            textLayoutResult = layout,
            color = color,
            topLeft = Offset(tooltipX + padding, lineTop),
        )
        lineTop += layout.size.height + lineGap
    }
}
