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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.domain.model.InterfaceColor
import com.r5companion.ui.theme.interfaceColorSwatch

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
