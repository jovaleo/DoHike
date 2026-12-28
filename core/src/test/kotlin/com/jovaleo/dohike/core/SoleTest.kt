package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class SoleTest {

    @Test
    fun `il tramonto a Roma torna con quello vero`() {
        // Calcolati con PyEphem, che è più preciso.
        controlla("2026-12-27T15:45:25Z", LocalDate.of(2026, 12, 27))
        controlla("2026-06-21T18:48:43Z", LocalDate.of(2026, 6, 21))
    }

    @Test
    fun `d'estate al polo il sole non tramonta`() {
        assertNull(Sole.tramonto(Punto(80.0, 10.0), LocalDate.of(2026, 6, 21)))
    }

    private fun controlla(atteso: String, giorno: LocalDate) {
        val calcolato = Sole.tramonto(Punto(41.90, 12.50), giorno)
        assertEquals(0.0, ChronoUnit.SECONDS.between(Instant.parse(atteso), calcolato) / 60.0, 4.0)
    }
}
