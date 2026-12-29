package com.activa73.evdata.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.activa73.evdata.ui.common.SyncStatusDot
import com.activa73.evdata.ui.common.formatFrenchDateTime
import com.activa73.evdata.ui.trips.TripHighlights
import com.activa73.evdata.ui.trips.TripItem

@Composable
internal fun LastTripCard(
    lastTrip: TripItem?,
    onClick: (() -> Unit)? = null,
    onSyncClick: (() -> Unit)? = null,
    isSyncing: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Dernier trajet", style = MaterialTheme.typography.titleMedium)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
                ),
        ) {
            if (lastTrip == null) {
                Text(
                    text = "Aucun trajet enregistré.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                val summary = lastTrip.trip.summary
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = formatFrenchDateTime(summary.startTime) +
                                if (summary.endTime == null) " · en cours" else "",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        TripHighlights(item = lastTrip)
                    }
                    SyncStatusDot(
                        isSynced = summary.isSynced,
                        onSyncClick = onSyncClick,
                        isSyncing = isSyncing,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp),
                    )
                }
            }
        }
    }
}
