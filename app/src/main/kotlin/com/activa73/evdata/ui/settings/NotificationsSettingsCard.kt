package com.activa73.evdata.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.model.UserSettings
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun NotificationsSettingsCard(
    settings: UserSettings?,
    locationMessage: String?,
    homeLocationCandidates: List<HomeLocationCandidate>,
    onSave: (
        notifyChargeComplete: Boolean,
        notifyLowBattery: Boolean,
        lowBatteryThresholdPct: Int,
        notifyPlugReminder: Boolean,
        plugReminderHour: Int,
        plugReminderMinute: Int,
    ) -> Unit,
    onUseVehicleLocation: () -> Unit,
    onClearHomeLocation: () -> Unit,
    onUseHomeCandidate: (HomeLocationCandidate) -> Unit,
    onSaveMapLocation: (Double, Double) -> Unit,
) {
    var showMapPicker by remember { mutableStateOf(false) }
    var candidatesExpanded by remember { mutableStateOf(false) }
    var notifyChargeComplete by remember(settings?.notifyChargeComplete) {
        mutableStateOf(settings?.notifyChargeComplete ?: true)
    }
    var notifyLowBattery by remember(settings?.notifyLowBattery) {
        mutableStateOf(settings?.notifyLowBattery ?: true)
    }
    var thresholdText by remember(settings?.lowBatteryThresholdPct) {
        mutableStateOf((settings?.lowBatteryThresholdPct ?: 20).toString())
    }
    var notifyPlugReminder by remember(settings?.notifyPlugReminder) {
        mutableStateOf(settings?.notifyPlugReminder ?: true)
    }
    var reminderHourText by remember(settings?.plugReminderHour) {
        mutableStateOf("%02d".format(settings?.plugReminderHour ?: 21))
    }
    var reminderMinuteText by remember(settings?.plugReminderMinute) {
        mutableStateOf("%02d".format(settings?.plugReminderMinute ?: 0))
    }
    var validationMessage by remember { mutableStateOf<String?>(null) }
    var hasLoaded by remember { mutableStateOf(false) }

    val homeLatitude = settings?.homeLatitude
    val homeLongitude = settings?.homeLongitude

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Notifications intelligentes", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Enregistrement automatique · contrôle de fond ~15 min.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            NotificationToggleRow(
                label = "Charge terminée / cible SOC",
                checked = notifyChargeComplete,
                onCheckedChange = { notifyChargeComplete = it },
            )
            NotificationToggleRow(
                label = "Batterie faible",
                checked = notifyLowBattery,
                onCheckedChange = { notifyLowBattery = it },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it },
                    label = { Text("Seuil %") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = reminderHourText,
                    onValueChange = { reminderHourText = it },
                    label = { Text("Heure") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = reminderMinuteText,
                    onValueChange = { reminderMinuteText = it },
                    label = { Text("Min") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            NotificationToggleRow(
                label = "Rappel branchement domicile",
                checked = notifyPlugReminder,
                onCheckedChange = { notifyPlugReminder = it },
            )

            val hasHome = homeLatitude != null && homeLongitude != null
            Text(
                text = if (hasHome) {
                    "Domicile : %.5f, %.5f".format(Locale.FRENCH, homeLatitude, homeLongitude)
                } else {
                    "Domicile non configuré : rappel inactif."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = onUseVehicleLocation,
                    modifier = Modifier.weight(1.5f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Position véhicule",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
                Button(
                    onClick = { showMapPicker = true },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Carte",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
                if (hasHome) {
                    Button(
                        onClick = onClearHomeLocation,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Effacer",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (homeLocationCandidates.isNotEmpty()) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = { candidatesExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        Text(
                            "Choisir parmi ${homeLocationCandidates.size} domicile(s) connu(s) ▾",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    DropdownMenu(
                        expanded = candidatesExpanded,
                        onDismissRequest = { candidatesExpanded = false },
                    ) {
                        homeLocationCandidates.forEach { candidate ->
                            DropdownMenuItem(
                                text = { Text(candidate.label) },
                                onClick = {
                                    candidatesExpanded = false
                                    onUseHomeCandidate(candidate)
                                },
                            )
                        }
                    }
                }
            }

            val threshold = thresholdText.trim().toIntOrNull()
            val hour = reminderHourText.trim().toIntOrNull()
            val minute = reminderMinuteText.trim().toIntOrNull()
            val valid = threshold != null && threshold in 1..100 &&
                hour != null && hour in 0..23 &&
                minute != null && minute in 0..59

            LaunchedEffect(
                notifyChargeComplete,
                notifyLowBattery,
                thresholdText,
                notifyPlugReminder,
                reminderHourText,
                reminderMinuteText,
            ) {
                if (!hasLoaded) {
                    hasLoaded = true
                    return@LaunchedEffect
                }
                delay(400)
                if (valid) {
                    validationMessage = null
                    onSave(
                        notifyChargeComplete,
                        notifyLowBattery,
                        threshold!!,
                        notifyPlugReminder,
                        hour!!,
                        minute!!,
                    )
                } else {
                    validationMessage = "Seuil (1-100 %) ou heure (HH:mm) invalide."
                }
            }

            validationMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            locationMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showMapPicker) {
        HomeLocationMapPickerDialog(
            initialLatitude = homeLatitude ?: homeLocationCandidates.firstOrNull()?.latitude,
            initialLongitude = homeLongitude ?: homeLocationCandidates.firstOrNull()?.longitude,
            onDismiss = { showMapPicker = false },
            onConfirm = { latitude, longitude ->
                showMapPicker = false
                onSaveMapLocation(latitude, longitude)
            },
        )
    }
}

@Composable
private fun NotificationToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
