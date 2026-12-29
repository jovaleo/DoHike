package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Prova il motore su un ritaglio di dati veri, intorno alla Pania della Croce. */
class MotorePercorsiTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private val zone = File(javaClass.getResource("/zone/E10_N40.rd5")!!.toURI()).parentFile
    private val motore by lazy { MotorePercorsi(zone, File(cartella.root, "regole")) }

    private val levigliani = Punto(44.0230, 10.2870)
    private val foceDiValli = Punto(44.0335, 10.3085)
    private val stazzema = Punto(43.9940, 10.3110)
    private val fornovolasco = Punto(44.0260, 10.3690)

    @Test
    fun `segue i sentieri invece della linea retta`() {
        val percorso = motore.calcola(listOf(levigliani, foceDiValli))
        assertTrue(percorso.distanzaM > 1.3 * levigliani.distanzaDa(foceDiValli))
        assertTrue(percorso.punti.first().punto.distanzaDa(levigliani) < 50)
        assertTrue(percorso.punti.last().punto.distanzaDa(foceDiValli) < 50)
        assertTrue(percorso.punti.zipWithNext().all { (a, b) -> a.punto.distanzaDa(b.punto) < 500 })
    }

    @Test
    fun `distanze e dislivelli tornano con il profilo`() {
        val percorso = motore.calcola(listOf(levigliani, foceDiValli))
        val quote = percorso.punti.map { it.quotaM!! }
        assertEquals(percorso.distanzaM, percorso.punti.last().distanzaM, 1.0)
        assertEquals(quote.last() - quote.first(), percorso.salitaM - percorso.discesaM, 2.0)
        assertTrue(percorso.salitaM > 500)
        assertTrue(percorso.discesaM >= 0)
    }

    @Test
    fun `al ritorno salita e discesa si scambiano`() {
        val ritorno = motore.calcola(listOf(foceDiValli, levigliani))
        assertTrue(ritorno.discesaM > 500)
        assertTrue(ritorno.discesaM > ritorno.salitaM)
    }

    @Test
    fun `il punto intermedio obbliga a passare di li`() {
        val diretto = motore.calcola(listOf(levigliani, foceDiValli))
        val conTappa = motore.calcola(listOf(levigliani, stazzema, foceDiValli))
        assertTrue(diretto.punti.none { it.punto.distanzaDa(stazzema) < 100 })
        assertTrue(conTappa.punti.any { it.punto.distanzaDa(stazzema) < 100 })
        assertTrue(conTappa.distanzaM > diretto.distanzaM)
    }

    @Test
    fun `un giro ad anello passa dalle tappe in ordine e torna alla partenza`() {
        val giro = motore.calcola(listOf(levigliani, foceDiValli, stazzema, levigliani))
        fun arrivoA(tappa: Punto) = giro.punti.indexOfFirst { it.punto.distanzaDa(tappa) < 100 }
        assertTrue(arrivoA(foceDiValli) in 1 until arrivoA(stazzema))
        assertTrue(giro.punti.first().punto.distanzaDa(levigliani) < 50)
        assertTrue(giro.punti.last().punto.distanzaDa(levigliani) < 50)
    }

    @Test
    fun `invertendo i punti la strada e la stessa`() {
        val pania = listOf(levigliani, stazzema, foceDiValli)
        for (tappe in listOf(listOf(levigliani, foceDiValli), listOf(stazzema, fornovolasco), pania)) {
            val su = motore.calcola(Itinerario(tappe))
            val giu = motore.calcola(Itinerario(tappe).inverti())
            assertEquals(su.distanzaM, giu.distanzaM, 1.0)
            assertStessaStrada(su.punti, giu.punti)
        }
    }

    @Test
    fun `il ritorno per la stessa strada e quello che troverebbe il motore`() {
        val andata = Itinerario(listOf(levigliani, stazzema, foceDiValli))
        val tutto = motore.calcola(andata.conRitorno())
        val cercato = motore.calcola(andata.conRitorno().passaggi)
        assertEquals(2 * motore.calcola(andata).distanzaM, tutto.distanzaM, 0.0)
        assertEquals(cercato.distanzaM, tutto.distanzaM, 1.0)
        assertEquals(cercato.salitaM, tutto.salitaM, 5.0)
        assertStessaStrada(cercato.punti, tutto.punti)
        assertEquals(cercato.metriPerGrado.keys, tutto.metriPerGrado.keys)
        for ((grado, metri) in cercato.metriPerGrado) assertEquals(metri, tutto.metriPerGrado.getValue(grado), 5.0)
    }

    @Test
    fun `al ritorno si puo passare da un'altra parte`() {
        val andata = Itinerario(listOf(levigliani, foceDiValli))
        val rifugio = Punto(44.03047, 10.30376)
        val giro = motore.calcola(andata.conRitorno().aggiungi(rifugio))
        val salita = motore.calcola(andata)
        // Fino alla meta non cambia niente.
        assertStessaStrada(salita.punti, giro.punti.filter { it.distanzaM <= salita.distanzaM })
        assertTrue(giro.punti.filter { it.distanzaM > salita.distanzaM }.any { it.punto.distanzaDa(rifugio) < 50 })
        assertTrue(giro.punti.last().punto.distanzaDa(levigliani) < 50)
        assertTrue(giro.chiuso)
        assertFalse(salita.chiuso)
    }

    /** Ogni punto di una linea sta sull'altra, a meno degli arrotondamenti. */
    private fun assertStessaStrada(una: List<PuntoPercorso>, altra: List<PuntoPercorso>) {
        for ((linea, confronto) in listOf(una to altra, altra to una)) {
            val tratti = confronto.zipWithNext { a, b -> Tratto(a.punto, b.punto) }
            for (p in linea) assertTrue("${p.punto}", tratti.minOf { it.piuVicino(p.punto).lontanoM } < 1)
        }
    }

    @Test
    fun `di partenza evita i tratti oltre T2 anche se allunga`() {
        val tappe = listOf(fornovolasco, foceDiValli)
        val normale = motore.calcola(tappe)
        val alpinistico = motore.calcola(tappe, DifficoltaSac.T6)
        assertEquals(normale, motore.calcola(tappe, DifficoltaSac.T2))
        assertTrue(normale.distanzaM > alpinistico.distanzaM + 1000)
        assertEquals(Grado.T2, normale.grado)
        assertEquals(Impegno.DIFFICILE, alpinistico.grado?.impegno)
    }

    @Test
    fun `non passa mai dalle ferrate`() {
        // Tra questi due punti la via più corta, 1,2 km, è la ferrata vicino a Fornovolasco.
        val sotto = Punto(44.0341, 10.3620)
        val sopra = Punto(44.0399, 10.3597)
        val ferrata = Punto(44.03796, 10.36041)
        for (difficolta in listOf(DifficoltaSac.T2, DifficoltaSac.T6)) {
            val percorso = motore.calcola(listOf(sotto, sopra), difficolta)
            assertTrue(percorso.punti.none { it.punto.distanzaDa(ferrata) < 10 })
        }
        // Con T6 si può girare intorno: più di 6 km invece di 1,2.
        assertTrue(motore.calcola(listOf(sotto, sopra), DifficoltaSac.T6).distanzaM > 5000)
    }

    @Test
    fun `misura i tratti senza difficolta indicata`() {
        val percorso = motore.calcola(listOf(stazzema, foceDiValli))
        // Quanti ne conta anche BRouter, sommando i tratti.
        assertEquals(1806.0, percorso.ignoti.sumOf { it.lungoM }, 1.0)
        assertTrue(percorso.ignoti.sumOf { it.lungoM } < percorso.distanzaM)
    }

    @Test
    fun `i pezzi vanno dalla partenza all'arrivo, uno di seguito all'altro`() {
        for (tappe in listOf(listOf(stazzema, foceDiValli), listOf(levigliani, levigliani.copy(latitudine = 44.0235)))) {
            val percorso = motore.calcola(tappe)
            assertEquals(0.0, percorso.pezzi.first().daM, 0.0)
            assertEquals(percorso.punti.last().distanzaM, percorso.pezzi.last().aM, 0.0)
            for ((prima, dopo) in percorso.pezzi.zipWithNext()) {
                assertEquals(prima.aM, dopo.daM, 0.0)
                assertTrue(prima.copy(daM = dopo.daM, aM = dopo.aM) != dopo)
            }
        }
    }

    @Test
    fun `dice dove la difficolta non e indicata`() {
        val percorso = motore.calcola(listOf(stazzema, foceDiValli))
        fun List<PuntoPercorso>.passaDa(luogo: Punto) = any { it.punto.distanzaDa(luogo) < 10 }
        // La mulattiera sotto Stazzema non ce l'ha, il sentiero che sale a Foce di Valli sì.
        val mulattiera = Punto(44.00022, 10.30772)
        val salita = Punto(44.02582, 10.31667)
        assertTrue(percorso.punti.passaDa(mulattiera) && percorso.punti.passaDa(salita))
        assertTrue(percorso.ignoti.any { percorso.puntiDi(it).passaDa(mulattiera) })
        assertFalse(percorso.ignoti.any { percorso.puntiDi(it).passaDa(salita) })
    }

    @Test
    fun `tornando dalla stessa strada i pezzi senza difficolta restano separati`() {
        val giro = motore.calcola(listOf(stazzema, foceDiValli, stazzema))
        val ignoti = giro.ignoti.map(giro::puntiDi)
        for (pezzo in ignoti) {
            // Punti uno dopo l'altro: altrimenti la linea salterebbe dall'andata al ritorno.
            val inizio = giro.punti.indexOf(pezzo.first())
            assertEquals(giro.punti.subList(inizio, inizio + pezzo.size), pezzo)
        }
        val (andata, ritorno) = ignoti.partition { it.last().distanzaM <= giro.distanzaM / 2 }
        fun metri(pezzi: List<List<PuntoPercorso>>) = pezzi.sumOf { it.last().distanzaM - it.first().distanzaM }
        assertTrue(metri(andata) > 0)
        assertEquals(metri(andata), metri(ritorno), 5.0)
    }

    @Test
    fun `dice se con questa difficolta non ci si arriva`() {
        val pania = Punto(44.0343, 10.3216)
        fallisce(MotivoFallimento.NESSUN_COLLEGAMENTO) {
            motore.calcola(listOf(levigliani, pania), DifficoltaSac.T1)
        }
    }

    @Test
    fun `dice se mancano i dati della zona`() {
        val vuota = MotorePercorsi(cartella.newFolder("vuota"), File(cartella.root, "regole"))
        fallisce(MotivoFallimento.DATI_MANCANTI) { vuota.calcola(listOf(levigliani, foceDiValli)) }
    }

    @Test
    fun `dice quanto resta fuori dai sentieri`() {
        val vicine = listOf(levigliani, foceDiValli)
        assertTrue(motore.calcola(vicine).distanzaDalleTappe(vicine) < 50)
        // Un punto a est di Fornovolasco, a circa 300 m dal sentiero più vicino ammesso.
        val lontane = listOf(foceDiValli, fornovolasco)
        assertTrue(motore.calcola(lontane).distanzaDalleTappe(lontane) > 250)
    }

    @Test
    fun `se annullato non calcola`() {
        fallisce(MotivoFallimento.ALTRO) {
            motore.calcola(listOf(levigliani, foceDiValli), annullato = { true })
        }
    }

    private fun fallisce(motivo: MotivoFallimento, calcolo: () -> Unit) {
        try {
            calcolo()
        } catch (e: PercorsoNonTrovato) {
            assertEquals(e.message, motivo, e.motivo)
            return
        }
        fail("Doveva fallire con $motivo")
    }
}
