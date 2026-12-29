package com.activa73.evdata.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.ui.charges.ChargeIcon
import com.activa73.evdata.ui.charges.ChargeIconKind
import com.activa73.evdata.ui.charges.ChargeItem
import com.activa73.evdata.ui.common.SyncStatusDot
import com.activa73.evdata.ui.common.formatFrenchDateTime
import com.activa73.evdata.ui.common.socTransitionText

@Composable
internal fun LastChargeCard(
    lastCharge: ChargeItem?,
    targetSocPct: Int? = null,
    onClick: (() -> Unit)? = null,
    onSyncClick: (() -> Unit)? = null,
    isSyncing: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Dernière recharge", style = MaterialTheme.typography.titleMedium)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
                ),
        ) {
            if (lastCharge == null) {
                Text(
                    text = "Aucune recharge enregistrée.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                val charge = lastCharge.charge
                LastChargeContent(
                    charge = charge,
                    address = lastCharge.address,
                    targetSocPct = targetSocPct,
                    onSyncClick = onSyncClick,
                    isSyncing = isSyncing,
                )
            }
        }
    }
}

@Composable
private fun LastChargeContent(
    charge: Charge,
    address: String,
    targetSocPct: Int?,
    onSyncClick: (() -> Unit)? = null,
    isSyncing: Boolean = false,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = formatFrenchDateTime(charge.startTime) +
                    if (charge.endTime == null) " · en cours" else "",
                style = MaterialTheme.typography.titleMedium,
            )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ChargeIcon(ChargeIconKind.LOCATION, color = muted, description = "Adresse")
            Text(
                text = address,
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val category = charge.locationName?.takeIf { it.isNotBlank() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ChargeIcon(ChargeIconKind.CATEGORY, color = muted, description = "Catégorie")
            Text(
                text = category ?: "Non catégorisée",
                style = MaterialTheme.typography.bodySmall,
                color = if (category == null) muted else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val provisionalTarget = if (charge.endTime == null) targetSocPct else null
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LastChargeMetric(
                icon = { ChargeIcon(ChargeIconKind.BATTERY, muted, "Batterie") },
                value = socTransitionText(
                    startPct = charge.startBatteryPct,
                    endPct = charge.endBatteryPct,
                    provisionalEndPct = provisionalTarget,
                ),
                modifier = Modifier.weight(1.45f),
            )
            LastChargeMetric(
                icon = { ChargeIcon(ChargeIconKind.ENERGY, muted, "Énergie") },
                value = AnnotatedString(
                    charge.energyAddedKwh?.let { "%.1f kWh".format(it) } ?: "—",
                ),
                modifier = Modifier.weight(1f),
            )
            LastChargeMetric(
                icon = { ChargeIcon(ChargeIconKind.POWER, muted, "Puissance moyenne") },
                value = AnnotatedString(
                    charge.avgPowerKw?.let { "%.1f kW".format(it) } ?: "—",
                ),
                modifier = Modifier.weight(0.85f),
            )
            Row(
                modifier = Modifier.weight(1.05f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "€",
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                )
                Text(
                    text = charge.costEur?.let { "%.2f €".format(it) } ?: "—",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            }
        }
        SyncStatusDot(
            isSynced = charge.isSynced,
            onSyncClick = onSyncClick,
            isSyncing = isSyncing,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp),
        )
    }
}

@Composable
private fun LastChargeMetric(
    icon: @Composable () -> Unit,
    value: AnnotatedString,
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
