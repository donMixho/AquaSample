package com.aldemar.aquasample.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aldemar.aquasample.data.model.UserRole
import com.aldemar.aquasample.data.remote.backend.AquaSampleBackendApi
import com.aldemar.aquasample.data.remote.backend.UserAccountDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

/** Reglas del formulario de cuentas: no dependen de la interfaz. */
object AccountValidation {
    private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    fun validate(email: String, name: String): Map<String, String> = buildMap {
        val value = email.trim()
        when {
            value.isEmpty() -> put("email", "Ingresa el correo de la cuenta.")
            value.length > 120 || !EMAIL.matches(value) -> put("email", "Correo no válido (ej: nombre@aldemar.cl).")
        }
        if (name.trim().length > 100) put("name", "Máximo 100 caracteres.")
    }
}

data class AccountsUiState(
    val accounts: List<UserAccountDto> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val email: String = "",
    val displayName: String = "",
    val role: UserRole = UserRole.OPERATOR,
    val fieldErrors: Map<String, String> = emptyMap(),
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

/** Gestión de cuentas del Administrador contra /api/users del backend. */
class AccountsViewModel(private val api: suspend () -> AquaSampleBackendApi) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountsUiState())
    val uiState = _uiState.asStateFlow()

    fun load() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val list = api().users().sortedBy { it.email }
                _uiState.update { it.copy(accounts = list, isLoading = false) }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = "No se pudieron cargar las cuentas. Revisa la conexión con el backend.")
                }
            }
        }
    }

    fun updateEmail(value: String) {
        _uiState.update { it.copy(email = value.take(120), fieldErrors = it.fieldErrors - "email", infoMessage = null) }
    }
    fun updateName(value: String) {
        _uiState.update { it.copy(displayName = value.take(101), fieldErrors = it.fieldErrors - "name", infoMessage = null) }
    }
    fun updateRole(role: UserRole) { _uiState.update { it.copy(role = role, infoMessage = null) } }

    /** Crea la cuenta del formulario o, si ya existe, le cambia el rol. */
    fun saveForm() {
        val s = _uiState.value
        if (s.isSaving) return
        val errors = AccountValidation.validate(s.email, s.displayName)
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors) }
            return
        }
        val email = s.email.trim().lowercase()
        val existing = s.accounts.firstOrNull { it.email.equals(email, ignoreCase = true) }
        persist(UserAccountDto(email, s.displayName.trim().ifBlank { null }, s.role.name, existing?.active ?: true),
            clearForm = true)
    }

    fun changeRole(account: UserAccountDto, role: UserRole) = persist(account.copy(role = role.name))
    fun setActive(account: UserAccountDto, active: Boolean) = persist(account.copy(active = active))

    private fun persist(account: UserAccountDto, clearForm: Boolean = false) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            try {
                val saved = api().saveUser(account.email, account)
                _uiState.update { st ->
                    val others = st.accounts.filterNot { it.email.equals(saved.email, ignoreCase = true) }
                    val next = st.copy(accounts = (others + saved).sortedBy { it.email }, isSaving = false,
                        infoMessage = "Cuenta ${saved.email} guardada.")
                    if (clearForm) next.copy(email = "", displayName = "", role = UserRole.OPERATOR) else next
                }
            } catch (e: CancellationException) { throw e
            } catch (e: HttpException) {
                val message = if (e.code() == 400)
                    "El servidor rechazó el cambio. Un administrador no puede quitarse su propio rol."
                else "No se pudo guardar (HTTP ${e.code()})."
                _uiState.update { it.copy(isSaving = false, errorMessage = message) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, errorMessage = "No se pudo guardar. Revisa la conexión con el backend.") }
            }
        }
    }
}
