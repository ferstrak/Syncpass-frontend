package com.example.syncpass.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.syncpass.data.local.ActividadEntity
import com.example.syncpass.data.local.TipoOperacion
import com.example.syncpass.ui.components.*
import com.example.syncpass.utils.Fechas
import com.example.syncpass.utils.LocationHelper
import com.example.syncpass.viewmodel.DocenteViewModel
import java.time.LocalTime
import java.util.Locale

// =====================================================================
// INICIO DOCENTE (dashboard)
// =====================================================================

@Composable
fun DocenteHomeScreen(
    vm: DocenteViewModel,
    onNuevoProyecto: () -> Unit,
    onNuevaActividad: () -> Unit,
    onAlumnos: () -> Unit,
    onActividad: (String) -> Unit,
    onSalir: () -> Unit,
    onReLogin: () -> Unit
) {
    val m by vm.metricas.collectAsStateWithLifecycle()
    val proyectos by vm.proyectos.collectAsStateWithLifecycle()
    val actividades by vm.actividades.collectAsStateWithLifecycle()
    val inscritos by vm.inscritosPorActividad.collectAsStateWithLifecycle()
    val operaciones by vm.operaciones.collectAsStateWithLifecycle()

    SyncScaffold(titulo = "Panel Docente", vm = vm, onReLogin = onReLogin, onSalir = onSalir) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TarjetaMetrica("Actividades", "${m.actividades}", Modifier.weight(1f))
                    TarjetaMetrica("Asistencias", "${m.asistenciasMarcadas}", Modifier.weight(1f))
                    TarjetaMetrica("Validadas", "${m.validadas}", Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onNuevoProyecto, modifier = Modifier.weight(1f)) { Text("+ Proyecto") }
                    Button(onClick = onNuevaActividad, modifier = Modifier.weight(1f)) { Text("+ Actividad") }
                    OutlinedButton(onClick = onAlumnos, modifier = Modifier.weight(1f)) { Text("Alumnos") }
                }
            }

            // Operaciones que el servidor rechazó: se muestran para que el docente sepa qué pasó
            val conError = operaciones.filter { it.error != null }
            if (conError.isNotEmpty()) {
                item { Seccion("Rechazados por el servidor") }
                items(conError, key = { it.id }) { op ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(nombreOperacion(op.tipo), style = MaterialTheme.typography.bodyLarge)
                            Text(op.error ?: "", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (proyectos.isEmpty()) {
                item {
                    Seccion("Proyectos")
                    TextoVacio("Aún no hay proyectos. Crea uno o presiona Sync para descargarlos.")
                }
            }
            proyectos.forEach { proyecto ->
                item(key = "p-" + proyecto.id) {
                    var dialogo by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Seccion(proyecto.titulo)
                        Spacer(Modifier.width(8.dp))
                        Etiqueta(proyecto.estado)
                        if (proyecto.pendienteSync) { Spacer(Modifier.width(4.dp)); Etiqueta("sin sincronizar") }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { dialogo = true }) { Text("Estado") }
                    }
                    if (dialogo) {
                        DialogoEstado(
                            titulo = "Estado del proyecto",
                            actual = proyecto.estado,
                            onElegir = { vm.cambiarEstadoProyecto(proyecto.id, it); dialogo = false },
                            onCerrar = { dialogo = false }
                        )
                    }
                    Text(
                        "${proyecto.areaTematica} · ${proyecto.unidadVecinal} · ${proyecto.fechaInicio} a ${proyecto.fechaTermino}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                val delProyecto = actividades.filter { it.proyectoId == proyecto.id }
                if (delProyecto.isEmpty()) item(key = "v-" + proyecto.id) { TextoVacio("Sin actividades.") }
                items(delProyecto, key = { it.id }) { actividad ->
                    TarjetaActividad(actividad, inscritos[actividad.id] ?: 0) { onActividad(actividad.id) }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun nombreOperacion(tipo: String) = when (tipo) {
    TipoOperacion.CREAR_PROYECTO -> "Crear proyecto"
    TipoOperacion.CREAR_ACTIVIDAD -> "Crear actividad"
    TipoOperacion.CREAR_ALUMNO -> "Crear alumno"
    TipoOperacion.ASIGNAR_VOLUNTARIO -> "Asignar voluntario"
    TipoOperacion.QUITAR_VOLUNTARIO -> "Quitar voluntario"
    TipoOperacion.ESTADO_ACTIVIDAD -> "Cambiar estado de actividad"
    TipoOperacion.ESTADO_PROYECTO -> "Cambiar estado de proyecto"
    else -> tipo
}

@Composable
fun TarjetaActividad(actividad: ActividadEntity, inscritos: Int, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(actividad.nombre, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Etiqueta(actividad.estado)
                if (actividad.pendienteSync) { Spacer(Modifier.width(4.dp)); Etiqueta("sin sincronizar") }
            }
            Text(Fechas.horario(actividad.fechaInicio, actividad.fechaTermino), style = MaterialTheme.typography.bodySmall)
            Text(
                "${actividad.recinto} · radio ${actividad.radioMetros} m · inscritos $inscritos/${actividad.cuposMaximos}",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

// =====================================================================
// CREAR PROYECTO (offline)
// =====================================================================

@Composable
fun CrearProyectoScreen(vm: DocenteViewModel, onVolver: () -> Unit, onReLogin: () -> Unit) {
    var titulo by remember { mutableStateOf("") }
    var descripcion by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var unidad by remember { mutableStateOf("") }
    var inicio by remember { mutableStateOf(Fechas.hoy()) }
    var termino by remember { mutableStateOf(Fechas.enDias(30)) }

    SyncScaffold(titulo = "Nuevo proyecto", vm = vm, onReLogin = onReLogin, onVolver = onVolver) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Campo(titulo, { titulo = it }, "Título")
            Campo(descripcion, { descripcion = it }, "Descripción", lineas = 3)
            Campo(area, { area = it }, "Área temática (ej. Tecnología)")
            Campo(unidad, { unidad = it }, "Unidad vecinal")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo(inicio, { inicio = it }, "Inicio (AAAA-MM-DD)", Modifier.weight(1f))
                Campo(termino, { termino = it }, "Término (AAAA-MM-DD)", Modifier.weight(1f))
            }
            Text("Se guarda en el teléfono y se envía al servidor al sincronizar.", style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = { vm.crearProyecto(titulo, descripcion, area, unidad, inicio, termino, onVolver) },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Guardar proyecto") }
        }
    }
}

// =====================================================================
// CREAR ACTIVIDAD (offline)
// =====================================================================

@Composable
fun CrearActividadScreen(vm: DocenteViewModel, onVolver: () -> Unit, onReLogin: () -> Unit) {
    val context = LocalContext.current
    val proyectos by vm.proyectos.collectAsStateWithLifecycle()
    val ubicacion by vm.ubicacion.collectAsStateWithLifecycle()
    val buscando by vm.buscandoUbicacion.collectAsStateWithLifecycle()

    val ahora = remember { LocalTime.now().withSecond(0).withNano(0) }
    var proyectoId by remember { mutableStateOf<String?>(null) }
    var nombre by remember { mutableStateOf("") }
    var descripcion by remember { mutableStateOf("") }
    var fecha by remember { mutableStateOf(Fechas.hoy()) }
    var horaInicio by remember { mutableStateOf(ahora.toString()) }
    var horaTermino by remember { mutableStateOf(ahora.plusHours(2).toString()) }
    var cupos by remember { mutableStateOf("20") }
    var recinto by remember { mutableStateOf("") }
    var direccion by remember { mutableStateOf("") }
    var latitud by remember { mutableStateOf("") }
    var longitud by remember { mutableStateOf("") }
    var radio by remember { mutableStateOf("100") }

    LaunchedEffect(ubicacion) {
        ubicacion?.let {
            latitud = String.format(Locale.US, "%.6f", it.latitude)
            longitud = String.format(Locale.US, "%.6f", it.longitude)
        }
    }

    val permisoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.usarMiUbicacion()
    }

    SyncScaffold(titulo = "Nueva actividad", vm = vm, onReLogin = onReLogin, onVolver = onVolver) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Proyecto", style = MaterialTheme.typography.titleSmall)
            val disponibles = proyectos.filter { it.estado == "PLANIFICADO" || it.estado == "ACTIVO" }
            if (disponibles.isEmpty()) TextoVacio("Primero crea un proyecto.")
            disponibles.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().selectable(selected = proyectoId == p.id, onClick = { proyectoId = p.id }),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = proyectoId == p.id, onClick = { proyectoId = p.id })
                    Text(p.titulo + if (p.pendienteSync) "  (sin sincronizar)" else "")
                }
            }
            Campo(nombre, { nombre = it }, "Nombre de la actividad")
            Campo(descripcion, { descripcion = it }, "Descripción (opcional)", lineas = 2)
            Campo(fecha, { fecha = it }, "Fecha (AAAA-MM-DD)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo(horaInicio, { horaInicio = it }, "Inicio (HH:MM)", Modifier.weight(1f))
                Campo(horaTermino, { horaTermino = it }, "Término (HH:MM)", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo(cupos, { cupos = it.filter(Char::isDigit) }, "Cupos", Modifier.weight(1f), KeyboardType.Number)
                Campo(radio, { radio = it.filter(Char::isDigit) }, "Radio GPS (m)", Modifier.weight(1f), KeyboardType.Number)
            }
            Campo(recinto, { recinto = it }, "Recinto")
            Campo(direccion, { direccion = it }, "Dirección (opcional)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo(latitud, { latitud = it }, "Latitud", Modifier.weight(1f), KeyboardType.Decimal)
                Campo(longitud, { longitud = it }, "Longitud", Modifier.weight(1f), KeyboardType.Decimal)
            }
            OutlinedButton(
                onClick = {
                    if (LocationHelper.tienePermiso(context)) vm.usarMiUbicacion()
                    else permisoLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                },
                enabled = !buscando,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (buscando) "Buscando GPS…" else "Usar mi ubicación actual")
            }
            Button(
                onClick = {
                    vm.crearActividad(
                        proyectoId, nombre, descripcion, fecha, horaInicio, horaTermino,
                        cupos, recinto, direccion, latitud, longitud, radio, onVolver
                    )
                },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Guardar actividad") }
        }
    }
}

// =====================================================================
// ALUMNOS (crear alumno offline)
// =====================================================================

@Composable
fun AlumnosScreen(vm: DocenteViewModel, onVolver: () -> Unit, onReLogin: () -> Unit) {
    val alumnos by vm.alumnos.collectAsStateWithLifecycle()
    var nombre by remember { mutableStateOf("") }
    var apellido by remember { mutableStateOf("") }
    var correo by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    SyncScaffold(titulo = "Alumnos voluntarios", vm = vm, onReLogin = onReLogin, onVolver = onVolver) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                Seccion("Crear alumno")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Campo(nombre, { nombre = it }, "Nombre", Modifier.weight(1f))
                        Campo(apellido, { apellido = it }, "Apellido", Modifier.weight(1f))
                    }
                    Campo(correo, { correo = it.trim() }, "Correo", tipo = KeyboardType.Email)
                    Campo(password, { password = it }, "Contraseña inicial (mín. 8)", tipo = KeyboardType.Password, esPassword = true)
                    Button(
                        onClick = {
                            vm.crearAlumno(nombre, apellido, correo, password) {
                                nombre = ""; apellido = ""; correo = ""; password = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Guardar alumno") }
                }
                Seccion("Alumnos (${alumnos.size})")
                if (alumnos.isEmpty()) TextoVacio("Presiona Sync para descargar la lista.")
            }
            items(alumnos, key = { it.id }) { a ->
                ListItem(
                    headlineContent = { Text("${a.nombre} ${a.apellido}") },
                    trailingContent = { if (a.pendienteSync) Etiqueta("sin sincronizar") }
                )
                HorizontalDivider()
            }
        }
    }
}

// =====================================================================
// DETALLE DE ACTIVIDAD: asignar voluntarios + resumen + pasar lista
// =====================================================================

@Composable
fun ActividadDetalleScreen(
    vm: DocenteViewModel,
    actividadId: String,
    onPasarLista: (String) -> Unit,
    onVolver: () -> Unit,
    onReLogin: () -> Unit
) {
    // remember: sin esto se crearía un Flow nuevo en cada recomposición
    val actividadFlow = remember(actividadId) { vm.actividadFlow(actividadId) }
    val actividad by actividadFlow.collectAsStateWithLifecycle(initialValue = null)
    val alumnos by vm.alumnos.collectAsStateWithLifecycle()
    val voluntarios by vm.voluntarios.collectAsStateWithLifecycle()
    val inscritos by vm.inscritosPorActividad.collectAsStateWithLifecycle()
    val resumen by vm.resumen.collectAsStateWithLifecycle()
    val asignados = voluntarios.filter { it.actividadId == actividadId }.map { it.alumnoId }.toSet()

    SyncScaffold(
        titulo = actividad?.nombre ?: "Actividad",
        subtitulo = actividad?.let { Fechas.horario(it.fechaInicio, it.fechaTermino) },
        vm = vm, onReLogin = onReLogin, onVolver = onVolver
    ) {
        val a = actividad ?: return@SyncScaffold
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                Spacer(Modifier.height(8.dp))
                Text("${a.recinto}${a.direccion?.let { " · $it" } ?: ""}")
                Text(
                    String.format(Locale.US, "GPS %.5f, %.5f · radio %d m · estado %s", a.latitud, a.longitud, a.radioMetros, a.estado),
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Inscritos: ${inscritos[a.id] ?: 0} de ${a.cuposMaximos}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onPasarLista(a.id) },
                    enabled = !a.pendienteSync,
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Pasar lista")
                }
                if (a.pendienteSync) {
                    Text("Sincroniza primero: la actividad aún no existe en el servidor.", style = MaterialTheme.typography.bodySmall)
                }

                Seccion("Estado de la actividad")
                var dialogoEstado by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Etiqueta(a.estado)
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = { dialogoEstado = true }) { Text("Cambiar estado") }
                }
                Text(
                    "Cancelar funciona como borrado: la actividad deja de estar disponible, pero se conservan sus asistencias y encuestas.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (dialogoEstado) {
                    DialogoEstado(
                        titulo = "Estado de la actividad",
                        actual = a.estado,
                        onElegir = { vm.cambiarEstadoActividad(a.id, it); dialogoEstado = false },
                        onCerrar = { dialogoEstado = false }
                    )
                }

                Seccion("Resumen del servidor")
                OutlinedButton(onClick = { vm.cargarResumen(a.id) }) { Text("Consultar (requiere internet)") }
                resumen?.let { r ->
                    r.asistencias?.let {
                        Text("Registros: ${it.registros ?: 0} · Validadas: ${it.validadas ?: 0} · Pendientes: ${it.pendientes ?: 0} · Rechazadas: ${it.rechazadas ?: 0}")
                    }
                    r.encuestas?.let {
                        Text(
                            "Encuestas: ${it.total ?: 0} · Satisfacción ${it.promedioSatisfaccion ?: "—"} ★ · Utilidad ${it.promedioUtilidad ?: "—"} ★"
                        )
                    }
                }

                Seccion("Voluntarios asignados")
                Text("Marca los alumnos que pueden pasar lista en esta actividad.", style = MaterialTheme.typography.bodySmall)
                if (alumnos.isEmpty()) TextoVacio("No hay alumnos. Créalos en \"Alumnos\" o presiona Sync.")
            }
            items(alumnos, key = { it.id }) { alumno ->
                val asignado = alumno.id in asignados
                Row(
                    Modifier.fillMaxWidth().clickable { vm.cambiarAsignacion(a.id, alumno.id, !asignado) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = asignado, onCheckedChange = { vm.cambiarAsignacion(a.id, alumno.id, it) })
                    Text("${alumno.nombre} ${alumno.apellido}", modifier = Modifier.weight(1f))
                    if (alumno.pendienteSync) Etiqueta("sin sincronizar")
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// =====================================================================

@Composable
fun Campo(
    valor: String,
    onChange: (String) -> Unit,
    etiqueta: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    tipo: KeyboardType = KeyboardType.Text,
    esPassword: Boolean = false,
    lineas: Int = 1
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onChange,
        label = { Text(etiqueta) },
        singleLine = lineas == 1,
        minLines = lineas,
        keyboardOptions = KeyboardOptions(keyboardType = tipo),
        visualTransformation = if (esPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = modifier
    )
}

private val ESTADOS = listOf(
    "PLANIFICADO" to "Planificado: visible para inscribirse",
    "ACTIVO" to "Activo: en curso",
    "FINALIZADO" to "Finalizado: ya no se pasa lista",
    "CANCELADO" to "Cancelado: se oculta (borrado lógico)"
)

/** Diálogo para elegir el nuevo estado. Funciona offline: el cambio queda en la cola del docente. */
@Composable
private fun DialogoEstado(titulo: String, actual: String, onElegir: (String) -> Unit, onCerrar: () -> Unit) {
    var elegido by remember { mutableStateOf(actual) }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(titulo) },
        text = {
            Column {
                ESTADOS.forEach { (estado, descripcion) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = elegido == estado, onClick = { elegido = estado }),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = elegido == estado, onClick = { elegido = estado })
                        Text(descripcion, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onElegir(elegido) }, enabled = elegido != actual) {
                Text(if (elegido == "CANCELADO") "Confirmar cancelación" else "Guardar", color =
                    if (elegido == "CANCELADO") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Volver") } }
    )
}
