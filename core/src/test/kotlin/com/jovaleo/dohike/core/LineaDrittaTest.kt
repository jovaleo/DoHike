package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class LineaDrittaTest {

    @Test
    fun `sta a metà della curva e non capovolge il testo, in ogni direzione e comunque sia girata la mappa`() {
        for (gradi in 0 until 360 step 5) for (girata in 0 until 360 step 15) {
            val verso = Math.toRadians(gradi.toDouble())
            val giro = Math.toRadians(girata.toDouble())
            val linea = LineaDritta.lungo(100 - 40 * cos(verso), 50 - 40 * sin(verso), 100.0, 50.0, 90.0, giro)
            val dx = linea.fineX - linea.inizioX
            val dy = linea.fineY - linea.inizioY
            val quale = "$gradi, mappa girata di $girata"
            assertEquals(quale, 100.0, (linea.inizioX + linea.fineX) / 2, 1e-9)
            assertEquals(quale, 50.0, (linea.inizioY + linea.fineY) / 2, 1e-9)
            assertEquals(quale, 90.0, hypot(dx, dy), 1e-9)
            assertEquals("$quale: direzione", 0.0, sin(atan2(dy, dx) - verso), 1e-9)
            assertTrue("$quale: capovolto", dx * cos(giro) - dy * sin(giro) >= -1e-9)
        }
    }

    @Test
    fun `una curva che torna al punto di partenza si scrive in orizzontale`() {
        assertEquals(LineaDritta(80.0, 50.0, 120.0, 50.0), LineaDritta.lungo(100.0, 50.0, 100.0, 50.0, 40.0))
        val girata = LineaDritta.lungo(100.0, 50.0, 100.0, 50.0, 40.0, giro = Math.PI / 2)
        // Con la mappa girata di 90 gradi l'orizzontale dello schermo è la verticale della mappa.
        assertEquals(70.0, girata.inizioY, 1e-9)
        assertEquals(30.0, girata.fineY, 1e-9)
    }
}
