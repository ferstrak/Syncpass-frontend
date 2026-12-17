package com.example.syncpass.data.remote

import com.google.gson.annotations.SerializedName

/*
 * DTOs = contrato JSON con el backend de la Persona A (SyncPass-backend).
 * - REQUESTS: camelCase, igual a los "record" de Java (ej. ActividadDtos.Actividad).
 * - RESPUESTAS de lectura: snake_case, porque el backend devuelve las columnas de Postgres (select *).
 * - Fechas: String ISO 8601; se convierten con utils/Fechas.
 * Las entidades de Room NO se envían directo: así un cambio en la BD local no rompe la API.
 */

// ===================== ms-usuarios (8081) =====================

data class LoginRequest(val correo: String, val password: String)

data class LoginResponse(
    val token: String,
    val id: String,
    val rol: String,
    @SerializedName("expires_in") val expiresIn: Long?
)

/** Registro público (crea ASISTENTE) y creación de alumnos por el docente usan el mismo body. */
data class RegistroRequest(
    val nombre: String,
    val apellido: String,
    val correo: String,
    val password: String
)

data class IdResponse(val id: String?, val rol: String? = null, val estado: String? = null)

data class AlumnoRemote(val id: String, val nombre: String?, val apellido: String?)

// ===================== ms-actividades (8082) =====================

data class ProyectoRequest(
    val titulo: String,
    val descripcion: String,
    val areaTematica: String,
    val unidadVecinal: String,
    val fechaInicio: String,  // "AAAA-MM-DD"
    val fechaTermino: String
)

data class ActividadRequest(
    val proyectoId: String,
    val nombre: String,
    val descripcion: String?,
    val fechaInicio: String,  // ISO con zona
    val fechaTermino: String,
    val cuposMaximos: Int,
    val recinto: String,
    val direccion: String?,
    val latitud: Double,
    val longitud: Double,
    val radioMetros: Int
)

data class AsignacionRequest(val alumnoId: String)

/** Body de PUT /api/actividades/{id}/estado y /api/proyectos/{id}/estado. */
data class EstadoRequest(val estado: String)

/** Payload interno de la cola para cambiar el estado de una actividad o proyecto. */
data class EstadoOperacion(val id: String, val estado: String)

/** Payload interno de la cola para asignar/quitar voluntario. */
data class VoluntarioOperacion(val actividadId: String, val alumnoId: String)

data class ProyectoRemote(
    val id: String,
    val titulo: String?,
    val descripcion: String?,
    @SerializedName("area_tematica") val areaTematica: String?,
    @SerializedName("unidad_vecinal") val unidadVecinal: String?,
    @SerializedName("fecha_inicio") val fechaInicio: String?,
    @SerializedName("fecha_termino") val fechaTermino: String?,
    val estado: String?,
    @SerializedName("fecha_actualizacion") val fechaActualizacion: String?
)

data class ActividadRemote(
    val id: String,
    @SerializedName("proyecto_id") val proyectoId: String,
    val nombre: String?,
    val descripcion: String?,
    @SerializedName("fecha_inicio") val fechaInicio: String?,
    @SerializedName("fecha_termino") val fechaTermino: String?,
    @SerializedName("cupos_maximos") val cuposMaximos: Int?,
    val recinto: String?,
    val direccion: String?,
    val latitud: Double?,
    val longitud: Double?,
    @SerializedName("radio_metros") val radioMetros: Int?,
    val estado: String?,
    @SerializedName("fecha_actualizacion") val fechaActualizacion: String?
)

data class VoluntarioRemote(
    @SerializedName("actividad_id") val actividadId: String,
    @SerializedName("alumno_id") val alumnoId: String,
    val activo: Boolean?,
    @SerializedName("fecha_actualizacion") val fechaActualizacion: String?
)

data class InscripcionRemote(
    val id: String,
    @SerializedName("actividad_id") val actividadId: String,
    @SerializedName("usuario_id") val usuarioId: String,
    val estado: String?,
    val nombre: String? = null,
    val apellido: String? = null,
    @SerializedName("fecha_actualizacion") val fechaActualizacion: String?
)

/** GET /api/catalogo/sync?desde=...  (snapshot completo + ids que cambiaron desde la marca) */
data class CatalogoResponse(
    val fechaServidor: String?,
    val snapshotCompleto: Boolean?,
    // Nullables: Gson no usa los valores por defecto de Kotlin; si falta un campo llega null.
    val proyectos: List<ProyectoRemote>?,
    val actividades: List<ActividadRemote>?,
    val voluntarios: List<VoluntarioRemote>?,
    val inscripciones: List<InscripcionRemote>?,
    val cambios: Map<String, List<String>>?
)

// ===================== ms-asistencias (8083) =====================

data class QrRequest(val inscripcionId: String)

data class QrResponse(
    val id: String,
    val inscripcionId: String,
    val tokenQr: String,
    val fechaExpiracion: String?
)

data class QrCodigoRemote(
    val id: String,
    @SerializedName("inscripcion_id") val inscripcionId: String,
    @SerializedName("token_hash") val tokenHash: String,
    @SerializedName("fecha_expiracion") val fechaExpiracion: String?,
    val activo: Boolean?
)

data class QrCacheResponse(val codigos: List<QrCodigoRemote>?)

data class RegistroAsistenciaRemote(
    val id: String,
    val inscripcionId: String,
    val tokenQr: String?,
    val fechaMarcacion: String,
    val latitud: Double?,
    val longitud: Double?,
    @SerializedName("is_synced") val isSynced: Boolean = false
)

data class AsistenciaRemote(
    val id: String,
    @SerializedName("inscripcion_id") val inscripcionId: String?,
    @SerializedName("actividad_id") val actividadId: String?,
    @SerializedName("estado_validacion") val estadoValidacion: String?,
    @SerializedName("fecha_marcacion") val fechaMarcacion: String?
)

data class ResumenAsistencias(
    val inscritos: Int?,
    val registros: Int?,
    val validadas: Int?,
    val pendientes: Int?,
    val rechazadas: Int?
)

// ===================== ms-encuestas (8084) =====================

data class EncuestaRemoteRequest(
    val id: String,
    val asistenciaId: String,
    val satisfaccion: Int,
    val utilidad: Int,
    val comentario: String?,
    val fechaRespuesta: String,
    @SerializedName("is_synced") val isSynced: Boolean = false
)

data class EncuestaRemote(
    val id: String,
    @SerializedName("asistencia_id") val asistenciaId: String,
    val satisfaccion: Int?,
    val utilidad: Int?,
    val comentario: String?,
    @SerializedName("fecha_respuesta") val fechaRespuesta: String?,
    @SerializedName("fecha_sincronizacion") val fechaSincronizacion: String?
)

data class ResumenEncuestas(
    val total: Int?,
    @SerializedName("promedio_satisfaccion") val promedioSatisfaccion: Double?,
    @SerializedName("promedio_utilidad") val promedioUtilidad: Double?
)

// ===================== Lotes (asistencias y encuestas) =====================

data class Lote<T>(val registros: List<T>)

/** Resultado por elemento del lote. GUARDADA / YA_REGISTRADA (is_synced=true) o ERROR (is_synced=false + mensaje). */
data class ResultadoLote(
    val idLocal: String?,
    val idServidor: String?,
    val resultado: String?,
    @SerializedName("is_synced") val isSynced: Boolean?,
    @SerializedName("estado_validacion") val estadoValidacion: String?,
    @SerializedName("fecha_sincronizacion") val fechaSincronizacion: String?,
    val mensaje: String?
)

data class LoteResponse(val resultados: List<ResultadoLote>?)

/** Cuerpo de error del backend (config/Errores.java). */
data class ErrorResponse(val mensaje: String?)
