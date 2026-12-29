package com.jovaleo.dohike.core

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Un pezzo di linea dritta sulla mappa. */
data class LineaDritta(val inizioX: Double, val inizioY: Double, val fineX: Double, val fineY: Double) {

    companion object {
        /**
         * La linea per scrivere dritto un testo corto che sta su una curva: passa per il suo mezzo e ne segue la
         * direzione. Sullo schermo va sempre da sinistra a destra, altrimenti il testo sarebbe capovolto.
         *
         * @param inizioX e [inizioY] dove comincia la curva
         * @param giro di quanto è girata la mappa, in radianti
         */
        fun lungo(
            inizioX: Double,
            inizioY: Double,
            mezzoX: Double,
            mezzoY: Double,
            lunga: Double,
            giro: Double = 0.0,
        ): LineaDritta {
            var versoX = mezzoX - inizioX
            var versoY = mezzoY - inizioY
            if (hypot(versoX, versoY) < 1) {
                // Una curva che torna su sé stessa non ha una direzione: si scrive in orizzontale.
                versoX = cos(giro)
                versoY = -sin(giro)
            } else if (versoX * cos(giro) - versoY * sin(giro) < 0) {
                versoX = -versoX
                versoY = -versoY
            }
            val passo = lunga / 2 / hypot(versoX, versoY)
            return LineaDritta(
                mezzoX - versoX * passo,
                mezzoY - versoY * passo,
                mezzoX + versoX * passo,
                mezzoY + versoY * passo,
            )
        }
    }
}
