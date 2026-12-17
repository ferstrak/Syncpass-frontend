package com.example.syncpass.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.syncpass.data.Resultado
import com.example.syncpass.data.SyncPassRepository
import com.example.syncpass.data.local.ActividadEntity
import com.example.syncpass.data.local.EncuestaEntity
import com.example.syncpass.data.local.InscripcionEntity
import com.example.syncpass.data.local.MiAsistenciaEntity
import com.example.syncpass.data.local.MiQrEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Perfil ASISTENTE (participante externo): se inscribe, muestra su QR y responde encuestas.
 * Inscribirse y pedir el QR necesitan internet; mostrar el QR y responder la encuesta, no.
 */
class AsistenteViewModel(repo: SyncPassRepository) : BaseSyncViewModel(repo) {

    private val miId = repo.session.actual?.usuarioId ?: ""

    val actividades: StateFlow<List<ActividadEntity>> = repo.catalogo.actividadesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Mis inscripciones vigentes (el catálogo del asistente solo trae las suyas). */
    val misInscripciones: StateFlow<List<InscripcionEntity>> = repo.catalogo.inscripcionesFlow()
        .map { lista -> lista.filter { it.usuarioId == miId && it.estado == "INSCRITO" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val misAsistencias: StateFlow<List<MiAsistenciaEntity>> = repo.cola.misAsistenciasFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val encuestas: StateFlow<List<EncuestaEntity>> = repo.cola.encuestasFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _ocupado = MutableStateFlow(false)
    val ocupado: StateFlow<Boolean> = _ocupado.asStateFlow()

    fun miQr(inscripcionId: String): Flow<MiQrEntity?> = repo.cola.miQrFlow(inscripcionId)

    private fun accion(textoOk: String, bloque: suspend () -> Resultado<*>) {
        if (_ocupado.value) return
        viewModelScope.launch {
            _ocupado.value = true
            when (val r = bloque()) {
                is Resultado.Ok<*> -> mostrar(textoOk)
                is Resultado.Error -> mostrar(r.mensaje)
            }
            _ocupado.value = false
        }
    }

    fun inscribirme(actividadId: String) =
        accion("¡Inscripción lista! Tu QR quedó guardado en el teléfono.") { repo.inscribirme(actividadId) }

    fun cancelar(inscripcion: InscripcionEntity) =
        accion("Inscripción cancelada.") { repo.cancelarInscripcion(inscripcion) }

    fun pedirQr(inscripcionId: String, actividadId: String) =
        accion("QR actualizado.") { repo.pedirQr(inscripcionId, actividadId) }
}
