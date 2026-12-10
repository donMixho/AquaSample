package com.aldemar.aquasample.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aldemar.aquasample.AquaSampleApp
import com.aldemar.aquasample.data.model.UserRole
import com.aldemar.aquasample.ui.viewmodel.AuthUiState
import com.aldemar.aquasample.worker.SyncScheduler
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Perfil de la sesión y, con cuenta real, dirección del backend. */
@Composable
fun ProfileDialog(auth: AuthUiState, onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as AquaSampleApp
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { url = app.settings.backendUrl() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mi perfil") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(auth.currentUserName, fontWeight = FontWeight.Bold)
                Text(auth.userEmail ?: "Sesión de demostración (sin correo)")
                Text("Rol: ${auth.currentRole.label}")
                Spacer(Modifier.height(8.dp))
                UserRole.permissionsOf(auth.currentRole).forEach { (name, granted) ->
                    Text("${if (granted) "✔" else "✘"} $name", style = MaterialTheme.typography.bodySmall)
                }
                if (!auth.isDemo) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it; urlError = null },
                        label = { Text("URL del backend") },
                        isError = urlError != null,
                        supportingText = urlError?.let { error -> { Text(error) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (auth.isDemo) onDismiss()
                else if (url.trim().toHttpUrlOrNull() == null) urlError = "Usa una URL como http://127.0.0.1:8080/api/"
                else scope.launch {
                    app.settings.setBackendUrl(url)
                    SyncScheduler.syncNow(app)
                    onDismiss()
                }
            }) { Text(if (auth.isDemo) "Cerrar" else "Guardar") }
        },
        dismissButton = { if (!auth.isDemo) TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
