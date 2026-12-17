package com.example.syncpass.data.remote

import com.example.syncpass.BuildConfig
import com.example.syncpass.data.session.SessionManager
import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Un Retrofit por microservicio (el backend no tiene API Gateway: cada uno tiene su puerto).
 * Las URLs se cambian en app/build.gradle.kts.
 */
class ApiClient(private val session: SessionManager) {

    val gson = Gson()

    /** Agrega "Authorization: Bearer <token>" a las rutas protegidas. */
    private val authInterceptor = Interceptor { chain ->
        val token = session.actual?.token
        if (token == null) chain.proceed(chain.request())
        else chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer $token").build())
    }

    private fun cliente(conToken: Boolean): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
        if (conToken) builder.addInterceptor(authInterceptor)
        return builder.build()
    }

    // Login y registro van SIN token: en Spring Security, mandar un token vencido
    // a una ruta pública igual responde 401.
    private val okHttpPublico = cliente(conToken = false)
    private val okHttp = cliente(conToken = true)

    private fun retrofit(baseUrl: String, client: OkHttpClient = okHttp): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    val auth: AuthApi by lazy { retrofit(BuildConfig.URL_USUARIOS, okHttpPublico).create(AuthApi::class.java) }
    val usuarios: UsuariosApi by lazy { retrofit(BuildConfig.URL_USUARIOS).create(UsuariosApi::class.java) }
    val actividades: ActividadesApi by lazy { retrofit(BuildConfig.URL_ACTIVIDADES).create(ActividadesApi::class.java) }
    val asistencias: AsistenciasApi by lazy { retrofit(BuildConfig.URL_ASISTENCIAS).create(AsistenciasApi::class.java) }
    val encuestas: EncuestasApi by lazy { retrofit(BuildConfig.URL_ENCUESTAS).create(EncuestasApi::class.java) }

    /** Lee {"mensaje": "..."} del cuerpo de error del backend. */
    fun mensajeDeError(resp: Response<*>): String {
        val cuerpo = try { resp.errorBody()?.string() } catch (e: Exception) { null }
        val mensaje = try { gson.fromJson(cuerpo, ErrorResponse::class.java)?.mensaje } catch (e: Exception) { null }
        return mensaje ?: when (resp.code()) {
            401 -> "Sesión expirada o credenciales incorrectas"
            403 -> "Sin permiso para esta acción"
            404 -> "No encontrado"
            409 -> "Registro duplicado"
            else -> "Error del servidor (HTTP ${resp.code()})"
        }
    }
}
