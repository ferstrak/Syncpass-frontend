package com.example.syncpass.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * CATÁLOGO: copia local (caché) de lo que vive en ms-actividades / ms-usuarios.
 * Las fechas se guardan como epoch en milisegundos (Long).
 *
 * pendienteSync = true  -> la fila la creó el DOCENTE sin internet y todavía no existe en el servidor.
 *                          Su id empieza con "local-" hasta que el servidor le asigne el UUID real.
 * fechaActualizacion    -> marca de tiempo del servidor; se usa para decidir si la copia local está vieja.
 */

@Entity(tableName = "proyectos")
data class ProyectoEntity(
    @PrimaryKey val id: String,
    val titulo: String,
    val descripcion: String,
    val areaTematica: String,
    val unidadVecinal: String,
    val fechaInicio: String,   // "AAAA-MM-DD" (el backend usa LocalDate)
    val fechaTermino: String,
    val estado: String,
    val fechaActualizacion: Long = 0,
    val pendienteSync: Boolean = false
)

@Entity(
    tableName = "actividades",
    indices = [Index(value = ["proyectoId"])]
)
data class ActividadEntity(
    @PrimaryKey val id: String,
    val proyectoId: String,
    val nombre: String,
    val descripcion: String?,
    val fechaInicio: Long,
    val fechaTermino: Long,
    val cuposMaximos: Int,
    val recinto: String,
    val direccion: String?,
    val latitud: Double,
    val longitud: Double,
    val radioMetros: Int,
    val estado: String,        // PLANIFICADO, ACTIVO, FINALIZADO, CANCELADO
    val fechaActualizacion: Long = 0,
    val pendienteSync: Boolean = false
)

/** Alumnos (voluntarios). Solo lo usa el DOCENTE para asignarlos. */
@Entity(tableName = "alumnos")
data class AlumnoEntity(
    @PrimaryKey val id: String,
    val nombre: String,
    val apellido: String,
    val pendienteSync: Boolean = false
)

/** Alumno asignado a una actividad (tabla voluntarios_asignados del servidor). */
@Entity(
    tableName = "voluntarios",
    primaryKeys = ["actividadId", "alumnoId"],
    indices = [Index(value = ["alumnoId"])]
)
data class VoluntarioEntity(
    val actividadId: String,
    val alumnoId: String,
    val activo: Boolean,
    val fechaActualizacion: Long = 0,
    val pendienteSync: Boolean = false
)

/** Asistente inscrito en una actividad. nombre/apellido llegan del endpoint de inscritos. */
@Entity(
    tableName = "inscripciones",
    indices = [Index(value = ["actividadId"]), Index(value = ["usuarioId"])]
)
data class InscripcionEntity(
    @PrimaryKey val id: String,
    val actividadId: String,
    val usuarioId: String,
    val estado: String,        // INSCRITO, CANCELADO
    val nombre: String? = null,
    val apellido: String? = null,
    val fechaActualizacion: Long = 0
)

/**
 * Caché de QR para pasar lista SIN internet: el servidor solo entrega el hash SHA-256 del token,
 * nunca el token. Al escanear, la app calcula el hash y lo busca aquí.
 */
@Entity(
    tableName = "qr_cache",
    indices = [Index(value = ["tokenHash"]), Index(value = ["inscripcionId"])]
)
data class QrCacheEntity(
    @PrimaryKey val id: String,
    val inscripcionId: String,
    val tokenHash: String,
    val fechaExpiracion: Long,
    val activo: Boolean
)

/** Equivalencia id local -> id del servidor (para operaciones del docente creadas offline). */
@Entity(tableName = "id_map")
data class IdMapEntity(
    @PrimaryKey val localId: String,
    val serverId: String
)
