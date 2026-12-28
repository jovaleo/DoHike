package com.jovaleo.dohike.core

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Un punto sulla mappa, in gradi. */
data class Punto(val latitudine: Double, val longitudine: Double) {

    /** Distanza in linea d'aria, in metri. */
    fun distanzaDa(altro: Punto): Double {
        val lat1 = Math.toRadians(latitudine)
        val lat2 = Math.toRadians(altro.latitudine)
        val differenzaLon = Math.toRadians(altro.longitudine - longitudine)
        val h = sin((lat2 - lat1) / 2).pow(2) + cos(lat1) * cos(lat2) * sin(differenzaLon / 2).pow(2)
        return 2 * RAGGIO_TERRA_M * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    private companion object {
        const val RAGGIO_TERRA_M = 6_371_000.0
    }
}
