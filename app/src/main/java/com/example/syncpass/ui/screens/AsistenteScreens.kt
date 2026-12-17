package com.example.syncpass.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.syncpass.ui.components.*
import com.example.syncpass.utils.Fechas
import com.example.syncpass.utils.QrUtils
import com.example.syncpass.viewmodel.AsistenteViewModel

// =====================================================================
// INICIO ASISTENTE
// =====================================================================

@Composable
fun AsistenteHomeScreen(
    vm: AsistenteViewModel,
    onVerQr: (inscripcionId: String, actividadId: String) -> Unit,
    onEncuesta: (asistenciaId: String) -> Unit,
    onSalir: () -> Unit,
    onReLogin: () -> Unit
) {
    val actividades by vm.actividades.collectAsStateWithLifecycle()
    val inscripciones by vm.misInscripciones.collectAsStateWithLifecycle()
    val asistencias by vm.misAsistencias.collectAsStateWithLifecycle()
    val encuestas by vm.encuestas.collectAsStateWithLifecycle()
    val ocupado by vm.ocupado.collectAsStateWithLifecycle()

    val porId = actividades.associateBy { it.id }
    val inscritoEn = inscripciones.map { it.actividadId }.toSet()
    val ahora = System.currentTimeMillis()
    val disponibles = actividades.filter {
        it.id !in inscritoEn && (it.estado == "PLANIFICADO" || it.estado == "ACTIVO") && it.fechaTermino > ahora
    }
    val encuestaPorAsistencia = encuestas.associateBy { it.asistenciaId }

    SyncScaffold(titulo = "Mis talleres", subtitulo = "Perfil asistente", vm = vm, onReLogin = onReLogin, onSalir = onSalir) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {

            // ---------- Mis inscripciones (con QR) ----------
            item { Seccion("Mis inscripciones") }
            if (inscripciones.isEmpty()) item { TextoVacio("Aún no te inscribes en ninguna actividad.") }
            items(inscripciones, key = { "i-" + it.id }) { ins ->
                val a = porId[ins.actividadId]
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(a?.nombre ?: "Actividad", style = MaterialTheme.typography.titleMedium)
                        a?.let {
                            Text(Fechas.horario(it.fechaInicio, it.fechaTermino), style = MaterialTheme.typography.bodySmall)
                            Text(it.recinto, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onVerQr(ins.id, ins.actividadId) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.QrCode, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Mi QR")
                            }
                            OutlinedButton(onClick = { vm.cancelar(ins) }, enabled = !ocupado, modifier = Modifier.weight(1f)) {
                                Text("Cancelar")
                            }
                        }
                    }
                }
            }

            // ---------- Mis asistencias + encuestas ----------
            item { Seccion("Mis asistencias") }
            if (asistencias.isEmpty()) item { TextoVacio("Cuando un voluntario escanee tu QR y sincronice, aparecerá aquí.") }
            items(asistencias, key = { "a-" + it.id }) { asis ->
                val encuesta = encuestaPorAsistencia[asis.id]
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(porId[asis.actividadId]?.nombre ?: "Actividad", modifier = Modifier.weight(1f))
                            Etiqueta(asis.estadoValidacion, colorEstado(asis.estadoValidacion))
                        }
                        Text("Marcada: ${Fechas.paraPantalla(asis.fechaMarcacion)}", style = MaterialTheme.typography.bodySmall)
                        when {
                            encuesta == null && asis.estadoValidacion == "VALIDADA" ->
                                Button(onClick = { onEncuesta(asis.id) }, modifier = Modifier.padding(top = 8.dp)) {
                                    Text("Responder encuesta")
                                }
                            encuesta == null ->
                                Text("La encuesta se habilita cuando la asistencia está VALIDADA.", style = MaterialTheme.typography.bodySmall)
                            encuesta.syncError != null ->
                                Text("Encuesta rechazada: ${encuesta.syncError}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            encuesta.isSynced ->
                                Text("Encuesta enviada ✓", style = MaterialTheme.typography.bodySmall)
                            else ->
                                Text("Encuesta guardada, pendiente de envío.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // ---------- Actividades disponibles ----------
            item {
                Seccion("Actividades disponibles")
                Text("Inscribirse necesita internet (el servidor controla los cupos).", style = MaterialTheme.typography.bodySmall)
            }
            if (disponibles.isEmpty()) item { TextoVacio("No hay actividades disponibles. Presiona Sync para actualizar.") }
            items(disponibles, key = { "d-" + it.id }) { a ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(a.nombre, style = MaterialTheme.typography.titleMedium)
                        a.descripcion?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Text(Fechas.horario(a.fechaInicio, a.fechaTermino), style = MaterialTheme.typography.bodySmall)
                        Text("${a.recinto} · ${a.cuposMaximos} cupos", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { vm.inscribirme(a.id) }, enabled = !ocupado, modifier = Modifier.padding(top = 8.dp)) {
                            Text("Inscribirme")
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// =====================================================================
// MI QR (se muestra sin internet)
// =====================================================================

@Composable
fun MiQrScreen(
    vm: AsistenteViewModel,
    inscripcionId: String,
    actividadId: String,
    onVolver: () -> Unit,
    onReLogin: () -> Unit
) {
    val qrFlow = remember(inscripcionId) { vm.miQr(inscripcionId) }
    val qr by qrFlow.collectAsStateWithLifecycle(initialValue = null)
    val actividades by vm.actividades.collectAsStateWithLifecycle()
    val ocupado by vm.ocupado.collectAsStateWithLifecycle()
    val actividad = actividades.firstOrNull { it.id == actividadId }

    // La imagen se genera en el teléfono (ZXing), no necesita internet
    val imagen = remember(qr?.tokenQr) {
        qr?.let { QrUtils.generarBitmap(QrUtils.armar(it.inscripcionId, it.tokenQr)).asImageBitmap() }
    }

    SyncScaffold(titulo = "Mi código QR", subtitulo = actividad?.nombre, vm = vm, onReLogin = onReLogin, onVolver = onVolver) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (imagen != null) {
                Box(Modifier.background(Color.White).padding(12.dp)) {
                    Image(bitmap = imagen, contentDescription = "Código QR de asistencia", modifier = Modifier.size(280.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text("Muéstralo al voluntario al llegar al taller.", textAlign = TextAlign.Center)
                qr?.let {
                    Text("Válido hasta: ${Fechas.paraPantalla(it.fechaExpiracion)}", style = MaterialTheme.typography.bodySmall)
                }
                Text("Funciona sin internet.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    "Todavía no tienes un QR para esta actividad. Conéctate a internet y genéralo.",
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(24.dp))
            OutlinedButton(onClick = { vm.pedirQr(inscripcionId, actividadId) }, enabled = !ocupado) {
                Text(if (imagen == null) "Generar QR" else "Generar uno nuevo")
            }
        }
    }
}

// =====================================================================
// ENCUESTA (offline)
// =====================================================================

@Composable
fun SurveyScreen(
    viewModel: com.example.syncpass.viewmodel.SurveyViewModel,
    onNavigateBack: () -> Unit,
    onReLogin: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SyncScaffold(titulo = "Encuesta de satisfacción", vm = viewModel, onReLogin = onReLogin, onVolver = onNavigateBack) {
        if (state.enviada) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("¡Gracias por tu opinión!", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text("Se guardó en el teléfono y se enviará cuando haya conexión.", textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                Button(onClick = onNavigateBack, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Volver") }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("¿Qué tal estuvo el taller?", style = MaterialTheme.typography.titleLarge)
                Text("Satisfacción general")
                SelectorEstrellas(valor = state.satisfaccion, onChange = viewModel::onSatisfaccion)
                Text("¿Qué tan útil te fue?")
                SelectorEstrellas(valor = state.utilidad, onChange = viewModel::onUtilidad)
                OutlinedTextField(
                    value = state.comentarios,
                    onValueChange = viewModel::onComentarios,
                    label = { Text("Comentarios (opcional)") },
                    supportingText = { Text("${state.comentarios.length}/${com.example.syncpass.viewmodel.SurveyViewModel.MAX_COMENTARIO}") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = viewModel::guardar,
                    enabled = !state.guardando,
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    if (state.guardando) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    else Text("Enviar encuesta")
                }
            }
        }
    }
}
