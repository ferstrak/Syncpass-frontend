package com.example.syncpass.utils

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.security.MessageDigest

/**
 * Contenido del QR del asistente:  SYNCPASS|<inscripcionId>|<tokenQr>
 *
 * - tokenQr lo genera ms-asistencias (POST /api/qr) y es secreto.
 * - inscripcionId va en el QR para que el alumno pueda registrar la asistencia aunque
 *   su caché esté desactualizada (el backend exige inscripcionId en cada registro).
 *   El servidor igual valida que el token corresponda a esa inscripción.
 */
object QrUtils {

    private const val PREFIJO = "SYNCPASS"

    data class ContenidoQr(val inscripcionId: String, val tokenQr: String)

    fun armar(inscripcionId: String, tokenQr: String): String = "$PREFIJO|$inscripcionId|$tokenQr"

    fun leer(texto: String): ContenidoQr? {
        val partes = texto.trim().split("|")
        if (partes.size != 3 || partes[0] != PREFIJO) return null
        if (partes[1].isBlank() || partes[2].isBlank()) return null
        return ContenidoQr(partes[1], partes[2])
    }

    /** Mismo hash que AsistenciaService.hash() del backend: SHA-256 en hexadecimal minúscula. */
    fun sha256(texto: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(texto.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** Genera la imagen del QR (ZXing) sin internet. */
    fun generarBitmap(contenido: String, tamano: Int = 720): Bitmap {
        val matriz = QRCodeWriter().encode(
            contenido, BarcodeFormat.QR_CODE, tamano, tamano,
            mapOf(EncodeHintType.MARGIN to 1)
        )
        val pixeles = IntArray(tamano * tamano) { i ->
            if (matriz[i % tamano, i / tamano]) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixeles, tamano, tamano, Bitmap.Config.ARGB_8888)
    }
}
