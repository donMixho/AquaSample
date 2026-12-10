package com.aldemar.aquasample.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.aldemar.aquasample.data.local.dao.SampleDao
import com.aldemar.aquasample.data.local.entity.SampleEntity
import com.aldemar.aquasample.data.model.SampleStatus
import com.aldemar.aquasample.data.model.UserRole
import com.aldemar.aquasample.data.remote.backend.AquaSampleBackendApi
import com.aldemar.aquasample.data.remote.backend.SampleSyncer
import com.aldemar.aquasample.data.remote.backend.SyncResult
import com.aldemar.aquasample.data.remote.backend.SyncStore
import com.aldemar.aquasample.data.remote.backend.UserAccountDto
import com.aldemar.aquasample.data.repository.AccountDisabledException
import com.aldemar.aquasample.data.repository.AuthAccount
import com.aldemar.aquasample.data.repository.AuthRepository
import com.aldemar.aquasample.data.repository.PhotoStorage
import com.aldemar.aquasample.data.repository.SampleRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/** Borrador, reenvío, corrección, eliminación, cuentas y recuperación de contraseña. */
@OptIn(ExperimentalCoroutinesApi::class)
class EftFeaturesTest {
    private val store = ViewModelStore()
    @Before fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { store.clear(); Dispatchers.resetMain() }

    private fun sample(status: SampleStatus, id: Long = 1) = SampleEntity(id = id, code = "MUE-$id", center = "C",
        train = "T", line = "L", sectionLengthCm = 100, timestamp = 1L, operatorName = "Op", manualCount = 5,
        observations = "ok", reviewStatus = status, supervisorComment = "Recontar", supervisorName = "Sup")

    private fun reviewVm(entity: SampleEntity, repo: SampleRepository = mockk(relaxed = true)): Pair<SupervisorReviewViewModel, SampleRepository> {
        every { repo.getSampleById(entity.id) } returns flowOf(entity)
        val vm = SupervisorReviewViewModel(repo)
        store.put("review-${entity.id}-${entity.reviewStatus}", vm)
        vm.loadSample(entity.id)
        return vm to repo
    }

    // ---------- Corrección del supervisor ----------
    @Test fun supervisorCorrectsCountAndObservations() = runTest {
        val (vm, repo) = reviewVm(sample(SampleStatus.PENDIENTE_REVISION))
        vm.updateCorrectionCount("abc"); assertNotNull(vm.uiState.value.countError)
        vm.updateCorrectionObservations(" "); assertNotNull(vm.uiState.value.observationsError)
        vm.saveCorrection("Sup", UserRole.SUPERVISOR)
        coVerify(exactly = 0) { repo.updateSample(any()) }
        vm.updateCorrectionCount("12"); vm.updateCorrectionObservations(" Recontado ")
        vm.saveCorrection("Sup", UserRole.OPERATOR) // sin permiso: no hace nada
        coVerify(exactly = 0) { repo.updateSample(any()) }
        vm.saveCorrection(" Sup ", UserRole.SUPERVISOR)
        coVerify {
            repo.updateSample(match {
                it.manualCount == 12 && it.observations == "Recontado" &&
                    it.reviewStatus == SampleStatus.CORREGIDA && it.supervisorName == "Sup"
            })
        }
        assertEquals("Corrección guardada.", vm.uiState.value.infoMessage)
        assertNull(vm.uiState.value.countDraft)
    }

    // ---------- Envío del operador ----------
    @Test fun operatorSendsDraftsAndResendsObservedSamples() = runTest {
        var done = 0
        val (draftVm, repo) = reviewVm(sample(SampleStatus.BORRADOR, id = 1))
        draftVm.submitForReview(UserRole.ANALYST) { done++ } // sin permiso
        draftVm.submitForReview(UserRole.OPERATOR) { done++ }
        coVerify { repo.updateSample(match { it.id == 1L && it.reviewStatus == SampleStatus.PENDIENTE_REVISION }) }

        val (observedVm, repo2) = reviewVm(sample(SampleStatus.OBSERVADA, id = 2))
        observedVm.updateCorrectionCount("9")
        observedVm.submitForReview(UserRole.OPERATOR) { done++ }
        coVerify {
            repo2.updateSample(match {
                it.manualCount == 9 && it.reviewStatus == SampleStatus.CORREGIDA && it.supervisorComment == "Recontar"
            })
        }
        assertEquals(2, done)

        val (validatedVm, repo3) = reviewVm(sample(SampleStatus.VALIDADA, id = 3))
        validatedVm.submitForReview(UserRole.OPERATOR) { done++ }
        assertEquals("Solo se envían borradores o muestras observadas.", validatedVm.uiState.value.errorMessage)
        coVerify(exactly = 0) { repo3.updateSample(any()) }
        assertEquals(2, done)
        assertNull(SupervisorReviewViewModel.nextStatusOnSubmit(SampleStatus.CORREGIDA))
    }

    @Test fun saveFailuresShowAMessage() = runTest {
        val failing = mockk<SampleRepository>(relaxed = true)
        coEvery { failing.updateSample(any()) } throws IllegalStateException("db")
        val (vm, _) = reviewVm(sample(SampleStatus.OBSERVADA), failing)
        vm.saveCorrection("Sup", UserRole.SUPERVISOR)
        assertEquals("No se pudo guardar la corrección. Reintenta.", vm.uiState.value.errorMessage)
        var sent = 0
        vm.submitForReview(UserRole.OPERATOR) { sent++ }
        assertEquals("No se pudo enviar la muestra. Reintenta.", vm.uiState.value.errorMessage)
        assertEquals(0, sent)
        assertFalse(vm.uiState.value.isSaving)
    }

    // ---------- Eliminación ----------
    @Test fun deleteRequiresPermissionAndReportsFailures() = runTest {
        var deleted = 0
        val (vm, repo) = reviewVm(sample(SampleStatus.PENDIENTE_REVISION, id = 4))
        vm.deleteSample(UserRole.OPERATOR) { deleted++ }
        coVerify(exactly = 0) { repo.deleteSample(any()) }
        vm.deleteSample(UserRole.ADMIN) { deleted++ }
        assertEquals(1, deleted)

        val failing = mockk<SampleRepository>(relaxed = true)
        coEvery { failing.deleteSample(any()) } throws java.io.IOException("offline")
        val (vm2, _) = reviewVm(sample(SampleStatus.PENDIENTE_REVISION, id = 5), failing)
        vm2.deleteSample(UserRole.SUPERVISOR) { deleted++ }
        assertEquals(1, deleted)
        assertEquals("No se pudo eliminar. Revisa la conexión con el backend y reintenta.", vm2.uiState.value.errorMessage)
    }

    @Test fun repositoryDeletesOnServerBeforeLocalCopy() = runTest {
        val dao = mockk<SampleDao>(relaxed = true)
        val repo = SampleRepository(dao)
        val target = sample(SampleStatus.PENDIENTE_REVISION)
        val order = mutableListOf<String>()
        repo.remoteDelete = { order.add("remote:$it") }
        repo.onDeleted = { order.add("photo:${it.code}") }
        coEvery { dao.deleteById(1) } answers { order.add("local"); Unit }
        repo.deleteSample(target)
        assertEquals(listOf("remote:MUE-1", "local", "photo:MUE-1"), order)
        repo.remoteDelete = { throw java.io.IOException("offline") }
        try { repo.deleteSample(target); fail() } catch (e: java.io.IOException) { }
        coVerify(exactly = 1) { dao.deleteById(1) }
    }

    // ---------- Borrador ----------
    @Test fun draftIsSavedAsBorradorAndNotSynced() = runTest {
        val repo = mockk<SampleRepository>()
        val photos = mockk<PhotoStorage>()
        every { repo.allCenters } returns flowOf(emptyList())
        coEvery { repo.insertSample(any()) } returns 3L
        coEvery { photos.verify(any()) } returns Unit
        coEvery { photos.importPhoto(any()) } returns "content://stored/1"
        coEvery { photos.discard(any()) } returns Unit
        val vm = SampleCreateViewModel(repo, photos, SavedStateHandle()); store.put("create", vm)
        vm.setOperator("Op"); vm.updateCenter("Centro"); vm.updateTrain("T"); vm.updateLine("L")
        vm.updateSectionLength("100"); vm.importPhoto("content://g/1")
        var savedId = 0L
        vm.saveSample(asDraft = true) { savedId = it }
        assertEquals(3L, savedId)
        coVerify { repo.insertSample(match { it.reviewStatus == SampleStatus.BORRADOR }) }

        val syncStore = mockk<SyncStore>(relaxed = true)
        coEvery { syncStore.getUnsynced() } returns listOf(sample(SampleStatus.BORRADOR))
        assertEquals(SyncResult(0, 0), SampleSyncer(syncStore, mockk<AquaSampleBackendApi>()).sync())
        coVerify(exactly = 0) { syncStore.finishUpload(any(), any()) }
    }

    // ---------- Cuentas (Administrador) ----------
    @Test fun accountValidationRules() {
        assertEquals(setOf("email"), AccountValidation.validate(" ", "").keys)
        assertEquals(setOf("email"), AccountValidation.validate("no-es-correo", "").keys)
        assertEquals(setOf("name"), AccountValidation.validate("a@b.cl", "x".repeat(101)).keys)
        assertTrue(AccountValidation.validate("a@b.cl", "Ana").isEmpty())
    }

    @Test fun accountsLoadSaveAndErrors() = runTest {
        val api = mockk<AquaSampleBackendApi>()
        val ana = UserAccountDto("ana@aldemar.cl", "Ana", "OPERATOR", true)
        coEvery { api.users() } returns listOf(ana)
        coEvery { api.saveUser(any(), any()) } answers { secondArg() }
        val vm = AccountsViewModel { api }; store.put("accounts", vm)
        vm.load()
        assertEquals(listOf(ana), vm.uiState.value.accounts)

        vm.updateEmail("malo"); vm.saveForm()
        assertTrue("email" in vm.uiState.value.fieldErrors)
        vm.updateEmail(" Luis@Aldemar.cl "); vm.updateName("Luis"); vm.updateRole(UserRole.SUPERVISOR); vm.saveForm()
        coVerify { api.saveUser("luis@aldemar.cl", UserAccountDto("luis@aldemar.cl", "Luis", "SUPERVISOR", true)) }
        assertEquals("", vm.uiState.value.email)
        assertEquals(2, vm.uiState.value.accounts.size)

        vm.changeRole(ana, UserRole.ANALYST)
        assertEquals("ANALYST", vm.uiState.value.accounts.first { it.email == ana.email }.role)
        vm.setActive(ana, false)
        assertFalse(vm.uiState.value.accounts.first { it.email == ana.email }.active)

        coEvery { api.saveUser(any(), any()) } throws HttpException(Response.error<Any>(400, "".toResponseBody()))
        vm.setActive(ana, true)
        assertEquals("El servidor rechazó el cambio. Un administrador no puede quitarse su propio rol.", vm.uiState.value.errorMessage)
        coEvery { api.saveUser(any(), any()) } throws HttpException(Response.error<Any>(500, "".toResponseBody()))
        vm.setActive(ana, true)
        assertEquals("No se pudo guardar (HTTP 500).", vm.uiState.value.errorMessage)
        coEvery { api.saveUser(any(), any()) } throws java.io.IOException("offline")
        vm.setActive(ana, true)
        assertEquals("No se pudo guardar. Revisa la conexión con el backend.", vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isSaving)

        coEvery { api.users() } throws java.io.IOException("offline")
        vm.load()
        assertEquals("No se pudieron cargar las cuentas. Revisa la conexión con el backend.", vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    // ---------- Recuperación de contraseña y cuenta desactivada ----------
    private class ResetAuth : AuthRepository {
        var resetFailure: Exception? = null
        var loginFailure: Exception = IllegalStateException("no")
        var sentTo: String? = null
        override suspend fun restore(): AuthAccount? = null
        override suspend fun login(email: String, password: String): AuthAccount = throw loginFailure
        override suspend fun register(email: String, password: String, name: String): AuthAccount = throw loginFailure
        override suspend fun resetPassword(email: String) { resetFailure?.let { throw it }; sentTo = email }
        override fun logout() {}
    }

    @Test fun passwordResetAndDisabledAccount() = runTest {
        val auth = ResetAuth()
        val vm = AuthViewModel(SavedStateHandle(), auth, true); store.put("auth", vm)
        vm.resetPassword("sin-arroba")
        assertNotNull(vm.uiState.value.errorMessage); assertNull(auth.sentTo)
        vm.resetPassword(" ana@aldemar.cl ")
        assertEquals("ana@aldemar.cl", auth.sentTo)
        assertNotNull(vm.uiState.value.infoMessage)
        vm.clearInfo(); assertNull(vm.uiState.value.infoMessage)
        auth.resetFailure = IllegalStateException("x")
        vm.resetPassword("ana@aldemar.cl")
        assertEquals("No se pudo enviar el correo. Revisa tu conexión y reintenta.", vm.uiState.value.errorMessage)

        auth.loginFailure = AccountDisabledException()
        vm.loginWithFirebase("ana@aldemar.cl", "secreto123")
        assertEquals("La cuenta fue desactivada por el administrador.", vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoggedIn)
    }
}
