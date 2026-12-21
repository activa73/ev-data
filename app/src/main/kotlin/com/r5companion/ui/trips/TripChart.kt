package com.r5companion.ui.trips

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.chart.Chart
import com.patrykandpatrick.vico.compose.chart.line.lineChart
import com.patrykandpatrick.vico.core.entry.FloatEntry
import com.patrykandpatrick.vico.core.entry.entryModelOf
import com.r5companion.domain.model.TripPoint
import kotlin.math.roundToInt

/**
 * Graphique Vico double courbe (vitesse + puissance kW) avec curseur vertical
 * synchronisé avec la carte : clic/glissement sur le graphique -> index sélectionné.
 */
@Composable
fun TripChart(
    points: List<TripPoint>,
    selectedIndex: Int?,
    onPointSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return

    val speedEntries = remember(points) {
        points.mapIndexed { index, point -> FloatEntry(index.toFloat(), point.speedKmh.toFloat()) }
    }
    val powerEntries = remember(points) {
        points.mapIndexed { index, point ->
            FloatEntry(index.toFloat(), (point.powerKw ?: 0.0).toFloat())
        }
    }
    val model = remember(speedEntries, powerEntries) {
        entryModelOf(speedEntries, powerEntries)
    }

    Box(modifier = modifier.fillMaxWidth().height(220.dp)) {
        Chart(
            chart = lineChart(),
            model = model,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(points.size) {
                    detectTapGestures { offset ->
                        val index = ((offset.x / size.width.coerceAtLeast(1)) *
                            (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                        onPointSelected(index)
                    }
                }
                .pointerInput(points.size) {
                    detectDragGestures { change, _ ->
                        val index = ((change.position.x / size.width.coerceAtLeast(1)) *
                            (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                        onPointSelected(index)
                    }
                },
        ) {
            val index = selectedIndex
            if (index != null && index in points.indices && points.size > 1) {
                val x = size.width * index / (points.size - 1).toFloat()
                drawLine(
                    color = Color(0xFFC62828),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 4f,
                )
            }
        }
    }
}
