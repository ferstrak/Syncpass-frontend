package com.example.syncpass.viewmodel

import android.content.Context
import android.location.Location
import android.util.Patterns
import androidx.lifecycle.viewModelScope
import com.example.syncpass.data.Resultado
import com.example.syncpass.data.SyncPassRepository
import com.example.syncpass.data.local.ActividadEntity
import com.example.syncpass.data.local.AlumnoEntity
import com.example.syncpass.data.local.OperacionPendienteEntity
import com.example.syncpass.data.local.ProyectoEntity
import com.example.syncpass.data.local.VoluntarioEntity
import com.example.syncpass.data.remote.ProyectoRequest
import com.example.syncpass.data.remote.RegistroRequest
import com.example.syncpass.data.remote.ResumenAsistencias
import com.example.syncpass.data.remote.ResumenEncuestas
import com.example.syncpass.utils.Fechas
import com.example.syncpass.utils.LocationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DocenteMetricas(
    val actividades: Int = 0,
    val asistenciasMarcadas: Int = 0,
    val validadas: Int = 0,
    val pendientesDeEnvio: Int = 0,
    val operacionesConError: Int = 0
)

data class ResumenServidor(
    val asistencias: ResumenAsistencias?,
    val encuestas: ResumenEncuestas?
)

/**
 * Perfil DOCENTE (administrador). Todo lo que crea funciona SIN internet:
 * se guarda local con un id "local-..." y se encola para enviarlo al servidor.
 */
class DocenteViewModel(
    repo: SyncPassRepository,
    private val appContext: Context
) : BaseSyncViewModel(repo) {

    val proyectos: StateFlow<List<ProyectoEntity>> = repo.catalogo.proyectosFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val actividades: StateFlow<List<ActividadEntity>> = repo.catalogo.actividadesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val alumnos: StateFlow<List<AlumnoEntity>> = repo.catalogo.alumnosFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val voluntarios: StateFlow<List<VoluntarioEntity>> = repo.catalogo.voluntariosActivosFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Cantidad de inscritos por actividad. */
    val inscritosPorActividad: StateFlow<Map<String, Int>> = repo.catalogo.inscripcionesFlow()
        .map { lista -> lista.filter { it.estado == "INSCRITO" }.groupingBy { it.actividadId }.eachCount() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val operaciones: StateFlow<List<OperacionPendienteEntity>> = repo.cola.operacionesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val metricas: StateFlow<DocenteMetricas> = combine(
        repo.catalogo.actividadesFlow(),
        repo.cola.registrosFlow(),
        repo.cola.totalPendientesFlow(),
        repo.cola.operacionesFlow()
    ) { actividades, registros, pendientes, ops ->
        DocenteMetricas(
            actividades = actividades.size,
            asistenciasMarcadas = registros.size,
            validadas = registros.count { it.estadoValidacion == "VALIDADA" },
            pendientesDeEnvio = pendientes,
            operacionesConError = ops.count { it.error != null }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocenteMetricas())

    fun actividadFlow(id: String) = repo.catalogo.actividadFlow(id)

    // ---------------- Crear proyecto ----------------

    fun crearProyecto(
        titulo: String, descripcion: String, area: String, unidadVecinal: String,
        inicio: String, termino: String, onOk: () -> Unit
    ) {
        val error = when {
            titulo.isBlank() || descripcion.isBlank() || area.isBlank() || unidadVecinal.isBlank() ->
                "Completa todos los campos"
            titulo.length > 150 -> "El título no puede superar 150 caracteres"
            !Fechas.esFechaValida(inicio) || !Fechas.esFechaValida(termino) -> "Las fechas deben tener formato AAAA-MM-DD"
            termino.trim() < inicio.trim() -> "La fecha de término no puede ser anterior al inicio"
            else -> null
        }
        if (error != null) { mostrar(error); return }
        viewModelScope.launch {
            repo.crearProyecto(
                ProyectoRequest(titulo.trim(), descripcion.trim(), area.trim(), unidadVecinal.trim(), inicio.trim(), termino.trim())
            )
            mostrar("Proyecto guardado. Se enviará al servidor al sincronizar.")
            onOk()
        }
    }

    // ---------------- Crear actividad ----------------

    private val _ubicacion = MutableStateFlow<Location?>(null)
    val ubicacion: StateFlow<Location?> = _ubicacion.asStateFlow()

    private val _buscandoUbicacion = MutableStateFlow(false)
    val buscandoUbicacion: StateFlow<Boolean> = _buscandoUbicacion.asStateFlow()

    /** El docente puede usar su ubicación actual como centro del radio GPS. */
    fun usarMiUbicacion() {
        viewModelScope.launch {
            _buscandoUbicacion.value = true
            val loc = LocationHelper.obtenerUbicacion(appContext)
            if (loc == null) mostrar("No se pudo obtener tu ubicación. Activa el GPS y da permiso.")
            _ubicacion.value = loc
            _buscandoUbicacion.value = false
        }
    }

    fun crearActividad(
        proyectoId: String?, nombre: String, descripcion: String, fecha: String, horaInicio: String,
        horaTermino: String, cupos: String, recinto: String, direccion: String,
        latitud: String, longitud: String, radio: String, onOk: () -> Unit
    ) {
        val inicio = Fechas.deFormulario(fecha, horaInicio)
        val termino = Fechas.deFormulario(fecha, horaTermino)
        val lat = latitud.replace(",", ".").toDoubleOrNull()
        val lng = longitud.replace(",", ".").toDoubleOrNull()
        val cuposInt = cupos.toIntOrNull()
        val radioInt = radio.toIntOrNull()
        val error = when {
            proyectoId == null -> "Elige un proyecto"
            nombre.isBlank() || recinto.isBlank() -> "Nombre y recinto son obligatorios"
            inicio == null || termino == null -> "Fecha (AAAA-MM-DD) u hora (HH:MM) inválida"
            termino <= inicio -> "La hora de término debe ser posterior al inicio"
            cuposInt == null || cuposInt <= 0 -> "Los cupos deben ser un número mayor a 0"
            radioInt == null || radioInt <= 0 -> "El radio debe ser un número mayor a 0"
            lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0 ->
                "Coordenadas inválidas (usa \"Mi ubicación\")"
            else -> null
        }
        if (error != null) { mostrar(error); return }
        viewModelScope.launch {
            repo.crearActividad(
                proyectoId = proyectoId!!, nombre = nombre.trim(), descripcion = descripcion.trim().ifBlank { null },
                inicio = inicio!!, termino = termino!!, cupos = cuposInt!!, recinto = recinto.trim(),
                direccion = direccion.trim().ifBlank { null }, latitud = lat!!, longitud = lng!!, radio = radioInt!!
            )
            mostrar("Actividad guardada. Se enviará al servidor al sincronizar.")
            onOk()
        }
    }

    // ---------------- Alumnos y voluntarios ----------------

    fun crearAlumno(nombre: String, apellido: String, correo: String, password: String, onOk: () -> Unit) {
        val error = when {
            nombre.isBlank() || apellido.isBlank() -> "Nombre y apellido son obligatorios"
            !Patterns.EMAIL_ADDRESS.matcher(correo.trim()).matches() -> "Correo inválido"
            password.length !in 8..50 -> "La contraseña debe tener entre 8 y 50 caracteres"
            else -> null
        }
        if (error != null) { mostrar(error); return }
        viewModelScope.launch {
            repo.crearAlumno(RegistroRequest(nombre.trim(), apellido.trim(), correo.trim(), password))
            mostrar("Alumno guardado. Se creará en el servidor al sincronizar.")
            onOk()
        }
    }

    fun cambiarAsignacion(actividadId: String, alumnoId: String, asignar: Boolean) {
        viewModelScope.launch { repo.asignarVoluntario(actividadId, alumnoId, asignar) }
    }

    // ---------------- Estado de actividades y proyectos (offline) ----------------

    fun cambiarEstadoActividad(actividadId: String, estado: String) {
        viewModelScope.launch {
            repo.cambiarEstadoActividad(actividadId, estado)
            mostrar("Actividad marcada como $estado. Se enviará al servidor al sincronizar.")
        }
    }

    fun cambiarEstadoProyecto(proyectoId: String, estado: String) {
        viewModelScope.launch {
            repo.cambiarEstadoProyecto(proyectoId, estado)
            mostrar("Proyecto marcado como $estado. Se enviará al servidor al sincronizar.")
        }
    }

    // ---------------- Resumen del servidor (online) ----------------

    private val _resumen = MutableStateFlow<ResumenServidor?>(null)
    val resumen: StateFlow<ResumenServidor?> = _resumen.asStateFlow()

    fun cargarResumen(actividadId: String) {
        if (actividadId.startsWith("local-")) { mostrar("Sincroniza primero: la actividad aún no existe en el servidor."); return }
        viewModelScope.launch {
            when (val r = repo.resumenServidor(actividadId)) {
                is Resultado.Ok -> _resumen.value = ResumenServidor(r.dato.first, r.dato.second)
                is Resultado.Error -> mostrar(r.mensaje)
            }
        }
    }
}
