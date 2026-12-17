package com.example.syncpass.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogoDao {

    // ---------------- PROYECTOS ----------------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarProyectos(proyectos: List<ProyectoEntity>)

    @Query("SELECT * FROM proyectos ORDER BY fechaInicio DESC")
    fun proyectosFlow(): Flow<List<ProyectoEntity>>

    @Query("SELECT * FROM proyectos")
    suspend fun proyectos(): List<ProyectoEntity>

    @Query("DELETE FROM proyectos WHERE pendienteSync = 0 AND id NOT IN (:idsVigentes)")
    suspend fun borrarProyectosNoVigentes(idsVigentes: List<String>)

    @Query("UPDATE proyectos SET estado = :estado WHERE id = :id")
    suspend fun cambiarEstadoProyecto(id: String, estado: String)

    @Query("UPDATE proyectos SET id = :serverId, pendienteSync = 0 WHERE id = :localId")
    suspend fun confirmarProyecto(localId: String, serverId: String)

    // ---------------- ACTIVIDADES ----------------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarActividades(actividades: List<ActividadEntity>)

    @Query("SELECT * FROM actividades ORDER BY fechaInicio")
    fun actividadesFlow(): Flow<List<ActividadEntity>>

    @Query("SELECT * FROM actividades")
    suspend fun actividades(): List<ActividadEntity>

    @Query("SELECT * FROM actividades WHERE id = :id LIMIT 1")
    suspend fun actividad(id: String): ActividadEntity?

    @Query("SELECT * FROM actividades WHERE id = :id LIMIT 1")
    fun actividadFlow(id: String): Flow<ActividadEntity?>

    @Query("DELETE FROM actividades WHERE pendienteSync = 0 AND id NOT IN (:idsVigentes)")
    suspend fun borrarActividadesNoVigentes(idsVigentes: List<String>)

    @Query("UPDATE actividades SET estado = :estado WHERE id = :id")
    suspend fun cambiarEstadoActividad(id: String, estado: String)

    @Query("UPDATE actividades SET id = :serverId, pendienteSync = 0 WHERE id = :localId")
    suspend fun confirmarActividad(localId: String, serverId: String)

    @Query("UPDATE actividades SET proyectoId = :serverId WHERE proyectoId = :localId")
    suspend fun reemplazarProyectoEnActividades(localId: String, serverId: String)

    // ---------------- ALUMNOS ----------------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarAlumnos(alumnos: List<AlumnoEntity>)

    @Query("SELECT * FROM alumnos ORDER BY nombre, apellido")
    fun alumnosFlow(): Flow<List<AlumnoEntity>>

    @Query("DELETE FROM alumnos WHERE pendienteSync = 0 AND id NOT IN (:idsVigentes)")
    suspend fun borrarAlumnosNoVigentes(idsVigentes: List<String>)

    @Query("UPDATE alumnos SET id = :serverId, pendienteSync = 0 WHERE id = :localId")
    suspend fun confirmarAlumno(localId: String, serverId: String)

    // ---------------- VOLUNTARIOS (asignaciones) ----------------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarVoluntarios(voluntarios: List<VoluntarioEntity>)

    @Query("SELECT * FROM voluntarios WHERE activo = 1")
    fun voluntariosActivosFlow(): Flow<List<VoluntarioEntity>>

    @Query("SELECT * FROM voluntarios")
    suspend fun voluntarios(): List<VoluntarioEntity>

    @Query("DELETE FROM voluntarios WHERE pendienteSync = 0")
    suspend fun borrarVoluntariosSincronizados()

    @Query("UPDATE voluntarios SET pendienteSync = 0 WHERE actividadId = :actividadId AND alumnoId = :alumnoId")
    suspend fun confirmarVoluntario(actividadId: String, alumnoId: String)

    @Query("UPDATE voluntarios SET actividadId = :serverId WHERE actividadId = :localId")
    suspend fun reemplazarActividadEnVoluntarios(localId: String, serverId: String)

    @Query("UPDATE voluntarios SET alumnoId = :serverId WHERE alumnoId = :localId")
    suspend fun reemplazarAlumnoEnVoluntarios(localId: String, serverId: String)

    // ---------------- INSCRIPCIONES ----------------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarInscripciones(inscripciones: List<InscripcionEntity>)

    @Query("SELECT * FROM inscripciones")
    suspend fun inscripciones(): List<InscripcionEntity>

    @Query("SELECT * FROM inscripciones")
    fun inscripcionesFlow(): Flow<List<InscripcionEntity>>

    @Query("SELECT * FROM inscripciones WHERE id = :id LIMIT 1")
    suspend fun inscripcion(id: String): InscripcionEntity?

    @Query("SELECT COUNT(*) FROM inscripciones WHERE actividadId = :actividadId AND estado = 'INSCRITO'")
    fun inscritosFlow(actividadId: String): Flow<Int>

    @Query("DELETE FROM inscripciones WHERE id NOT IN (:idsVigentes)")
    suspend fun borrarInscripcionesNoVigentes(idsVigentes: List<String>)

    // ---------------- CACHÉ QR (para pasar lista offline) ----------------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarQrCache(codigos: List<QrCacheEntity>)

    @Query("DELETE FROM qr_cache WHERE inscripcionId IN (SELECT id FROM inscripciones WHERE actividadId = :actividadId)")
    suspend fun borrarQrCacheDeActividad(actividadId: String)

    @Query("SELECT * FROM qr_cache WHERE tokenHash = :hash AND activo = 1 LIMIT 1")
    suspend fun qrPorHash(hash: String): QrCacheEntity?

    // ---------------- MAPA DE IDS ----------------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarIdMap(map: IdMapEntity)

    @Query("SELECT serverId FROM id_map WHERE localId = :localId LIMIT 1")
    suspend fun serverIdDe(localId: String): String?
}
