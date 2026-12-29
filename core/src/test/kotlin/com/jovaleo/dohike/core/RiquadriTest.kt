package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** I riquadri sono bianchi o neri, come il tema del telefono: le scritte si devono leggere in tutti e due i casi. */
class RiquadriTest {

    @Test
    fun `nei riquadri si legge tutto, con il tema chiaro e con quello scuro`() {
        for (tema in ColoriApp.entries) {
            val fondo = tema["riquadro"]
            for (scritta in listOf("testo_pannello", "testo_secondario", "accento", "avviso")) {
                val quanto = contrasto(sopra(tema[scritta], fondo), fondo)
                assertTrue("$tema, $scritta: $quanto", quanto >= 4.5)
            }
            for (disegno in listOf("presa", "profilo")) {
                val quanto = contrasto(sopra(tema[disegno], fondo), fondo)
                assertTrue("$tema, $disegno: $quanto", quanto >= 1.6)
            }
        }
    }

    @Test
    fun `con il tema scuro i riquadri sono neri`() {
        assertEquals(0xFF000000.toInt(), ColoriApp.SCURI["riquadro"])
    }

    @Test
    fun `la mappa, la barra di ricerca e i pulsanti restano quelli del tema chiaro`() {
        val fissi = listOf(
            "verde", "percorso", "percorso_ignoto", "bordo_percorso", "blu_posizione", "alone_posizione", "alone_tappa",
            "partenza", "arrivo", "impianti", "velo_barra", "testo_barra", "sfondo_fonti", "testo_fonti",
        )
        for (nome in fissi) assertEquals(nome, ColoriApp.CHIARI[nome], ColoriApp.SCURI[nome])
    }

    @Test
    fun `i segni della legenda si vedono anche con il tema scuro`() {
        // Sono disegnati per la mappa, che è chiara: senza un fondo chiaro quelli neri e grigi sparirebbero.
        val fondo = ColoriApp.SCURI["fondo_segno"]
        for (segno in listOf("percorso", "blu_posizione", "partenza", "arrivo", "impianti")) {
            assertTrue(segno, contrasto(ColoriApp.SCURI[segno], fondo) >= 4.5)
        }
        assertTrue(contrasto(NERO, fondo) > 15)
    }

    private companion object {
        const val NERO = 0xFF000000.toInt()
    }
}
