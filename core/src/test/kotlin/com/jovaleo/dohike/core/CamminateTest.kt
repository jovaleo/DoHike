package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Camminate intere con un GPS che sbaglia come quello vero: ogni 2 secondi una posizione, con un errore
 * che va alla deriva piano. Si controlla che i numeri mostrati siano vicini a quelli veri.
 *
 * I percorsi di montagna sono veri, intorno alla Pania della Croce: hanno tornanti, salite ripide e
 * tratti fatti due volte, che nei sentieri inventati non ci sono.
 */
class CamminateTest {

    @get:Rule
    val cartella = TemporaryFolder()

    @Test
    fun `in piano la salita resta piccola`() {
        val salite = giri { cammina(it, sentiero(it, 8000) { 100 + 5 * sin(it * 20) }, APERTO) }.map { it.traccia.salitaM }
        // Le ondulazioni vere sono una trentina di metri; prima della correzione ne uscivano duecento.
        assertTrue("$salite", salite.average() < 60 && salite.all { it < 120 })
    }

    @Test
    fun `strada, salita e tempo sono vicini a quelli veri`() {
        val esiti = giri { cammina(it, traversata, APERTO) }
        controlla("strada", esiti.map { it.traccia.distanzaM / it.sentiero.lungo }, 0.95..1.05)
        controlla("salita", esiti.map { it.traccia.salitaM / it.sentiero.salita }, 0.85..1.05)
        controlla("tempo", esiti.map { it.traccia.inCammino.inWholeSeconds / it.camminati }, 0.95..1.05)
    }

    @Test
    fun `nel bosco i numeri peggiorano ma restano sensati`() {
        val esiti = giri { cammina(it, traversata, BOSCO) }
        controlla("strada", esiti.map { it.traccia.distanzaM / it.sentiero.lungo }, 0.95..1.15)
        controlla("salita", esiti.map { it.traccia.salitaM / it.sentiero.salita }, 0.8..1.1)
        controlla("tempo", esiti.map { it.traccia.inCammino.inWholeSeconds / it.camminati }, 0.95..1.08)
    }

    @Test
    fun `seguendo un percorso la salita e quella del percorso anche nel bosco`() {
        val esiti = giri { cammina(it, traversata, BOSCO, segue = true) }
        controlla("salita", esiti.map { it.traccia.salitaM / it.sentiero.salita }, 0.95..1.05)
        assertEquals("falsi allarmi", 0, esiti.sumOf { it.allarmi })
    }

    @Test
    fun `in un'andata e ritorno sa sempre quanto manca`() {
        val errori = giri { cammina(it, andataRitorno, BOSCO, segue = true).errori.map(::abs) }.flatten().sorted()
        val esiti = listOf(errori[errori.size / 2], errori[errori.size * 98 / 100], errori.last())
        assertTrue("$esiti", esiti[0] < 30 && esiti[1] < 90 && esiti[2] < 300)
    }

    @Test
    fun `sa da che parte si va, anche facendo il percorso al contrario e nel bosco`() {
        for (alContrario in listOf(false, true)) {
            val giusto = if (alContrario) Verso.PARTENZA else Verso.ARRIVO
            val versi = giri { cammina(it, tornanti, BOSCO, segue = true, alContrario = alContrario).versi }.flatten()
            // Comprese le soste, e il primo minuto quando ancora non lo si può sapere.
            val quanti = versi.count { it == giusto }.toDouble() / versi.size
            assertTrue("$giusto: $quanti", quanti > 0.97)
        }
    }

    @Test
    fun `una lunga sosta non aggiunge strada`() {
        val esiti = giri { caso ->
            val corto = sentiero(caso, 1000) { 500.0 }
            val senza = cammina(Random(1), corto, BOSCO, soste = emptyMap()).traccia.distanzaM
            cammina(Random(1), corto, BOSCO, soste = mapOf(500 to 3600)).traccia.distanzaM - senza
        }
        assertTrue("$esiti", esiti.average() < 150)
    }

    // Percorsi

    private val motore by lazy {
        val zone = File(javaClass.getResource("/zone/E10_N40.rd5")!!.toURI()).parentFile
        MotorePercorsi(zone, File(cartella.root, "regole"))
    }
    private val foceDiValli = Punto(44.0335, 10.3085)

    /** 11 km con 1200 metri di salita, da Fornovolasco. */
    private val traversata by lazy { sentiero(motore.calcola(listOf(Punto(44.0260, 10.3690), foceDiValli))) }

    private val levigliani = Punto(44.0230, 10.2870)

    /** Da Levigliani e ritorno: 9 km con 650 metri di salita. */
    private val andataRitorno by lazy { sentiero(motore.calcola(listOf(levigliani, foceDiValli, levigliani))) }

    /** Da Levigliani senza tornare: salendo, tanti pezzi del sentiero passano vicini uno all'altro. */
    private val tornanti by lazy { sentiero(motore.calcola(listOf(levigliani, foceDiValli))) }

    // Simulazione

    private class Sentiero(val punti: List<Punto>, val quote: List<Double>) {
        val metri = punti.zipWithNext { a, b -> a.distanzaDa(b) }.runningFold(0.0) { somma, tratto -> somma + tratto }
        val lungo = metri.last()
        val salita = dislivelli(quote).first
        val percorso = Percorso(
            punti.indices.map { PuntoPercorso(punti[it], metri[it], quote[it]) }, lungo, salita, 0.0, emptyList(),
        )

        /** La velocità in ogni punto, in metri al secondo: dipende dalla pendenza dei 50 metri intorno. */
        val passi = punti.indices.map { i ->
            val a = (i downTo 0).firstOrNull { metri[i] - metri[it] >= 50 } ?: 0
            val b = (i..punti.lastIndex).firstOrNull { metri[it] - metri[i] >= 50 } ?: punti.lastIndex
            val tratto = metri[b] - metri[a]
            val dislivello = quote[b] - quote[a]
            val tempo = StimaTempi().calcola(tratto / 1000, maxOf(dislivello, 0.0), maxOf(-dislivello, 0.0))
            tratto / tempo.inWholeMilliseconds * 1000
        }
    }

    private class Segnale(val largo: Double, val alto: Double, val velocita: Double, val precisione: Float)

    private class Esito(
        val sentiero: Sentiero,
        val traccia: Traccia,
        val camminati: Double,
        val allarmi: Int,
        val errori: List<Double>,
        val versi: List<Verso?>,
    )

    /** L'errore non è a caso ogni volta: va alla deriva, e il telefono lo smussa. */
    private class Deriva(private val caso: Random, private val errore: Double, private val memoria: Double) {
        private var vera = caso.nextGaussian() * errore
        private var smussata = vera
        fun avanti(): Double {
            val resta = exp(-PASSO_S / memoria)
            vera = vera * resta + caso.nextGaussian() * errore * sqrt(1 - resta * resta)
            smussata += (vera - smussata) * (1 - exp(-PASSO_S / 6.0))
            return smussata
        }
    }

    private fun sentiero(percorso: Percorso) =
        Sentiero(percorso.punti.map { it.punto }, percorso.punti.map { it.quotaM!! })

    /** Un sentiero che curva a caso; la quota dipende dalla parte di strada fatta. */
    private fun sentiero(caso: Random, metri: Int, quota: (Double) -> Double): Sentiero {
        var est = 0.0
        var nord = 0.0
        var verso = 0.5
        var curva = 0.0
        val punti = List(metri / 10 + 1) {
            punto(est, nord).also {
                curva = curva * 0.8 + caso.nextGaussian() * 0.12
                verso += curva + if (abs(verso - 0.5) > 1.6) (0.5 - verso) * 0.1 else 0.0
                est += 10 * sin(verso)
                nord += 10 * cos(verso)
            }
        }
        return Sentiero(punti, punti.indices.map { quota(it * 10.0 / metri) })
    }

    private fun punto(est: Double, nord: Double) =
        Punto(44.0 + nord / METRI_PER_GRADO, 10.3 + est / (METRI_PER_GRADO * cos(Math.toRadians(44.0))))

    /**
     * @param segue se sulla mappa c'è il percorso
     * @param alContrario se quello sulla mappa va nell'altro verso
     * @param soste a quanti metri ci si ferma, e per quanti secondi
     */
    private fun cammina(
        caso: Random,
        sentiero: Sentiero,
        segnale: Segnale,
        segue: Boolean = false,
        alContrario: Boolean = false,
        soste: Map<Int, Int> = mapOf(1000 to 90, 2500 to 300, 4000 to 120, 5000 to 2400, 7000 to 240),
    ): Esito {
        val est = Deriva(caso, segnale.largo, 60.0)
        val nord = Deriva(caso, segnale.largo, 60.0)
        val alto = Deriva(caso, segnale.alto, 150.0)
        val velocitaEst = Deriva(caso, segnale.velocita, 8.0)
        val velocitaNord = Deriva(caso, segnale.velocita, 8.0)
        val filtro = FiltroGps()
        val altimetro = Altimetro()
        val guardia = GuardiaPercorso(sentiero.punti)
        val percorso = if (alContrario) sentiero.percorso.inverti() else sentiero.percorso
        val avanzamento = Avanzamento(percorso)
        val punti = ArrayList<PuntoTraccia>()
        val errori = ArrayList<Double>()
        val versi = ArrayList<Verso?>()
        var allarmi = 0
        var secondi = 0.0
        var camminati = 0.0
        var metri = 0.0
        var i = 1
        val daFare = soste.toSortedMap()
        var sosta = 0.0
        while (metri < sentiero.lungo) {
            secondi += PASSO_S
            var velocita = 0.0
            if (sosta > 0) {
                sosta -= PASSO_S
            } else {
                velocita = sentiero.passi[i]
                metri += velocita * PASSO_S
                camminati += PASSO_S
                if (daFare.isNotEmpty() && metri > daFare.firstKey()) sosta = daFare.remove(daFare.firstKey())!!.toDouble()
            }
            while (i < sentiero.punti.lastIndex && sentiero.metri[i] < metri) i++
            val parte = ((metri - sentiero.metri[i - 1]) / (sentiero.metri[i] - sentiero.metri[i - 1])).coerceAtMost(1.0)
            val a = sentiero.punti[i - 1]
            val b = sentiero.punti[i]
            val qui = Punto(
                a.latitudine + (b.latitudine - a.latitudine) * parte + nord.avanti() / METRI_PER_GRADO,
                a.longitudine + (b.longitudine - a.longitudine) * parte +
                    est.avanti() / (METRI_PER_GRADO * cos(Math.toRadians(44.0))),
            )
            val quota = sentiero.quote[i - 1] + (sentiero.quote[i] - sentiero.quote[i - 1]) * parte
            val letta = hypot(velocita + velocitaEst.avanti(), velocitaNord.avanti()).toFloat()

            var sulPercorso: Double? = null
            if (segue) {
                if (guardia.controlla(qui, segnale.precisione) == GuardiaPercorso.Avviso.USCITO) allarmi++
                val situazione = avanzamento.aggiorna(PuntoTraccia(qui, null, (secondi * 1000).toLong()), segnale.precisione, letta)
                errori += situazione.manca.metri - (sentiero.lungo - metri)
                versi += situazione.verso
                if (situazione.lontanoM <= 25) sulPercorso = percorso.quotaA(situazione.fattiM)
            }
            val nuovo = PuntoTraccia(
                qui,
                altimetro.aggiorna(quota + 47 + alto.avanti(), segnale.alto, sulPercorso),
                (secondi * 1000).toLong(),
            )
            if (filtro.daTenere(punti.lastOrNull(), nuovo, segnale.precisione, letta)) punti += nuovo
        }
        return Esito(sentiero, Traccia(punti), camminati, allarmi, errori, versi)
    }

    /** Lo stesso giro con errori diversi, sempre gli stessi a ogni prova. */
    private fun <T> giri(giro: (Random) -> T): List<T> =
        (1..6).toList().parallelStream().map { giro(Random(it.toLong())) }.toList()

    private fun controlla(che: String, rapporti: List<Double>, tra: ClosedFloatingPointRange<Double>) =
        assertTrue("$che: ${rapporti.map { "%.2f".format(it) }}", rapporti.average() in tra)

    private companion object {
        const val PASSO_S = 2.0
        const val METRI_PER_GRADO = 111_195.0
        val APERTO = Segnale(largo = 3.0, alto = 5.0, velocita = 0.15, precisione = 5f)
        val BOSCO = Segnale(largo = 7.0, alto = 9.0, velocita = 0.3, precisione = 11f)
    }
}
