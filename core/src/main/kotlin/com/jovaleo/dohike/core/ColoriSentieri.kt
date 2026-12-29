package com.jovaleo.dohike.core

private const val TRASPARENZA = 0xFF shl 24

/**
 * Fa diventare rosso ogni colore, e lascia com'erano bianco, nero e grigi.
 *
 * Waymarked Trails dà un colore a ogni tipo di itinerario, e quello dei sentieri locali è quasi il viola
 * del percorso: sulla mappa si confondevano. In rosso disegna già i sentieri del CAI, come fa la mappa
 * salvata. Forma e tratto delle linee, che dicono la difficoltà, non cambiano.
 *
 * Su un'immagine già rossa non cambia nulla: si può ripetere su quelle salvate.
 *
 * @param punti i colori dell'immagine in ARGB, uno per punto, che vengono sostituiti
 * @return falso se era già tutto a posto
 */
fun sentieriRossi(punti: IntArray): Boolean {
    var cambiati = false
    for (i in punti.indices) {
        val punto = punti[i]
        val rosso = punto shr 16 and 0xFF
        val verde = punto shr 8 and 0xFF
        val blu = punto and 0xFF
        // Il più forte e il più debole dei tre bastano: vivacità e luce restano quelle, cambia solo la tinta.
        val forte = maxOf(rosso, verde, blu)
        val debole = minOf(rosso, verde, blu)
        val nuovo = (punto and TRASPARENZA) or (forte shl 16) or (debole shl 8) or debole
        if (nuovo != punto) {
            punti[i] = nuovo
            cambiati = true
        }
    }
    return cambiati
}
