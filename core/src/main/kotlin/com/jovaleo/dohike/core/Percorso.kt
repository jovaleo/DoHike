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
    /** I pezzi su sentieri di cui OpenStreetMap non indica la difficoltà: di ognuno i punti, dal primo all'ultimo. */
    val senzaDifficolta: List<List<PuntoPercorso>>,
    /** Il grado più alto tra quelli indicati lungo il percorso, o nulla se non ce n'è nessuno. */
    val difficolta: DifficoltaSac?,
) {
    /** Quanti metri sono su sentieri di cui OpenStreetMap non indica la difficoltà. */
    val senzaDifficoltaM: Double get() = senzaDifficolta.sumOf { it.last().distanzaM - it.first().distanzaM }

    /** Falso se le quote non si conoscono, come in certi file GPX: allora il tempo vale solo in piano. */
    val conQuote: Boolean get() = punti.count { it.quotaM != null } >= 2

    /** La quota a tanti metri dalla partenza, se si conosce. */
    fun quotaA(metri: Double): Double? {
        val dopo = punti.indexOfFirst { it.distanzaM >= metri }.let { if (it < 0) punti.lastIndex else it }
        val b = punti[dopo]
        val a = punti[maxOf(dopo - 1, 0)]
        val tratto = b.distanzaM - a.distanzaM
        if (a.quotaM == null || b.quotaM == null || tratto <= 0) return b.quotaM
        return a.quotaM + (b.quotaM - a.quotaM) * ((metri - a.distanzaM) / tratto).coerceIn(0.0, 1.0)
    }

    /** Tempo di cammino, senza le soste. */
    val tempo: Duration = StimaTempi().calcola(distanzaM / 1000, salitaM, discesaM)

    /**
     * Quanto è lontana dal percorso la tappa più lontana, in metri.
     * Se si tocca dove non passano sentieri, il percorso si ferma al più vicino.
     */
    fun distanzaDalleTappe(tappe: List<Punto>): Double =
        tappe.maxOf { tappa -> punti.minOf { it.punto.distanzaDa(tappa) } }
}
