package com.activa73.evdata.ui.settings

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
import androidx.compose.material3.AlertDialog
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.BuildConfig
import com.activa73.evdata.domain.model.CloudAccountState
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.RestoreMode
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.ui.theme.interfaceColorSwatch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAdvanced: () -> Unit,
    onOpenNotice: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    backupViewModel: BackupViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val renaultCredentials by viewModel.renaultCredentials.collectAsStateWithLifecycle()
    val renaultMessage by viewModel.renaultMessage.collectAsStateWithLifecycle()
    val cloudAccount by viewModel.cloudAccount.collectAsStateWithLifecycle()
    val cloudMessage by viewModel.cloudMessage.collectAsStateWithLifecycle()
    val notificationMessage by viewModel.notificationMessage.collectAsStateWithLifecycle()
    val homeLocationCandidates by viewModel.homeLocationCandidates.collectAsStateWithLifecycle()
    val backupState by backupViewModel.uiState.collectAsStateWithLifecycle()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri?.let(backupViewModel::exportToUri)
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let(backupViewModel::prepareImport)
    }

    var renaultEmail by remember(renaultCredentials.email) { mutableStateOf(renaultCredentials.email) }
    var renaultPassword by remember(renaultCredentials.password) { mutableStateOf(renaultCredentials.password) }
    var cloudEmail by remember { mutableStateOf("") }
    var cloudPassword by remember { mutableStateOf("") }
    var driverName by remember(settings?.driverName) { mutableStateOf(settings?.driverName.orEmpty()) }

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
                    Text("Espace partagé", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Un seul compte pour les deux conducteurs. Sans compte connecté, " +
                            "l'application reste utilisable localement.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    when (val account = cloudAccount) {
                        is CloudAccountState.SignedIn -> {
                            Text(
                                text = "Connecté : ${account.email}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Button(
                                onClick = viewModel::signOutCloudAccount,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Se déconnecter de ce téléphone")
                            }
                        }
                        CloudAccountState.Loading -> {
                            Text("Vérification du compte…", style = MaterialTheme.typography.bodySmall)
                        }
                        CloudAccountState.SignedOut -> {
                            OutlinedTextField(
                                value = cloudEmail,
                                onValueChange = { cloudEmail = it },
                                label = { Text("Email du compte partagé") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = cloudPassword,
                                onValueChange = { cloudPassword = it },
                                label = { Text("Mot de passe") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    viewModel.signInCloudAccount(cloudEmail, cloudPassword)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Se connecter")
                            }
                            TextButton(
                                onClick = {
                                    viewModel.signUpCloudAccount(cloudEmail, cloudPassword)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Créer le compte partagé")
                            }
                        }
                    }
                    cloudMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Conducteur de ce téléphone", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = driverName,
                        onValueChange = { driverName = it },
                        label = { Text("Prénom") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { viewModel.saveDriverName(driverName) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enregistrer le prénom")
                    }
                }
            }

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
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
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                "Enregistrer les identifiants",
                                textAlign = TextAlign.Center,
                            )
                        }
                        Button(
                            onClick = { viewModel.testRenaultConnection() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Tester la connexion", textAlign = TextAlign.Center)
                        }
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

            NotificationsSettingsCard(
                settings = settings,
                locationMessage = notificationMessage,
                homeLocationCandidates = homeLocationCandidates,
                onSave = viewModel::saveNotificationSettings,
                onUseVehicleLocation = viewModel::saveHomeLocationFromVehicle,
                onClearHomeLocation = viewModel::clearHomeLocation,
                onUseHomeCandidate = viewModel::useHomeLocationCandidate,
                onSaveMapLocation = viewModel::saveHomeLocationFromCoordinates,
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Sauvegarde & restauration", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Inclut trajets, recharges et réglages. Les identifiants Renault " +
                            "et le compte partagé ne sont pas exportés.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                exportBackupLauncher.launch(
                                    "evdata-backup-${
                                        LocalDateTime.now().format(
                                            DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"),
                                        )
                                    }.json",
                                )
                            },
                            enabled = !backupState.busy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Exporter")
                        }
                        Button(
                            onClick = { importBackupLauncher.launch(arrayOf("*/*")) },
                            enabled = !backupState.busy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Importer")
                        }
                    }
                    if (backupState.busy) {
                        Text(
                            text = "Traitement en cours…",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    backupState.message?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (backupState.isError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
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

            Button(
                onClick = onOpenNotice,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Notice")
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("À propos", style = MaterialTheme.typography.titleMedium)
                    Text("EV Data", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    backupState.pendingImport?.let { pending ->
        val overview = pending.overview
        AlertDialog(
            onDismissRequest = backupViewModel::cancelImport,
            title = { Text("Restaurer la sauvegarde") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    pending.fileName?.let { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "${overview.tripCount} trajets, ${overview.chargeCount} recharges, " +
                            "${overview.pointCount} points GPS, ${overview.placeCount} lieux, " +
                            "${overview.chargeSampleCount} points de charge",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Fusionner : ajoute ou met à jour les éléments les plus récents " +
                            "sans supprimer le reste.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Remplacer : efface les trajets, recharges et lieux locaux avant de " +
                            "restaurer (compte partagé et identifiants Renault conservés).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = { backupViewModel.confirmImport(RestoreMode.MERGE) },
                        enabled = !backupState.busy,
                    ) {
                        Text("Fusionner")
                    }
                    TextButton(
                        onClick = { backupViewModel.confirmImport(RestoreMode.REPLACE) },
                        enabled = !backupState.busy,
                    ) {
                        Text(
                            text = "Remplacer",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = backupViewModel::cancelImport) {
                    Text("Annuler")
                }
            },
        )
    }
}
