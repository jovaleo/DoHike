package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PercorsoTest {

    /** Un punto ogni 0,001 gradi di latitudine, circa 111 metri. */
    private fun su(passi: Int, fuori: Double = 0.0) = Punto(44.03 + passi * 0.001, 10.32 + fuori)

    private fun percorso(punti: List<Punto>): Percorso {
        var metri = 0.0
        val conMetri = punti.mapIndexed { i, punto ->
            if (i > 0) metri += punto.distanzaDa(punti[i - 1])
            PuntoPercorso(punto, metri, 1000.0)
        }
        return Percorso(conMetri, metri, 0.0, 0.0, emptyList())
    }

    private fun controlla(attesi: List<Double>, percorso: Percorso, tappe: List<Punto>) {
        val trovati = percorso.metriDelleTappe(tappe)
        assertEquals(attesi.size, trovati.size)
        attesi.zip(trovati).forEach { (atteso, trovato) -> assertEquals(atteso * PASSO_M, trovato, 2.0) }
    }

    private val salita = percorso((0..10).map { su(it) })
    private val andataERitorno = percorso(((0..10) + (9 downTo 0)).map { su(it) })

    @Test
    fun `le tappe stanno dove il percorso ci passa piu vicino`() {
        controlla(listOf(0.0, 3.5, 7.0, 10.0), salita, listOf(su(0), Punto(44.0335, 10.3205), su(7, 0.0005), su(10)))
    }

    @Test
    fun `partenza e arrivo stanno ai capi, anche se coincidono`() {
        controlla(emptyList(), salita, emptyList())
        controlla(listOf(0.0), salita, listOf(su(0)))
        controlla(listOf(0.0, 10.0), salita, listOf(su(0), su(10)))
        controlla(listOf(0.0, 10.0, 20.0), andataERitorno, listOf(su(0), su(10), su(0)))
    }

    @Test
    fun `nell'andata e ritorno conta l'ordine delle tappe`() {
        controlla(listOf(0.0, 4.0, 10.0, 20.0), andataERitorno, listOf(su(0), su(4), su(10), su(0)))
        controlla(listOf(0.0, 10.0, 16.0, 20.0), andataERitorno, listOf(su(0), su(10), su(4), su(0)))
        controlla(listOf(0.0, 4.0, 10.0, 16.0, 20.0), andataERitorno, listOf(su(0), su(4), su(10), su(4), su(0)))
    }

    @Test
    fun `la stessa tappa due volte di fila sta nello stesso posto`() {
        controlla(listOf(0.0, 4.0, 4.0, 10.0), salita, listOf(su(0), su(4), su(4), su(10)))
    }

    // Al contrario, e con il ritorno

    /** Sale per 11 punti, prima su strada e poi su sentiero. */
    private val vario = salita.copy(
        punti = salita.punti.mapIndexed { i, p -> p.copy(quotaM = 1000.0 + 30 * i) },
        salitaM = 300.0,
        discesaM = 20.0,
        pezzi = listOf(
            PezzoPercorso(0.0, salita.punti[4].distanzaM, Grado.STRADA),
            PezzoPercorso(salita.punti[4].distanzaM, salita.punti[7].distanzaM, Grado.IGNOTO),
            PezzoPercorso(salita.punti[7].distanzaM, salita.distanzaM, Grado.E, segnato = true, cai = "7"),
        ),
    )

    private fun Percorso.luoghi(quali: List<PuntoPercorso> = punti) = quali.map { it.punto }

    @Test
    fun `al contrario salita e discesa si scambiano, e ogni pezzo resta dov'era`() {
        val giu = vario.inverti()
        assertEquals(vario.luoghi().reversed(), giu.luoghi())
        assertEquals(0.0, giu.punti.first().distanzaM, 0.0)
        assertEquals(vario.distanzaM, giu.punti.last().distanzaM, 0.0)
        assertEquals(listOf(vario.distanzaM, 20.0, 300.0), listOf(giu.distanzaM, giu.salitaM, giu.discesaM))
        assertEquals(listOf(Grado.E, Grado.IGNOTO, Grado.STRADA), giu.pezzi.map { it.grado })
        assertEquals("7", giu.pezzi.first().cai)
        for ((prima, dopo) in vario.pezzi.reversed().zip(giu.pezzi)) {
            assertEquals(vario.luoghi(vario.puntiDi(prima)).reversed(), giu.luoghi(giu.puntiDi(dopo)))
        }
    }

    @Test
    fun `con il ritorno si rifa la stessa strada`() {
        val tutto = vario.conRitorno()
        assertEquals(vario.luoghi() + vario.luoghi().reversed().drop(1), tutto.luoghi())
        assertEquals(tutto.punti.sortedBy { it.distanzaM }, tutto.punti)
        assertEquals(2 * vario.distanzaM, tutto.punti.last().distanzaM, 0.0)
        assertEquals(listOf(2 * vario.distanzaM, 320.0, 320.0), listOf(tutto.distanzaM, tutto.salitaM, tutto.discesaM))
        // In cima il pezzo continua: è uno solo.
        assertEquals(
            listOf(Grado.STRADA, Grado.IGNOTO, Grado.E, Grado.IGNOTO, Grado.STRADA),
            tutto.pezzi.map { it.grado },
        )
        for ((prima, dopo) in tutto.pezzi.zipWithNext()) assertEquals(prima.aM, dopo.daM, 0.0)
        assertEquals(tutto.distanzaM, tutto.pezzi.last().aM, 0.0)
        for (pezzo in tutto.pezzi) {
            val suoi = tutto.puntiDi(pezzo)
            assertEquals(pezzo.daM, suoi.first().distanzaM, 0.0)
            assertEquals(pezzo.aM, suoi.last().distanzaM, 0.0)
        }
        controlla(listOf(0.0, 4.0, 10.0, 20.0), tutto, listOf(su(0), su(4), su(10), su(0)))
    }

    @Test
    fun `sa se si torna gia alla partenza`() {
        assertFalse(vario.chiuso)
        assertTrue(vario.conRitorno().chiuso)
        // Toccata con il dito, la partenza non è proprio lo stesso punto.
        assertTrue(percorso(((0..10) + (9 downTo 0)).map { su(it) } + su(0, 0.0005)).chiuso)
    }

    // I pezzi

    private fun a(pezzi: List<Pair<Int, Grado>>): Percorso {
        var fine = 0.0
        return salita.copy(
            pezzi = pezzi.map { (lungo, grado) -> PezzoPercorso(fine, fine + lungo, grado).also { fine = it.aM } },
        )
    }

    private fun List<PezzoPercorso>.scritti() = map { (it.aM - it.daM).toInt() to it.grado }

    @Test
    fun `il grado e il piu alto che si conosce`() {
        assertNull(a(listOf(100 to Grado.STRADA, 100 to Grado.IGNOTO)).grado)
        assertEquals(Grado.T2, a(listOf(100 to Grado.E, 100 to Grado.T2, 100 to Grado.T1, 100 to Grado.IGNOTO)).grado)
        assertEquals(Grado.E, a(listOf(100 to Grado.T1, 100 to Grado.E, 100 to Grado.STRADA)).grado)
        assertEquals(Grado.EE, a(listOf(100 to Grado.EE, 100 to Grado.T2)).grado)
    }

    @Test
    fun `conta i metri di ogni grado, dal piu facile`() {
        val vario = a(listOf(100 to Grado.STRADA, 200 to Grado.T2, 50 to Grado.IGNOTO, 300 to Grado.T1, 400 to Grado.T2))
        assertEquals(
            listOf(Grado.T1 to 300.0, Grado.T2 to 600.0, Grado.IGNOTO to 50.0, Grado.STRADA to 100.0),
            vario.metriPerGrado.toList(),
        )
    }

    @Test
    fun `distingue quello che puo superare il limite`() {
        val noto = PezzoPercorso(0.0, 100.0, Grado.T2)
        val ignoto = PezzoPercorso(100.0, 200.0, Grado.IGNOTO)
        val facile = PezzoPercorso(200.0, 300.0, Grado.E, segnato = true, cai = "7")
        val difficile = PezzoPercorso(300.0, 400.0, Grado.EE, segnato = true, cai = "SAV")
        val percorso = salita.copy(pezzi = listOf(noto, ignoto, facile, difficile))
        assertEquals(listOf(ignoto), percorso.ignoti)
        assertEquals(listOf(facile), percorso.entroIlLimite)
        assertEquals(listOf(difficile), percorso.perEsperti)
    }

    @Test
    fun `nel profilo spariscono i pezzi troppo corti per vedersi`() {
        val vario = a(listOf(500 to Grado.T1, 20 to Grado.STRADA, 300 to Grado.T1, 600 to Grado.T2, 10 to Grado.IGNOTO))
        assertEquals(listOf(820 to Grado.T1, 610 to Grado.T2), vario.fasce(50.0).scritti())
        assertEquals(vario.pezzi, vario.fasce(5.0))
        // Vince il più lungo accanto, non il primo.
        assertEquals(listOf(130 to Grado.T2), a(listOf(30 to Grado.T1, 100 to Grado.T2)).fasce(50.0).scritti())
    }

    @Test
    fun `nel profilo tanti pezzetti diventano quello che c'e di piu`() {
        val misto = a(List(20) { if (it % 2 == 0) 40 to Grado.T1 else 30 to Grado.STRADA })
        assertEquals(listOf(700 to Grado.T1), misto.fasce(100.0).scritti())
        assertEquals(emptyList<PezzoPercorso>(), a(emptyList()).fasce(100.0))
    }

    @Test
    fun `nel profilo conta solo il grado`() {
        val due = listOf(
            PezzoPercorso(0.0, 500.0, Grado.E, segnato = true, cai = "7"),
            PezzoPercorso(500.0, 900.0, Grado.E, segnato = true, cai = "119"),
        )
        assertEquals(listOf(PezzoPercorso(0.0, 900.0, Grado.E)), salita.copy(pezzi = due).fasce(50.0))
    }

    private companion object {
        const val PASSO_M = 111.195
    }
}
