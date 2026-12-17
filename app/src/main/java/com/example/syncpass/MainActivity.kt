package com.example.syncpass

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.syncpass.data.ServiceLocator
import com.example.syncpass.data.session.Roles
import com.example.syncpass.data.session.SessionManager
import com.example.syncpass.sync.SyncScheduler
import com.example.syncpass.ui.screens.*
import com.example.syncpass.ui.theme.SyncPassTheme
import com.example.syncpass.viewmodel.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ServiceLocator.init(applicationContext)

        // Offline-First: si hay sesión guardada, WorkManager sincroniza cuando haya red.
        if (ServiceLocator.session.actual != null) {
            SyncScheduler.programarSyncPeriodica(applicationContext)
            SyncScheduler.programarSyncInmediata(applicationContext)
        }

        setContent {
            SyncPassTheme {
                AppNavigation(ServiceLocator.session)
            }
        }
    }
}

private object Rutas {
    const val LOGIN = "login"
    const val REGISTRO = "registro"

    const val DOCENTE = "docente"
    const val NUEVO_PROYECTO = "docente/proyecto/nuevo"
    const val NUEVA_ACTIVIDAD = "docente/actividad/nueva"
    const val ALUMNOS = "docente/alumnos"
    const val ACTIVIDAD = "docente/actividad/{actividadId}"

    const val ALUMNO = "alumno"
    const val SCANNER = "scanner/{actividadId}"

    const val ASISTENTE = "asistente"
    const val MI_QR = "asistente/qr/{inscripcionId}/{actividadId}"
    const val ENCUESTA = "asistente/encuesta/{asistenciaId}"

    fun actividad(id: String) = "docente/actividad/$id"
    fun scanner(id: String) = "scanner/$id"
    fun miQr(inscripcionId: String, actividadId: String) = "asistente/qr/$inscripcionId/$actividadId"
    fun encuesta(asistenciaId: String) = "asistente/encuesta/$asistenciaId"

    fun inicioDe(rol: String?) = when (rol) {
        Roles.DOCENTE -> DOCENTE
        Roles.ALUMNO -> ALUMNO
        Roles.ASISTENTE -> ASISTENTE
        else -> LOGIN
    }
}

/**
 * NAVEGACIÓN SEGURA:
 * - Sin sesión solo se puede ver login y registro.
 * - Cada pantalla declara qué roles la pueden abrir (RutaProtegida). Si otro rol llega
 *   (por ejemplo con un deep link) se le manda al login.
 * - Al cerrar sesión se limpia toda la pila: el botón "atrás" no vuelve a pantallas privadas.
 * Además, el backend vuelve a validar el rol en cada petición (JWT).
 */
@Composable
fun AppNavigation(session: SessionManager) {
    val navController = rememberNavController()
    val repo = ServiceLocator.repo
    val sesion by session.sesion.collectAsStateWithLifecycle()

    fun irAlInicio(rol: String) = navController.navigate(Rutas.inicioDe(rol)) {
        popUpTo(navController.graph.id) { inclusive = true }
        launchSingleTop = true
    }

    val salir: () -> Unit = {
        navController.navigate(Rutas.LOGIN) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }
    // Sesión vencida: login sin borrar datos (si entra el mismo usuario, sigue todo igual)
    val reLogin: () -> Unit = { navController.navigate(Rutas.LOGIN) }

    NavHost(navController = navController, startDestination = Rutas.inicioDe(session.actual?.rol)) {

        // ---------------- Públicas ----------------
        composable(Rutas.LOGIN) {
            val vm: LoginViewModel = viewModel(factory = factoryDe { LoginViewModel(repo) })
            LoginScreen(
                viewModel = vm,
                onLoginSuccess = { irAlInicio(it.rol) },
                onIrARegistro = { navController.navigate(Rutas.REGISTRO) }
            )
        }
        composable(Rutas.REGISTRO) {
            val vm: LoginViewModel = viewModel(factory = factoryDe { LoginViewModel(repo) })
            RegistroScreen(
                viewModel = vm,
                onLoginSuccess = { irAlInicio(it.rol) },
                onVolver = { navController.popBackStack() }
            )
        }

        // ---------------- DOCENTE ----------------
        composable(Rutas.DOCENTE) {
            RutaProtegida(sesion?.rol, listOf(Roles.DOCENTE), salir) {
                DocenteHomeScreen(
                    vm = docenteVm(),
                    onNuevoProyecto = { navController.navigate(Rutas.NUEVO_PROYECTO) },
                    onNuevaActividad = { navController.navigate(Rutas.NUEVA_ACTIVIDAD) },
                    onAlumnos = { navController.navigate(Rutas.ALUMNOS) },
                    onActividad = { navController.navigate(Rutas.actividad(it)) },
                    onSalir = salir,
                    onReLogin = reLogin
                )
            }
        }
        composable(Rutas.NUEVO_PROYECTO) {
            RutaProtegida(sesion?.rol, listOf(Roles.DOCENTE), salir) {
                CrearProyectoScreen(docenteVm(), onVolver = { navController.popBackStack() }, onReLogin = reLogin)
            }
        }
        composable(Rutas.NUEVA_ACTIVIDAD) {
            RutaProtegida(sesion?.rol, listOf(Roles.DOCENTE), salir) {
                CrearActividadScreen(docenteVm(), onVolver = { navController.popBackStack() }, onReLogin = reLogin)
            }
        }
        composable(Rutas.ALUMNOS) {
            RutaProtegida(sesion?.rol, listOf(Roles.DOCENTE), salir) {
                AlumnosScreen(docenteVm(), onVolver = { navController.popBackStack() }, onReLogin = reLogin)
            }
        }
        composable(Rutas.ACTIVIDAD, arguments = listOf(navArgument("actividadId") { type = NavType.StringType })) { entry ->
            val actividadId = entry.arguments?.getString("actividadId").orEmpty()
            RutaProtegida(sesion?.rol, listOf(Roles.DOCENTE), salir) {
                ActividadDetalleScreen(
                    vm = docenteVm(),
                    actividadId = actividadId,
                    onPasarLista = { navController.navigate(Rutas.scanner(it)) },
                    onVolver = { navController.popBackStack() },
                    onReLogin = reLogin
                )
            }
        }

        // ---------------- ALUMNO (y docente) ----------------
        composable(Rutas.ALUMNO) {
            RutaProtegida(sesion?.rol, listOf(Roles.ALUMNO), salir) {
                val vm: AlumnoViewModel = viewModel(factory = factoryDe { AlumnoViewModel(repo) })
                AlumnoHomeScreen(
                    vm = vm,
                    onPasarLista = { navController.navigate(Rutas.scanner(it)) },
                    onSalir = salir,
                    onReLogin = reLogin
                )
            }
        }
        composable(Rutas.SCANNER, arguments = listOf(navArgument("actividadId") { type = NavType.StringType })) { entry ->
            val actividadId = entry.arguments?.getString("actividadId").orEmpty()
            RutaProtegida(sesion?.rol, listOf(Roles.ALUMNO, Roles.DOCENTE), salir) {
                val vm: ScanViewModel = viewModel(factory = factoryDe { ScanViewModel(repo, actividadId) })
                ScanScreen(viewModel = vm, onNavigateBack = { navController.popBackStack() }, onReLogin = reLogin)
            }
        }

        // ---------------- ASISTENTE ----------------
        composable(Rutas.ASISTENTE) {
            RutaProtegida(sesion?.rol, listOf(Roles.ASISTENTE), salir) {
                AsistenteHomeScreen(
                    vm = asistenteVm(),
                    onVerQr = { inscripcionId, actividadId -> navController.navigate(Rutas.miQr(inscripcionId, actividadId)) },
                    onEncuesta = { navController.navigate(Rutas.encuesta(it)) },
                    onSalir = salir,
                    onReLogin = reLogin
                )
            }
        }
        composable(
            Rutas.MI_QR,
            arguments = listOf(
                navArgument("inscripcionId") { type = NavType.StringType },
                navArgument("actividadId") { type = NavType.StringType }
            )
        ) { entry ->
            val inscripcionId = entry.arguments?.getString("inscripcionId").orEmpty()
            val actividadId = entry.arguments?.getString("actividadId").orEmpty()
            RutaProtegida(sesion?.rol, listOf(Roles.ASISTENTE), salir) {
                MiQrScreen(asistenteVm(), inscripcionId, actividadId, onVolver = { navController.popBackStack() }, onReLogin = reLogin)
            }
        }
        composable(Rutas.ENCUESTA, arguments = listOf(navArgument("asistenciaId") { type = NavType.StringType })) { entry ->
            val asistenciaId = entry.arguments?.getString("asistenciaId").orEmpty()
            RutaProtegida(sesion?.rol, listOf(Roles.ASISTENTE), salir) {
                val vm: SurveyViewModel = viewModel(factory = factoryDe { SurveyViewModel(repo, asistenciaId) })
                SurveyScreen(viewModel = vm, onNavigateBack = { navController.popBackStack() }, onReLogin = reLogin)
            }
        }
    }
}

@Composable
private fun docenteVm(): DocenteViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel(factory = factoryDe { DocenteViewModel(ServiceLocator.repo, context) })
}

@Composable
private fun asistenteVm(): AsistenteViewModel =
    viewModel(factory = factoryDe { AsistenteViewModel(ServiceLocator.repo) })

/** Muestra la pantalla solo si el rol de la sesión está permitido; si no, vuelve al login. */
@Composable
private fun RutaProtegida(rolActual: String?, permitidos: List<String>, onNoPermitido: () -> Unit, contenido: @Composable () -> Unit) {
    val permitido = rolActual != null && rolActual in permitidos
    LaunchedEffect(permitido) { if (!permitido) onNoPermitido() }
    if (permitido) contenido()
}
