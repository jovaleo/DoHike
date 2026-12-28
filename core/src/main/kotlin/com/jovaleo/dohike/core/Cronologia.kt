package com.jovaleo.dohike.core

/** Ricorda i cambiamenti di una cosa, per annullarli e rimetterli uno alla volta. */
class Cronologia<T : Any>(iniziale: T) {

    private val prima = ArrayDeque<T>()
    private val dopo = ArrayDeque<T>()

    var attuale: T = iniziale
        private set

    val puoAnnullare: Boolean get() = prima.isNotEmpty()
    val puoRipetere: Boolean get() = dopo.isNotEmpty()

    /** Un cambiamento nuovo: quelli annullati non si possono più rimettere. */
    fun cambia(nuovo: T) {
        if (nuovo == attuale) return
        prima.addLast(attuale)
        if (prima.size > MASSIMO) prima.removeFirst()
        dopo.clear()
        attuale = nuovo
    }

    fun annulla() {
        val vecchio = prima.removeLastOrNull() ?: return
        dopo.addLast(attuale)
        attuale = vecchio
    }

    fun ripeti() {
        val nuovo = dopo.removeLastOrNull() ?: return
        prima.addLast(attuale)
        attuale = nuovo
    }

    private companion object {
        const val MASSIMO = 200
    }
}
