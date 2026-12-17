package com.example.syncpass.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/*
 * COLAS DE TRANSACCIONES PENDIENTES (Offline-First).
 * Todo lo que el usuario hace sin red queda aquí con isSynced = false
 * y el SyncWorker lo envía por lotes cuando vuelve la conexión.
 *
 * syncError != null -> el servidor RECHAZÓ el dato (ej. "QR inválido"). No se reintenta,
 *                      se muestra al usuario. Un error de RED no llena este campo (sí se reintenta).
 */

/** Asistencia marcada por un ALUMNO o DOCENTE al escanear el QR de un asistente. */
@Entity(
    tableName = "registros_asistencia",
    indices = [
        Index(value = ["isSynced"]),
        Index(value = ["actividadId"]),
        Index(value = ["inscripcionId"], unique = true) // una asistencia por inscripción
    ]
)
data class RegistroAsistenciaEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(), // UUID del dispositivo (idempotencia)
    val actividadId: String,
    val inscripcionId: String,
    val tokenQr: String?,
    val fechaMarcacion: Long,
    val latitud: Double?,
    val longitud: Double?,
    val precisionMetros: Float?,
    val esValidoGpsLocal: Boolean,   // cálculo del teléfono; el servidor recalcula y manda
    val verificadoOffline: Boolean,  // el hash del QR estaba en la caché descargada
    val isSynced: Boolean = false,
    val idServidor: String? = null,
    val estadoValidacion: String? = null, // VALIDADA / RECHAZADA / PENDIENTE (lo decide el servidor)
    val fechaSincronizacion: Long? = null,
    val syncError: String? = null
)

/** Encuesta respondida por el ASISTENTE sobre una asistencia suya ya validada. */
@Entity(
    tableName = "encuestas",
    indices = [
        Index(value = ["isSynced"]),
        Index(value = ["asistenciaId"], unique = true) // una encuesta por asistencia
    ]
)
data class EncuestaEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val asistenciaId: String,   // UUID del servidor de la asistencia
    val actividadId: String,
    val satisfaccion: Int,      // 1 a 5
    val utilidad: Int,          // 1 a 5
    val comentario: String,
    val fechaRespuesta: Long,
    val isSynced: Boolean = false,
    val fechaSincronizacion: Long? = null,
    val syncError: String? = null
)

/**
 * Operaciones del DOCENTE hechas sin internet (crear proyecto, actividad, alumno, asignar voluntario).
 * Se envían en orden de creación. payload = JSON del request que espera el backend.
 */
@Entity(tableName = "operaciones_pendientes", indices = [Index(value = ["creadaEn"])])
data class OperacionPendienteEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tipo: String,          // ver TipoOperacion
    val payload: String,
    val localId: String?,      // id temporal de la fila creada (si aplica)
    val creadaEn: Long = System.currentTimeMillis(),
    val error: String? = null
)

object TipoOperacion {
    const val CREAR_PROYECTO = "CREAR_PROYECTO"
    const val CREAR_ACTIVIDAD = "CREAR_ACTIVIDAD"
    const val CREAR_ALUMNO = "CREAR_ALUMNO"
    const val ASIGNAR_VOLUNTARIO = "ASIGNAR_VOLUNTARIO"
    const val QUITAR_VOLUNTARIO = "QUITAR_VOLUNTARIO"
    const val ESTADO_ACTIVIDAD = "ESTADO_ACTIVIDAD"
    const val ESTADO_PROYECTO = "ESTADO_PROYECTO"
}

/** QR propio del ASISTENTE (token entregado por el servidor) para mostrarlo sin internet. */
@Entity(tableName = "mis_qr")
data class MiQrEntity(
    @PrimaryKey val inscripcionId: String,
    val actividadId: String,
    val tokenQr: String,
    val fechaExpiracion: Long
)

/** Asistencias del propio ASISTENTE descargadas del servidor (para saber qué encuestas puede responder). */
@Entity(tableName = "mis_asistencias")
data class MiAsistenciaEntity(
    @PrimaryKey val id: String,
    val actividadId: String,
    val estadoValidacion: String,
    val fechaMarcacion: Long
)
