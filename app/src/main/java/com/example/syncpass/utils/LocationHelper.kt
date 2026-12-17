package com.example.syncpass.utils

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

object LocationHelper {

    private const val TIMEOUT_GPS_MS = 8_000L

    fun tienePermiso(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Pide una ubicación ACTUAL (no la última guardada, que puede ser de hace horas).
     * Funciona sin internet: el GPS no necesita datos móviles.
     * Si en 8 segundos no hay respuesta, usa la última conocida. Si tampoco hay, devuelve null.
     */
    @SuppressLint("MissingPermission")
    suspend fun obtenerUbicacion(context: Context): Location? {
        if (!tienePermiso(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)

        val actual = withTimeoutOrNull(TIMEOUT_GPS_MS) {
            suspendCancellableCoroutine<Location?> { cont ->
                val cts = CancellationTokenSource()
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                cont.invokeOnCancellation { cts.cancel() }
            }
        }
        if (actual != null) return actual

        return suspendCancellableCoroutine<Location?> { cont ->
            client.lastLocation
                .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        }
    }
}
