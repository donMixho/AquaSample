package com.aldemar.aquasample.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aldemar.aquasample.data.local.entity.SampleEntity
import com.aldemar.aquasample.data.model.SampleStatus
import com.aldemar.aquasample.data.model.UserRole
import com.aldemar.aquasample.data.repository.SampleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ReviewUiState(val sample: SampleEntity? = null, val supervisorComment: String = "",
    val isLoading: Boolean = true, val isSaving: Boolean = false, val isUpdated: Boolean = false,
    val errorMessage: String? = null,
    /** Borradores de la corrección; null = se muestra el valor guardado. */
    val countDraft: String? = null, val observationsDraft: String? = null,
    val countError: String? = null, val observationsError: String? = null,
    val infoMessage: String? = null)

class SupervisorReviewViewModel(private val repository: SampleRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState = _uiState.asStateFlow()
    private var loadJob: Job? = null
    private var loadedId: Long? = null
    private var commentEdited = false
    fun loadSample(sampleId: Long) {
        if (loadedId == sampleId && loadJob?.isActive == true) return
        loadJob?.cancel()
        loadedId = sampleId
        commentEdited = false
        _uiState.value = ReviewUiState()
        loadJob = viewModelScope.launch {
            try {
                repository.getSampleById(sampleId).collect { sample ->
                    _uiState.value = _uiState.value.copy(sample = sample, isLoading = false,
                        supervisorComment = if (commentEdited) _uiState.value.supervisorComment else sample?.supervisorComment.orEmpty(),
                        errorMessage = if (sample == null) "La muestra no existe." else null)
                }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "No se pudo cargar la muestra.")
            }
        }
    }
    fun updateComment(comment: String) {
        commentEdited = true
        _uiState.value = _uiState.value.copy(supervisorComment = comment.take(2001), errorMessage = null)
    }
    fun updateCorrectionCount(value: String) {
        val text = value.take(16)
        _uiState.value = _uiState.value.copy(countDraft = text,
            countError = SampleValidation.validateCount(text), infoMessage = null)
    }
    fun updateCorrectionObservations(value: String) {
        val text = value.take(2001)
        _uiState.value = _uiState.value.copy(observationsDraft = text,
            observationsError = SampleValidation.validateObservations(text), infoMessage = null)
    }
    /** Conteo y observaciones a guardar (lo escrito o el valor actual); null si algún campo es inválido. */
    private fun validatedEdits(sample: SampleEntity): Pair<Int, String>? {
        val current = _uiState.value
        val countText = current.countDraft ?: sample.manualCount.toString()
        val observations = current.observationsDraft ?: sample.observations
        val countError = SampleValidation.validateCount(countText)
        val observationsError = SampleValidation.validateObservations(observations)
        if (countError != null || observationsError != null) {
            _uiState.value = current.copy(countError = countError, observationsError = observationsError)
            return null
        }
        return countText.trim().toInt() to observations.trim()
    }

    /** El supervisor corrige conteo y observaciones; la muestra queda CORREGIDA y pendiente de sincronizar. */
    fun saveCorrection(supervisorName: String, role: UserRole) {
        val sample = _uiState.value.sample ?: return
        if (_uiState.value.isSaving || !role.canReview) return
        val (count, observations) = validatedEdits(sample) ?: return
        persist(sample.copy(manualCount = count, observations = observations,
            reviewStatus = SampleStatus.CORREGIDA, supervisorName = supervisorName.trim()),
            "No se pudo guardar la corrección. Reintenta.") {
            _uiState.value = _uiState.value.copy(infoMessage = "Corrección guardada.")
        }
    }

    /** Operador: envía un borrador (queda PENDIENTE_REVISION) o reenvía una muestra observada (queda CORREGIDA). */
    fun submitForReview(role: UserRole, onSuccess: () -> Unit) {
        val sample = _uiState.value.sample ?: return
        if (_uiState.value.isSaving || !role.canCreateSamples) return
        val next = nextStatusOnSubmit(sample.reviewStatus)
        if (next == null) {
            _uiState.value = _uiState.value.copy(errorMessage = "Solo se envían borradores o muestras observadas.")
            return
        }
        val (count, observations) = validatedEdits(sample) ?: return
        persist(sample.copy(manualCount = count, observations = observations, reviewStatus = next),
            "No se pudo enviar la muestra. Reintenta.", onSuccess)
    }

    private fun persist(updated: SampleEntity, failureMessage: String, onSuccess: () -> Unit) {
        _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null, infoMessage = null)
        viewModelScope.launch {
            try {
                repository.updateSample(updated)
                _uiState.value = _uiState.value.copy(isSaving = false, countDraft = null, observationsDraft = null)
                onSuccess()
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isSaving = false, errorMessage = failureMessage)
            }
        }
    }
    fun deleteSample(role: UserRole, onSuccess: () -> Unit) {
        val sample = _uiState.value.sample ?: return
        if (_uiState.value.isSaving || !role.canReview) return
        _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null, infoMessage = null)
        viewModelScope.launch {
            try {
                repository.deleteSample(sample)
                onSuccess()
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isSaving = false,
                    errorMessage = "No se pudo eliminar. Revisa la conexión con el backend y reintenta.")
            }
        }
    }
    fun applyReview(newStatus: SampleStatus, supervisorName: String, role: UserRole, onSuccess: () -> Unit) {
        if (_uiState.value.isSaving) return
        val sample = _uiState.value.sample ?: return
        val comment = _uiState.value.supervisorComment.trim()
        val error = when {
            !role.canReview -> "Solo el perfil supervisor puede emitir un dictamen."
            supervisorName.isBlank() -> "Falta el nombre del supervisor."
            newStatus != SampleStatus.VALIDADA && newStatus != SampleStatus.OBSERVADA -> "Selecciona Validar u Observar."
            else -> SampleValidation.validateReview(newStatus == SampleStatus.OBSERVADA, comment)
        }
        if (error != null) { _uiState.value = _uiState.value.copy(errorMessage = error); return }
        _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null)
        viewModelScope.launch {
            try {
                repository.updateStatus(sample.id, newStatus,
                    comment.ifBlank { "Muestra revisada y validada." }, supervisorName.trim())
                _uiState.value = _uiState.value.copy(isSaving = false, isUpdated = true)
                onSuccess()
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isSaving = false, errorMessage = "No se pudo guardar el dictamen. Reintenta.")
            }
        }
    }

    companion object {
        /** Estado al que pasa una muestra enviada por el operador; null si no se puede enviar. */
        fun nextStatusOnSubmit(status: SampleStatus): SampleStatus? = when (status) {
            SampleStatus.BORRADOR -> SampleStatus.PENDIENTE_REVISION
            SampleStatus.OBSERVADA -> SampleStatus.CORREGIDA
            else -> null
        }
    }
}
