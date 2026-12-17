package com.example.syncpass.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.syncpass.data.Resultado
import com.example.syncpass.data.SyncPassRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Lo común a los 3 perfiles: botón "Sync", contador de pendientes, mensajes y cerrar sesión.
 */
open class BaseSyncViewModel(protected val repo: SyncPassRepository) : ViewModel() {

    val pendientes: StateFlow<Int> = repo.cola.totalPendientesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val sesionExpirada: StateFlow<Boolean> = repo.session.expirada

    private val _mensaje = MutableStateFlow<String?>(null)
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private val _sincronizando = MutableStateFlow(false)
    val sincronizando: StateFlow<Boolean> = _sincronizando.asStateFlow()

    /** Si no es null, se muestra un diálogo para confirmar salir perdiendo datos pendientes. */
    private val _confirmarSalida = MutableStateFlow<String?>(null)
    val confirmarSalida: StateFlow<String?> = _confirmarSalida.asStateFlow()

    protected fun mostrar(texto: String) { _mensaje.value = texto }
    fun limpiarMensaje() { _mensaje.value = null }

    fun sincronizarAhora() {
        if (_sincronizando.value) return
        viewModelScope.launch {
            _sincronizando.value = true
            _mensaje.value = repo.sincronizar().resumen()
            _sincronizando.value = false
        }
    }

    fun cerrarSesion(forzar: Boolean = false, onSalir: () -> Unit) {
        viewModelScope.launch {
            when (val r = repo.cerrarSesion(forzar)) {
                is Resultado.Ok -> { _confirmarSalida.value = null; onSalir() }
                is Resultado.Error -> _confirmarSalida.value = r.mensaje
            }
        }
    }

    fun cancelarSalida() { _confirmarSalida.value = null }
}

/** Evita repetir el object : ViewModelProvider.Factory en cada pantalla. */
@Suppress("UNCHECKED_CAST")
inline fun <VM : ViewModel> factoryDe(crossinline crear: () -> VM): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T = crear() as T
    }
