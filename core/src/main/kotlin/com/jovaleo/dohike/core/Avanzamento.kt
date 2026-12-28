package com.jovaleo.dohike.core

import kotlin.math.abs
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
 * Un anello passa due volte dalla partenza, e un'andata e ritorno due volte da ogni punto: per non
 * confondersi si sceglie il passaggio che continua da dove si era.
 */
class Avanzamento(private val percorso: Percorso) {

    private val tratti = percorso.punti.map { it.punto }.zipWithNext { a, b -> Tratto(a, b) }
    private var fattiM = 0.0
    private var cominciato = false

    fun aggiorna(qui: Punto): Situazione {
        val distanze = tratti.map { it.piuVicino(qui) }
        val minima = distanze.minOfOrNull { it.lontanoM } ?: percorso.punti.first().punto.distanzaDa(qui)
        val possibili = distanze.withIndex().filter { (_, vicino) -> vicino.lontanoM <= minima + INCERTEZZA_M }
        val scelto = possibili.map { (i, vicino) ->
            val da = percorso.punti[i].distanzaM
            da + (percorso.punti[i + 1].distanzaM - da) * vicino.parte
        }.minByOrNull { posto ->
            // Tornare indietro è possibile, ma tra due passaggi vicini è più probabile andare avanti.
            if (posto >= fattiM) posto - fattiM else 3 * abs(posto - fattiM)
        }
        val situazione = situazione(minima, scelto ?: 0.0)
        // Lontano dal percorso il punto più vicino salta di qua e di là: si tiene quello di prima.
        if (situazione.sulPercorso) {
            cominciato = true
            if (scelto != null) fattiM = scelto
        }
        return situazione.copy(cominciato = cominciato)
    }

    private fun situazione(lontanoM: Double, fatti: Double): Situazione {
        val manca = (percorso.punti.last().distanzaM - fatti).coerceAtLeast(0.0)
        val quote = percorso.punti.filter { it.distanzaM >= fatti }.mapNotNull { it.quotaM }
        val (salita, discesa) = dislivelli(quote)
        val tempo = StimaTempi().calcola(manca / 1000, salita, discesa)
        return Situazione(lontanoM, fatti, manca, salita, tempo, cominciato)
    }

    private companion object {
        /** Passaggi lontani quasi uguale si possono confondere, per l'errore del GPS. */
        const val INCERTEZZA_M = 20.0
    }
}
