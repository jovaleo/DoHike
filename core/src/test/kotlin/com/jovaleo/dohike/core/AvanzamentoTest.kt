package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs

/** Camminate simulate: posizioni ogni 10 metri lungo il percorso, con l'errore del GPS. */
class AvanzamentoTest {

    private val caso = Random(7)
    private var ora = 0L

    /** Otto tratti da 100 metri, a 15 metri uno dall'altro. */
    private val tornanti = percorso(
        List(8 * 11) { i ->
            val lungo = if (i / 11 % 2 == 0) i % 11 else 10 - i % 11
            Punto(44.0 + i / 11 * GRADI_10_M * 1.5, 10.0 + lungo * GRADI_10_M * 1.39)
        },
    )

    @Test
    fun `su una salita la strada che manca scende fino a zero`() {
        val salita = percorso(List(101) { Punto(44.0 + it * GRADI_10_M * 5, 10.0) }, quota = { 500.0 + it * 4 })
        val avanzamento = Avanzamento(salita)
        val prima = avanzamento.aggiorna(salita.punti.first().punto)
        assertEquals(salita.distanzaM, prima.manca.metri, 1.0)
        assertEquals(salita.tempo.inWholeMinutes.toDouble(), prima.manca.tempo.inWholeMinutes.toDouble(), 1.0)
        assertEquals(400.0, prima.manca.salitaM, 1.0)
        assertFalse(prima.arrivato)
        assertEquals(200.0, Avanzamento(salita).aggiorna(salita.punti[50].punto).manca.salitaM, 8.0)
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
        assertEquals(anello.distanzaM, avanzamento.aggiorna(anello.punti.first().punto).manca.metri, 5.0)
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
            val avanzamento = Avanzamento(nuovo)
            val inCima = avanzamento.ripercorri(fatti(salita.punti))!!
            assertEquals(salita.distanzaM, inCima.manca.metri, 1.0)
            assertEquals(0.0, inCima.manca.salitaM, 0.0)
            assertFalse(inCima.arrivato)
            val tornando = salita.punti.reversed().map { avanzamento.aggiorna(it.punto) }
            assertEquals(salita.distanzaM / 2, tornando[30].manca.metri, 1.0)
            assertTrue(tornando.last().arrivato)
        }
    }

    @Test
    fun `si puo tornare indietro anche prima della cima`() {
        val salita = percorso(List(61) { Punto(44.0 + it * 0.0004, 10.0) }, quota = { 500.0 + it * 5 })
        for (dove in listOf(5, 30, 55)) {
            val avanzamento = Avanzamento(salita.inverti())
            val qui = avanzamento.ripercorri(fatti(salita.punti.take(dove + 1)))!!
            assertEquals(salita.punti[dove].distanzaM, qui.manca.metri, 1.0)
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
        // Dove lo si è lasciato, anche se da qui il punto più vicino è un altro.
        assertEquals(percorso.punti[40].distanzaM, fuori.fattiM, 20.0)
        assertEquals(emptyList<Verso>(), fuori.daDire(ora))
        val rientrato = avanzamento.aggiorna(percorso.punti[60].punto)
        assertTrue(rientrato.sulPercorso)
        assertEquals(percorso.distanzaM * 0.4, rientrato.manca.metri, 10.0)
    }

    @Test
    fun `dopo un centinaio di metri si sa da che parte si va, e quanto manca da quella parte`() {
        val salita = percorso(List(101) { Punto(44.0 + it * GRADI_10_M * 5, 10.0) }, quota = { 500.0 + it * 4 })
        for (verso in Verso.entries) {
            val avanzamento = Avanzamento(salita)
            val strada = if (verso == Verso.ARRIVO) salita.punti.drop(50) else salita.punti.take(51).reversed()
            val inizio = avanzamento.aggiorna(strada.first().punto)
            assertNull(inizio.verso)
            assertEquals(Verso.entries, inizio.daDire(ora))
            assertEquals(salita.distanzaM / 2, inizio.allaPartenza.metri, 1.0)
            assertEquals(salita.distanzaM / 2, inizio.allArrivo.metri, 1.0)
            val dopo = strada.drop(1).map { p ->
                avanzamento.aggiorna(p.punto).also {
                    if (p !in strada.take(3)) {
                        assertEquals(verso, it.verso)
                        assertEquals(if (it.arrivato) emptyList() else listOf(verso), it.daDire(ora))
                    }
                }
            }
            // Verso la partenza si scende: ci vuole meno tempo.
            val aMeta = dopo[24]
            assertEquals(salita.distanzaM / 4, aMeta.manca.metri, 1.0)
            assertEquals(if (verso == Verso.ARRIVO) 100.0 else 0.0, aMeta.manca.salitaM, 5.0)
            assertTrue(dopo.last().arrivato)
        }
    }

    @Test
    fun `se si torna indietro se ne accorge da solo`() {
        val percorso = percorso(List(201) { Punto(44.0 + it * GRADI_10_M, 10.0) })
        val avanzamento = Avanzamento(percorso)
        val andando = percorso.punti.take(121).map { avanzamento.aggiorna(it.punto) }
        assertEquals(Verso.ARRIVO, andando.last().verso)
        val tornando = percorso.punti.take(120).reversed().map { avanzamento.aggiorna(it.punto) }
        assertEquals(Verso.ARRIVO, tornando[2].verso)
        assertTrue(tornando.drop(10).all { it.verso == Verso.PARTENZA })
        assertEquals(600.0, tornando[59].manca.metri, 1.0)
        assertTrue(tornando.last().arrivato)
    }

    @Test
    fun `un anello si puo fare nei due versi`() {
        val anello = percorso(
            List(41) { Punto(44.0, 10.0 + it * 0.0005) } + List(41) { Punto(44.0 + it * 0.0005, 10.02) } +
                List(41) { Punto(44.02 - it * 0.0005, 10.02 - it * 0.0005) },
        )
        val avanzamento = Avanzamento(anello)
        val giro = anello.inverti().punti.map { it to avanzamento.aggiorna(it.punto) }
        // Finché si è alla partenza si pensa al verso scelto sulla mappa.
        assertEquals(listOf(Verso.ARRIVO), giro.first().second.daDire(ora))
        for ((vero, situazione) in giro.drop(4)) {
            assertEquals(Verso.PARTENZA, situazione.verso)
            assertEquals(anello.distanzaM - vero.distanzaM, situazione.manca.metri, 1.0)
        }
        assertTrue(giro.last().second.arrivato)
    }

    @Test
    fun `tra due tornanti vicini non salta da uno all'altro`() {
        for (verso in Verso.entries) for (inizio in 0..60) {
            val strada = (if (verso == Verso.ARRIVO) tornanti.punti else tornanti.punti.reversed()).drop(inizio).take(15)
            val avanzamento = Avanzamento(tornanti)
            strada.forEachIndexed { i, vero ->
                val situazione = avanzamento.aggiorna(vero.punto)
                val quando = "$verso da $inizio, dopo $i"
                // Appena acceso il GPS sa dove si è, e dopo un minuto anche da che parte si va.
                if (i == 0) assertNull(quando, situazione.verso) else assertTrue(quando, situazione.verso in setOf(null, verso))
                if (i == strada.lastIndex) assertEquals(quando, verso, situazione.verso)
                if (i == 0 || situazione.verso != null) assertEquals(quando, vero.distanzaM, situazione.fattiM, 1.0)
            }
        }
    }

    @Test
    fun `anche tra i tornanti, dopo Inverti si sa subito quanto manca per tornare`() {
        for (fine in 10..tornanti.punti.lastIndex) {
            val qui = Avanzamento(tornanti.inverti()).ripercorri(fatti(tornanti.punti.take(fine + 1)))!!
            assertEquals("a $fine", tornanti.punti[fine].distanzaM, qui.manca.metri, 1.0)
        }
    }

    @Test
    fun `in un'andata e ritorno si va sempre all'arrivo`() {
        val salita = percorso(List(61) { Punto(44.0 + it * 0.0004, 10.0) })
        val tutto = salita.conRitorno()
        val avanzamento = Avanzamento(tutto)
        val versi = tutto.punti.map { avanzamento.aggiorna(it.punto).verso }
        assertTrue(versi.drop(4).all { it == Verso.ARRIVO })
    }

    @Test
    fun `dopo una sosta dice di nuovo quanto manca da tutte e due le parti`() {
        val percorso = percorso(List(101) { Punto(44.0 + it * GRADI_10_M * 5, 10.0) })
        val avanzamento = Avanzamento(percorso)
        val qui = percorso.punti.take(31).map { avanzamento.aggiorna(it.punto) }.last()
        assertEquals(listOf(Verso.ARRIVO), qui.daDire(ora + 60_000))
        assertEquals(Verso.entries, qui.daDire(ora + 10 * 60_000))
        // Chi registra legge sempre quanto manca a dove stava andando.
        assertEquals(percorso.distanzaM * 0.7, qui.manca.metri, 1.0)
    }

    @Test
    fun `da fermi non si fida del GPS che vaga`() {
        val percorso = percorso(List(101) { Punto(44.0 + it * GRADI_10_M * 5, 10.0) })
        val avanzamento = Avanzamento(percorso)
        val qui = percorso.punti[50].punto
        repeat(900) {
            ora += 2_000
            val sbagliata = Punto(qui.latitudine + caso.nextGaussian() * GRADI_10_M, qui.longitudine + caso.nextGaussian() * GRADI_10_M)
            assertNull(avanzamento.aggiorna(PuntoTraccia(sbagliata, null, ora), 15f, 0.1f).verso)
        }
    }

    @Test
    fun `cambiato il percorso si va di nuovo all'arrivo, anche se finora lo si e fatto al contrario`() {
        val percorso = percorso(List(101) { Punto(44.0 + it * GRADI_10_M * 5, 10.0) })
        val strada = fatti(percorso.punti.take(31))
        val dritto = Avanzamento(percorso).ripercorri(strada)!!
        assertEquals(Verso.ARRIVO, dritto.verso)
        val invertito = Avanzamento(percorso.inverti())
        val qui = invertito.ripercorri(strada)!!
        assertNull(qui.verso)
        assertEquals(percorso.distanzaM * 0.3, qui.manca.metri, 1.0)
        // Se poi si continua a camminare come prima, vuol dire che si va alla partenza.
        assertEquals(Verso.PARTENZA, percorso.punti.subList(31, 34).map { invertito.aggiorna(it.punto) }.last().verso)
        assertNull(Avanzamento(percorso).ripercorri(emptyList()))
    }

    /** Una posizione ogni 10 secondi, da un GPS che ci vede bene. */
    private fun Avanzamento.aggiorna(qui: Punto): Situazione {
        ora += 10_000
        return aggiorna(PuntoTraccia(qui, null, ora), 5f)
    }

    /** La strada già fatta, come la conserva chi registra. */
    private fun fatti(punti: List<PuntoPercorso>) = punti.map { p ->
        ora += 10_000
        PuntoTraccia(p.punto, null, ora)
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
            val errore = abs(percorso.distanzaM - fatti - situazione.manca.metri)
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
