package com.example.syncpass.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.syncpass.data.ServiceLocator

/**
 * WorkManager ejecuta este Worker SOLO cuando hay red (ver SyncScheduler),
 * incluso si la app está cerrada. Si falla por red/servidor devuelve retry()
 * y WorkManager reintenta con backoff exponencial (10s, 20s, 40s...).
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        ServiceLocator.init(applicationContext)
        if (ServiceLocator.session.actual == null) return Result.success() // nadie logueado: nada que hacer

        val resultado = ServiceLocator.sync.sincronizar()
        Log.d("SYNC_WORKER", "Intento ${runAttemptCount + 1}: ${resultado.resumen()}")

        return when {
            resultado.exito -> Result.success()
            resultado.sesionExpirada -> Result.failure() // reintentar no sirve: hay que volver a iniciar sesión
            runAttemptCount < MAX_REINTENTOS -> Result.retry()
            else -> Result.failure() // la sync periódica lo volverá a intentar más tarde
        }
    }

    companion object {
        private const val MAX_REINTENTOS = 5
    }
}
