package com.example.syncpass.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object SyncScheduler {

    private const val SYNC_INMEDIATA = "sync_inmediata"
    private const val SYNC_PERIODICA = "sync_periodica"

    private val conRed = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    /**
     * Se llama cada vez que se guarda algo offline.
     * Si no hay red, el trabajo queda "en espera" y WorkManager lo dispara solo
     * en cuanto vuelve la conexión (esto reemplaza al antiguo NetworkObserver).
     */
    fun programarSyncInmediata(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(conRed)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(SYNC_INMEDIATA, ExistingWorkPolicy.KEEP, request)
    }

    /** Red de seguridad: cada 15 min (mínimo que permite Android) revisa si quedó algo pendiente. */
    fun programarSyncPeriodica(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(conRed)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(SYNC_PERIODICA, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Al cerrar sesión: no seguir sincronizando con una sesión que ya no existe. */
    fun cancelar(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(SYNC_INMEDIATA)
        WorkManager.getInstance(context).cancelUniqueWork(SYNC_PERIODICA)
    }
}
