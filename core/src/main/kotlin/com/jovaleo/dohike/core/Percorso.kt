package com.jovaleo.dohike.core

import kotlin.time.Duration

/** Un punto del percorso: quanta strada c'è dalla partenza e a che quota si è, se si conosce. */
data class PuntoPercorso(val punto: Punto, val distanzaM: Double, val quotaM: Double?)

/** Un percorso calcolato lungo i sentieri. */
data class Percorso(
    val punti: List<PuntoPercorso>,
    val distanzaM: Double,
    val salitaM: Double,
    val discesaM: Double,
    /** Quanti metri sono su sentieri di cui OpenStreetMap non indica la difficoltà. */
    val senzaDifficoltaM: Double,
    /** Il grado più alto tra quelli indicati lungo il percorso, o nulla se non ce n'è nessuno. */
    val difficolta: DifficoltaSac?,
) {
    /** Falso se le quote non si conoscono, come in certi file GPX: allora il tempo vale solo in piano. */
    val conQuote: Boolean get() = punti.count { it.quotaM != null } >= 2

    /** Tempo di cammino, senza le soste. */
    val tempo: Duration = StimaTempi().calcola(distanzaM / 1000, salitaM, discesaM)

    /**
     * Quanto è lontana dal percorso la tappa più lontana, in metri.
     * Se si tocca dove non passano sentieri, il percorso si ferma al più vicino.
     */
    fun distanzaDalleTappe(tappe: List<Punto>): Double =
        tappe.maxOf { tappa -> punti.minOf { it.punto.distanzaDa(tappa) } }
}
