package com.activa73.evdata.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.model.UserSettings

@Composable
internal fun ThermalComparisonCard(
    settings: UserSettings?,
    onSave: (Double, Double) -> Unit,
) {
    var consumption by remember(settings?.thermalConsumptionL100) {
        mutableStateOf(formatTariffRate(settings?.thermalConsumptionL100 ?: 6.0))
    }
    var fuelPrice by remember(settings?.thermalFuelEurPerL) {
        mutableStateOf(formatTariffRate(settings?.thermalFuelEurPerL ?: 1.80))
    }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(settings, consumption, fuelPrice) {
        if (settings == null) return@LaunchedEffect
        val parsedConsumption = parseTariffRate(consumption)?.takeIf { it > 0.0 }
        val parsedFuelPrice = parseTariffRate(fuelPrice)?.takeIf { it > 0.0 }
        if (parsedConsumption == null || parsedFuelPrice == null) {
            error = "Valeurs invalides."
            return@LaunchedEffect
        }
        error = null
        if (settings.thermalConsumptionL100 != parsedConsumption ||
            settings.thermalFuelEurPerL != parsedFuelPrice
        ) {
            onSave(parsedConsumption, parsedFuelPrice)
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Comparaison thermique", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = consumption,
                    onValueChange = { consumption = it },
                    label = { Text("Conso (L/100 km)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = fuelPrice,
                    onValueChange = { fuelPrice = it },
                    label = { Text("Essence (€/L)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            error?.let { validationError ->
                Text(
                    validationError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
