package com.aldemar.aquasample.data.remote.supabase

import com.aldemar.aquasample.BuildConfig
import com.aldemar.aquasample.data.local.entity.SampleEntity
import com.aldemar.aquasample.data.model.SampleStatus
import com.aldemar.aquasample.data.model.SyncStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Cliente centralizado para la comunicación con Supabase (PostgreSQL + Storage + Auth).
 * Las credenciales se leen de forma segura desde BuildConfig.
 */
object SupabaseClientProvider {
    val client by lazy {
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_ANON_KEY
        ) {
            install(Postgrest)
            install(Storage)
            install(Auth)
        }
    }
}

/**
 * DTO para la tabla 'muestra' en PostgreSQL de Supabase.
 */
@Serializable
data class SupabaseMuestraDto(
    @SerialName("codigo_muestra") val code: String,
    @SerialName("concesion") val concession: String? = null,
    @SerialName("centro") val center: String,
    @SerialName("tren") val train: String,
    @SerialName("linea") val line: String,
    @SerialName("longitud_tramo_cm") val sectionLengthCm: Int,
    @SerialName("timestamp") val timestamp: Long,
    @SerialName("operador_nombre") val operatorName: String,
    @SerialName("conteo_manual") val manualCount: Int,
    @SerialName("marcadores_json") val markerCoordinatesJson: String = "[]",
    @SerialName("observaciones") val observations: String = "",
    @SerialName("estado_revision") val reviewStatus: String = "PENDIENTE_REVISION",
    @SerialName("comentario_supervisor") val supervisorComment: String? = null,
    @SerialName("nombre_supervisor") val supervisorName: String? = null,
    @SerialName("storage_bucket") val storageBucket: String? = "sample-photos",
    @SerialName("storage_path") val storagePath: String? = null,
    @SerialName("fecha_actualizacion") val lastUpdated: Long = System.currentTimeMillis()
)

fun SampleEntity.toSupabaseDto(storagePath: String? = null) = SupabaseMuestraDto(
    code = code,
    concession = concession,
    center = center,
    train = train,
    line = line,
    sectionLengthCm = sectionLengthCm,
    timestamp = timestamp,
    operatorName = operatorName,
    manualCount = manualCount,
    markerCoordinatesJson = markerCoordinatesJson,
    observations = observations,
    reviewStatus = reviewStatus.name,
    supervisorComment = supervisorComment,
    supervisorName = supervisorName,
    storageBucket = "sample-photos",
    storagePath = storagePath
)

fun SupabaseMuestraDto.toEntity(localPhotoUri: String? = null) = SampleEntity(
    code = code,
    concession = concession,
    center = center,
    train = train,
    line = line,
    sectionLengthCm = sectionLengthCm,
    timestamp = timestamp,
    operatorName = operatorName,
    manualCount = manualCount,
    markerCoordinatesJson = markerCoordinatesJson,
    observations = observations,
    photoPath = localPhotoUri,
    reviewStatus = try { SampleStatus.valueOf(reviewStatus) } catch (_: Exception) { SampleStatus.PENDIENTE_REVISION },
    syncStatus = SyncStatus.SINCRONIZADO,
    supervisorComment = supervisorComment,
    supervisorName = supervisorName
)
