package com.r5companion.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.domain.model.ElectricityTariffType
import com.r5companion.domain.model.HcTimeRange
import com.r5companion.domain.model.InterfaceColor
import com.r5companion.domain.model.UserSettings
import com.r5companion.ui.theme.interfaceColorSwatch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAdvanced: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val renaultCredentials by viewModel.renaultCredentials.collectAsStateWithLifecycle()
    val renaultMessage by viewModel.renaultMessage.collectAsStateWithLifecycle()

    var renaultEmail by remember(renaultCredentials.email) { mutableStateOf(renaultCredentials.email) }
    var renaultPassword by remember(renaultCredentials.password) { mutableStateOf(renaultCredentials.password) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Réglages") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Retour") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InterfaceColorCard(
                selected = settings?.interfaceColor ?: InterfaceColor.DEFAULT,
                onSelect = viewModel::selectInterfaceColor,
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Compte My Renault", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = renaultEmail,
                        onValueChange = { renaultEmail = it },
                        label = { Text("Email My Renault") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = renaultPassword,
                        onValueChange = { renaultPassword = it },
                        label = { Text("Mot de passe") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            viewModel.saveRenaultCredentials(
                                email = renaultEmail,
                                password = renaultPassword,
                                gigyaApiKey = renaultCredentials.gigyaApiKey,
                                kamereonApiKey = renaultCredentials.kamereonApiKey,
                                country = renaultCredentials.country,
                                gigyaUrl = renaultCredentials.gigyaUrl,
                                kamereonUrl = renaultCredentials.kamereonUrl,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enregistrer les identifiants")
                    }
                    Button(
                        onClick = { viewModel.testRenaultConnection() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Tester la connexion")
                    }
                    TextButton(
                        onClick = { viewModel.clearRenaultCredentials() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Effacer les identifiants Renault")
                    }
                    renaultMessage?.let { message ->
                        val centered = message == "Connexion réussie"
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                            modifier = if (centered) Modifier.fillMaxWidth() else Modifier,
                        )
                    }
                }
            }

            ElectricityTariffCard(
                settings = settings,
                onSave = viewModel::saveElectricityTariff,
            )

            ThermalComparisonCard(
                settings = settings,
                onSave = viewModel::saveThermalComparison,
            )

            Button(
                onClick = onOpenAdvanced,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Avancé")
            }
        }
    }
}

@Composable
private fun ElectricityTariffCard(
    settings: UserSettings?,
    onSave: (ElectricityTariffType, Double, Double, Double, List<HcTimeRange>) -> Unit,
) {
    var type by remember(settings?.tariffType) {
        mutableStateOf(settings?.tariffType ?: ElectricityTariffType.HP_HC)
    }
    var standardRate by remember(settings?.tariffStandardEurPerKwh) {
        mutableStateOf(formatTariffRate(settings?.tariffStandardEurPerKwh ?: 0.27))
    }
    var hcRate by remember(settings?.tariffHcEurPerKwh) {
        mutableStateOf(formatTariffRate(settings?.tariffHcEurPerKwh ?: 0.20))
    }
    var hpRate by remember(settings?.tariffHpEurPerKwh) {
        mutableStateOf(formatTariffRate(settings?.tariffHpEurPerKwh ?: 0.27))
    }
    val savedRanges = settings?.hcRanges ?: listOf(HcTimeRange.DEFAULT_NIGHT)
    var hc1Start by remember(settings?.hcRanges) {
        mutableStateOf(HcTimeRange.formatTime(savedRanges.getOrNull(0)?.startMinute ?: HcTimeRange.DEFAULT_NIGHT.startMinute))
    }
    var hc1End by remember(settings?.hcRanges) {
        mutableStateOf(HcTimeRange.formatTime(savedRanges.getOrNull(0)?.endMinute ?: HcTimeRange.DEFAULT_NIGHT.endMinute))
    }
    var secondRangeEnabled by remember(settings?.hcRanges) {
        mutableStateOf(savedRanges.size > 1)
    }
    var hc2Start by remember(settings?.hcRanges) {
        mutableStateOf(HcTimeRange.formatTime(savedRanges.getOrNull(1)?.startMinute ?: HcTimeRange.DEFAULT_MIDDAY.startMinute))
    }
    var hc2End by remember(settings?.hcRanges) {
        mutableStateOf(HcTimeRange.formatTime(savedRanges.getOrNull(1)?.endMinute ?: HcTimeRange.DEFAULT_MIDDAY.endMinute))
    }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        settings,
        type,
        standardRate,
        hcRate,
        hpRate,
        hc1Start,
        hc1End,
        secondRangeEnabled,
        hc2Start,
        hc2End,
    ) {
        if (settings == null) return@LaunchedEffect
        val parsedStandard = parseTariffRate(standardRate)
        val parsedHc = parseTariffRate(hcRate)
        val parsedHp = parseTariffRate(hpRate)
        val ranges = mutableListOf<HcTimeRange>()
        var validationError: String? = null

        if (type == ElectricityTariffType.STANDARD) {
            if (parsedStandard == null) {
                validationError = "Tarif invalide."
            }
        } else {
            if (parsedHc == null || parsedHp == null) {
                validationError = "Tarifs invalides."
            } else {
                val start1 = HcTimeRange.parseTime(hc1Start)
                val end1 = HcTimeRange.parseTime(hc1End)
                when {
                    start1 == null || end1 == null ->
                        validationError = "Plage HC 1 invalide (format HH:mm)."
                    start1 == end1 ->
                        validationError = "Début et fin de la plage HC 1 identiques."
                    else -> ranges.add(HcTimeRange(start1, end1))
                }
                if (validationError == null && secondRangeEnabled) {
                    val start2 = HcTimeRange.parseTime(hc2Start)
                    val end2 = HcTimeRange.parseTime(hc2End)
                    when {
                        start2 == null || end2 == null ->
                            validationError = "Plage HC 2 invalide (format HH:mm)."
                        start2 == end2 ->
                            validationError = "Début et fin de la plage HC 2 identiques."
                        else -> ranges.add(HcTimeRange(start2, end2))
                    }
                }
            }
        }

        error = validationError
        if (validationError != null) return@LaunchedEffect

        val rangesToSave = if (type == ElectricityTariffType.HP_HC) {
            ranges
        } else {
            settings.hcRanges
        }
        val standardValue = parsedStandard ?: settings.tariffStandardEurPerKwh
        val hcValue = parsedHc ?: settings.tariffHcEurPerKwh
        val hpValue = parsedHp ?: settings.tariffHpEurPerKwh
        if (settings.tariffType != type ||
            settings.tariffStandardEurPerKwh != standardValue ||
            settings.tariffHcEurPerKwh != hcValue ||
            settings.tariffHpEurPerKwh != hpValue ||
            settings.hcRanges != rangesToSave
        ) {
            onSave(type, standardValue, hcValue, hpValue, rangesToSave)
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Tarifs électricité", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = type == ElectricityTariffType.STANDARD,
                    onClick = { type = ElectricityTariffType.STANDARD },
                    label = { Text("Standard") },
                )
                FilterChip(
                    selected = type == ElectricityTariffType.HP_HC,
                    onClick = { type = ElectricityTariffType.HP_HC },
                    label = { Text("HP / HC") },
                )
            }
            if (type == ElectricityTariffType.STANDARD) {
                OutlinedTextField(
                    value = standardRate,
                    onValueChange = { standardRate = it },
                    label = { Text("Tarif (€/kWh)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = hcRate,
                        onValueChange = { hcRate = it },
                        label = { Text("Tarif HC (€/kWh)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = hpRate,
                        onValueChange = { hpRate = it },
                        label = { Text("Tarif HP (€/kWh)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "HC 1",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.width(32.dp),
                    )
                    OutlinedTextField(
                        value = hc1Start,
                        onValueChange = { hc1Start = it },
                        label = { Text("Début") },
                        placeholder = { Text("22:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = hc1End,
                        onValueChange = { hc1End = it },
                        label = { Text("Fin") },
                        placeholder = { Text("06:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                FilterChip(
                    selected = secondRangeEnabled,
                    onClick = { secondRangeEnabled = !secondRangeEnabled },
                    label = { Text("Ajouter une 2e plage HC") },
                )
                if (secondRangeEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "HC 2",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(32.dp),
                        )
                        OutlinedTextField(
                            value = hc2Start,
                            onValueChange = { hc2Start = it },
                            label = { Text("Début") },
                            placeholder = { Text("12:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = hc2End,
                            onValueChange = { hc2End = it },
                            label = { Text("Fin") },
                            placeholder = { Text("14:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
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

@Composable
private fun ThermalComparisonCard(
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

private fun parseTariffRate(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

private fun formatTariffRate(value: Double): String =
    String.format(Locale.FRENCH, "%.2f", value)

@Composable
private fun InterfaceColorCard(
    selected: InterfaceColor,
    onSelect: (InterfaceColor) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Couleur de l'interface", style = MaterialTheme.typography.titleMedium)
            Text(
                "Coloris disponibles sur la Renault 5 E-Tech electric.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                InterfaceColor.entries.forEach { color ->
                    val isSelected = color == selected
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(color) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = CircleShape,
                                )
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(interfaceColorSwatch(color)),
                        )
                        Text(
                            text = color.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 11.sp,
                            ),
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            minLines = 2,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}
