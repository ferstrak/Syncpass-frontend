package com.example.syncpass.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la validación GPS (corren en el PC, sin emulador: botón ▶ junto a la clase). */
class GeoUtilsTest {

    private val latEvento = -33.4489
    private val lngEvento = -70.6693

    @Test
    fun mismaPosicion_distanciaCero() {
        assertEquals(0.0, GeoUtils.distanciaMetros(latEvento, lngEvento, latEvento, lngEvento), 0.001)
    }

    @Test
    fun santiagoAValparaiso_aprox98km() {
        val d = GeoUtils.distanciaMetros(latEvento, lngEvento, -33.0472, -71.6127)
        assertEquals(98_000.0, d, 3_000.0)
    }

    @Test
    fun aCincuentaMetros_esValidoConRadio100() {
        // 0.00045° de latitud ≈ 50 m
        val d = GeoUtils.distanciaMetros(latEvento, lngEvento, latEvento + 0.00045, lngEvento)
        assertEquals(50.0, d, 2.0)
        assertTrue(GeoUtils.estaDentroDelRadio(d, 100.0))
    }

    @Test
    fun aDoscientosMetros_noEsValidoConRadio100() {
        val d = GeoUtils.distanciaMetros(latEvento, lngEvento, latEvento + 0.0018, lngEvento)
        assertFalse(GeoUtils.estaDentroDelRadio(d, 100.0))
    }

    @Test
    fun sinGps_noEsValido() {
        assertFalse(GeoUtils.estaDentroDelRadio(null, 100.0))
    }
}
