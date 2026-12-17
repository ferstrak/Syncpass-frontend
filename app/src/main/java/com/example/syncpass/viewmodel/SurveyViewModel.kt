package com.example.syncpass.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.syncpass.data.Resultado
import com.example.syncpass.data.SyncPassRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SurveyUiState(
    val satisfaccion: Int = 0, // 0 = aún no elige
    val utilidad: Int = 0,
    val comentarios: String = "",
    val guardando: Boolean = false,
    val enviada: Boolean = false,
    val error: String? = null
)

/** Encuesta del ASISTENTE sobre una asistencia suya ya validada. Se guarda offline. */
class SurveyViewModel(
    repo: SyncPassRepository,
    private val asistenciaId: String
) : BaseSyncViewModel(repo) {

    private val _uiState = MutableStateFlow(SurveyUiState())
    val uiState: StateFlow<SurveyUiState> = _uiState.asStateFlow()

    fun onSatisfaccion(valor: Int) { _uiState.value = _uiState.value.copy(satisfaccion = valor, error = null) }
    fun onUtilidad(valor: Int) { _uiState.value = _uiState.value.copy(utilidad = valor, error = null) }
    fun onComentarios(texto: String) {
        if (texto.length <= MAX_COMENTARIO) _uiState.value = _uiState.value.copy(comentarios = texto)
    }

    fun guardar() {
        val s = _uiState.value
        if (s.satisfaccion !in 1..5 || s.utilidad !in 1..5) {
            _uiState.value = s.copy(error = "Elige de 1 a 5 estrellas en ambas preguntas.")
            return
        }
        _uiState.value = s.copy(guardando = true, error = null)
        viewModelScope.launch {
            _uiState.value = when (val r = repo.guardarEncuesta(asistenciaId, s.satisfaccion, s.utilidad, s.comentarios)) {
                is Resultado.Ok -> _uiState.value.copy(guardando = false, enviada = true)
                is Resultado.Error -> _uiState.value.copy(guardando = false, error = r.mensaje)
            }
        }
    }

    companion object {
        const val MAX_COMENTARIO = 2000 // límite de EncuestaDtos.Registro en el backend
    }
}
