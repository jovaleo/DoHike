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
            for (scritta in listOf("testo_pannello", "testo_secondario", "accento", "avviso", "linea_posizione")) {
                val quanto = contrasto(sopra(tema[scritta], fondo), fondo)
                assertTrue("$tema, $scritta: $quanto", quanto >= 4.5)
            }
            for (punto in listOf("linea_partenza", "linea_intermedio", "linea_arrivo")) {
                val quanto = contrasto(tema[punto], fondo)
                assertTrue("$tema, $punto: $quanto", quanto >= 3)
            }
            val presa = contrasto(sopra(tema["presa"], fondo), fondo)
            assertTrue("$tema: $presa", presa >= 1.6)
        }
    }

    @Test
    fun `nel profilo si vedono tutte le linee, e i gradi scritti sotto si leggono`() {
        for (tema in ColoriApp.entries) for (impegno in Impegno.entries) {
            val fondo = tema["riquadro"]
            val linea = contrasto(tema.di(impegno), fondo)
            assertTrue("$tema, $impegno: $linea", linea >= 3)
            // Dove non si sa ci sono le righe, e la scritta ha il suo fondo.
            if (impegno == Impegno.IGNOTO) continue
            val scritta = contrasto(sopra(tema["testo_pannello"], tema.sotto(impegno)), tema.sotto(impegno))
            assertTrue("$tema, $impegno: $scritta", scritta >= 4.5)
        }
    }

    @Test
    fun `nel profilo i gradi non si confondono`() {
        val conosciuti = Impegno.entries - Impegno.IGNOTO
        for (tema in ColoriApp.entries) for (uno in conosciuti) for (altro in conosciuti - uno) {
            val quanto = distanza(tema.sotto(uno), tema.sotto(altro))
            assertTrue("$tema, $uno e $altro: $quanto", quanto >= 25)
        }
    }

    private fun ColoriApp.di(impegno: Impegno) = get("grado_" + impegno.name.lowercase())

    /** Il colore che si vede sotto la linea del profilo. */
    private fun ColoriApp.sotto(impegno: Impegno): Int {
        val copre = (COLORE_PROFILO * 255).toInt()
        return sopra(di(impegno) and 0xFFFFFF or (copre shl 24), get("riquadro"))
    }

    @Test
    fun `con il tema scuro i riquadri sono neri`() {
        assertEquals(0xFF000000.toInt(), ColoriApp.SCURI["riquadro"])
    }

    @Test
    fun `la mappa e i pulsanti restano quelli del tema chiaro`() {
        val fissi = listOf(
            "verde", "percorso", "percorso_ignoto", "bordo_percorso", "blu_posizione", "alone_posizione", "alone_tappa",
            "partenza", "arrivo", "impianti", "velo_barra", "sfondo_fonti", "testo_fonti",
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
