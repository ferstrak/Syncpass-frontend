package com.example.syncpass.viewmodel

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.syncpass.data.Resultado
import com.example.syncpass.data.SyncPassRepository
import com.example.syncpass.data.session.Sesion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AuthUiState(
    val nombre: String = "",
    val apellido: String = "",
    val correo: String = "",
    val password: String = "",
    val password2: String = "",
    val cargando: Boolean = false,
    val error: String? = null,
    val sesion: Sesion? = null // != null -> login correcto, navegar según el rol
)

/** Login y registro (ms-usuarios). */
class LoginViewModel(private val repo: SyncPassRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState(correo = repo.session.actual?.correo ?: ""))
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private fun editar(cambio: AuthUiState.() -> AuthUiState) { _uiState.value = _uiState.value.cambio().copy(error = null) }

    fun onNombre(v: String) = editar { copy(nombre = v) }
    fun onApellido(v: String) = editar { copy(apellido = v) }
    fun onCorreo(v: String) = editar { copy(correo = v.trim()) }
    fun onPassword(v: String) = editar { copy(password = v) }
    fun onPassword2(v: String) = editar { copy(password2 = v) }

    private fun correoValido(c: String) = Patterns.EMAIL_ADDRESS.matcher(c).matches()

    fun login() {
        val s = _uiState.value
        when {
            !correoValido(s.correo) -> { _uiState.value = s.copy(error = "Ingresa un correo válido"); return }
            s.password.isBlank() -> { _uiState.value = s.copy(error = "Ingresa tu contraseña"); return }
        }
        ejecutar { repo.login(s.correo, s.password) }
    }

    /** Las reglas son las mismas que valida el backend (UsuarioDtos.Registro). */
    fun registrar() {
        val s = _uiState.value
        val error = when {
            s.nombre.isBlank() || s.apellido.isBlank() -> "Nombre y apellido son obligatorios"
            !correoValido(s.correo) -> "Ingresa un correo válido"
            s.password.length < 8 -> "La contraseña debe tener al menos 8 caracteres"
            s.password.length > 50 -> "La contraseña no puede tener más de 50 caracteres"
            s.password != s.password2 -> "Las contraseñas no coinciden"
            else -> null
        }
        if (error != null) { _uiState.value = s.copy(error = error); return }
        ejecutar { repo.registrar(s.nombre, s.apellido, s.correo, s.password) }
    }

    private fun ejecutar(accion: suspend () -> Resultado<Sesion>) {
        _uiState.value = _uiState.value.copy(cargando = true, error = null)
        viewModelScope.launch {
            _uiState.value = when (val r = accion()) {
                is Resultado.Ok -> _uiState.value.copy(cargando = false, sesion = r.dato, password = "", password2 = "")
                is Resultado.Error -> _uiState.value.copy(cargando = false, error = r.mensaje)
            }
        }
    }
}
