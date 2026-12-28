package com.jovaleo.dohike.core

import kotlin.time.Duration

/**
 * A che punto si è: quanto manca all'arrivo, o quanto si è lontani se non si è sul percorso.
 *
 * @property fattiM dove si è lungo il percorso, in metri dalla partenza
 * @property cominciato vero dopo che sul percorso ci si è saliti almeno una volta
 */
data class Situazione(
    val lontanoM: Double,
    val fattiM: Double,
    val mancaM: Double,
    val mancaSalitaM: Double,
    val mancaTempo: Duration,
    val cominciato: Boolean,
) {
    val sulPercorso: Boolean get() = lontanoM <= VICINO_M
    val arrivato: Boolean get() = sulPercorso && mancaM <= VICINO_M

    private companion object {
        const val VICINO_M = 50.0
    }
}

/**
 * Segue chi cammina lungo il percorso.
 *
 * Un anello passa due volte dalla partenza, e un'andata e ritorno due volte da ogni punto. Dalla
 * posizione sola non si capisce quale delle due sia, quindi si tengono aperte tutte le ipotesi: andare
 * avanti non costa nulla, tornare indietro o saltare un pezzo sì. Vale quella che finora costa meno.
 */
class Avanzamento(private val percorso: Percorso) {

    /** Dove si potrebbe essere lungo il percorso, e quanta strada strana si deve supporre per crederci. */
    private class Ipotesi(val posto: Double, val costo: Double)

    private val tratti = percorso.punti.map { it.punto }.zipWithNext { a, b -> Tratto(a, b) }
    private var ipotesi: List<Ipotesi> = emptyList()

    /** Dove si era quando si sono confrontate le ipotesi l'ultima volta. */
    private var ultimo: Punto? = null

    fun aggiorna(qui: Punto): Situazione {
        val distanze = tratti.map { it.piuVicino(qui) }
        val minima = distanze.minOfOrNull { it.lontanoM } ?: percorso.punti.first().punto.distanzaDa(qui)
        val passo = ultimo?.distanzaDa(qui)
        val nuove = passaggi(distanze, minima + INCERTEZZA_M).map { i ->
            val da = percorso.punti[i].distanzaM
            val posto = da + (percorso.punti[i + 1].distanzaM - da) * distanze[i].parte
            // All'inizio è più probabile il primo passaggio, ma ci si può anche salire a metà.
            Ipotesi(
                posto,
                if (passo == null) posto * PESO_INIZIALE
                else ipotesi.minOf { it.costo + costo(posto - it.posto, passo) },
            )
        }
        val scelta = nuove.minByOrNull { it.costo }
        val situazione = situazione(minima, scelta?.posto ?: 0.0)
        // Lontano dal percorso il punto più vicino salta di qua e di là: si tengono le ipotesi di prima.
        // Lo stesso da fermi, quando si muove solo l'errore del GPS.
        if (situazione.sulPercorso && scelta != null && (passo == null || passo >= PASSO_M)) {
            ipotesi = nuove.map { Ipotesi(it.posto, it.costo - scelta.costo) }
            ultimo = qui
        }
        return situazione.copy(cominciato = ultimo != null)
    }

    /** Quanto è strano aver fatto [avanti] metri di percorso spostandosi di [passo] metri. */
    private fun costo(avanti: Double, passo: Double): Double =
        if (avanti < 0) -3 * avanti else (avanti - 1.5 * passo).coerceAtLeast(0.0)

    /**
     * I tratti in cui il percorso passa di qui, entro la distanza data: quelli che hanno davanti chi
     * cammina, e gli spigoli, dove il punto più vicino è la fine di un tratto e l'inizio del seguente.
     */
    private fun passaggi(distanze: List<Tratto.Vicino>, entroM: Double): List<Int> = distanze.indices.filter { i ->
        val parte = distanze[i].parte
        distanze[i].lontanoM <= entroM && when (parte) {
            0.0 -> i == 0 || distanze[i - 1].parte == 1.0
            1.0 -> i == distanze.lastIndex
            else -> true
        }
    }

    private fun situazione(lontanoM: Double, fatti: Double): Situazione {
        val manca = (percorso.punti.last().distanzaM - fatti).coerceAtLeast(0.0)
        val quote = percorso.punti.filter { it.distanzaM >= fatti }.mapNotNull { it.quotaM }
        val (salita, discesa) = dislivelli(quote)
        val tempo = StimaTempi().calcola(manca / 1000, salita, discesa)
        return Situazione(lontanoM, fatti, manca, salita, tempo, cominciato = false)
    }

    private companion object {
        /** Passaggi lontani quasi uguale si possono confondere, per l'errore del GPS. */
        const val INCERTEZZA_M = 20.0
        const val PASSO_M = 15.0
        const val PESO_INIZIALE = 0.1
    }
}
