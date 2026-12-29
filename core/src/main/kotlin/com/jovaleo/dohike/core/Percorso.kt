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
    /** Com'è, un pezzo dopo l'altro dalla partenza all'arrivo. */
    val pezzi: List<PezzoPercorso>,
) {
    /** I pezzi di sentiero di cui non si sa la difficoltà, che quindi può superare il limite. */
    val ignoti: List<PezzoPercorso> = pezzi.filter { it.grado == Grado.IGNOTO }

    /** I pezzi che per il CAI sono da esperti: anche questi possono superare il limite. */
    val perEsperti: List<PezzoPercorso> =
        pezzi.filter { it.cai != null && it.grado.impegno == Impegno.DIFFICILE }

    /** I pezzi che per il CAI sono da tutti o da escursionisti: di solito restano entro il limite. */
    val entroIlLimite: List<PezzoPercorso> =
        pezzi.filter { it.cai != null && it.grado.impegno != Impegno.DIFFICILE }

    /** Il grado più alto che si conosce, o nulla se non se ne conosce nessuno. */
    val grado: Grado? = pezzi.map { it.grado }.filter { it.impegno <= Impegno.DIFFICILE }.maxOrNull()

    /** Quanti metri ci sono di ogni grado, dal più facile in poi. */
    val metriPerGrado: Map<Grado, Double>
        get() = pezzi.groupBy { it.grado }.mapValues { (_, uguali) -> uguali.sumOf { it.lungoM } }.toSortedMap()

    /** Le linee da disegnare dove la difficoltà può superare il limite. */
    val oltreIlLimite: List<List<PuntoPercorso>>
        get() = (ignoti + perEsperti).map(::puntiDi).filter { it.size > 1 }

    /** I punti di un pezzo, dal primo all'ultimo. */
    fun puntiDi(pezzo: PezzoPercorso): List<PuntoPercorso> = punti.filter { it.distanzaM in pezzo.daM..pezzo.aM }

    /**
     * I pezzi come si disegnano nel profilo, dove conta solo il grado.
     *
     * @param minimoM quelli più corti non si vedrebbero: prendono il grado del più lungo tra i due accanto
     */
    fun fasce(minimoM: Double): List<PezzoPercorso> {
        var fasce = pezzi.map { PezzoPercorso(it.daM, it.aM, it.grado) }.uniti()
        while (fasce.size > 1) {
            val corta = fasce.minBy { it.lungoM }
            if (corta.lungoM >= minimoM) break
            val dove = fasce.indexOf(corta)
            val accanto = listOfNotNull(fasce.getOrNull(dove - 1), fasce.getOrNull(dove + 1)).maxBy { it.lungoM }
            fasce = fasce.map { if (it === corta) it.copy(grado = accanto.grado) else it }.uniti()
        }
        return fasce
    }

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

    /** Vero se finisce più o meno dove comincia: il ritorno c'è già. */
    val chiuso: Boolean get() = punti.first().punto.distanzaDa(punti.last().punto) <= CHIUSO_M

    /** La stessa strada, dall'arrivo alla partenza. */
    fun inverti(): Percorso {
        val fine = punti.last().distanzaM
        return copy(
            punti = punti.reversed().map { it.copy(distanzaM = fine - it.distanzaM) },
            salitaM = discesaM,
            discesaM = salitaM,
            pezzi = pezzi.reversed().map { it.copy(daM = fine - it.aM, aM = fine - it.daM) },
        )
    }

    /** Fino all'arrivo e poi di nuovo alla partenza, per la stessa strada. */
    fun conRitorno(): Percorso {
        val fine = punti.last().distanzaM
        val indietro = inverti()
        return Percorso(
            punti = punti + indietro.punti.drop(1).map { it.copy(distanzaM = fine + it.distanzaM) },
            distanzaM = 2 * distanzaM,
            salitaM = salitaM + discesaM,
            discesaM = salitaM + discesaM,
            pezzi = (pezzi + indietro.pezzi.map { it.copy(daM = fine + it.daM, aM = fine + it.aM) }).uniti(),
        )
    }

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

    private companion object {
        /** Toccando la partenza per chiudere un giro il dito non è preciso. */
        const val CHIUSO_M = 100.0
    }
}
