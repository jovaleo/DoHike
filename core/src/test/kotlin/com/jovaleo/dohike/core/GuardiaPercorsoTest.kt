package com.jovaleo.dohike.core

import com.jovaleo.dohike.core.GuardiaPercorso.Avviso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuardiaPercorsoTest {

    // Un percorso dritto verso est, lungo circa 800 m, con solo due punti.
    private val guardia = GuardiaPercorso(listOf(Punto(44.0, 10.30), Punto(44.0, 10.31)))

    private fun aNord(metri: Double, longitudine: Double = 10.305) = Punto(44.0 + metri / 111_195, longitudine)

    private fun controlla(metri: Double) = guardia.controlla(aNord(metri), 10f)

    @Test
    fun `misura la distanza dal tratto e non solo dai suoi estremi`() {
        assertEquals(100.0, guardia.distanza(aNord(100.0)), 1.0)
        assertEquals(400.0, guardia.distanza(Punto(44.0, 10.315)), 5.0)
    }

    @Test
    fun `avvisa una volta quando si esce e una quando si rientra`() {
        assertNull(controlla(5.0))
        assertNull(controlla(100.0))
        assertNull(controlla(100.0))
        assertEquals(Avviso.USCITO, controlla(100.0))
        assertNull(controlla(120.0))
        assertEquals(Avviso.RIENTRATO, controlla(10.0))
        assertNull(controlla(5.0))
    }

    @Test
    fun `non avvisa per un errore del GPS`() {
        controlla(5.0)
        repeat(5) {
            assertNull(controlla(200.0))
            assertNull(controlla(200.0))
            assertNull(controlla(40.0))
        }
    }

    @Test
    fun `non avvisa prima di essere arrivati sul percorso`() {
        repeat(10) { assertNull(controlla(500.0)) }
    }
}
