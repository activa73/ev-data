package com.activa73.evdata.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

/** Dialogue d'édition de l'étiquette conducteur d'un trajet ou d'une recharge. */
@Composable
fun DriverLabelEditDialog(
    current: String?,
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit,
) {
    var value by remember(current) { mutableStateOf(current.orEmpty()) }
    val normalized = value.trim().takeIf { it.isNotEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Conducteur") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Étiquette conducteur pour cette entrée.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { if (it.length <= 30) value = it },
                    label = { Text("Prénom ou libellé") },
                    singleLine = true,
                )
                if (current != null) {
                    TextButton(onClick = { onConfirm(null) }) {
                        Text("Effacer l'étiquette")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(normalized) }) {
                Text("Valider")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}
