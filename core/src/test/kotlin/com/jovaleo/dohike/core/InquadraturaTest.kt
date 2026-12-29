package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InquadraturaTest {

    private val cima = Punto(44.0351, 10.3211)
    private val paese = Punto(43.9950, 10.3420)

    @Test
    fun `un percorso breve si vede da vicino e in un'immagine non troppo piccola`() {
        val vista = Inquadratura.intorno(listOf(cima, cima))
        assertEquals(16, vista.zoom)
        assertEquals(1200, vista.larghezza)
        assertEquals(1200, vista.altezza)
    }

    @Test
    fun `il percorso sta tutto dentro con un po' di bordo`() {
        for (altro in listOf(paese, Punto(44.0351, 10.9), Punto(43.0, 10.3211), Punto(46.5, 11.5))) {
            val vista = Inquadratura.intorno(listOf(cima, altro))
            for (punto in listOf(cima, altro)) {
                val (x, y) = dove(punto, vista)
                assertTrue("$x in ${vista.larghezza}", x in 138.0..vista.larghezza - 138.0)
                assertTrue("$y in ${vista.altezza}", y in 138.0..vista.altezza - 138.0)
            }
        }
    }

    @Test
    fun `i quadrati da scaricare sono pochi e coprono l'immagine`() {
        for (altro in listOf(paese, Punto(44.4, 10.9), Punto(46.5, 11.5))) {
            val vista = Inquadratura.intorno(listOf(cima, altro))
            assertTrue(vista.colonne.count() * vista.righe.count() <= 36)
            assertTrue(vista.colonne.first * vista.lato <= vista.sinistra)
            assertTrue((vista.colonne.last + 1) * vista.lato >= vista.sinistra + vista.larghezza)
            assertTrue(vista.righe.first * vista.lato <= vista.alto)
            assertTrue((vista.righe.last + 1) * vista.lato >= vista.alto + vista.altezza)
        }
    }

    /** Calcolato in un altro modo, con la formula di OpenStreetMap. */
    private fun dove(punto: Punto, vista: Inquadratura): Pair<Double, Double> {
        val mondo = vista.lato * Math.pow(2.0, vista.zoom.toDouble())
        val seno = Math.sin(Math.toRadians(punto.latitudine))
        val y = 0.5 - Math.log((1 + seno) / (1 - seno)) / (4 * Math.PI)
        return (punto.longitudine + 180) / 360 * mondo - vista.sinistra to y * mondo - vista.alto
    }
}
