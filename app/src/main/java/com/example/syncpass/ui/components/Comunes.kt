package com.example.syncpass.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.syncpass.viewmodel.BaseSyncViewModel

/**
 * Estructura común de todas las pantallas con sesión:
 * título, botón Sync con contador de pendientes, cerrar sesión, aviso de sesión expirada y mensajes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScaffold(
    titulo: String,
    vm: BaseSyncViewModel,
    onReLogin: () -> Unit,
    subtitulo: String? = null,
    onVolver: (() -> Unit)? = null,
    onSalir: (() -> Unit)? = null,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    val pendientes by vm.pendientes.collectAsStateWithLifecycle()
    val sincronizando by vm.sincronizando.collectAsStateWithLifecycle()
    val mensaje by vm.mensaje.collectAsStateWithLifecycle()
    val expirada by vm.sesionExpirada.collectAsStateWithLifecycle()
    val confirmarSalida by vm.confirmarSalida.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(mensaje) {
        mensaje?.let {
            snackbar.showSnackbar(it, withDismissAction = true)
            vm.limpiarMensaje()
        }
    }

    confirmarSalida?.let { texto ->
        AlertDialog(
            onDismissRequest = vm::cancelarSalida,
            title = { Text("¿Cerrar sesión?") },
            text = { Text("$texto Si sales ahora se perderán. Te recomendamos sincronizar primero.") },
            confirmButton = {
                TextButton(onClick = { vm.cerrarSesion(forzar = true) { onSalir?.invoke() } }) {
                    Text("Salir igual", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelarSalida(); vm.sincronizarAhora() }) { Text("Sincronizar") }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = floatingActionButton,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(titulo, maxLines = 1)
                        if (subtitulo != null) {
                            Text(
                                subtitulo,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (onVolver != null) {
                        IconButton(onClick = onVolver) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    }
                },
                actions = {
                    // Botón Sync con contador de pendientes (útil para la demo)
                    BadgedBox(
                        badge = { if (pendientes > 0) Badge { Text("$pendientes") } },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        IconButton(onClick = vm::sincronizarAhora, enabled = !sincronizando) {
                            if (sincronizando) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Filled.Sync, contentDescription = "Sincronizar")
                        }
                    }
                    if (onSalir != null) {
                        IconButton(onClick = { vm.cerrarSesion { onSalir() } }) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Cerrar sesión")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (expirada) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Sesión expirada: puedes seguir trabajando offline, pero para sincronizar debes iniciar sesión.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onReLogin) { Text("Entrar") }
                    }
                }
            }
            if (pendientes > 0) {
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "$pendientes pendiente(s) de sincronizar. Se enviarán solos cuando haya internet.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}

@Composable
fun Seccion(titulo: String) {
    Text(
        titulo,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@Composable
fun Etiqueta(texto: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.secondaryContainer) {
    Surface(color = color, shape = MaterialTheme.shapes.small) {
        Text(texto, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Composable
fun TarjetaMetrica(titulo: String, valor: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(10.dp)) {
            Text(titulo, style = MaterialTheme.typography.bodySmall)
            Text(valor, fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun TextoVacio(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}

/** 5 estrellas; cada una mide 48dp (tamaño táctil mínimo recomendado). */
@Composable
fun SelectorEstrellas(valor: Int, onChange: (Int) -> Unit) {
    Row {
        (1..5).forEach { i ->
            IconButton(onClick = { onChange(i) }, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = if (i <= valor) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = "$i estrellas",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
    }
}

/** Color de la etiqueta según el estado de validación de una asistencia. */
@Composable
fun colorEstado(estado: String?): androidx.compose.ui.graphics.Color = when (estado) {
    "VALIDADA" -> androidx.compose.ui.graphics.Color(0xFFC8E6C9)
    "RECHAZADA" -> MaterialTheme.colorScheme.errorContainer
    else -> MaterialTheme.colorScheme.surfaceVariant
}
