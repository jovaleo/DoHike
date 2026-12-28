package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Test

class StimaTempiTest {

    private val stima = StimaTempi()

    @Test
    fun `in piano conta solo la distanza`() {
        assertEquals(150L, stima.calcola(distanzaKm = 10.0, salitaM = 0.0).inWholeMinutes)
    }

    @Test
    fun `al tempo in piano si somma meta del tempo di salita`() {
        assertEquals(210L, stima.calcola(distanzaKm = 10.0, salitaM = 600.0).inWholeMinutes)
    }

    @Test
    fun `se la salita pesa di piu comanda la salita`() {
        assertEquals(270L, stima.calcola(distanzaKm = 4.0, salitaM = 1200.0).inWholeMinutes)
    }

    @Test
    fun `conta anche la discesa`() {
        val tempo = stima.calcola(distanzaKm = 8.0, salitaM = 600.0, discesaM = 600.0)
        assertEquals(252L, tempo.inWholeMinutes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rifiuta valori negativi`() {
        stima.calcola(distanzaKm = -1.0, salitaM = 0.0)
    }
}
