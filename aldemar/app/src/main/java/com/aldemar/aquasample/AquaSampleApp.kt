package com.aldemar.aquasample

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import com.aldemar.aquasample.data.repository.AccountDisabledException
import com.aldemar.aquasample.data.model.UserRole
import com.aldemar.aquasample.data.remote.backend.AquaSampleBackendApi
import com.aldemar.aquasample.data.remote.backend.BackendClient
import com.aldemar.aquasample.data.repository.awaitResult
import com.google.firebase.auth.FirebaseAuth
import android.app.Application
import com.aldemar.aquasample.data.local.AquaSampleDatabase
import com.aldemar.aquasample.data.local.accessibility.AccessibilityPreferences
import com.aldemar.aquasample.data.repository.SampleRepository
import com.aldemar.aquasample.worker.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Clase principal de la Aplicación (Application Class).
 *
 * Propósito y funcionamiento:
 * - Se ejecuta antes que cualquier Activity o pantalla.
 * - Sirve como punto de acceso global (Singleton) para instanciar la base de datos Room y el Repositorio.
 * - Al arrancar la app, dispara la corrutina en segundo plano para verificar y precargar
 *   los datos iniciales de prueba (centros de cultivo y muestras de demostración)
 *   para que la app esté lista para ser evaluada o defendida en terreno.
 */
class AquaSampleApp : Application() {

    // Scope global para tareas asíncronas de la app que sobreviven al ciclo de vida de las pantallas
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Instancia única (lazy) de la base de datos Room SQLite
    val database by lazy { AquaSampleDatabase.getDatabase(this) }

    // Repositorio central que conecta los DAOs con la lógica de negocio y los ViewModels
    val repository by lazy {
        SampleRepository(database.sampleDao()) { SyncScheduler.syncNow(this) }.apply {
            remoteDelete = { code -> deleteFromBackend(code) }
            onDeleted = { photoStorage.discard(it.photoPath) }
        }
    }
    val settings by lazy { com.aldemar.aquasample.data.remote.AppSettings(this) }
    val marineRepository by lazy { com.aldemar.aquasample.data.remote.marine.MarineRepository.create(settings) }
    val demoDatabase by lazy { AquaSampleDatabase.build(this, "aquasample_demo.db") }
    val demoRepository by lazy {
        SampleRepository(demoDatabase.sampleDao()).apply { onDeleted = { photoStorage.discard(it.photoPath) } }
    }

    val photoStorage by lazy { com.aldemar.aquasample.data.repository.PhotoStorage(this) }
    val accessibilityPreferences by lazy { AccessibilityPreferences(this) }

    /** Cliente del backend con el token de la sesión Firebase actual. */
    suspend fun backendApi(): AquaSampleBackendApi {
        val user = FirebaseAuth.getInstance().currentUser ?: error("Sesión no disponible")
        val token = user.getIdToken(false).awaitResult().token ?: error("Sesión no disponible")
        return BackendClient.create(settings.backendUrl(), token)
    }

    /** Rol asignado por el administrador en el backend; sin conexión usa el último rol conocido. */
    suspend fun lookupRole(uid: String, token: String): UserRole? {
        val me = try {
            withTimeoutOrNull(5_000) { BackendClient.create(settings.backendUrl(), token).me() }
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { null }
        if (me == null) return settings.cachedRole(uid)
        if (!me.active) throw AccountDisabledException()
        return UserRole.fromName(me.role).also { settings.saveRole(uid, it) }
    }

    private suspend fun deleteFromBackend(code: String) {
        val response = backendApi().delete(code)
        // 404: la muestra nunca llegó al servidor, así que se puede borrar localmente.
        check(response.isSuccessful || response.code() == 404) { "El servidor respondió ${response.code()}" }
    }

    fun resetDemoRepository() {
        applicationScope.launch {
            demoRepository.resetDemoData()
        }
    }

    override fun onCreate() {
        super.onCreate()
        SyncScheduler.schedulePeriodic(this)
        // Asegura centros en la BD real y restablece la BD demo con sus datos estáticos originales
        applicationScope.launch {
            repository.ensureInitialData(includeDemoSamples = false)
            demoRepository.resetDemoData()
        }
    }
}
