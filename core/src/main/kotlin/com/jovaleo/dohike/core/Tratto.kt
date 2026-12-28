package com.jovaleo.dohike.core

import kotlin.math.cos
import kotlin.math.hypot

/** Un pezzo dritto di percorso. */
internal class Tratto(private val a: Punto, private val b: Punto) {

    /** @property parte dove si trova il punto più vicino: 0 all'inizio del tratto, 1 alla fine */
    class Vicino(val lontanoM: Double, val parte: Double)

    /** Su distanze così piccole la terra si può considerare piatta, centrata sulla posizione. */
    fun piuVicino(p: Punto): Vicino {
        val perLongitudine = METRI_PER_GRADO * cos(Math.toRadians(p.latitudine))
        val ax = (a.longitudine - p.longitudine) * perLongitudine
        val ay = (a.latitudine - p.latitudine) * METRI_PER_GRADO
        val dx = (b.longitudine - a.longitudine) * perLongitudine
        val dy = (b.latitudine - a.latitudine) * METRI_PER_GRADO
        val lunghezza2 = dx * dx + dy * dy
        val t = if (lunghezza2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / lunghezza2).coerceIn(0.0, 1.0)
        return Vicino(hypot(ax + t * dx, ay + t * dy), t)
    }

    private companion object {
        const val METRI_PER_GRADO = 111_195.0
    }
}
