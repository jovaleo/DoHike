package com.jovaleo.dohike.core

/**
 * I punti toccati sulla mappa, da percorrere nell'ordine in cui sono stati toccati.
 *
 * Il primo è la partenza e l'ultimo l'arrivo: ogni nuovo punto prosegue il giro
 * e quello che era l'arrivo diventa un punto intermedio. Con il ritorno si finisce di nuovo
 * alla partenza, e i punti nuovi dicono da dove si torna.
 *
 * @property andata i punti dalla partenza alla meta
 * @property ritorno i punti in mezzo tra la meta e la partenza, dove si torna; nullo se non si torna
 */
data class Itinerario(val andata: List<Punto> = emptyList(), val ritorno: List<Punto>? = null) {

    val completo: Boolean get() = andata.size >= 2

    /** Vero se tornando si ripassa dai punti dell'andata, e quindi dalla stessa strada. */
    val stessaStrada: Boolean get() = ritorno != null && ritorno == inMezzo.reversed()

    /** Tutti i punti da cui si passa, uno dopo l'altro. */
    val passaggi: List<Punto> get() = if (ritorno == null) andata else andata + ritorno + andata.first()

    /** I punti numerati sulla mappa. Quelli da cui si ripassa tornando per la stessa strada hanno già il loro numero. */
    val tappe: List<Punto> get() = if (stessaStrada) andata + andata.first() else passaggi

    /** Il punto messo per ultimo: con il ritorno non è quello dove si arriva. */
    val ultimo: Punto? get() = ritorno?.takeIf { !stessaStrada }?.lastOrNull() ?: andata.lastOrNull()

    private val inMezzo: List<Punto> get() = andata.drop(1).dropLast(1)

    /** Se si torna per la stessa strada, il primo punto nuovo la cambia: da lì in poi vale lui. */
    fun aggiungi(punto: Punto) = when {
        ritorno == null -> Itinerario(andata + punto)
        stessaStrada -> Itinerario(andata, listOf(punto))
        else -> Itinerario(andata, ritorno + punto)
    }

    /**
     * Mette altrove il punto numero [quale] di [tappe], contando da zero. L'ordine non cambia.
     * Con il ritorno partenza e arrivo sono lo stesso punto, e si spostano insieme.
     */
    fun sposta(quale: Int, dove: Punto): Itinerario {
        val qui = if (ritorno != null && quale == tappe.lastIndex) 0 else quale
        val nuova = andata.mapIndexed { i, tappa -> if (i == qui) dove else tappa }
        return when {
            ritorno == null -> Itinerario(nuova)
            stessaStrada -> Itinerario(nuova).conRitorno()
            else -> Itinerario(nuova, ritorno.mapIndexed { i, tappa -> if (andata.size + i == qui) dove else tappa })
        }
    }

    /** Dall'arrivo alla partenza. Con il ritorno si parte sempre da lì, ma si fa il giro nell'altro verso. */
    fun inverti(): Itinerario =
        if (ritorno == null) Itinerario(andata.reversed())
        else Itinerario(listOf(andata.first()) + ritorno.reversed() + andata.last(), inMezzo.reversed())

    /** Aggiunge il ritorno alla partenza, per la stessa strada. */
    fun conRitorno() = Itinerario(andata, inMezzo.reversed())

    fun senzaRitorno() = Itinerario(andata)

    /** Come si è arrivati a questi punti, un cambiamento alla volta. */
    val passi: List<Itinerario>
        get() = buildList {
            andata.indices.forEach { add(Itinerario(andata.take(it + 1))) }
            if (ritorno == null) return@buildList
            add(Itinerario(andata).conRitorno())
            if (!stessaStrada) ritorno.indices.forEach { add(Itinerario(andata, ritorno.take(it + 1))) }
            // Un giro invertito può tornare dritto alla partenza, senza punti in mezzo.
            if (last() != this@Itinerario) add(this@Itinerario)
        }
}
