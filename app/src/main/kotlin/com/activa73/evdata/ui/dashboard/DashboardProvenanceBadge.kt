package com.activa73.evdata.ui.dashboard

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.model.TelemetrySource

/** Badge de provenance de la télémétrie affichée (OBD2, Kamereon, Mock, MQTT). */
@Composable
internal fun TelemetryProvenanceBadge(
    source: TelemetrySource,
    modifier: Modifier = Modifier,
) {
    val containerColor = when (source) {
        TelemetrySource.OBD -> MaterialTheme.colorScheme.primaryContainer
        TelemetrySource.KAMEREON -> MaterialTheme.colorScheme.secondaryContainer
        TelemetrySource.MOCK -> MaterialTheme.colorScheme.tertiaryContainer
        TelemetrySource.MQTT -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when (source) {
        TelemetrySource.OBD -> MaterialTheme.colorScheme.onPrimaryContainer
        TelemetrySource.KAMEREON -> MaterialTheme.colorScheme.onSecondaryContainer
        TelemetrySource.MOCK -> MaterialTheme.colorScheme.onTertiaryContainer
        TelemetrySource.MQTT -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = telemetrySourceLabel(source),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
