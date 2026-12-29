package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineaImpiantoTest {

    private fun dritta(lunga: Double, dp: Double = 1.0) = LineaImpianto(listOf(0.0 to 0.0, lunga to 0.0), dp)

    @Test
    fun `il segno sta in mezzo e la freccia tra il segno e la stazione alta`() {
        val linea = dritta(200.0)
        assertEquals(listOf(PuntoLinea(100.0, 0.0, 1.0, 0.0)), linea.segni())
        assertEquals(listOf(PuntoLinea(155.5, 0.0, 1.0, 0.0)), linea.frecce())
    }

    @Test
    fun `le frecce non toccano mai i segni e non escono dalla linea`() {
        for (lunga in 1..4_000) {
            val linea = dritta(lunga.toDouble())
            val segni = linea.segni().map { it.x }
            val frecce = linea.frecce().map { it.x }
            assertTrue("$lunga: ${frecce.size} frecce, ${segni.size} segni", frecce.isEmpty() || frecce.size == segni.size)
            for ((i, freccia) in frecce.withIndex()) {
                assertTrue("$lunga: freccia sul segno", freccia - 6 >= segni[i] + 11)
                assertTrue("$lunga: freccia sul segno dopo", freccia + 6 <= (segni.getOrNull(i + 1)?.minus(11) ?: lunga.toDouble()))
            }
        }
    }

    @Test
    fun `se la linea è corta c'è solo il segno`() {
        assertEquals(1, dritta(50.0).segni().size)
        assertEquals(0, dritta(50.0).frecce().size)
        assertEquals(1, dritta(60.0).frecce().size)
    }

    @Test
    fun `da vicino segni e frecce si ripetono`() {
        val linea = dritta(1_000.0)
        assertEquals(3, linea.segni().size)
        assertEquals(3, linea.frecce().size)
    }

    @Test
    fun `su uno schermo più fitto le distanze sono le stesse`() {
        val normale = dritta(400.0)
        val fitto = dritta(400.0 * 2.875, dp = 2.875)
        assertEquals(normale.segni().single().x, fitto.segni().single().x / 2.875, 1e-9)
        assertEquals(normale.frecce().single().x, fitto.frecce().single().x / 2.875, 1e-9)
    }

    @Test
    fun `la freccia va dove va la linea, anche se piega`() {
        // Sale verso il bordo alto dello schermo e poi gira a destra.
        val linea = LineaImpianto(listOf(0.0 to 0.0, 0.0 to -120.0, 0.0 to -120.0, 100.0 to -120.0), 1.0)
        assertEquals(PuntoLinea(0.0, -110.0, 0.0, -1.0), linea.segni().single())
        assertEquals(PuntoLinea(50.5, -120.0, 1.0, 0.0), linea.frecce().single())
    }
}
