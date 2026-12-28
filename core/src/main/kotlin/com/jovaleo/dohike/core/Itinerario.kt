package com.jovaleo.dohike.core

/**
 * I punti toccati sulla mappa, da percorrere nell'ordine in cui sono stati toccati.
 *
 * Il primo è la partenza e l'ultimo l'arrivo: ogni nuovo punto prosegue il giro
 * e quello che era l'arrivo diventa un punto intermedio.
 */
data class Itinerario(val tappe: List<Punto> = emptyList()) {

    val completo: Boolean get() = tappe.size >= 2

    fun aggiungi(punto: Punto) = Itinerario(tappe + punto)

    /** Mette altrove il punto numero [quale], contando da zero. L'ordine non cambia. */
    fun sposta(quale: Int, dove: Punto) = Itinerario(tappe.mapIndexed { i, tappa -> if (i == quale) dove else tappa })

    /** Come si è arrivati a questi punti, aggiungendone uno alla volta. */
    val passi: List<Itinerario> get() = tappe.indices.map { Itinerario(tappe.take(it + 1)) }
}
