package com.aldemar.aquasample.data.remote.backend

import com.aldemar.aquasample.data.model.SampleStatus
import com.aldemar.aquasample.data.local.entity.SampleEntity
import com.aldemar.aquasample.data.model.SyncStatus
import com.aldemar.aquasample.data.remote.supabase.SupabaseClientProvider
import com.aldemar.aquasample.data.remote.supabase.toSupabaseDto
import com.aldemar.aquasample.data.repository.PhotoStorage
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.storage.storage
import kotlin.coroutines.cancellation.CancellationException

/** Acceso mínimo a la BD local que necesita la sincronización (lo implementa SampleRepository). */
interface SyncStore {
    /** Muestras PENDIENTE_SINCRONIZACION y ERROR_SINCRONIZACION (reintento). */
    suspend fun getUnsynced(): List<SampleEntity>
    suspend fun markSyncStatus(id: Long, status: SyncStatus)
    suspend fun finishUpload(snapshot: SampleEntity, status: SyncStatus) = markSyncStatus(snapshot.id, status)
}

data class SyncResult(val synced: Int, val failed: Int)

class SampleSyncer(
    private val store: SyncStore,
    private val api: AquaSampleBackendApi,
    private val photoStorage: PhotoStorage? = null
) {
    /**
     * Envía cada muestra con su `code` único a Supabase (Storage + PostgreSQL) y al backend API.
     * Si la muestra incluye foto, se comprime previamente a JPEG (~1280px / 80%).
     * Ante cualquier fallo, conserva el estado como ERROR_SINCRONIZACION para reintento automático por WorkManager.
     */
    suspend fun sync(): SyncResult {
        var ok = 0
        var bad = 0
        for (sample in store.getUnsynced()) {
            // Los borradores quedan solo en el dispositivo hasta que el operador los envía.
            if (sample.reviewStatus == SampleStatus.BORRADOR) continue
            val success = try {
                var storagePath: String? = null

                // 1. Subida de la foto comprimida a Supabase Storage
                if (!sample.photoPath.isNullOrBlank() && photoStorage != null) {
                    try {
                        val compressedBytes = photoStorage.compressForUpload(sample.photoPath)
                        storagePath = "photos/${sample.code}.jpg"
                        SupabaseClientProvider.client.storage
                            .from("sample-photos")
                            .upload(storagePath, compressedBytes) { upsert = true }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) { }
                }

                // 2. Upsert en la tabla PostgreSQL 'muestra' de Supabase
                val supabaseOk = try {
                    val supabaseDto = sample.toSupabaseDto(storagePath = storagePath)
                    SupabaseClientProvider.client.postgrest
                        .from("muestra")
                        .upsert(supabaseDto)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }

                // 3. Respaldo / Sincronización vía API REST tradicional si corresponde
                val apiOk = try {
                    val dto = sample.toDto()
                    val r = api.create(dto)
                    r.isSuccessful || (r.code() == 409 && api.update(dto.code, dto).isSuccessful)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }

                supabaseOk || apiOk
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            store.finishUpload(sample, if (success) SyncStatus.SINCRONIZADO else SyncStatus.ERROR_SINCRONIZACION)
            if (success) ok++ else bad++
        }
        return SyncResult(ok, bad)
    }
}
