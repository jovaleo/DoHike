package com.jovaleo.dohike.core

import kotlin.math.hypot

/** Un punto di una linea sullo schermo, con la direzione che la linea ha lì: [versoX] e [versoY] fanno insieme 1. */
data class PuntoLinea(val x: Double, val y: Double, val versoX: Double, val versoY: Double)

/**
 * La linea di un impianto sullo schermo, e dove metterci sopra i segni e le frecce.
 *
 * @param punti x e y, a partire dalla stazione bassa
 * @param dp quanto è lungo un dp nella stessa misura dei punti
 */
class LineaImpianto(private val punti: List<Pair<Double, Double>>, private val dp: Double) {

    private val tratti = punti.zipWithNext().filter { (a, b) -> a != b }
    private val lunghezza = tratti.sumOf { (a, b) -> lungo(a, b) }

    /** Quanto distano dalla stazione bassa: un segno in mezzo, di più se da vicino la linea è molto lunga. */
    private val segni: List<Double> = (lunghezza / (OGNI * dp)).toInt().coerceAtLeast(1).let { quanti ->
        List(quanti) { lunghezza * (it + 0.5) / quanti }
    }

    /** Dove mettere il segno che dice che impianto è. */
    fun segni(): List<PuntoLinea> = segni.mapNotNull(::a)

    /**
     * Dove mettere le frecce: una dopo ogni segno, a metà di quello che resta fino al segno dopo o alla stazione alta.
     * Nessuna se tra il segno e la stazione non c'è posto.
     */
    fun frecce(): List<PuntoLinea> {
        val mezzoSegno = SEGNO / 2 * dp
        if (lunghezza - segni.last() - mezzoSegno < POSTO_FRECCIA * dp) return emptyList()
        val dopo = segni.drop(1).map { it - mezzoSegno } + lunghezza
        return segni.zip(dopo) { segno, fine -> (segno + mezzoSegno + fine) / 2 }.mapNotNull(::a)
    }

    private fun a(distanza: Double): PuntoLinea? {
        var resto = distanza
        for ((a, b) in tratti) {
            val lungo = lungo(a, b)
            if (resto <= lungo || b == punti.last()) {
                val versoX = (b.first - a.first) / lungo
                val versoY = (b.second - a.second) / lungo
                return PuntoLinea(a.first + versoX * resto, a.second + versoY * resto, versoX, versoY)
            }
            resto -= lungo
        }
        return null
    }

    private fun lungo(a: Pair<Double, Double>, b: Pair<Double, Double>) = hypot(b.first - a.first, b.second - a.second)

    companion object {
        /** Quanto è lunga una freccia, in dp. */
        const val FRECCIA = 12.0

        /** Quanto è largo un segno, in dp. */
        private const val SEGNO = 22.0

        /** Con un po' di spazio prima e dopo. */
        private const val POSTO_FRECCIA = FRECCIA + 6

        /** Un segno ogni tanti dp. */
        private const val OGNI = 300
    }
}
