package com.jovaleo.dohike.core

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.ceil
import kotlin.math.tan

/**
 * Il pezzo di mappa che contiene un percorso, per farne un'immagine.
 *
 * Le misure sono in pixel dell'immagine; [sinistra] e [alto] partono dall'angolo della mappa del mondo.
 */
data class Inquadratura(
    val zoom: Int,
    val sinistra: Int,
    val alto: Int,
    val larghezza: Int,
    val altezza: Int,
    /** Il lato dei quadrati di cui è fatta la mappa. */
    val lato: Int,
) {
    /** I quadrati della mappa da disegnare. */
    val colonne: IntRange get() = sinistra.floorDiv(lato)..(sinistra + larghezza - 1).floorDiv(lato)
    val righe: IntRange get() = alto.floorDiv(lato)..(alto + altezza - 1).floorDiv(lato)

    companion object {
        /** I quadrati da scaricare sono al massimo 36 per strato, quanti se ne vedono sfogliando la mappa. */
        const val LATO = 384
        private const val MASSIMA = 1600
        private const val MINIMA = 1200
        private const val BORDO = 140
        private const val ZOOM_MASSIMO = 16

        /** Il più da vicino possibile, con il percorso tutto dentro. */
        fun intorno(punti: List<Punto>): Inquadratura {
            require(punti.isNotEmpty()) { "Serve almeno un punto" }
            val orizzontali = punti.map { (it.longitudine + 180) / 360 }
            val verticali = punti.map { (1 - asinh(tan(Math.toRadians(it.latitudine))) / PI) / 2 }
            val sinistra = orizzontali.min()
            val alto = verticali.min()
            val largo = orizzontali.max() - sinistra
            val lungo = verticali.max() - alto

            fun mondo(zoom: Int) = LATO.toDouble() * (1 shl zoom)
            val zoom = (ZOOM_MASSIMO downTo 1).firstOrNull { maxOf(largo, lungo) * mondo(it) <= MASSIMA - 2 * BORDO } ?: 0

            fun misura(quanto: Double) = (ceil(quanto * mondo(zoom)).toInt() + 2 * BORDO).coerceIn(MINIMA, MASSIMA)
            val larghezza = misura(largo)
            val altezza = misura(lungo)
            return Inquadratura(
                zoom,
                ((sinistra + largo / 2) * mondo(zoom)).toInt() - larghezza / 2,
                ((alto + lungo / 2) * mondo(zoom)).toInt() - altezza / 2,
                larghezza,
                altezza,
                LATO,
            )
        }
    }
}
