package com.example.syncpass.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.syncpass.ui.components.*
import com.example.syncpass.utils.Fechas
import com.example.syncpass.viewmodel.AlumnoViewModel

/** Perfil ALUMNO (voluntario): sus actividades asignadas y el botón para pasar lista. */
@Composable
fun AlumnoHomeScreen(
    vm: AlumnoViewModel,
    onPasarLista: (String) -> Unit,
    onSalir: () -> Unit,
    onReLogin: () -> Unit
) {
    val actividades by vm.actividades.collectAsStateWithLifecycle()
    val inscritos by vm.inscritosPorActividad.collectAsStateWithLifecycle()
    val registros by vm.registros.collectAsStateWithLifecycle()

    SyncScaffold(titulo = "Voluntario", subtitulo = "Mis actividades asignadas", vm = vm, onReLogin = onReLogin, onSalir = onSalir) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                Text(
                    "Antes de ir a terreno, presiona Sync con internet: se descargan los inscritos y los códigos QR " +
                        "para poder pasar lista en modo avión.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                if (actividades.isEmpty()) TextoVacio("No tienes actividades asignadas (o aún no sincronizas).")
            }
            items(actividades, key = { it.id }) { a ->
                val marcadas = registros.filter { it.actividadId == a.id }
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(a.nombre, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Etiqueta(a.estado)
                        }
                        Text(Fechas.horario(a.fechaInicio, a.fechaTermino), style = MaterialTheme.typography.bodySmall)
                        Text(a.recinto, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Inscritos: ${inscritos[a.id] ?: 0} · Marcados: ${marcadas.size} " +
                                "(${marcadas.count { !it.isSynced && it.syncError == null }} sin enviar)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        marcadas.filter { it.syncError != null }.forEach {
                            Text("Rechazado: ${it.syncError}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { onPasarLista(a.id) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Pasar lista")
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
