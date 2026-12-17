package com.example.syncpass.sync

import android.util.Log
import androidx.room.withTransaction
import com.example.syncpass.data.local.ActividadEntity
import com.example.syncpass.data.local.AlumnoEntity
import com.example.syncpass.data.local.AppDatabase
import com.example.syncpass.data.local.EncuestaEntity
import com.example.syncpass.data.local.IdMapEntity
import com.example.syncpass.data.local.InscripcionEntity
import com.example.syncpass.data.local.MiAsistenciaEntity
import com.example.syncpass.data.local.ProyectoEntity
import com.example.syncpass.data.local.QrCacheEntity
import com.example.syncpass.data.local.TipoOperacion
import com.example.syncpass.data.local.VoluntarioEntity
import com.example.syncpass.data.remote.ActividadRemote
import com.example.syncpass.data.remote.ActividadRequest
import com.example.syncpass.data.remote.ApiClient
import com.example.syncpass.data.remote.AsignacionRequest
import com.example.syncpass.data.remote.EncuestaRemoteRequest
import com.example.syncpass.data.remote.EstadoOperacion
import com.example.syncpass.data.remote.EstadoRequest
import com.example.syncpass.data.remote.IdResponse
import com.example.syncpass.data.remote.InscripcionRemote
import com.example.syncpass.data.remote.Lote
import com.example.syncpass.data.remote.ProyectoRemote
import com.example.syncpass.data.remote.ProyectoRequest
import com.example.syncpass.data.remote.RegistroAsistenciaRemote
import com.example.syncpass.data.remote.RegistroRequest
import com.example.syncpass.data.remote.VoluntarioOperacion
import com.example.syncpass.data.session.Roles
import com.example.syncpass.data.session.SessionManager
import com.example.syncpass.utils.Fechas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.Response
import java.io.IOException

data class SyncResultado(
    val operacionesEnviadas: Int = 0,
    val operacionesRechazadas: Int = 0,
    val asistenciasEnviadas: Int = 0,
    val asistenciasRechazadas: Int = 0,
    val encuestasEnviadas: Int = 0,
    val encuestasRechazadas: Int = 0,
    val cambiosDescargados: Int = 0,
    val error: String? = null,
    val sesionExpirada: Boolean = false
) {
    val exito: Boolean get() = error == null

    fun resumen(): String = when {
        sesionExpirada -> "Tu sesión expiró. Vuelve a iniciar sesión para sincronizar (tus datos siguen guardados)."
        error != null -> "No se pudo sincronizar: $error. Se reintentará automáticamente."
        else -> buildString {
            append("Sincronizado")
            val partes = mutableListOf<String>()
            if (operacionesEnviadas > 0) partes += "$operacionesEnviadas cambios del docente"
            if (asistenciasEnviadas > 0) partes += "$asistenciasEnviadas asistencias"
            if (encuestasEnviadas > 0) partes += "$encuestasEnviadas encuestas"
            if (cambiosDescargados > 0) partes += "$cambiosDescargados novedades descargadas"
            if (partes.isNotEmpty()) append(": " + partes.joinToString(", "))
            val rechazos = operacionesRechazadas + asistenciasRechazadas + encuestasRechazadas
            if (rechazos > 0) append(". $rechazos rechazados por el servidor (ver detalle)")
        }
    }
}

private class SesionExpiradaException : Exception()
private class ServidorException(mensaje: String) : Exception(mensaje)

/**
 * PROTOCOLO DE SINCRONIZACIÓN BIDIRECCIONAL
 *
 * SUBIDA (lo que se hizo offline, isSynced = false):
 *   1. Operaciones del docente (crear proyecto/actividad/alumno, asignar voluntario), en orden.
 *   2. Asistencias en lotes de máx. 100 -> POST /api/asistencias/sync
 *   3. Encuestas en lotes de máx. 100   -> POST /api/encuestas/sync
 *   Por cada elemento el servidor responde GUARDADA / YA_REGISTRADA (is_synced=true) o ERROR + mensaje.
 *   Solo se marca isSynced = true lo que el servidor confirma. Un error de red NO marca nada.
 *
 * BAJADA (catálogo y estados):
 *   - GET /api/catalogo/sync?desde=<última fechaServidor - 2 min de solapamiento>
 *   - Se compara fechaActualizacion: solo se reemplaza la copia local si la del servidor es igual o más nueva.
 *   - Se borran localmente las filas que ya no vienen en el snapshot (salvo las creadas offline aún pendientes).
 *   - Inscritos + hashes de QR por actividad (para pasar lista sin internet).
 *   - Estado de validación de las asistencias (el docente puede revisarlas).
 *   La marca "desde" solo avanza si la descarga terminó bien.
 */
class SyncManager(
    private val db: AppDatabase,
    private val api: ApiClient,
    private val session: SessionManager
) {
    private val catalogo = db.catalogoDao()
    private val cola = db.colaDao()
    private val mutex = Mutex() // el Worker y el botón "Sync" no corren a la vez

    suspend fun sincronizar(): SyncResultado = mutex.withLock {
        withContext(Dispatchers.IO) {
            val sesion = session.actual ?: return@withContext SyncResultado(error = "no hay sesión")
            try {
                ejecutar(sesion.rol).also {
                    session.ultimaSyncExitosa = System.currentTimeMillis()
                    Log.d(TAG, "OK $it")
                }
            } catch (e: SesionExpiradaException) {
                session.marcarExpirada()
                SyncResultado(error = "sesión expirada", sesionExpirada = true)
            } catch (e: ServidorException) {
                Log.e(TAG, "Servidor: ${e.message}")
                SyncResultado(error = e.message)
            } catch (e: IOException) {
                Log.e(TAG, "Red: ${e.message}")
                SyncResultado(error = "sin conexión con el servidor")
            } catch (e: Exception) {
                Log.e(TAG, "Inesperado", e)
                SyncResultado(error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private suspend fun ejecutar(rol: String): SyncResultado {
        var r = SyncResultado()
        val pasaLista = rol == Roles.DOCENTE || rol == Roles.ALUMNO

        // ---------- SUBIDA ----------
        if (rol == Roles.DOCENTE) {
            val (ok, rechazadas) = enviarOperaciones()
            r = r.copy(operacionesEnviadas = ok, operacionesRechazadas = rechazadas)
        }
        if (pasaLista) {
            val (ok, rechazadas) = enviarAsistencias()
            r = r.copy(asistenciasEnviadas = ok, asistenciasRechazadas = rechazadas)
        }

        // ---------- BAJADA ----------
        val fechaServidor = descargarCatalogo().also { r = r.copy(cambiosDescargados = it.second) }.first
        if (pasaLista) {
            descargarInscritosYQr()
            actualizarEstadosAsistencias(fechaServidor)
        }
        if (rol == Roles.DOCENTE) descargarAlumnos()

        // ---------- ASISTENTE: primero bajar sus asistencias validadas, después subir encuestas ----------
        if (rol == Roles.ASISTENTE) {
            descargarMisAsistencias()
            val (ok, rechazadas) = enviarEncuestas()
            r = r.copy(encuestasEnviadas = ok, encuestasRechazadas = rechazadas)
            descargarMisEncuestas()
        }
        return r
    }

    // =====================================================================
    // SUBIDA
    // =====================================================================

    /** Si es 401 lanza SesionExpirada; si es otro error lanza ServidorException; si no, devuelve el body. */
    private fun <T> Response<T>.cuerpo(): T? {
        if (code() == 401) throw SesionExpiradaException()
        if (!isSuccessful) throw ServidorException(api.mensajeDeError(this))
        return body()
    }

    /** Ids "local-..." se traducen al id real del servidor. null = la fila de la que depende aún no se sube. */
    private suspend fun resolver(id: String): String? =
        if (!id.startsWith(LOCAL)) id else catalogo.serverIdDe(id)

    private suspend fun enviarOperaciones(): Pair<Int, Int> {
        var ok = 0
        var rechazadas = 0
        for (op in cola.operacionesPendientes()) {
            val resp: Response<*> = when (op.tipo) {
                TipoOperacion.CREAR_PROYECTO ->
                    api.actividades.crearProyecto(api.gson.fromJson(op.payload, ProyectoRequest::class.java))

                TipoOperacion.CREAR_ACTIVIDAD -> {
                    val req = api.gson.fromJson(op.payload, ActividadRequest::class.java)
                    val proyectoId = resolver(req.proyectoId) ?: continue
                    api.actividades.crearActividad(req.copy(proyectoId = proyectoId))
                }

                TipoOperacion.CREAR_ALUMNO ->
                    api.usuarios.crearAlumno(api.gson.fromJson(op.payload, RegistroRequest::class.java))

                TipoOperacion.ASIGNAR_VOLUNTARIO, TipoOperacion.QUITAR_VOLUNTARIO -> {
                    val v = api.gson.fromJson(op.payload, VoluntarioOperacion::class.java)
                    val actividadId = resolver(v.actividadId) ?: continue
                    val alumnoId = resolver(v.alumnoId) ?: continue
                    if (op.tipo == TipoOperacion.ASIGNAR_VOLUNTARIO)
                        api.actividades.asignarVoluntario(actividadId, AsignacionRequest(alumnoId))
                    else
                        api.actividades.quitarVoluntario(actividadId, alumnoId)
                }

                TipoOperacion.ESTADO_ACTIVIDAD, TipoOperacion.ESTADO_PROYECTO -> {
                    val e = api.gson.fromJson(op.payload, EstadoOperacion::class.java)
                    val id = resolver(e.id) ?: continue
                    if (op.tipo == TipoOperacion.ESTADO_ACTIVIDAD)
                        api.actividades.estadoActividad(id, EstadoRequest(e.estado))
                    else
                        api.actividades.estadoProyecto(id, EstadoRequest(e.estado))
                }

                else -> {
                    cola.rechazarOperacion(op.id, "Operación desconocida")
                    continue
                }
            }

            when {
                resp.code() == 401 -> throw SesionExpiradaException()
                resp.isSuccessful -> {
                    confirmarOperacion(op.tipo, op.localId, op.payload, resp.body() as? IdResponse)
                    cola.borrarOperacion(op.id)
                    ok++
                }
                // 5xx: el servidor tiene un problema -> se reintenta todo más tarde
                resp.code() >= 500 -> throw ServidorException(api.mensajeDeError(resp))
                // 4xx: el servidor rechazó el dato -> no se reintenta, se muestra al docente
                else -> {
                    cola.rechazarOperacion(op.id, api.mensajeDeError(resp))
                    rechazadas++
                }
            }
        }
        return ok to rechazadas
    }

    /** Reemplaza el id temporal "local-..." por el UUID que entregó el servidor. */
    private suspend fun confirmarOperacion(tipo: String, localId: String?, payload: String, body: IdResponse?) {
        val serverId = body?.id
        db.withTransaction {
            when (tipo) {
                TipoOperacion.CREAR_PROYECTO -> if (localId != null && serverId != null) {
                    catalogo.guardarIdMap(IdMapEntity(localId, serverId))
                    catalogo.confirmarProyecto(localId, serverId)
                    catalogo.reemplazarProyectoEnActividades(localId, serverId)
                }
                TipoOperacion.CREAR_ACTIVIDAD -> if (localId != null && serverId != null) {
                    catalogo.guardarIdMap(IdMapEntity(localId, serverId))
                    catalogo.confirmarActividad(localId, serverId)
                    catalogo.reemplazarActividadEnVoluntarios(localId, serverId)
                }
                TipoOperacion.CREAR_ALUMNO -> if (localId != null && serverId != null) {
                    catalogo.guardarIdMap(IdMapEntity(localId, serverId))
                    catalogo.confirmarAlumno(localId, serverId)
                    catalogo.reemplazarAlumnoEnVoluntarios(localId, serverId)
                }
                TipoOperacion.ASIGNAR_VOLUNTARIO, TipoOperacion.QUITAR_VOLUNTARIO -> {
                    val v = api.gson.fromJson(payload, VoluntarioOperacion::class.java)
                    catalogo.confirmarVoluntario(resolver(v.actividadId) ?: v.actividadId, resolver(v.alumnoId) ?: v.alumnoId)
                }
            }
        }
    }

    private suspend fun enviarAsistencias(): Pair<Int, Int> {
        var ok = 0
        var rechazadas = 0
        while (true) {
            val pendientes = cola.registrosPendientes(LOTE_MAX)
            if (pendientes.isEmpty()) break
            val lote = Lote(pendientes.map {
                RegistroAsistenciaRemote(
                    id = it.id,
                    inscripcionId = it.inscripcionId,
                    tokenQr = it.tokenQr,
                    fechaMarcacion = Fechas.aIso(it.fechaMarcacion),
                    latitud = it.latitud,
                    longitud = it.longitud,
                    isSynced = false
                )
            })
            val resultados = api.asistencias.sincronizar(lote).cuerpo()?.resultados.orEmpty()
            for (res in resultados) {
                val idLocal = res.idLocal ?: continue
                if (res.isSynced == true) {
                    cola.confirmarRegistro(idLocal, res.idServidor, res.estadoValidacion, Fechas.desdeServidor(res.fechaSincronizacion))
                    ok++
                } else {
                    cola.rechazarRegistro(idLocal, res.mensaje ?: "Rechazado por el servidor")
                    rechazadas++
                }
            }
            // Protección: si el servidor no respondió por ninguno, no repetir para siempre
            val procesados = resultados.mapNotNull { it.idLocal }.toSet()
            if (pendientes.none { it.id in procesados }) break
        }
        return ok to rechazadas
    }

    private suspend fun enviarEncuestas(): Pair<Int, Int> {
        var ok = 0
        var rechazadas = 0
        while (true) {
            val pendientes = cola.encuestasPendientes(LOTE_MAX)
            if (pendientes.isEmpty()) break
            val lote = Lote(pendientes.map {
                EncuestaRemoteRequest(
                    id = it.id,
                    asistenciaId = it.asistenciaId,
                    satisfaccion = it.satisfaccion,
                    utilidad = it.utilidad,
                    comentario = it.comentario.ifBlank { null },
                    fechaRespuesta = Fechas.aIso(it.fechaRespuesta),
                    isSynced = false
                )
            })
            val resultados = api.encuestas.sincronizar(lote).cuerpo()?.resultados.orEmpty()
            for (res in resultados) {
                val idLocal = res.idLocal ?: continue
                if (res.isSynced == true) {
                    cola.confirmarEncuesta(idLocal, Fechas.desdeServidor(res.fechaSincronizacion))
                    ok++
                } else {
                    cola.rechazarEncuesta(idLocal, res.mensaje ?: "Rechazada por el servidor")
                    rechazadas++
                }
            }
            val procesados = resultados.mapNotNull { it.idLocal }.toSet()
            if (pendientes.none { it.id in procesados }) break
        }
        return ok to rechazadas
    }

    // =====================================================================
    // BAJADA
    // =====================================================================

    /** Devuelve (fechaServidor, cantidad de cambios). */
    private suspend fun descargarCatalogo(): Pair<String?, Int> {
        val desde = session.ultimaSyncCatalogo
            ?.let { Fechas.desdeServidor(it) }
            ?.let { Fechas.aIsoUtc(it - SOLAPAMIENTO_MS) }
        val cat = api.actividades.catalogo(desde).cuerpo() ?: return null to 0

        db.withTransaction {
            // PROYECTOS: last-write-wins por fechaActualizacion
            val proyectos = cat.proyectos.orEmpty().map { it.toEntity() }
            val proyectosLocales = catalogo.proyectos().associateBy { it.id }
            catalogo.guardarProyectos(proyectos.filter { esMasNuevo(it.fechaActualizacion, proyectosLocales[it.id]?.fechaActualizacion) })
            catalogo.borrarProyectosNoVigentes(proyectos.map { it.id })

            // ACTIVIDADES
            val actividades = cat.actividades.orEmpty().map { it.toEntity() }
            val actividadesLocales = catalogo.actividades().associateBy { it.id }
            catalogo.guardarActividades(actividades.filter { esMasNuevo(it.fechaActualizacion, actividadesLocales[it.id]?.fechaActualizacion) })
            catalogo.borrarActividadesNoVigentes(actividades.map { it.id })

            // INSCRIPCIONES (se conserva el nombre si ya lo teníamos)
            val inscripcionesLocales = catalogo.inscripciones().associateBy { it.id }
            val inscripciones = cat.inscripciones.orEmpty().map { remoto ->
                val local = inscripcionesLocales[remoto.id]
                remoto.toEntity().copy(
                    nombre = remoto.nombre ?: local?.nombre,
                    apellido = remoto.apellido ?: local?.apellido
                )
            }
            catalogo.guardarInscripciones(inscripciones.filter { esMasNuevo(it.fechaActualizacion, inscripcionesLocales[it.id]?.fechaActualizacion) })
            catalogo.borrarInscripcionesNoVigentes(inscripciones.map { it.id })

            // VOLUNTARIOS: se respetan las asignaciones hechas offline que aún no se suben
            val pendientes = catalogo.voluntarios().filter { it.pendienteSync }
                .map { it.actividadId to it.alumnoId }.toSet()
            catalogo.borrarVoluntariosSincronizados()
            catalogo.guardarVoluntarios(
                cat.voluntarios.orEmpty()
                    .filter { (it.actividadId to it.alumnoId) !in pendientes }
                    .map {
                        VoluntarioEntity(
                            actividadId = it.actividadId,
                            alumnoId = it.alumnoId,
                            activo = it.activo ?: true,
                            fechaActualizacion = Fechas.desdeServidor(it.fechaActualizacion) ?: 0
                        )
                    }
            )
        }

        // La marca solo avanza si todo lo anterior terminó bien
        cat.fechaServidor?.let { session.ultimaSyncCatalogo = it }

        val cambios = cat.cambios?.values?.sumOf { it.size } ?: 0
        return cat.fechaServidor to cambios
    }

    private fun esMasNuevo(servidor: Long, local: Long?): Boolean = local == null || servidor >= local

    /** Inscritos (con nombre) y hashes de QR de las actividades vigentes, para pasar lista offline. */
    private suspend fun descargarInscritosYQr() {
        val ahora = System.currentTimeMillis()
        val vigentes = catalogo.actividades().filter {
            !it.pendienteSync && it.estado in listOf("PLANIFICADO", "ACTIVO") && it.fechaTermino > ahora - UN_DIA_MS
        }
        for (actividad in vigentes) {
            val inscritos = api.actividades.inscritos(actividad.id)
            if (inscritos.code() == 401) throw SesionExpiradaException()
            if (inscritos.isSuccessful) {
                catalogo.guardarInscripciones(inscritos.body().orEmpty().map { it.toEntity() })
            }
            val qr = api.asistencias.cacheQr(actividad.id)
            if (qr.code() == 401) throw SesionExpiradaException()
            if (qr.isSuccessful) {
                db.withTransaction {
                    catalogo.borrarQrCacheDeActividad(actividad.id)
                    catalogo.guardarQrCache(qr.body()?.codigos.orEmpty().map {
                        QrCacheEntity(
                            id = it.id,
                            inscripcionId = it.inscripcionId,
                            tokenHash = it.tokenHash.lowercase(),
                            fechaExpiracion = Fechas.desdeServidor(it.fechaExpiracion) ?: Long.MAX_VALUE,
                            activo = it.activo ?: true
                        )
                    })
                }
            }
        }
    }

    /** El docente puede cambiar VALIDADA/RECHAZADA/PENDIENTE: se baja con ?desde= (solo lo modificado). */
    private suspend fun actualizarEstadosAsistencias(fechaServidor: String?) {
        val desde = session.ultimaSyncAsistencias
            ?.let { Fechas.desdeServidor(it) }
            ?.let { Fechas.aIsoUtc(it - SOLAPAMIENTO_MS) }
        for (actividadId in cola.actividadesConRegistrosSincronizados()) {
            val resp = api.asistencias.asistenciasDeActividad(actividadId, desde)
            if (resp.code() == 401) throw SesionExpiradaException()
            if (!resp.isSuccessful) continue
            resp.body().orEmpty().forEach { a ->
                a.estadoValidacion?.let { cola.actualizarEstadoRegistro(a.id, it) }
            }
        }
        fechaServidor?.let { session.ultimaSyncAsistencias = it }
    }

    private suspend fun descargarAlumnos() {
        val alumnos = api.usuarios.alumnos().cuerpo().orEmpty()
        db.withTransaction {
            catalogo.guardarAlumnos(alumnos.map { AlumnoEntity(it.id, it.nombre ?: "", it.apellido ?: "") })
            catalogo.borrarAlumnosNoVigentes(alumnos.map { it.id })
        }
    }

    private suspend fun descargarMisAsistencias() {
        val lista = api.asistencias.misAsistencias().cuerpo().orEmpty()
        db.withTransaction {
            cola.borrarMisAsistencias()
            cola.guardarMisAsistencias(lista.map {
                MiAsistenciaEntity(
                    id = it.id,
                    actividadId = it.actividadId ?: "",
                    estadoValidacion = it.estadoValidacion ?: "PENDIENTE",
                    fechaMarcacion = Fechas.desdeServidor(it.fechaMarcacion) ?: 0
                )
            })
        }
    }

    /** Encuestas que el asistente ya envió (por ejemplo desde otro teléfono). */
    private suspend fun descargarMisEncuestas() {
        val lista = api.encuestas.misEncuestas().cuerpo().orEmpty()
        cola.insertarEncuestasDelServidor(lista.map {
            EncuestaEntity(
                id = it.id,
                asistenciaId = it.asistenciaId,
                actividadId = cola.miAsistencia(it.asistenciaId)?.actividadId ?: "",
                satisfaccion = it.satisfaccion ?: 0,
                utilidad = it.utilidad ?: 0,
                comentario = it.comentario ?: "",
                fechaRespuesta = Fechas.desdeServidor(it.fechaRespuesta) ?: 0,
                isSynced = true,
                fechaSincronizacion = Fechas.desdeServidor(it.fechaSincronizacion)
            )
        })
    }

    // ---------------- Mappers DTO -> Entity ----------------

    private fun ProyectoRemote.toEntity() = ProyectoEntity(
        id = id,
        titulo = titulo ?: "",
        descripcion = descripcion ?: "",
        areaTematica = areaTematica ?: "",
        unidadVecinal = unidadVecinal ?: "",
        fechaInicio = fechaInicio?.take(10) ?: "",
        fechaTermino = fechaTermino?.take(10) ?: "",
        estado = estado ?: "PLANIFICADO",
        fechaActualizacion = Fechas.desdeServidor(fechaActualizacion) ?: 0
    )

    private fun ActividadRemote.toEntity() = ActividadEntity(
        id = id,
        proyectoId = proyectoId,
        nombre = nombre ?: "",
        descripcion = descripcion,
        fechaInicio = Fechas.desdeServidor(fechaInicio) ?: 0,
        fechaTermino = Fechas.desdeServidor(fechaTermino) ?: 0,
        cuposMaximos = cuposMaximos ?: 0,
        recinto = recinto ?: "",
        direccion = direccion,
        latitud = latitud ?: 0.0,
        longitud = longitud ?: 0.0,
        radioMetros = radioMetros ?: 100,
        estado = estado ?: "PLANIFICADO",
        fechaActualizacion = Fechas.desdeServidor(fechaActualizacion) ?: 0
    )

    private fun InscripcionRemote.toEntity() = InscripcionEntity(
        id = id,
        actividadId = actividadId,
        usuarioId = usuarioId,
        estado = estado ?: "INSCRITO",
        nombre = nombre,
        apellido = apellido,
        fechaActualizacion = Fechas.desdeServidor(fechaActualizacion) ?: 0
    )

    companion object {
        const val LOCAL = "local-"
        private const val TAG = "SYNC"
        private const val LOTE_MAX = 100              // máximo que acepta el backend por envío
        private const val SOLAPAMIENTO_MS = 2 * 60_000L
        private const val UN_DIA_MS = 24 * 60 * 60_000L
    }
}
