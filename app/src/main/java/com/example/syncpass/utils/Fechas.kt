package com.example.syncpass.utils

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * El backend usa ISO 8601 con zona horaria ("2026-11-28T10:30:00-03:00").
 * En Room guardamos epoch en milisegundos (Long), que es fácil de comparar y ordenar.
 */
object Fechas {

    private val formatoPantalla = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm")
    private val formatoHora = DateTimeFormatter.ofPattern("HH:mm")

    /** Epoch ms -> ISO con la zona del teléfono (para enviar al servidor). */
    fun aIso(millis: Long): String =
        OffsetDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    /** Epoch ms -> ISO en UTC ("...Z"). Se usa en el parámetro ?desde= para no tener un "+" en la URL. */
    fun aIsoUtc(millis: Long): String =
        OffsetDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    /** Texto del servidor -> epoch ms. Acepta fecha-hora ISO, solo fecha o un número. Devuelve null si no se entiende. */
    fun desdeServidor(texto: String?): Long? {
        if (texto.isNullOrBlank()) return null
        texto.toLongOrNull()?.let { return it }
        return try {
            OffsetDateTime.parse(texto).toInstant().toEpochMilli()
        } catch (e: Exception) {
            // Por si Jackson envía la zona sin ":" (ej. "+0000")
            runCatching {
                OffsetDateTime.parse(texto, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ"))
                    .toInstant().toEpochMilli()
            }.getOrNull()?.let { return it }
            try {
                LocalDate.parse(texto.take(10)).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            } catch (e2: Exception) {
                null
            }
        }
    }

    /** "AAAA-MM-DD" + "HH:MM" -> epoch ms en la zona del teléfono. null si el formato es inválido. */
    fun deFormulario(fecha: String, hora: String): Long? = try {
        LocalDateTime.of(LocalDate.parse(fecha.trim()), LocalTime.parse(hora.trim()))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    } catch (e: Exception) {
        null
    }

    fun esFechaValida(fecha: String): Boolean = try {
        LocalDate.parse(fecha.trim()); true
    } catch (e: Exception) {
        false
    }

    fun hoy(): String = LocalDate.now().toString()
    fun enDias(dias: Long): String = LocalDate.now().plusDays(dias).toString()

    fun paraPantalla(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(formatoPantalla)

    fun horario(inicio: Long, termino: Long): String =
        paraPantalla(inicio) + " – " + Instant.ofEpochMilli(termino).atZone(ZoneId.systemDefault()).format(formatoHora)
}
