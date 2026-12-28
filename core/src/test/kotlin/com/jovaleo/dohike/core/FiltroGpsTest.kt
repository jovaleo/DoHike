package com.jovaleo.dohike.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FiltroGpsTest {

    /** Un punto a tanti metri verso nord dalla partenza. */
    private fun punto(metri: Double, secondi: Int) =
        PuntoTraccia(Punto(44.0 + metri / 111_195, 10.3), null, secondi * 1000L)

    @Test
    fun `scarta posizioni imprecise, ferme o impossibili`() {
        val filtro = FiltroGps()
        val qui = punto(0.0, 0)
        assertTrue(filtro.daTenere(null, qui, 10f))
        assertFalse(filtro.daTenere(null, qui, 80f))
        assertTrue(filtro.daTenere(qui, punto(12.0, 10), 10f))
        assertFalse(filtro.daTenere(qui, punto(3.0, 10), 5f))
        assertFalse(filtro.daTenere(qui, punto(12.0, 10), 30f))
        assertFalse(filtro.daTenere(qui, punto(500.0, 10), 10f))
        assertFalse(filtro.daTenere(qui, punto(12.0, 0), 10f))
    }

    @Test
    fun `se il satellite dice fermi non segue il segnale che vaga`() {
        val filtro = FiltroGps()
        val qui = punto(0.0, 0)
        for (secondi in 0..58 step 2) filtro.daTenere(qui, punto(0.0, secondi), 5f, 0.1f)
        assertFalse(filtro.daTenere(qui, punto(12.0, 60), 5f, 0.1f))
        assertTrue(filtro.daTenere(qui, punto(30.0, 62), 5f, 0.1f))
        for (secondi in 64..90 step 2) filtro.daTenere(qui, punto(0.0, secondi), 5f, 1.2f)
        assertTrue(filtro.daTenere(qui, punto(12.0, 92), 5f, 1.2f))
    }
}
