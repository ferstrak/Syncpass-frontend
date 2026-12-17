package com.example.syncpass.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.example.syncpass.data.local.ActividadEntity
import com.example.syncpass.data.local.AlumnoEntity
import com.example.syncpass.data.local.AppDatabase
import com.example.syncpass.data.local.EncuestaEntity
import com.example.syncpass.data.local.InscripcionEntity
import com.example.syncpass.data.local.MiQrEntity
import com.example.syncpass.data.local.OperacionPendienteEntity
import com.example.syncpass.data.local.ProyectoEntity
import com.example.syncpass.data.local.RegistroAsistenciaEntity
import com.example.syncpass.data.local.TipoOperacion
import com.example.syncpass.data.local.VoluntarioEntity
import com.example.syncpass.data.remote.ActividadRequest
import com.example.syncpass.data.remote.ApiClient
import com.example.syncpass.data.remote.EstadoOperacion
import com.example.syncpass.data.remote.LoginRequest
import com.example.syncpass.data.remote.ProyectoRequest
import com.example.syncpass.data.remote.QrRequest
import com.example.syncpass.data.remote.RegistroRequest
import com.example.syncpass.data.remote.ResumenAsistencias
import com.example.syncpass.data.remote.ResumenEncuestas
import com.example.syncpass.data.remote.VoluntarioOperacion
import com.example.syncpass.data.session.Roles
import com.example.syncpass.data.session.Sesion
import com.example.syncpass.data.session.SessionManager
import com.example.syncpass.sync.SyncManager
import com.example.syncpass.sync.SyncResultado
import com.example.syncpass.sync.SyncScheduler
import com.example.syncpass.utils.Fechas
import com.example.syncpass.utils.GeoUtils
import com.example.syncpass.utils.LocationHelper
import com.example.syncpass.utils.QrUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/** Resultado simple para operaciones que pueden fallar con un mensaje para el usuario. */
sealed interface Resultado<out T> {
    data class Ok<T>(val dato: T) : Resultado<T>
    data class Error(val mensaje: String) : Resultado<Nothing>
}

sealed interface ResultadoEscaneo {
    data class Ok(
        val nombre: String,
        val esValidoGps: Boolean,
        val distanciaMetros: Double?,
        val radioMetros: Int,
        val verificadoOffline: Boolean
    ) : ResultadoEscaneo
    data class Error(val mensaje: String) : ResultadoEscaneo
}

/**
 * Único punto de acceso a los datos para los ViewModels.
 * - Lo que es "de terreno" (pasar lista, encuesta, tareas del docente) se guarda LOCAL y se encola.
 * - Lo que solo el servidor puede hacer (login, inscribirse, emitir el token QR) requiere internet.
 */
class SyncPassRepository(
    private val appContext: Context,
    private val db: AppDatabase,
    private val api: ApiClient,
    val session: SessionManager,
    private val syncManager: SyncManager
) {
    val catalogo = db.catalogoDao()
    val cola = db.colaDao()

    private fun sinRed(e: Exception) = Resultado.Error(
        if (e is IOException) "Sin conexión con el servidor. Esta acción necesita internet."
        else e.message ?: "Error inesperado"
    )

    // =====================================================================
    // SESIÓN (ms-usuarios)
    // =====================================================================

    suspend fun login(correo: String, password: String): Resultado<Sesion> = withContext(Dispatchers.IO) {
        try {
            val resp = api.auth.login(LoginRequest(correo.trim(), password))
            if (resp.code() == 401) return@withContext Resultado.Error("Correo o contraseña incorrectos")
            val body = resp.body()
            if (!resp.isSuccessful || body == null) return@withContext Resultado.Error(api.mensajeDeError(resp))

            // Si entra OTRO usuario en este teléfono, se limpian los datos locales del anterior.
            val anterior = session.ultimoUsuarioId
            if (anterior != null && anterior != body.id) {
                if (cola.totalPendientes() > 0) {
                    return@withContext Resultado.Error(
                        "Hay datos sin sincronizar de otro usuario en este teléfono. Ese usuario debe entrar y sincronizar primero."
                    )
                }
                db.clearAllTables()
                session.cerrar()
            }

            val sesion = Sesion(
                token = body.token,
                usuarioId = body.id,
                rol = body.rol,
                correo = correo.trim().lowercase(),
                expiraEn = System.currentTimeMillis() + (body.expiresIn ?: 28_800L) * 1000
            )
            session.guardar(sesion)
            SyncScheduler.programarSyncPeriodica(appContext)
            SyncScheduler.programarSyncInmediata(appContext)
            Resultado.Ok(sesion)
        } catch (e: Exception) {
            if (e is IOException) Resultado.Error("Sin conexión. Para iniciar sesión necesitas internet (después la app funciona offline).")
            else sinRed(e)
        }
    }

    /** Registro público: el backend crea siempre un ASISTENTE. Luego inicia sesión automáticamente. */
    suspend fun registrar(nombre: String, apellido: String, correo: String, password: String): Resultado<Sesion> =
        withContext(Dispatchers.IO) {
            try {
                val resp = api.auth.registro(RegistroRequest(nombre.trim(), apellido.trim(), correo.trim(), password))
                if (resp.code() == 409) return@withContext Resultado.Error("Ese correo ya está registrado")
                if (!resp.isSuccessful) return@withContext Resultado.Error(api.mensajeDeError(resp))
                login(correo, password)
            } catch (e: Exception) {
                sinRed(e)
            }
        }

    /** No deja cerrar sesión con datos sin enviar (se perderían), salvo que el usuario lo fuerce. */
    suspend fun cerrarSesion(forzar: Boolean): Resultado<Unit> = withContext(Dispatchers.IO) {
        val pendientes = cola.totalPendientes()
        if (pendientes > 0 && !forzar) {
            return@withContext Resultado.Error("Tienes $pendientes datos sin sincronizar.")
        }
        SyncScheduler.cancelar(appContext)
        db.clearAllTables()
        session.cerrar()
        Resultado.Ok(Unit)
    }

    suspend fun sincronizar(): SyncResultado = syncManager.sincronizar()

    // =====================================================================
    // DOCENTE: funciones OFFLINE (se guardan local + operación en la cola)
    // =====================================================================

    private fun nuevoIdLocal() = SyncManager.LOCAL + UUID.randomUUID().toString()

    private suspend fun encolar(tipo: String, payload: Any, localId: String?) {
        cola.insertarOperacion(OperacionPendienteEntity(tipo = tipo, payload = api.gson.toJson(payload), localId = localId))
    }

    suspend fun crearProyecto(req: ProyectoRequest) {
        val id = nuevoIdLocal()
        db.withTransaction {
            catalogo.guardarProyectos(listOf(
                ProyectoEntity(
                    id = id, titulo = req.titulo, descripcion = req.descripcion,
                    areaTematica = req.areaTematica, unidadVecinal = req.unidadVecinal,
                    fechaInicio = req.fechaInicio, fechaTermino = req.fechaTermino,
                    estado = "PLANIFICADO", pendienteSync = true
                )
            ))
            encolar(TipoOperacion.CREAR_PROYECTO, req, id)
        }
        SyncScheduler.programarSyncInmediata(appContext)
    }

    suspend fun crearActividad(
        proyectoId: String, nombre: String, descripcion: String?, inicio: Long, termino: Long,
        cupos: Int, recinto: String, direccion: String?, latitud: Double, longitud: Double, radio: Int
    ) {
        val id = nuevoIdLocal()
        val req = ActividadRequest(
            proyectoId = proyectoId, // puede ser "local-..." si el proyecto también se creó offline
            nombre = nombre, descripcion = descripcion,
            fechaInicio = Fechas.aIso(inicio), fechaTermino = Fechas.aIso(termino),
            cuposMaximos = cupos, recinto = recinto, direccion = direccion,
            latitud = latitud, longitud = longitud, radioMetros = radio
        )
        db.withTransaction {
            catalogo.guardarActividades(listOf(
                ActividadEntity(
                    id = id, proyectoId = proyectoId, nombre = nombre, descripcion = descripcion,
                    fechaInicio = inicio, fechaTermino = termino, cuposMaximos = cupos,
                    recinto = recinto, direccion = direccion, latitud = latitud, longitud = longitud,
                    radioMetros = radio, estado = "PLANIFICADO", pendienteSync = true
                )
            ))
            encolar(TipoOperacion.CREAR_ACTIVIDAD, req, id)
        }
        SyncScheduler.programarSyncInmediata(appContext)
    }

    suspend fun crearAlumno(req: RegistroRequest) {
        val id = nuevoIdLocal()
        db.withTransaction {
            catalogo.guardarAlumnos(listOf(AlumnoEntity(id, req.nombre, req.apellido, pendienteSync = true)))
            encolar(TipoOperacion.CREAR_ALUMNO, req, id)
        }
        SyncScheduler.programarSyncInmediata(appContext)
    }

    suspend fun asignarVoluntario(actividadId: String, alumnoId: String, asignar: Boolean) {
        db.withTransaction {
            catalogo.guardarVoluntarios(listOf(VoluntarioEntity(actividadId, alumnoId, activo = asignar, pendienteSync = true)))
            encolar(
                if (asignar) TipoOperacion.ASIGNAR_VOLUNTARIO else TipoOperacion.QUITAR_VOLUNTARIO,
                VoluntarioOperacion(actividadId, alumnoId), null
            )
        }
        SyncScheduler.programarSyncInmediata(appContext)
    }

    /**
     * Cambiar estado (offline): PLANIFICADO, ACTIVO, FINALIZADO o CANCELADO.
     * No se borra nada: CANCELADO es un "borrado lógico" que conserva asistencias y encuestas.
     */
    suspend fun cambiarEstadoActividad(actividadId: String, estado: String) {
        db.withTransaction {
            catalogo.cambiarEstadoActividad(actividadId, estado)
            encolar(TipoOperacion.ESTADO_ACTIVIDAD, EstadoOperacion(actividadId, estado), null)
        }
        SyncScheduler.programarSyncInmediata(appContext)
    }

    suspend fun cambiarEstadoProyecto(proyectoId: String, estado: String) {
        db.withTransaction {
            catalogo.cambiarEstadoProyecto(proyectoId, estado)
            encolar(TipoOperacion.ESTADO_PROYECTO, EstadoOperacion(proyectoId, estado), null)
        }
        SyncScheduler.programarSyncInmediata(appContext)
    }

    /** Resumen calculado por el servidor (requiere internet). */
    suspend fun resumenServidor(actividadId: String): Resultado<Pair<ResumenAsistencias?, ResumenEncuestas?>> =
        withContext(Dispatchers.IO) {
            try {
                val a = api.asistencias.resumen(actividadId)
                val e = api.encuestas.resumen(actividadId)
                if (!a.isSuccessful) return@withContext Resultado.Error(api.mensajeDeError(a))
                Resultado.Ok(a.body() to e.body())
            } catch (ex: Exception) {
                sinRed(ex)
            }
        }

    // =====================================================================
    // ALUMNO / DOCENTE: PASAR LISTA (100% offline)
    // =====================================================================

    suspend fun registrarAsistencia(actividadId: String, textoQr: String): ResultadoEscaneo = withContext(Dispatchers.IO) {
        val qr = QrUtils.leer(textoQr)
            ?: return@withContext ResultadoEscaneo.Error("Este código no es un QR de SyncPass.")
        val actividad = catalogo.actividad(actividadId)
            ?: return@withContext ResultadoEscaneo.Error("La actividad ya no está en el teléfono. Sincroniza.")

        if (actividad.estado == "CANCELADO" || actividad.estado == "FINALIZADO") {
            return@withContext ResultadoEscaneo.Error("La actividad está ${actividad.estado.lowercase()}.")
        }
        val ahora = System.currentTimeMillis()
        // El backend rechaza marcas fuera del horario: mejor avisar ahora que al sincronizar.
        if (ahora < actividad.fechaInicio || ahora > actividad.fechaTermino) {
            return@withContext ResultadoEscaneo.Error(
                "Solo se puede pasar lista durante la actividad (${Fechas.horario(actividad.fechaInicio, actividad.fechaTermino)})."
            )
        }

        val inscripcion = catalogo.inscripcion(qr.inscripcionId)
        if (inscripcion != null && inscripcion.actividadId != actividadId) {
            return@withContext ResultadoEscaneo.Error("Este QR es de otra actividad.")
        }
        if (inscripcion != null && inscripcion.estado != "INSCRITO") {
            return@withContext ResultadoEscaneo.Error("La inscripción de esta persona está cancelada.")
        }
        val nombre = inscripcion?.let { listOfNotNull(it.nombre, it.apellido).joinToString(" ") }
            ?.takeIf { it.isNotBlank() } ?: "Asistente"

        if (cola.existeRegistro(qr.inscripcionId)) {
            return@withContext ResultadoEscaneo.Error("$nombre ya tiene su asistencia registrada.")
        }

        // Verificación offline del QR con los hashes descargados (el token nunca se guarda en el servidor)
        val enCache = catalogo.qrPorHash(QrUtils.sha256(qr.tokenQr))
        if (enCache != null && enCache.inscripcionId != qr.inscripcionId) {
            return@withContext ResultadoEscaneo.Error("QR alterado: el código no corresponde a esa inscripción.")
        }
        val verificado = enCache != null && ahora < enCache.fechaExpiracion

        // GPS: funciona en modo avión
        val ubicacion = LocationHelper.obtenerUbicacion(appContext)
        val distancia = ubicacion?.let {
            GeoUtils.distanciaMetros(it.latitude, it.longitude, actividad.latitud, actividad.longitud)
        }
        val esValido = GeoUtils.estaDentroDelRadio(distancia, actividad.radioMetros.toDouble())

        try {
            cola.insertarRegistro(
                RegistroAsistenciaEntity(
                    actividadId = actividadId,
                    inscripcionId = qr.inscripcionId,
                    tokenQr = qr.tokenQr,
                    fechaMarcacion = ahora,
                    latitud = ubicacion?.latitude,
                    longitud = ubicacion?.longitude,
                    precisionMetros = ubicacion?.accuracy,
                    esValidoGpsLocal = esValido,
                    verificadoOffline = verificado
                )
            )
        } catch (e: SQLiteConstraintException) {
            return@withContext ResultadoEscaneo.Error("$nombre ya tiene su asistencia registrada.")
        }
        SyncScheduler.programarSyncInmediata(appContext)

        ResultadoEscaneo.Ok(nombre, esValido, distancia, actividad.radioMetros, verificado)
    }

    // =====================================================================
    // ASISTENTE
    // =====================================================================

    /** Inscribirse requiere internet (el servidor controla los cupos). Luego pide el QR automáticamente. */
    suspend fun inscribirme(actividadId: String): Resultado<String> = withContext(Dispatchers.IO) {
        try {
            val resp = api.actividades.inscribirme(actividadId)
            val body = resp.body()
            if (!resp.isSuccessful || body?.id == null) return@withContext Resultado.Error(api.mensajeDeError(resp))
            catalogo.guardarInscripciones(listOf(
                InscripcionEntity(
                    id = body.id, actividadId = actividadId,
                    usuarioId = session.actual?.usuarioId ?: "", estado = body.estado ?: "INSCRITO"
                )
            ))
            pedirQr(body.id, actividadId)
            Resultado.Ok(body.id)
        } catch (e: Exception) {
            sinRed(e)
        }
    }

    suspend fun cancelarInscripcion(inscripcion: InscripcionEntity): Resultado<Unit> = withContext(Dispatchers.IO) {
        try {
            val resp = api.actividades.cancelarInscripcion(inscripcion.actividadId)
            if (!resp.isSuccessful) return@withContext Resultado.Error(api.mensajeDeError(resp))
            catalogo.guardarInscripciones(listOf(inscripcion.copy(estado = "CANCELADO")))
            Resultado.Ok(Unit)
        } catch (e: Exception) {
            sinRed(e)
        }
    }

    /** El servidor genera el token; la app lo guarda para mostrar el QR sin internet. */
    suspend fun pedirQr(inscripcionId: String, actividadId: String): Resultado<Unit> = withContext(Dispatchers.IO) {
        try {
            val resp = api.asistencias.emitirQr(QrRequest(inscripcionId))
            val body = resp.body()
            if (!resp.isSuccessful || body == null) return@withContext Resultado.Error(api.mensajeDeError(resp))
            cola.guardarMiQr(
                MiQrEntity(
                    inscripcionId = inscripcionId,
                    actividadId = actividadId,
                    tokenQr = body.tokenQr,
                    fechaExpiracion = Fechas.desdeServidor(body.fechaExpiracion) ?: Long.MAX_VALUE
                )
            )
            Resultado.Ok(Unit)
        } catch (e: Exception) {
            sinRed(e)
        }
    }

    /** Encuesta OFFLINE sobre una asistencia propia ya VALIDADA. */
    suspend fun guardarEncuesta(asistenciaId: String, satisfaccion: Int, utilidad: Int, comentario: String): Resultado<Unit> =
        withContext(Dispatchers.IO) {
            val asistencia = cola.miAsistencia(asistenciaId)
                ?: return@withContext Resultado.Error("No se encontró la asistencia. Sincroniza.")
            if (asistencia.estadoValidacion != "VALIDADA") {
                return@withContext Resultado.Error("Solo puedes evaluar actividades con asistencia validada.")
            }
            try {
                cola.insertarEncuesta(
                    EncuestaEntity(
                        asistenciaId = asistenciaId,
                        actividadId = asistencia.actividadId,
                        satisfaccion = satisfaccion,
                        utilidad = utilidad,
                        comentario = comentario.trim(),
                        fechaRespuesta = System.currentTimeMillis()
                    )
                )
            } catch (e: SQLiteConstraintException) {
                return@withContext Resultado.Error("Ya respondiste la encuesta de esta actividad.")
            }
            SyncScheduler.programarSyncInmediata(appContext)
            Resultado.Ok(Unit)
        }

    val esDocente: Boolean get() = session.actual?.rol == Roles.DOCENTE
}
