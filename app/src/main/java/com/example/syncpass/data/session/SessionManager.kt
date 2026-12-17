package com.example.syncpass.data.session

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object Roles {
    const val DOCENTE = "DOCENTE"
    const val ALUMNO = "ALUMNO"       // estudiante voluntario
    const val ASISTENTE = "ASISTENTE" // participante externo
}

data class Sesion(
    val token: String,
    val usuarioId: String,
    val rol: String,
    val correo: String,
    val expiraEn: Long
) {
    val tokenVencido: Boolean get() = System.currentTimeMillis() >= expiraEn
}

/**
 * Guarda la sesión (token JWT de ms-usuarios) en SharedPreferences.
 * Así la app abre directo en el menú del rol aunque no haya internet (Offline-First).
 * El token dura 8 horas: si vence, se puede seguir trabajando offline y solo se pide
 * iniciar sesión de nuevo para sincronizar.
 *
 * También guarda las marcas de tiempo de la última sincronización ("desde").
 */
class SessionManager(context: Context) {

    private val prefs = context.getSharedPreferences("syncpass_sesion", Context.MODE_PRIVATE)

    private val _sesion = MutableStateFlow(leer())
    val sesion: StateFlow<Sesion?> = _sesion.asStateFlow()

    /** true cuando el servidor respondió 401: hay que volver a iniciar sesión para sincronizar. */
    private val _expirada = MutableStateFlow(false)
    val expirada: StateFlow<Boolean> = _expirada.asStateFlow()

    val actual: Sesion? get() = _sesion.value

    private fun leer(): Sesion? {
        val token = prefs.getString(K_TOKEN, null) ?: return null
        return Sesion(
            token = token,
            usuarioId = prefs.getString(K_ID, "") ?: "",
            rol = prefs.getString(K_ROL, "") ?: "",
            correo = prefs.getString(K_CORREO, "") ?: "",
            expiraEn = prefs.getLong(K_EXPIRA, 0)
        )
    }

    fun guardar(sesion: Sesion) {
        prefs.edit()
            .putString(K_TOKEN, sesion.token)
            .putString(K_ID, sesion.usuarioId)
            .putString(K_ROL, sesion.rol)
            .putString(K_CORREO, sesion.correo)
            .putLong(K_EXPIRA, sesion.expiraEn)
            .apply()
        _sesion.value = sesion
        _expirada.value = false
    }

    fun marcarExpirada() { _expirada.value = true }

    /** Dueño de los datos locales: si entra otro usuario, la BD local se limpia. */
    val ultimoUsuarioId: String? get() = prefs.getString(K_ID, null)

    var ultimaSyncCatalogo: String?
        get() = prefs.getString(K_SYNC_CATALOGO, null)
        set(v) { prefs.edit().putString(K_SYNC_CATALOGO, v).apply() }

    var ultimaSyncAsistencias: String?
        get() = prefs.getString(K_SYNC_ASISTENCIAS, null)
        set(v) { prefs.edit().putString(K_SYNC_ASISTENCIAS, v).apply() }

    /** Momento (epoch ms) de la última sincronización exitosa, para mostrarlo en pantalla. */
    var ultimaSyncExitosa: Long
        get() = prefs.getLong(K_SYNC_OK, 0)
        set(v) { prefs.edit().putLong(K_SYNC_OK, v).apply() }

    fun cerrar() {
        prefs.edit().clear().apply()
        _sesion.value = null
        _expirada.value = false
    }

    private companion object {
        const val K_TOKEN = "token"
        const val K_ID = "usuario_id"
        const val K_ROL = "rol"
        const val K_CORREO = "correo"
        const val K_EXPIRA = "expira_en"
        const val K_SYNC_CATALOGO = "ultima_sync_catalogo"
        const val K_SYNC_ASISTENCIAS = "ultima_sync_asistencias"
        const val K_SYNC_OK = "ultima_sync_ok"
    }
}
