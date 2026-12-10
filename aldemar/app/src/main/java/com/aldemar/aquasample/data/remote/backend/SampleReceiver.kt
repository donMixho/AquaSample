package com.aldemar.aquasample.data.remote.backend

import com.aldemar.aquasample.data.local.entity.SampleEntity
import com.aldemar.aquasample.data.model.SampleStatus
import com.aldemar.aquasample.data.model.SyncStatus
import com.aldemar.aquasample.data.remote.supabase.SupabaseClientProvider
import com.aldemar.aquasample.data.remote.supabase.SupabaseMuestraDto
import com.aldemar.aquasample.data.remote.supabase.toEntity
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.from
import kotlin.coroutines.cancellation.CancellationException

/** Receives server records; the store performs the conflict check inside a transaction. */
class SampleReceiver(
    private val api: AquaSampleBackendApi,
    private val merge: suspend (SampleEntity) -> Boolean
) {
    suspend fun receive(): Int {
        var received = 0

        // 1. Descarga e integración de datos desde Supabase PostgreSQL ('muestra')
        try {
            val supabaseRecords = SupabaseClientProvider.client.postgrest
                .from("muestra")
                .select()
                .decodeList<SupabaseMuestraDto>()
            for (dto in supabaseRecords) {
                if (dto.code.isNotBlank() && dto.sectionLengthCm > 0 && dto.manualCount >= 0) {
                    if (merge(dto.toEntity())) received++
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Si la consulta a Supabase falla, se continúa con la API REST como respaldo.
        }

        // 2. Consulta y respaldo vía API REST tradicional
        try {
            val records = api.list().map { dto ->
                require(dto.code.isNotBlank() && dto.sectionLengthCm > 0 && dto.manualCount >= 0)
                SampleEntity(code = dto.code, concession = dto.concession, center = dto.center,
                    train = dto.train, line = dto.line, sectionLengthCm = dto.sectionLengthCm,
                    timestamp = dto.timestamp, operatorName = dto.operatorName, manualCount = dto.manualCount,
                    markerCoordinatesJson = dto.markerCoordinatesJson, observations = dto.observations,
                    reviewStatus = SampleStatus.valueOf(dto.reviewStatus), syncStatus = SyncStatus.SINCRONIZADO,
                    supervisorComment = dto.supervisorComment, supervisorName = dto.supervisorName)
            }
            for (record in records) if (merge(record)) received++
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) { }

        return received
    }
}
