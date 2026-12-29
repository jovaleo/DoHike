package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TappaToccataTest {

    private fun toccata(vararg tappe: Scarto) = tappaToccata(tappe.toList(), centro = 18.0, raggio = 24.0)

    @Test
    fun `prende il punto piu vicino al dito`() {
        assertEquals(1, toccata(Scarto(100.0, 0.0), Scarto(5.0, -5.0), Scarto(-60.0, 80.0)))
    }

    @Test
    fun `lontano dai punti non prende nulla`() {
        assertNull(toccata())
        assertNull(toccata(Scarto(100.0, 0.0), Scarto(0.0, 60.0)))
    }

    @Test
    fun `se partenza e arrivo coincidono decide il tondo premuto`() {
        // Il dito è sul tondo a destra del punto, poi su quello a sinistra.
        val aDestra = Scarto(-18.0, -18.0)
        val aSinistra = Scarto(18.0, -18.0)
        assertEquals(0, toccata(aDestra, Scarto(200.0, 200.0), aDestra))
        assertEquals(2, toccata(aSinistra, Scarto(200.0, 200.0), aSinistra))
    }

    @Test
    fun `a parita vince quella disegnata sopra`() {
        assertEquals(2, toccata(Scarto(0.0, 0.0), Scarto(200.0, 0.0), Scarto(0.0, 0.0)))
    }
}
