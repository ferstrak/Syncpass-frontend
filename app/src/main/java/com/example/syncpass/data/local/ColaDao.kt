package com.example.syncpass.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ColaDao {

    // ---------------- ASISTENCIAS (alumno / docente) ----------------

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertarRegistro(registro: RegistroAsistenciaEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM registros_asistencia WHERE inscripcionId = :inscripcionId)")
    suspend fun existeRegistro(inscripcionId: String): Boolean

    // Cola: pendientes que no fueron rechazados por el servidor (usa el índice de isSynced)
    @Query("SELECT * FROM registros_asistencia WHERE isSynced = 0 AND syncError IS NULL ORDER BY fechaMarcacion LIMIT :limite")
    suspend fun registrosPendientes(limite: Int = 100): List<RegistroAsistenciaEntity>

    @Query(
        "UPDATE registros_asistencia SET isSynced = 1, idServidor = :idServidor, estadoValidacion = :estado, " +
            "fechaSincronizacion = :fechaSync, syncError = NULL WHERE id = :idLocal"
    )
    suspend fun confirmarRegistro(idLocal: String, idServidor: String?, estado: String?, fechaSync: Long?)

    @Query("UPDATE registros_asistencia SET syncError = :mensaje WHERE id = :idLocal")
    suspend fun rechazarRegistro(idLocal: String, mensaje: String)

    @Query("UPDATE registros_asistencia SET estadoValidacion = :estado WHERE idServidor = :idServidor")
    suspend fun actualizarEstadoRegistro(idServidor: String, estado: String)

    @Query("SELECT DISTINCT actividadId FROM registros_asistencia WHERE isSynced = 1")
    suspend fun actividadesConRegistrosSincronizados(): List<String>

    @Query("SELECT * FROM registros_asistencia ORDER BY fechaMarcacion DESC")
    fun registrosFlow(): Flow<List<RegistroAsistenciaEntity>>

    @Query("SELECT COUNT(*) FROM registros_asistencia WHERE isSynced = 0 AND syncError IS NULL")
    fun registrosPendientesFlow(): Flow<Int>

    // ---------------- ENCUESTAS (asistente) ----------------

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertarEncuesta(encuesta: EncuestaEntity)

    // Encuestas ya registradas en el servidor (descargadas): si ya existe una para esa asistencia, se ignora
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarEncuestasDelServidor(encuestas: List<EncuestaEntity>)

    @Query("SELECT * FROM encuestas WHERE isSynced = 0 AND syncError IS NULL ORDER BY fechaRespuesta LIMIT :limite")
    suspend fun encuestasPendientes(limite: Int = 100): List<EncuestaEntity>

    @Query("UPDATE encuestas SET isSynced = 1, fechaSincronizacion = :fechaSync, syncError = NULL WHERE id = :idLocal")
    suspend fun confirmarEncuesta(idLocal: String, fechaSync: Long?)

    @Query("UPDATE encuestas SET syncError = :mensaje WHERE id = :idLocal")
    suspend fun rechazarEncuesta(idLocal: String, mensaje: String)

    @Query("SELECT * FROM encuestas")
    fun encuestasFlow(): Flow<List<EncuestaEntity>>

    @Query("SELECT COUNT(*) FROM encuestas WHERE isSynced = 0 AND syncError IS NULL")
    fun encuestasPendientesFlow(): Flow<Int>

    // ---------------- OPERACIONES DEL DOCENTE ----------------

    @Insert
    suspend fun insertarOperacion(op: OperacionPendienteEntity)

    @Query("SELECT * FROM operaciones_pendientes WHERE error IS NULL ORDER BY creadaEn")
    suspend fun operacionesPendientes(): List<OperacionPendienteEntity>

    @Query("DELETE FROM operaciones_pendientes WHERE id = :id")
    suspend fun borrarOperacion(id: String)

    @Query("UPDATE operaciones_pendientes SET error = :mensaje WHERE id = :id")
    suspend fun rechazarOperacion(id: String, mensaje: String)

    @Query("SELECT * FROM operaciones_pendientes ORDER BY creadaEn")
    fun operacionesFlow(): Flow<List<OperacionPendienteEntity>>

    // ---------------- QR Y ASISTENCIAS PROPIAS (asistente) ----------------

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarMiQr(qr: MiQrEntity)

    @Query("SELECT * FROM mis_qr WHERE inscripcionId = :inscripcionId LIMIT 1")
    fun miQrFlow(inscripcionId: String): Flow<MiQrEntity?>

    @Query("DELETE FROM mis_asistencias")
    suspend fun borrarMisAsistencias()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarMisAsistencias(lista: List<MiAsistenciaEntity>)

    @Query("SELECT * FROM mis_asistencias ORDER BY fechaMarcacion DESC")
    fun misAsistenciasFlow(): Flow<List<MiAsistenciaEntity>>

    @Query("SELECT * FROM mis_asistencias WHERE id = :id LIMIT 1")
    suspend fun miAsistencia(id: String): MiAsistenciaEntity?

    // ---------------- TOTAL PENDIENTE (para bloquear el cierre de sesión) ----------------

    @Query(
        "SELECT (SELECT COUNT(*) FROM registros_asistencia WHERE isSynced = 0 AND syncError IS NULL) + " +
            "(SELECT COUNT(*) FROM encuestas WHERE isSynced = 0 AND syncError IS NULL) + " +
            "(SELECT COUNT(*) FROM operaciones_pendientes WHERE error IS NULL)"
    )
    fun totalPendientesFlow(): Flow<Int>

    @Query(
        "SELECT (SELECT COUNT(*) FROM registros_asistencia WHERE isSynced = 0 AND syncError IS NULL) + " +
            "(SELECT COUNT(*) FROM encuestas WHERE isSynced = 0 AND syncError IS NULL) + " +
            "(SELECT COUNT(*) FROM operaciones_pendientes WHERE error IS NULL)"
    )
    suspend fun totalPendientes(): Int
}
