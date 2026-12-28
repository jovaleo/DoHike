package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AltimetroTest {

    @Test
    fun `sul percorso vale la quota dei sentieri`() {
        val altimetro = Altimetro()
        assertEquals(900.0, altimetro.aggiorna(955.0, 5.0, 900.0)!!, 0.0)
        assertEquals(903.0, altimetro.aggiorna(940.0, 5.0, 903.0)!!, 0.0)
        assertEquals(905.0, altimetro.aggiorna(null, 5.0, 905.0)!!, 0.0)
    }

    @Test
    fun `uscendo dal percorso la quota non salta`() {
        val altimetro = Altimetro()
        altimetro.aggiorna(955.0, 5.0, 900.0)
        assertEquals(900.0, altimetro.aggiorna(957.0, 5.0, null)!!, 0.0)
        assertEquals(939.0, altimetro.aggiorna(1000.0, 5.0, null)!!, 0.1)
    }

    @Test
    fun `senza percorso toglie lo scarto del GPS e ignora le oscillazioni`() {
        val altimetro = Altimetro()
        assertEquals(500.0, altimetro.aggiorna(547.0, 5.0, null)!!, 0.0)
        for (scarto in listOf(4.0, -5.0, 6.0, -3.0)) {
            assertEquals(500.0, altimetro.aggiorna(547.0 + scarto, 5.0, null)!!, 0.0)
        }
        assertNull(altimetro.aggiorna(null, 5.0, null))
    }
}
