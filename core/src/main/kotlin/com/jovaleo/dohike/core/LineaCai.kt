package com.jovaleo.dohike.core

/** Un sentiero del CAI, con il numero e il grado, e le linee spezzate dove passa. */
internal class LineaCai(val nome: String, val grado: Grado, linee: List<List<Punto>>) {

    private val tratti = linee.flatMap { it.zipWithNext(::Tratto) }
    private val latitudini = linee.flatten().map { it.latitudine }.intorno()
    private val longitudini = linee.flatten().map { it.longitudine }.intorno()

    fun passaDa(luogo: Punto): Boolean =
        // Quasi tutti i sentieri sono altrove: a questi non si misura la distanza.
        luogo.latitudine in latitudini && luogo.longitudine in longitudini &&
            tratti.any { it.piuVicino(luogo).lontanoM <= VICINO_M }

    private fun List<Double>.intorno() = if (isEmpty()) 1.0..0.0 else min() - MARGINE..max() + MARGINE

    private companion object {
        /** Waymarked Trails semplifica le linee, che si scostano dal sentiero vero fino a 30 metri. */
        const val VICINO_M = 30.0

        /** In gradi: più di 30 metri. */
        const val MARGINE = 0.001
    }
}

/** Sotto questa lunghezza di solito il sentiero incrocia il percorso e basta. */
private const val INSIEME_M = 100.0

/**
 * Dà il grado del CAI ai pezzi di sentiero che non ne hanno uno, dove il percorso segue un sentiero del CAI.
 *
 * Se ne segue più d'uno vale il grado più basso: il CAI dà a tutto il sentiero quello del suo punto più difficile, quindi
 * un pezzo che fa parte di un sentiero E non è mai più difficile di così.
 */
internal fun Percorso.conGradiCai(sentieri: List<LineaCai>): Percorso {
    val tratti = punti.zipWithNext()
    val pezzoDi = tratti.map { (a, b) ->
        val mezzo = (a.distanzaM + b.distanzaM) / 2
        pezzi.firstOrNull { mezzo <= it.aM } ?: pezzi.last()
    }
    fun metri(insieme: IntRange) = punti[insieme.last + 1].distanzaM - punti[insieme.first].distanzaM

    val seguiti = sentieri.flatMap { sentiero ->
        val vicini = punti.map { sentiero.passaDa(it.punto) }
        val insieme = tratti.mapIndexed { i, (a, b) ->
            pezzoDi[i].segnato && vicini[i] && vicini[i + 1] && sentiero.passaDa(aMeta(a.punto, b.punto))
        }
        doveVero(insieme).filter { metri(it) >= INSIEME_M }.map { sentiero to it }
    }
    val trovati = arrayOfNulls<LineaCai>(tratti.size)
    // A pari grado si dice il sentiero che si segue più a lungo.
    for ((sentiero, dove) in seguiti.sortedWith(compareBy({ it.first.grado }, { -metri(it.second) }))) {
        for (i in dove) if (trovati[i] == null) trovati[i] = sentiero
    }

    val nuovi = tratti.mapIndexed { i, (a, b) ->
        val pezzo = pezzoDi[i].copy(daM = a.distanzaM, aM = b.distanzaM)
        if (pezzo.senzaGradoSuo) pezzo.copy(grado = trovati[i]?.grado ?: Grado.IGNOTO, cai = trovati[i]?.nome) else pezzo
    }
    return copy(pezzi = nuovi.uniti())
}

/** Gli intervalli in cui i valori sono tutti veri. */
private fun doveVero(valori: List<Boolean>): List<IntRange> {
    val inizi = valori.indices.filter { valori[it] && (it == 0 || !valori[it - 1]) }
    val fini = valori.indices.filter { valori[it] && (it == valori.lastIndex || !valori[it + 1]) }
    return inizi.zip(fini) { inizio, fine -> inizio..fine }
}

private fun aMeta(a: Punto, b: Punto) =
    Punto((a.latitudine + b.latitudine) / 2, (a.longitudine + b.longitudine) / 2)
