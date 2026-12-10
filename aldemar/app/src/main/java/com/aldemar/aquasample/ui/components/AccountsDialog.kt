package com.aldemar.aquasample.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aldemar.aquasample.AquaSampleApp
import com.aldemar.aquasample.data.model.UserRole
import com.aldemar.aquasample.ui.viewmodel.AccountsViewModel

/** Gestión de cuentas (solo Administrador): crear cuentas, cambiar su rol y activarlas o desactivarlas. */
@Composable
fun AccountsDialog(onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as AquaSampleApp
    val viewModel: AccountsViewModel = viewModel(key = "accounts", factory = viewModelFactory {
        initializer { AccountsViewModel { app.backendApi() } }
    })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gestión de cuentas") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Nueva cuenta o cambio de rol", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = state.email,
                    onValueChange = viewModel::updateEmail,
                    label = { Text("Correo") },
                    isError = "email" in state.fieldErrors,
                    supportingText = state.fieldErrors["email"]?.let { error -> { Text(error) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.displayName,
                    onValueChange = viewModel::updateName,
                    label = { Text("Nombre (opcional)") },
                    isError = "name" in state.fieldErrors,
                    supportingText = state.fieldErrors["name"]?.let { error -> { Text(error) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                RoleSelector(state.role, viewModel::updateRole)
                Button(onClick = viewModel::saveForm, enabled = !state.isSaving, modifier = Modifier.fillMaxWidth()) {
                    Text("Guardar cuenta")
                }
                state.infoMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                if (state.isLoading) CircularProgressIndicator()
                state.accounts.forEach { account ->
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(account.email, fontWeight = FontWeight.SemiBold)
                        account.displayName?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RoleSelector(UserRole.fromName(account.role)) { viewModel.changeRole(account, it) }
                            Spacer(Modifier.weight(1f))
                            Text(if (account.active) "Activa" else "Inactiva", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = account.active,
                                enabled = !state.isSaving,
                                onCheckedChange = { viewModel.setActive(account, it) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

@Composable
private fun RoleSelector(selected: UserRole, onSelect: (UserRole) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("Rol: ${selected.shortLabel} ▾") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            UserRole.entries.forEach { role ->
                DropdownMenuItem(text = { Text(role.label) }, onClick = {
                    open = false
                    onSelect(role)
                })
            }
        }
    }
}
