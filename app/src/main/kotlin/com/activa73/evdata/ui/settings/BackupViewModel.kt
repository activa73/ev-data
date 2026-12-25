package com.activa73.evdata.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.BackupOverview
import com.activa73.evdata.domain.model.RestoreMode
import com.activa73.evdata.domain.model.RestoreResult
import com.activa73.evdata.domain.repository.BackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject

data class PendingBackupImport(
    val fileName: String?,
    val overview: BackupOverview,
    val json: String,
)

data class BackupUiState(
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val pendingImport: PendingBackupImport? = null,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupRepository: BackupRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    fun exportToUri(uri: Uri) {
        if (_uiState.value.busy) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, message = null, isError = false) }
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val export = backupRepository.exportBackup()
                    val stream = appContext.contentResolver.openOutputStream(uri)
                        ?: error("Impossible d'ouvrir le fichier de destination")
                    stream.use { output ->
                        output.write(export.json.toByteArray(Charsets.UTF_8))
                    }
                    export
                }
            }
            _uiState.update { current ->
                result.fold(
                    onSuccess = { export ->
                        current.copy(
                            busy = false,
                            message = "Sauvegarde exportée : ${export.overview.countsSummary()}.",
                            isError = false,
                        )
                    },
                    onFailure = { error ->
                        current.copy(
                            busy = false,
                            message = "Export impossible : ${error.userMessage()}",
                            isError = true,
                        )
                    },
                )
            }
        }
    }

    fun prepareImport(uri: Uri) {
        if (_uiState.value.busy) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, message = null, isError = false) }
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val json = readBackupText(uri)
                    val overview = backupRepository.inspectBackup(json)
                    PendingBackupImport(
                        fileName = uri.lastPathSegment?.substringAfterLast('/'),
                        overview = overview,
                        json = json,
                    )
                }
            }
            _uiState.update { current ->
                result.fold(
                    onSuccess = { pending ->
                        current.copy(
                            busy = false,
                            pendingImport = pending,
                            message = null,
                            isError = false,
                        )
                    },
                    onFailure = { error ->
                        current.copy(
                            busy = false,
                            message = "Import impossible : ${error.userMessage()}",
                            isError = true,
                        )
                    },
                )
            }
        }
    }

    fun confirmImport(mode: RestoreMode) {
        val pending = _uiState.value.pendingImport ?: return
        if (_uiState.value.busy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(busy = true, pendingImport = null, message = null, isError = false)
            }
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    backupRepository.restoreBackup(pending.json, mode)
                }
            }
            result.onSuccess { SyncScheduling.requestImmediate(appContext) }
            _uiState.update { current ->
                result.fold(
                    onSuccess = { restored ->
                        current.copy(
                            busy = false,
                            message = restoreMessage(mode, restored),
                            isError = false,
                        )
                    },
                    onFailure = { error ->
                        current.copy(
                            busy = false,
                            message = "Restauration impossible : ${error.userMessage()}",
                            isError = true,
                        )
                    },
                )
            }
        }
    }

    fun cancelImport() {
        _uiState.update { it.copy(pendingImport = null) }
    }

    private fun readBackupText(uri: Uri): String {
        val input = appContext.contentResolver.openInputStream(uri)
            ?: error("Impossible d'ouvrir le fichier sélectionné")
        val bytes = input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_BACKUP_BYTES) {
                    error("Fichier trop volumineux (maximum 50 Mo)")
                }
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
        return bytes.toString(Charsets.UTF_8)
    }

    private fun restoreMessage(mode: RestoreMode, result: RestoreResult): String {
        val modeLabel = if (mode == RestoreMode.MERGE) "fusion" else "remplacement"
        val parts = buildList {
            if (mode == RestoreMode.MERGE) {
                add("${result.tripsAdded} trajets ajoutés")
                add("${result.tripsUpdated} mis à jour")
                if (result.tripsSkipped > 0) add("${result.tripsSkipped} ignorés")
                add("${result.chargesAdded} recharges ajoutées")
                if (result.chargesUpdated > 0) add("${result.chargesUpdated} mises à jour")
                if (result.chargesSkipped > 0) add("${result.chargesSkipped} ignorées")
            } else {
                add("${result.tripsAdded} trajets restaurés")
                add("${result.chargesAdded} recharges restaurées")
            }
            add("${result.pointsRestored} points GPS")
            if (result.chargeSamplesRestored > 0) {
                add("${result.chargeSamplesRestored} points de charge")
            }
            if (result.settingsRestored) add("réglages restaurés")
        }
        return "Sauvegarde restaurée ($modeLabel) : ${parts.joinToString(", ")}."
    }

    private fun BackupOverview.countsSummary(): String =
        "$tripCount trajets, $chargeCount recharges, $pointCount points GPS, " +
            "$chargeSampleCount points de charge"

    private fun Throwable.userMessage(): String =
        message?.takeIf { it.isNotBlank() } ?: "erreur inconnue"

    private companion object {
        const val MAX_BACKUP_BYTES = 50 * 1024 * 1024
    }
}
