package com.jovaleo.dohike.core

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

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

    /**
     * Il tempo passato a camminare, senza le soste.
     *
     * Su una salita ripida si va piano quasi come da fermi, quindi non basta guardare la velocità: se
     * tra due punti è passato molto più tempo di quello che serve su quella pendenza, in mezzo c'è
     * stata una sosta, e si conta solo il tempo che serve.
     */
    val inCammino: Duration by lazy {
        punti.zipWithNext { a, b ->
            val passato = (b.ora - a.ora).milliseconds
            val dislivello = (b.quotaM ?: 0.0) - (a.quotaM ?: b.quotaM ?: 0.0)
            val serve = StimaTempi().calcola(
                a.punto.distanzaDa(b.punto) / 1000,
                salitaM = dislivello.coerceAtLeast(0.0),
                discesaM = (-dislivello).coerceAtLeast(0.0),
            )
            if (passato <= maxOf(PAUSA, serve * PASSO_LENTO)) passato else serve
        }.fold(Duration.ZERO, Duration::plus)
    }

    private val dislivelli: Pair<Double, Double> by lazy { dislivelli(punti.mapNotNull { it.quotaM }) }

    private companion object {
        /** Fermarsi per meno di così a riprendere fiato fa parte del cammino. */
        val PAUSA = 1.minutes

        /** Quante volte più del tempo previsto si può metterci restando in cammino. */
        const val PASSO_LENTO = 2.5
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
