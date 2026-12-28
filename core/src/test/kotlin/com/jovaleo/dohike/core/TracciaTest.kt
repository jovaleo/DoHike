package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class TracciaTest {

    /** Un punto a tanti metri verso nord dalla partenza. */
    private fun punto(metri: Double, quota: Double?, secondi: Int) =
        PuntoTraccia(Punto(44.0 + metri / 111_195, 10.3), quota, secondi * 1000L)

    @Test
    fun `una traccia vuota vale zero`() {
        assertEquals(0.0, Traccia().distanzaM, 0.0)
        assertEquals(0.0, Traccia().salitaM, 0.0)
        assertEquals(Duration.ZERO, Traccia().durata)
        assertEquals(Duration.ZERO, Traccia().inCammino)
    }

    @Test
    fun `le soste non contano come cammino`() {
        val traccia = Traccia(
            listOf(punto(0.0, null, 0), punto(300.0, null, 300), punto(310.0, null, 1500), punto(610.0, null, 1800)),
        )
        assertEquals(610.0, traccia.distanzaM, 1.0)
        assertEquals(30.minutes, traccia.durata)
        assertEquals(10.minutes, traccia.inCammino)
    }

    @Test
    fun `le oscillazioni della quota non diventano salita`() {
        val piatta = Traccia((0..100).map { punto(it * 10.0, 500.0 + if (it % 2 == 0) 3 else -3, it * 10) })
        assertEquals(0.0, piatta.salitaM, 0.0)
        assertEquals(0.0, piatta.discesaM, 0.0)
    }

    @Test
    fun `somma salita e discesa`() {
        val quote = (0..100).map { 500.0 + it } + (99 downTo 50).map { 500.0 + it }
        val traccia = Traccia(quote.mapIndexed { i, q -> punto(i * 10.0, q, i * 10) })
        assertEquals(100.0, traccia.salitaM, 0.1)
        assertEquals(50.0, traccia.discesaM, 0.1)
    }

    @Test
    fun `un saliscendi somma ogni tratto`() {
        val quote = listOf(500, 503, 560, 556, 580, 530, 534, 510, 540).map { it.toDouble() }
        val traccia = Traccia(quote.mapIndexed { i, q -> punto(i * 50.0, q, i * 60) })
        assertEquals(110.0, traccia.salitaM, 0.1)
        assertEquals(70.0, traccia.discesaM, 0.1)
    }

    @Test
    fun `il filtro scarta posizioni imprecise, ferme o impossibili`() {
        val qui = punto(0.0, null, 0)
        assertTrue(FiltroGps.daTenere(null, qui, 10f))
        assertFalse(FiltroGps.daTenere(null, qui, 80f))
        assertTrue(FiltroGps.daTenere(qui, punto(12.0, null, 10), 10f))
        assertFalse(FiltroGps.daTenere(qui, punto(3.0, null, 10), 5f))
        assertFalse(FiltroGps.daTenere(qui, punto(12.0, null, 10), 30f))
        assertFalse(FiltroGps.daTenere(qui, punto(500.0, null, 10), 10f))
        assertFalse(FiltroGps.daTenere(qui, punto(12.0, null, 0), 10f))
    }
}
