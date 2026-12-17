package com.example.syncpass.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        // Catálogo (caché de lo que hay en el servidor)
        ProyectoEntity::class,
        ActividadEntity::class,
        AlumnoEntity::class,
        VoluntarioEntity::class,
        InscripcionEntity::class,
        QrCacheEntity::class,
        IdMapEntity::class,
        // Colas de transacciones pendientes
        RegistroAsistenciaEntity::class,
        EncuestaEntity::class,
        OperacionPendienteEntity::class,
        // Datos propios del asistente
        MiQrEntity::class,
        MiAsistenciaEntity::class
    ],
    version = 6
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun catalogoDao(): CatalogoDao
    abstract fun colaDao(): ColaDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun obtenerBaseDeDatos(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "syncpass_db"
                )
                    // DEUDA TÉCNICA CONSCIENTE: en desarrollo borramos la BD al cambiar el esquema.
                    // Antes de producción hay que reemplazarlo por Migrations reales
                    // (si no, se perderían registros que aún no se sincronizan).
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
