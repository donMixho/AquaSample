package com.aldemar.aquasample.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aldemar.aquasample.data.model.UserRole

/**
 * Control de Permisos por Rol (solo ADMIN). Muestra qué permite cada rol (UserRole).
 * Para cambiar lo que puede hacer una persona se le asigna otro rol en "Gestión de cuentas".
 */
@Composable
fun RolePermissionsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Control de Permisos por Rol") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text("Para cambiar los permisos de una persona, asígnale otro rol en Gestión de cuentas.",
                        style = MaterialTheme.typography.bodySmall)
                }
                items(UserRole.entries) { role ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(8.dp)) {
                            Text(role.label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            UserRole.permissionsOf(role).forEach { (name, granted) ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(name, style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = granted, enabled = false, onCheckedChange = null)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
