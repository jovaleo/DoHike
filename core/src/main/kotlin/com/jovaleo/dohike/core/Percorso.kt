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

    /**
     * Dove stanno le tappe lungo il percorso, in metri dalla partenza.
     *
     * La prima è all'inizio e l'ultima alla fine. Dove la strada passa due volte dallo stesso posto vale il
     * passaggio che rispetta l'ordine delle tappe: tra tutti i modi di metterle in fila si prende quello che
     * le lascia più vicine al percorso.
     */
    fun metriDelleTappe(tappe: List<Punto>): List<Double> {
        if (tappe.isEmpty()) return emptyList()
        val fine = punti.last().distanzaM
        val tratti = punti.zipWithNext { a, b -> Tratto(a.punto, b.punto) }
        if (tappe.size <= 2 || tratti.isEmpty()) return tappe.indices.map { if (it == 0) 0.0 else fine }

        val vicini = tappe.subList(1, tappe.lastIndex).map { tappa -> tratti.map { it.piuVicino(tappa) } }
        // Per ogni tappa e ogni tratto: il tratto migliore fin lì, e quanto costa la fila che ci arriva.
        var costi = DoubleArray(tratti.size)
        val migliori = vicini.map { distanze ->
            val nuovi = DoubleArray(tratti.size)
            val scelti = IntArray(tratti.size)
            for (i in tratti.indices) {
                val qui = costi[i] + distanze[i].lontanoM
                val meglioPrima = i > 0 && nuovi[i - 1] <= qui
                nuovi[i] = if (meglioPrima) nuovi[i - 1] else qui
                scelti[i] = if (meglioPrima) scelti[i - 1] else i
            }
            costi = nuovi
            scelti
        }
        val quali = IntArray(vicini.size)
        var entro = tratti.lastIndex
        for (k in vicini.indices.reversed()) {
            entro = migliori[k][entro]
            quali[k] = entro
        }
        var ultimo = 0.0
        val inMezzo = vicini.mapIndexed { k, distanze ->
            val da = punti[quali[k]].distanzaM
            val posto = da + (punti[quali[k] + 1].distanzaM - da) * distanze[quali[k]].parte
            // Due tappe sullo stesso tratto dritto: la seconda non può venire prima.
            ultimo = maxOf(ultimo, posto)
            ultimo
        }
        return listOf(0.0) + inMezzo + fine
    }
}
