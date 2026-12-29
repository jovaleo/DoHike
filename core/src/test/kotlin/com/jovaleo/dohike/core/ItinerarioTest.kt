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

    // Il ritorno

    private val rifugio = Punto(44.05, 10.2)
    private val sorgente = Punto(44.06, 10.3)
    private val altrove = Punto(44.02, 10.1)
    private val salita = Itinerario(listOf(partenza, rifugio, arrivo))
    private val giro = salita.conRitorno().aggiungi(sorgente).aggiungi(altrove)

    @Test
    fun `all'inizio si torna per la stessa strada, senza rinumerare i punti`() {
        val andataERitorno = salita.conRitorno()
        assertTrue(andataERitorno.stessaStrada)
        assertEquals(listOf(partenza, rifugio, arrivo, partenza), andataERitorno.tappe)
        assertEquals(listOf(partenza, rifugio, arrivo, rifugio, partenza), andataERitorno.passaggi)
        assertEquals(salita, andataERitorno.senzaRitorno())
        assertEquals(arrivo, andataERitorno.ultimo)

        assertTrue(base.conRitorno().stessaStrada)
        assertEquals(listOf(partenza, arrivo, partenza), base.conRitorno().tappe)
        assertFalse(salita.stessaStrada)
        assertEquals(salita.tappe, salita.passaggi)
    }

    @Test
    fun `i punti nuovi dicono da dove si torna, e si finisce sempre alla partenza`() {
        assertFalse(giro.stessaStrada)
        assertEquals(listOf(partenza, rifugio, arrivo, sorgente, altrove, partenza), giro.tappe)
        assertEquals(giro.tappe, giro.passaggi)
        assertEquals(altrove, giro.ultimo)
        assertEquals(salita, giro.senzaRitorno())
    }

    @Test
    fun `al contrario si parte dall'arrivo`() {
        assertEquals(listOf(arrivo, rifugio, partenza), salita.inverti().tappe)
        assertEquals(salita, salita.inverti().inverti())
    }

    @Test
    fun `un giro al contrario comincia sempre dalla partenza`() {
        assertEquals(giro.tappe.reversed(), giro.inverti().tappe)
        assertEquals(giro, giro.inverti().inverti())
        // Tolto il ritorno, si arriva alla stessa meta dall'altra parte.
        assertEquals(listOf(partenza, altrove, sorgente, arrivo), giro.inverti().senzaRitorno().tappe)
        // Per la stessa strada il contrario è uguale.
        assertEquals(salita.conRitorno(), salita.conRitorno().inverti())
    }

    @Test
    fun `invertito, si puo tornare dritti senza punti in mezzo`() {
        val dritto = base.conRitorno().aggiungi(sorgente).inverti()
        assertEquals(listOf(partenza, sorgente, arrivo, partenza), dritto.tappe)
        assertEquals(dritto.tappe, dritto.passaggi)
        assertFalse(dritto.stessaStrada)
        assertEquals(arrivo, dritto.ultimo)
        assertEquals(listOf(partenza, sorgente, arrivo, altrove, partenza), dritto.aggiungi(altrove).tappe)
    }

    @Test
    fun `con il ritorno partenza e arrivo si spostano insieme`() {
        val nuova = Punto(44.001, 10.001)
        for (quale in listOf(0, 3)) {
            val spostato = salita.conRitorno().sposta(quale, nuova)
            assertEquals(listOf(nuova, rifugio, arrivo, nuova), spostato.tappe)
            assertTrue(spostato.stessaStrada)
        }
        for (quale in listOf(0, 5)) {
            assertEquals(listOf(nuova, rifugio, arrivo, sorgente, altrove, nuova), giro.sposta(quale, nuova).tappe)
        }
    }

    @Test
    fun `si sposta ogni punto, all'andata e al ritorno`() {
        val nuovo = Punto(44.055, 10.25)
        val stessa = salita.conRitorno().sposta(1, nuovo)
        assertEquals(listOf(partenza, nuovo, arrivo, nuovo, partenza), stessa.passaggi)
        for (quale in 1..4) {
            val attese = giro.tappe.mapIndexed { i, tappa -> if (i == quale) nuovo else tappa }
            assertEquals(attese, giro.sposta(quale, nuovo).tappe)
        }
    }

    @Test
    fun `anche i passi del ritorno si annullano uno alla volta`() {
        fun passi(quale: Itinerario) = quale.passi.map { it.tappe.size }
        assertEquals(listOf(1, 2, 3, 4), passi(salita.conRitorno()))
        // Prima il ritorno per la stessa strada, poi i punti che lo cambiano.
        assertEquals(listOf(1, 2, 3, 4, 5, 6), passi(giro))
        assertEquals(salita.conRitorno(), giro.passi[3])
        val dritto = base.conRitorno().aggiungi(sorgente).inverti()
        for (uno in listOf(salita, salita.conRitorno(), giro, giro.inverti(), dritto)) {
            assertEquals(uno, uno.passi.last())
            assertEquals(uno.passi.distinct(), uno.passi)
        }
    }

    @Test
    fun `la distanza in linea d'aria torna`() {
        // Un grado di latitudine sono circa 111 km.
        assertEquals(111_195.0, Punto(43.0, 11.0).distanzaDa(Punto(44.0, 11.0)), 5.0)
    }
}
