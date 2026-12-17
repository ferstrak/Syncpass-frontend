package com.example.syncpass.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** ms-usuarios (puerto 8081), rutas PÚBLICAS: se llaman sin token. */
interface AuthApi {
    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): Response<LoginResponse>

    @POST("api/auth/registro")
    suspend fun registro(@Body body: RegistroRequest): Response<IdResponse>
}

/** ms-usuarios (puerto 8081), rutas protegidas: alumnos (solo DOCENTE). */
interface UsuariosApi {
    @GET("api/usuarios/alumnos")
    suspend fun alumnos(): Response<List<AlumnoRemote>>

    @POST("api/usuarios/alumnos")
    suspend fun crearAlumno(@Body body: RegistroRequest): Response<IdResponse>
}

/** ms-actividades (puerto 8082): proyectos, actividades, voluntarios, inscripciones y catálogo. */
interface ActividadesApi {
    @POST("api/proyectos")
    suspend fun crearProyecto(@Body body: ProyectoRequest): Response<IdResponse>

    @POST("api/actividades")
    suspend fun crearActividad(@Body body: ActividadRequest): Response<IdResponse>

    /** Solo DOCENTE, sobre sus propias actividades. "Borrar" = CANCELADO (borrado lógico). */
    @PUT("api/actividades/{id}/estado")
    suspend fun estadoActividad(@Path("id") actividadId: String, @Body body: EstadoRequest): Response<Unit>

    @PUT("api/proyectos/{id}/estado")
    suspend fun estadoProyecto(@Path("id") proyectoId: String, @Body body: EstadoRequest): Response<Unit>

    @POST("api/actividades/{id}/voluntarios")
    suspend fun asignarVoluntario(@Path("id") actividadId: String, @Body body: AsignacionRequest): Response<Unit>

    @DELETE("api/actividades/{id}/voluntarios/{alumno}")
    suspend fun quitarVoluntario(@Path("id") actividadId: String, @Path("alumno") alumnoId: String): Response<Unit>

    @POST("api/actividades/{id}/inscripciones")
    suspend fun inscribirme(@Path("id") actividadId: String): Response<IdResponse>

    @DELETE("api/actividades/{id}/inscripciones")
    suspend fun cancelarInscripcion(@Path("id") actividadId: String): Response<Unit>

    /** Inscritos con nombre y apellido (DOCENTE o ALUMNO asignado). */
    @GET("api/actividades/{id}/inscripciones")
    suspend fun inscritos(@Path("id") actividadId: String): Response<List<InscripcionRemote>>

    @GET("api/catalogo/sync")
    suspend fun catalogo(@Query("desde") desde: String?): Response<CatalogoResponse>
}

/** ms-asistencias (puerto 8083): QR y asistencias. */
interface AsistenciasApi {
    @POST("api/qr")
    suspend fun emitirQr(@Body body: QrRequest): Response<QrResponse>

    @GET("api/qr/cache/{actividadId}")
    suspend fun cacheQr(@Path("actividadId") actividadId: String): Response<QrCacheResponse>

    @POST("api/asistencias/sync")
    suspend fun sincronizar(@Body lote: Lote<RegistroAsistenciaRemote>): Response<LoteResponse>

    @GET("api/asistencias")
    suspend fun asistenciasDeActividad(
        @Query("actividadId") actividadId: String,
        @Query("desde") desde: String?
    ): Response<List<AsistenciaRemote>>

    @GET("api/asistencias/mias")
    suspend fun misAsistencias(): Response<List<AsistenciaRemote>>

    @GET("api/asistencias/resumen")
    suspend fun resumen(@Query("actividadId") actividadId: String): Response<ResumenAsistencias>
}

/** ms-encuestas (puerto 8084). */
interface EncuestasApi {
    @POST("api/encuestas/sync")
    suspend fun sincronizar(@Body lote: Lote<EncuestaRemoteRequest>): Response<LoteResponse>

    @GET("api/encuestas/mias")
    suspend fun misEncuestas(): Response<List<EncuestaRemote>>

    @GET("api/encuestas/resumen")
    suspend fun resumen(@Query("actividadId") actividadId: String): Response<ResumenEncuestas>
}
