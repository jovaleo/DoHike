package com.jovaleo.dohike.core

import kotlin.math.hypot

/** Una tappa vista dal dito: di quanto è più a destra e più in basso, in dp dello schermo. */
data class Scarto(val destra: Double, val sotto: Double)

/**
 * La tappa che si sta premendo, contando da zero, o nulla se sotto il dito non ce n'è.
 *
 * Vale sia il punto sia il tondo con il numero, che sta di lato: a destra, o a sinistra per l'arrivo.
 * Così, se partenza e arrivo coincidono, si sceglie quale prendere.
 *
 * @param centro dal punto al centro del tondo, in orizzontale e in verticale
 * @param raggio quanto lontano può essere il dito
 */
fun tappaToccata(tappe: List<Scarto>, centro: Double, raggio: Double): Int? {
    fun distanza(i: Int): Double {
        val (destra, sotto) = tappe[i]
        val diLato = if (i > 0 && i == tappe.lastIndex) -centro else centro
        return minOf(hypot(destra, sotto), hypot(destra + diLato, sotto + centro))
    }
    // A parità vince l'ultima, che è disegnata sopra alle altre.
    return tappe.indices.reversed().minByOrNull(::distanza)?.takeIf { distanza(it) <= raggio }
}
