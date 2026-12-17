package com.example.syncpass.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas sin emulador (botón ▶ junto a la clase). */
class QrYFechasTest {

    @Test
    fun sha256_igualAlDelBackend() {
        // Valor conocido de SHA-256("abc"); el backend usa HexFormat en minúsculas, igual que la app
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            QrUtils.sha256("abc")
        )
    }

    @Test
    fun contenidoQr_idaYVuelta() {
        val texto = QrUtils.armar("40000000-0000-4000-8000-000000000002", "tokenSecreto_-123")
        val leido = QrUtils.leer(texto)!!
        assertEquals("40000000-0000-4000-8000-000000000002", leido.inscripcionId)
        assertEquals("tokenSecreto_-123", leido.tokenQr)
    }

    @Test
    fun qrAjeno_seRechaza() {
        assertNull(QrUtils.leer("AS001"))
        assertNull(QrUtils.leer("OTRA|a|b"))
        assertNull(QrUtils.leer("SYNCPASS||b"))
    }

    @Test
    fun fechas_isoIdaYVuelta() {
        val ahora = 1_764_276_123_000L
        assertEquals(ahora, Fechas.desdeServidor(Fechas.aIso(ahora)))
        assertEquals(ahora, Fechas.desdeServidor(Fechas.aIsoUtc(ahora)))
        assertTrue(Fechas.aIsoUtc(ahora).endsWith("Z"))
    }

    @Test
    fun fechas_formatoJacksonDelBackend() {
        assertEquals(1_795_867_200_000L, Fechas.desdeServidor("2026-11-28T12:00:00.000+00:00"))
        assertEquals(1_795_867_200_000L, Fechas.desdeServidor("2026-11-28T09:00:00-03:00"))
        assertNull(Fechas.desdeServidor("no es fecha"))
    }
}
