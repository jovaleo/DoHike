package com.jovaleo.dohike.core

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Dove si era a una certa ora, in millisecondi dal 1970. */
data class PuntoTraccia(val punto: Punto, val quotaM: Double?, val ora: Long)

/**
 * Una foto scattata durante l'uscita.
 *
 * @property indirizzo dove la tiene Android: la foto sta nella galleria, non qui
 */
data class Foto(val punto: Punto, val indirizzo: String, val ora: Long)

/** La strada fatta davvero, registrata con il GPS, e le foto scattate. */
data class Traccia(val punti: List<PuntoTraccia> = emptyList(), val foto: List<Foto> = emptyList()) {

    val distanzaM: Double by lazy { punti.zipWithNext { a, b -> a.punto.distanzaDa(b.punto) }.sum() }

    val salitaM: Double by lazy { dislivelli.first }
    val discesaM: Double by lazy { dislivelli.second }

    /** Dalla partenza all'arrivo, soste comprese. */
    val durata: Duration
        get() = if (punti.isEmpty()) Duration.ZERO else (punti.last().ora - punti.first().ora).milliseconds

    /** Il tempo passato a camminare, senza le soste. */
    val inCammino: Duration by lazy {
        punti.zipWithNext { a, b ->
            val millisecondi = b.ora - a.ora
            val velocita = a.punto.distanzaDa(b.punto) / maxOf(millisecondi / 1000.0, 1.0)
            if (millisecondi <= SOSTA_MS || velocita >= PASSO_MINIMO) millisecondi else 0
        }.sum().milliseconds
    }

    private val dislivelli: Pair<Double, Double> by lazy { dislivelli(punti.mapNotNull { it.quotaM }) }

    private companion object {
        const val SOSTA_MS = 60_000L

        /** In metri al secondo: più piano di così, per più di un minuto, è una sosta. */
        const val PASSO_MINIMO = 0.2
    }
}

private const val SOGLIA_M = 8.0

/**
 * Salita e discesa, in metri. La quota del GPS balla di qualche metro: si sommano solo i tratti
 * tra una cima e un fondo lontani almeno quanto la soglia.
 */
internal fun dislivelli(quote: List<Double>): Pair<Double, Double> {
    var salita = 0.0
    var discesa = 0.0
    var minima = quote.firstOrNull() ?: 0.0
    var massima = minima
    var saliva: Boolean? = null
    for (quota in quote) {
        minima = minOf(minima, quota)
        massima = maxOf(massima, quota)
        if (saliva != false && massima - quota >= SOGLIA_M) {
            // Si era arrivati in cima e ora si scende.
            if (saliva == true) salita += massima - minima
            saliva = false
            minima = quota
        } else if (saliva != true && quota - minima >= SOGLIA_M) {
            if (saliva == false) discesa += massima - minima
            saliva = true
            massima = quota
        }
    }
    if (saliva == true) salita += massima - minima
    if (saliva == false) discesa += massima - minima
    return salita to discesa
}

/** Sceglie quali posizioni del GPS tenere: da fermi il segnale vaga e allungherebbe la strada. */
object FiltroGps {
    private const val PRECISIONE_MINIMA_M = 35f
    private const val PASSO_M = 6.0

    /** In metri al secondo: a piedi non si va più veloci, quindi è un errore del GPS. */
    private const val VELOCITA_MASSIMA = 8.0

    fun daTenere(ultimo: PuntoTraccia?, nuovo: PuntoTraccia, precisioneM: Float): Boolean {
        if (precisioneM > PRECISIONE_MINIMA_M) return false
        if (ultimo == null) return true
        val secondi = (nuovo.ora - ultimo.ora) / 1000.0
        if (secondi <= 0) return false
        val metri = ultimo.punto.distanzaDa(nuovo.punto)
        return metri >= maxOf(PASSO_M, precisioneM * 0.6) && metri / secondi <= VELOCITA_MASSIMA
    }
}
