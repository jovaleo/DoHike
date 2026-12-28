package com.jovaleo.dohike.core

/**
 * Controlla se chi cammina è ancora sul percorso.
 *
 * Comincia ad avvisare solo dopo che ci si è saliti: per arrivare alla partenza si può passare ovunque.
 */
class GuardiaPercorso(private val percorso: List<Punto>) {

    enum class Avviso { USCITO, RIENTRATO }

    private enum class Stato { NON_ANCORA_ARRIVATO, SUL_PERCORSO, FUORI }

    private val tratti = percorso.zipWithNext { a, b -> Tratto(a, b) }
    private var stato = Stato.NON_ANCORA_ARRIVATO
    private var lontanoDiFila = 0

    /** Risponde che cosa dire a chi cammina con la nuova posizione, o nulla se non è cambiato niente. */
    fun controlla(posizione: Punto, precisioneM: Float): Avviso? {
        val distanza = distanza(posizione)
        if (distanza <= VICINO_M) {
            lontanoDiFila = 0
            val prima = stato
            stato = Stato.SUL_PERCORSO
            return if (prima == Stato.FUORI) Avviso.RIENTRATO else null
        }
        // Una posizione sola può essere un errore del GPS: ne servono tre di fila.
        lontanoDiFila = if (distanza > LONTANO_M + precisioneM) lontanoDiFila + 1 else 0
        if (stato == Stato.SUL_PERCORSO && lontanoDiFila >= CONFERME) {
            stato = Stato.FUORI
            return Avviso.USCITO
        }
        return null
    }

    /** Quanto si è lontani dal percorso, in metri. */
    fun distanza(posizione: Punto): Double =
        tratti.minOfOrNull { it.piuVicino(posizione).lontanoM } ?: percorso[0].distanzaDa(posizione)

    private companion object {
        const val VICINO_M = 30.0
        const val LONTANO_M = 50.0
        const val CONFERME = 3
    }
}
