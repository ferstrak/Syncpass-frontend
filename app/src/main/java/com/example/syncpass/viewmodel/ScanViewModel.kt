package com.example.syncpass.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.syncpass.data.ResultadoEscaneo
import com.example.syncpass.data.SyncPassRepository
import com.example.syncpass.data.local.ActividadEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** Un único estado para la pantalla: nunca "cargando y con error" a la vez. */
sealed interface ScanUiState {
    data object Escaneando : ScanUiState
    data object Procesando : ScanUiState
    data class Listo(val resultado: ResultadoEscaneo) : ScanUiState
}

/** Pasar lista: funciona 100% en modo avión. */
class ScanViewModel(
    repo: SyncPassRepository,
    private val actividadId: String
) : BaseSyncViewModel(repo) {

    private val _uiState = MutableStateFlow<ScanUiState>(ScanUiState.Escaneando)
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    val actividad: StateFlow<ActividadEntity?> = repo.catalogo.actividadFlow(actividadId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val registradosEnActividad: StateFlow<Int> = repo.cola.registrosFlow()
        .map { lista -> lista.count { it.actividadId == actividadId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val inscritos: StateFlow<Int> = repo.catalogo.inscritosFlow(actividadId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    // La cámara entrega muchos frames por segundo: esto evita procesar el mismo QR varias veces.
    private val procesando = AtomicBoolean(false)

    /** Llamado desde el analizador de la cámara. */
    fun onQrDetectado(texto: String) {
        if (_uiState.value !is ScanUiState.Escaneando) return
        if (!procesando.compareAndSet(false, true)) return
        _uiState.value = ScanUiState.Procesando
        viewModelScope.launch {
            try {
                _uiState.value = ScanUiState.Listo(repo.registrarAsistencia(actividadId, texto))
            } catch (e: Exception) {
                _uiState.value = ScanUiState.Listo(ResultadoEscaneo.Error("No se pudo guardar: ${e.message}"))
            } finally {
                procesando.set(false)
            }
        }
    }

    fun escanearOtro() { _uiState.value = ScanUiState.Escaneando }
}
