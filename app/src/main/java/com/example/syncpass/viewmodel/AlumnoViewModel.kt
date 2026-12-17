package com.example.syncpass.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.syncpass.data.SyncPassRepository
import com.example.syncpass.data.local.ActividadEntity
import com.example.syncpass.data.local.RegistroAsistenciaEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Perfil ALUMNO (estudiante voluntario): ve solo las actividades a las que el docente
 * lo asignó (el catálogo del servidor ya viene filtrado) y pasa lista en ellas.
 */
class AlumnoViewModel(repo: SyncPassRepository) : BaseSyncViewModel(repo) {

    val actividades: StateFlow<List<ActividadEntity>> = repo.catalogo.actividadesFlow()
        .map { lista -> lista.filter { it.estado != "CANCELADO" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val inscritosPorActividad: StateFlow<Map<String, Int>> = repo.catalogo.inscripcionesFlow()
        .map { lista -> lista.filter { it.estado == "INSCRITO" }.groupingBy { it.actividadId }.eachCount() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val registros: StateFlow<List<RegistroAsistenciaEntity>> = repo.cola.registrosFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
