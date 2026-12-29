package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs

/** Camminate simulate: posizioni ogni 10 metri lungo il percorso, con l'errore del GPS. */
class AvanzamentoTest {

    private val caso = Random(7)

    @Test
    fun `su una salita la strada che manca scende fino a zero`() {
        val salita = percorso(List(101) { Punto(44.0 + it * GRADI_10_M * 5, 10.0) }, quota = { 500.0 + it * 4 })
        val avanzamento = Avanzamento(salita)
        val prima = avanzamento.aggiorna(salita.punti.first().punto)
        assertEquals(salita.distanzaM, prima.mancaM, 1.0)
        assertEquals(salita.tempo.inWholeMinutes.toDouble(), prima.mancaTempo.inWholeMinutes.toDouble(), 1.0)
        assertEquals(400.0, prima.mancaSalitaM, 1.0)
        assertFalse(prima.arrivato)
        assertEquals(200.0, Avanzamento(salita).aggiorna(salita.punti[50].punto).mancaSalitaM, 8.0)
        controlla(salita, avanzamento)
        assertTrue(avanzamento.aggiorna(salita.punti.last().punto).arrivato)
    }

    @Test
    fun `in un anello all'inizio manca tutto anche se si e all'arrivo`() {
        val anello = percorso(
            List(41) { Punto(44.0, 10.0 + it * 0.0005) } + List(41) { Punto(44.0 + it * 0.0005, 10.02) } +
                List(41) { Punto(44.02 - it * 0.0005, 10.02 - it * 0.0005) },
        )
        val avanzamento = Avanzamento(anello)
        assertEquals(anello.distanzaM, avanzamento.aggiorna(anello.punti.first().punto).mancaM, 5.0)
        controlla(anello, avanzamento)
        assertTrue(avanzamento.aggiorna(anello.punti.last().punto).arrivato)
    }

    @Test
    fun `nell'andata e ritorno sulla stessa strada non confonde i due sensi`() {
        val andata = List(61) { Punto(44.0 + it * 0.0004, 10.0) }
        val percorso = percorso(andata + andata.reversed().drop(1))
        controlla(percorso, Avanzamento(percorso))
    }

    @Test
    fun `in cima si puo invertire, o aggiungere il ritorno`() {
        val salita = percorso(List(61) { Punto(44.0 + it * 0.0004, 10.0) }, quota = { 500.0 + it * 5 })
        for (nuovo in listOf(salita.inverti(), salita.conRitorno())) {
            // Come fa la registrazione quando il percorso cambia: ripassa la strada già fatta.
            val avanzamento = Avanzamento(nuovo)
            val inCima = salita.punti.map { avanzamento.aggiorna(it.punto) }.last()
            assertEquals(salita.distanzaM, inCima.mancaM, 1.0)
            assertEquals(0.0, inCima.mancaSalitaM, 0.0)
            assertFalse(inCima.arrivato)
            val tornando = salita.punti.reversed().map { avanzamento.aggiorna(it.punto) }
            assertEquals(salita.distanzaM / 2, tornando[30].mancaM, 1.0)
            assertTrue(tornando.last().arrivato)
        }
    }

    @Test
    fun `si puo tornare indietro anche prima della cima`() {
        val salita = percorso(List(61) { Punto(44.0 + it * 0.0004, 10.0) }, quota = { 500.0 + it * 5 })
        for (dove in listOf(5, 30, 55)) {
            val avanzamento = Avanzamento(salita.inverti())
            val qui = salita.punti.take(dove + 1).map { avanzamento.aggiorna(it.punto) }.last()
            assertEquals(salita.punti[dove].distanzaM, qui.mancaM, 1.0)
            assertFalse(qui.arrivato)
            assertTrue(salita.punti.take(dove).reversed().map { avanzamento.aggiorna(it.punto) }.last().arrivato)
        }
    }

    @Test
    fun `prima di arrivare alla partenza il percorso non e ancora cominciato`() {
        val percorso = percorso(List(101) { Punto(44.0, 10.0 + it * 0.0005) })
        val avanzamento = Avanzamento(percorso)
        val prima = avanzamento.aggiorna(Punto(44.0, 9.99))
        assertFalse(prima.sulPercorso)
        assertFalse(prima.cominciato)
        assertTrue(avanzamento.aggiorna(percorso.punti[3].punto).cominciato)
        assertTrue(avanzamento.aggiorna(Punto(44.01, 10.001)).cominciato)
    }

    @Test
    fun `fuori dal percorso dice quanto si e lontani e poi riprende da dove si rientra`() {
        val percorso = percorso(List(101) { Punto(44.0, 10.0 + it * 0.0005) })
        val avanzamento = Avanzamento(percorso)
        for (i in 0..40) avanzamento.aggiorna(percorso.punti[i].punto)
        val fuori = avanzamento.aggiorna(Punto(44.002, 10.022))
        assertFalse(fuori.sulPercorso)
        assertEquals(222.0, fuori.lontanoM, 5.0)
        val rientrato = avanzamento.aggiorna(percorso.punti[60].punto)
        assertTrue(rientrato.sulPercorso)
        assertEquals(percorso.distanzaM * 0.4, rientrato.mancaM, 10.0)
    }

    /** Cammina per tutto il percorso e controlla che la strada che manca sia sempre giusta. */
    private fun controlla(percorso: Percorso, avanzamento: Avanzamento) {
        for (passo in 1..(percorso.distanzaM / 10).toInt()) {
            val fatti = passo * 10.0
            val dopo = percorso.punti.indexOfFirst { it.distanzaM >= fatti }.coerceAtLeast(1)
            val a = percorso.punti[dopo - 1]
            val b = percorso.punti[dopo]
            val parte = (fatti - a.distanzaM) / (b.distanzaM - a.distanzaM)
            val qui = Punto(
                a.punto.latitudine + (b.punto.latitudine - a.punto.latitudine) * parte + caso.nextGaussian() * 4 * GRADI_10_M / 10,
                a.punto.longitudine + (b.punto.longitudine - a.punto.longitudine) * parte + caso.nextGaussian() * 4 * GRADI_10_M / 10,
            )
            val situazione = avanzamento.aggiorna(qui)
            val errore = abs(percorso.distanzaM - fatti - situazione.mancaM)
            assertTrue("a $fatti m sbaglia di $errore", situazione.sulPercorso && errore < 60)
        }
    }

    private fun percorso(punti: List<Punto>, quota: (Int) -> Double = { 100.0 }): Percorso {
        var distanza = 0.0
        val conDistanza = punti.mapIndexed { i, punto ->
            if (i > 0) distanza += punto.distanzaDa(punti[i - 1])
            PuntoPercorso(punto, distanza, quota(i))
        }
        val (salita, discesa) = dislivelli(conDistanza.mapNotNull { it.quotaM })
        return Percorso(conDistanza, distanza, salita, discesa, emptyList())
    }

    private companion object {
        const val GRADI_10_M = 0.00009
    }
}
