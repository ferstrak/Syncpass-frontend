package com.example.syncpass.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.syncpass.data.ResultadoEscaneo
import com.example.syncpass.ui.components.SyncScaffold
import com.example.syncpass.utils.QrCodeAnalyzer
import com.example.syncpass.viewmodel.ScanUiState
import com.example.syncpass.viewmodel.ScanViewModel
import java.util.concurrent.Executors

@Composable
fun ScanScreen(
    viewModel: ScanViewModel,
    onNavigateBack: () -> Unit,
    onReLogin: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actividad by viewModel.actividad.collectAsStateWithLifecycle()
    val registrados by viewModel.registradosEnActividad.collectAsStateWithLifecycle()
    val inscritos by viewModel.inscritos.collectAsStateWithLifecycle()

    fun tiene(permiso: String) =
        ContextCompat.checkSelfPermission(context, permiso) == PackageManager.PERMISSION_GRANTED

    var hasCameraPermission by remember { mutableStateOf(tiene(Manifest.permission.CAMERA)) }
    var hasLocationPermission by remember { mutableStateOf(tiene(Manifest.permission.ACCESS_FINE_LOCATION)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permisos ->
        hasCameraPermission = permisos[Manifest.permission.CAMERA] ?: hasCameraPermission
        hasLocationPermission = (permisos[Manifest.permission.ACCESS_FINE_LOCATION] ?: false) ||
            (permisos[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false) || hasLocationPermission
    }
    val pedirPermisos = {
        permissionLauncher.launch(
            arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission || !hasLocationPermission) pedirPermisos()
    }

    SyncScaffold(
        titulo = "Pasar lista",
        subtitulo = actividad?.nombre,
        vm = viewModel,
        onReLogin = onReLogin,
        onVolver = onNavigateBack
    ) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Marcados en esta actividad: $registrados de $inscritos inscritos",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            if (!hasLocationPermission && hasCameraPermission) {
                Text(
                    "Sin permiso de ubicación: el servidor dejará la asistencia como PENDIENTE.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (!hasCameraPermission) {
                    PermisosFaltantes(onPedir = pedirPermisos)
                } else when (val s = state) {
                    ScanUiState.Escaneando -> CameraPreview(onQr = viewModel::onQrDetectado)

                    ScanUiState.Procesando -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                        Text("Obteniendo ubicación GPS…")
                    }

                    is ScanUiState.Listo -> when (val r = s.resultado) {
                        is ResultadoEscaneo.Ok -> ResultadoExito(r, onOtro = viewModel::escanearOtro)
                        is ResultadoEscaneo.Error -> ResultadoError(r.mensaje, onOtro = viewModel::escanearOtro)
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPreview(onQr: (String) -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    // Al salir de la composición (QR leído o pantalla cerrada) se libera la cámara.
    DisposableEffect(Unit) {
        onDispose {
            cameraProvider?.unbindAll()
            analyzerExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                val provider = future.get()
                cameraProvider = provider

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                @Suppress("DEPRECATION")
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setTargetResolution(Size(640, 480))
                    .build()
                    .also { it.setAnalyzer(analyzerExecutor, QrCodeAnalyzer(onQr)) }

                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                } catch (e: Exception) {
                    Log.e("CameraX", "Error al iniciar la cámara", e)
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}

@Composable
private fun ResultadoExito(r: ResultadoEscaneo.Ok, onOtro: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
        Icon(
            imageVector = if (r.esValidoGps) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (r.esValidoGps) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(72.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text("¡Asistencia registrada!", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(r.nombre, fontSize = 20.sp)
        Spacer(Modifier.height(12.dp))

        val distancia = r.distanciaMetros?.toInt()
        val textoGps = when {
            distancia == null -> "GPS no disponible: el servidor la dejará PENDIENTE de revisión."
            r.esValidoGps -> "GPS válido: a $distancia m del recinto (máx. ${r.radioMetros} m)."
            else -> "Fuera del radio: a $distancia m del recinto (máx. ${r.radioMetros} m). El servidor la rechazará."
        }
        Text(
            textoGps,
            textAlign = TextAlign.Center,
            color = if (r.esValidoGps) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (r.verificadoOffline) "QR verificado con la caché del teléfono."
            else "QR no estaba en la caché (emitido después de tu última sync): lo verificará el servidor.",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )
        Text(
            "Guardada en el teléfono. Se enviará cuando haya conexión.",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onOtro, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Escanear otro") }
    }
}

@Composable
private fun ResultadoError(mensaje: String, onOtro: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
        Icon(Icons.Filled.Error, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(12.dp))
        Text(mensaje, textAlign = TextAlign.Center, fontSize = 18.sp)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onOtro, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Intentar de nuevo") }
    }
}

@Composable
private fun PermisosFaltantes(onPedir: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
        Text(
            "Se necesita permiso de cámara para escanear y de ubicación para validar la asistencia.",
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onPedir) { Text("Dar permisos") }
    }
}
