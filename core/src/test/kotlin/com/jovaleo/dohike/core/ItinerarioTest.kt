package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItinerarioTest {

    private val partenza = Punto(44.0, 10.0)
    private val arrivo = Punto(44.0, 10.4)
    private val base = Itinerario().aggiungi(partenza).aggiungi(arrivo)

    @Test
    fun `servono partenza e arrivo`() {
        assertFalse(Itinerario().completo)
        assertFalse(Itinerario().aggiungi(partenza).completo)
        assertTrue(base.completo)
        assertEquals(listOf(partenza, arrivo), base.tappe)
    }

    @Test
    fun `i punti restano nell'ordine in cui si toccano`() {
        val oltre = Punto(44.1, 10.5)
        // Sta tra partenza e arrivo, ma è stato toccato per ultimo: ci si passa per ultimo.
        val inMezzo = Punto(44.01, 10.1)
        val giro = base.aggiungi(oltre).aggiungi(inMezzo)
        assertEquals(listOf(partenza, arrivo, oltre, inMezzo), giro.tappe)
    }

    @Test
    fun `si puo tornare alla partenza`() {
        assertEquals(listOf(partenza, arrivo, partenza), base.aggiungi(partenza).tappe)
    }

    @Test
    fun `spostando un punto gli altri restano al loro posto`() {
        val altrove = Punto(44.02, 10.2)
        assertEquals(listOf(altrove, arrivo), base.sposta(0, altrove).tappe)
        assertEquals(listOf(partenza, altrove), base.sposta(1, altrove).tappe)
        // In un anello partenza e arrivo coincidono: se ne sposta uno solo.
        assertEquals(listOf(partenza, arrivo, altrove), base.aggiungi(partenza).sposta(2, altrove).tappe)
    }

    @Test
    fun `i passi aggiungono un punto alla volta`() {
        assertEquals(listOf(listOf(partenza), listOf(partenza, arrivo)), base.passi.map { it.tappe })
        assertEquals(emptyList<Itinerario>(), Itinerario().passi)
    }

    @Test
    fun `la distanza in linea d'aria torna`() {
        // Un grado di latitudine sono circa 111 km.
        assertEquals(111_195.0, Punto(43.0, 11.0).distanzaDa(Punto(44.0, 11.0)), 5.0)
    }
}
