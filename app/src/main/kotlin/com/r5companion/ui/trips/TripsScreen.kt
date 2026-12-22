package com.r5companion.ui.trips

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.ui.common.formatFrenchDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripsScreen(
    onBack: () -> Unit,
    onTripClick: (String) -> Unit,
    viewModel: TripsViewModel = hiltViewModel(),
) {
    val trips by viewModel.tripItems.collectAsStateWithLifecycle()
    var deleteCandidateId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Journal des trajets") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Retour") } },
            )
        },
    ) { padding ->
        if (trips.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Aucun trajet enregistré pour le moment.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(trips, key = { it.trip.summary.id }) { item ->
                    TripRow(
                        item = item,
                        showDelete = deleteCandidateId == item.trip.summary.id,
                        onClick = {
                            if (deleteCandidateId != null) {
                                deleteCandidateId = null
                            } else {
                                onTripClick(item.trip.summary.id)
                            }
                        },
                        onLongClick = { deleteCandidateId = item.trip.summary.id },
                        onDeleteClick = {
                            deleteCandidateId = null
                            viewModel.deleteTrip(item.trip.summary.id)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TripRow(
    item: TripItem,
    showDelete: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val trip = item.trip
    Card(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(end = if (showDelete) 28.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = formatFrenchDateTime(trip.summary.startTime),
                    style = MaterialTheme.typography.titleMedium,
                )
                AddressLine(address = item.startAddress, checkered = false)
                AddressLine(address = item.endAddress, checkered = true)
                Text(
                    text = "Catégorie : ${trip.summary.category} · synchronisé : ${trip.summary.isSynced}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricItem(
                        icon = { MetricIcon(MetricKind.DISTANCE) },
                        value = "%.1f km".format(trip.metrics.distanceKm),
                        modifier = Modifier.weight(1f),
                    )
                    MetricItem(
                        icon = { MetricIcon(MetricKind.DURATION) },
                        value = "%d s".format(trip.metrics.durationSec),
                        modifier = Modifier.weight(1f),
                    )
                    MetricItem(
                        icon = { MetricIcon(MetricKind.CONSUMPTION) },
                        value = trip.metrics.consumptionKwh100Km
                            ?.let { "%.1f kWh/100 km".format(it) } ?: "—",
                        modifier = Modifier.weight(1.5f),
                    )
                }
            }
            if (showDelete) {
                TextButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(32.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(
                        "✕",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddressLine(address: String, checkered: Boolean) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FlagIcon(
            checkered = checkered,
            color = if (checkered) color else Color(0xFF2E9E4F),
        )
        Text(
            text = address,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FlagIcon(checkered: Boolean, color: Color) {
    Canvas(
        modifier = Modifier
            .size(16.dp)
            .semantics { contentDescription = if (checkered) "Arrivée" else "Départ" },
    ) {
        val stroke = 1.6.dp.toPx()
        val poleX = 3.dp.toPx()
        drawLine(
            color = if (checkered) Color(0xFFB0B0B0) else color,
            start = Offset(poleX, 1.dp.toPx()),
            end = Offset(poleX, size.height - 1.dp.toPx()),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        if (checkered) {
            val left = 4.dp.toPx()
            val top = 2.dp.toPx()
            val width = size.width - left - 1.dp.toPx()
            val height = 8.dp.toPx()
            val cols = 3
            val rows = 2
            val cellW = width / cols
            val cellH = height / rows
            for (row in 0 until rows) {
                for (col in 0 until cols) {
                    drawRect(
                        color = if ((row + col) % 2 == 0) Color.White else Color(0xFF5A5A5A),
                        topLeft = Offset(left + col * cellW, top + row * cellH),
                        size = androidx.compose.ui.geometry.Size(cellW, cellH),
                    )
                }
            }
        } else {
            val path = Path().apply {
                moveTo(4.dp.toPx(), 2.dp.toPx())
                lineTo(size.width - 1.dp.toPx(), 5.dp.toPx())
                lineTo(4.dp.toPx(), 9.dp.toPx())
                close()
            }
            drawPath(path = path, color = color)
        }
    }
}

private enum class MetricKind { DISTANCE, DURATION, CONSUMPTION }

@Composable
private fun MetricItem(
    icon: @Composable () -> Unit,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon()
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MetricIcon(kind: MetricKind) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val description = when (kind) {
        MetricKind.DISTANCE -> "Distance"
        MetricKind.DURATION -> "Durée"
        MetricKind.CONSUMPTION -> "Consommation"
    }
    Canvas(
        modifier = Modifier
            .size(16.dp)
            .semantics { contentDescription = description },
    ) {
        val stroke = 1.6.dp.toPx()
        when (kind) {
            MetricKind.DISTANCE -> {
                val path = Path().apply {
                    moveTo(3.dp.toPx(), 13.dp.toPx())
                    cubicTo(
                        3.dp.toPx(),
                        7.dp.toPx(),
                        13.dp.toPx(),
                        9.dp.toPx(),
                        13.dp.toPx(),
                        3.dp.toPx(),
                    )
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(3.dp.toPx(), 13.dp.toPx()))
                drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(13.dp.toPx(), 3.dp.toPx()))
            }
            MetricKind.DURATION -> {
                val center = Offset(8.dp.toPx(), 8.dp.toPx())
                drawCircle(
                    color = color,
                    radius = 6.dp.toPx(),
                    center = center,
                    style = Stroke(width = stroke),
                )
                drawLine(
                    color = color,
                    start = center,
                    end = Offset(8.dp.toPx(), 4.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = center,
                    end = Offset(11.dp.toPx(), 8.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            MetricKind.CONSUMPTION -> {
                val bolt = Path().apply {
                    moveTo(9.dp.toPx(), 1.dp.toPx())
                    lineTo(3.dp.toPx(), 9.dp.toPx())
                    lineTo(7.dp.toPx(), 9.dp.toPx())
                    lineTo(6.dp.toPx(), 15.dp.toPx())
                    lineTo(13.dp.toPx(), 6.dp.toPx())
                    lineTo(9.dp.toPx(), 6.dp.toPx())
                    close()
                }
                drawPath(path = bolt, color = color)
            }
        }
    }
}
