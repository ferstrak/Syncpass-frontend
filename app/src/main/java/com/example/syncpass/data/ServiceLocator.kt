package com.example.syncpass.data

import android.content.Context
import com.example.syncpass.data.local.AppDatabase
import com.example.syncpass.data.remote.ApiClient
import com.example.syncpass.data.session.SessionManager
import com.example.syncpass.sync.SyncManager

/**
 * "Inyección de dependencias" manual y simple: una sola instancia de cada pieza.
 * Lo usan MainActivity (para crear los ViewModels) y el SyncWorker.
 */
object ServiceLocator {

    private lateinit var appContext: Context

    fun init(context: Context) {
        if (!::appContext.isInitialized) appContext = context.applicationContext
    }

    val database: AppDatabase by lazy { AppDatabase.obtenerBaseDeDatos(appContext) }
    val session: SessionManager by lazy { SessionManager(appContext) }
    val api: ApiClient by lazy { ApiClient(session) }
    val sync: SyncManager by lazy { SyncManager(database, api, session) }
    val repo: SyncPassRepository by lazy { SyncPassRepository(appContext, database, api, session, sync) }
}
