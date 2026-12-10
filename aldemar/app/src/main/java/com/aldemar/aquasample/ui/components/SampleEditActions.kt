package com.aldemar.aquasample.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aldemar.aquasample.data.model.SampleStatus
import com.aldemar.aquasample.data.model.UserRole
import com.aldemar.aquasample.ui.viewmodel.ReviewUiState
import com.aldemar.aquasample.ui.viewmodel.SupervisorReviewViewModel

/**
 * Edición de una muestra según el rol:
 * - Operador: completa y envía un borrador, o corrige y reenvía una muestra observada.
 * - Supervisor/Administrador: corrige conteo y observaciones y puede eliminar la muestra.
 * Las reglas de validación viven en el ViewModel; aquí solo se muestran los mensajes por campo.
 */
@Composable
fun SampleEditActions(
    state: ReviewUiState,
    viewModel: SupervisorReviewViewModel,
    userName: String,
    role: UserRole,
    onFinished: () -> Unit
) {
    val sample = state.sample ?: return
    val canSubmit = role.canCreateSamples && SupervisorReviewViewModel.nextStatusOnSubmit(sample.reviewStatus) != null
    if (!role.canReview && !canSubmit) return
    var confirmDelete by remember { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = when {
                    role.canReview -> "Corregir muestra"
                    sample.reviewStatus == SampleStatus.BORRADOR -> "Completar y enviar borrador"
                    else -> "Corregir y reenviar"
                },
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.countDraft ?: sample.manualCount.toString(),
                onValueChange = viewModel::updateCorrectionCount,
                label = { Text("Conteo") },
                isError = state.countError != null,
                supportingText = state.countError?.let { error -> { Text(error) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                enabled = !state.isSaving,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.observationsDraft ?: sample.observations,
                onValueChange = viewModel::updateCorrectionObservations,
                label = { Text("Observaciones") },
                isError = state.observationsError != null,
                supportingText = state.observationsError?.let { error -> { Text(error) } },
                enabled = !state.isSaving,
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            state.infoMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            if (canSubmit) {
                Button(
                    onClick = { viewModel.submitForReview(role, onFinished) },
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (sample.reviewStatus == SampleStatus.BORRADOR) "Enviar a revisión" else "Reenviar corregida")
                }
            }
            if (role.canReview) {
                Button(
                    onClick = { viewModel.saveCorrection(userName, role) },
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Guardar corrección") }
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Eliminar muestra", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminar ${sample.code}") },
            text = { Text("Se eliminará la muestra y su fotografía. No se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.deleteSample(role, onFinished)
                }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } }
        )
    }
}
