package com.jovaleo.dohike.core

/*
 * I colori della mappa online, cambiati perché ci si distinguano bene i nomi, i sentieri e le linee dell'app.
 * Un'immagine è l'elenco dei suoi punti in ARGB, che vengono sostituiti.
 */

/** Il colore degli itinerari segnati: abbastanza chiaro da lasciar vedere il rosso del CAI, che ci passa sopra. */
const val ROSSO_ITINERARI = 0xFFEB6464.toInt()

/** Quanta luce in più hanno le ombre della mappa di base. */
private const val LUCE_BASE = 0.6f

/** Quanto resta dei colori della mappa di base. */
private const val COLORE_BASE = 0.7f

/** Sotto questa differenza tra i tre colori un punto è quasi grigio. */
private const val QUASI_GRIGIO = 20

/**
 * Rende la mappa di base più chiara e meno colorata, così risaltano i sentieri e il percorso.
 *
 * Schiarisce i toni di mezzo, come le ombre dei versanti, e lascia fermi i due estremi: il nero dei
 * nomi resta nero e si legge meglio, e il verde chiaro del bosco non diventa bianco come un prato.
 * Il viola dei confini di stato, quasi quello del percorso, diventa grigio.
 */
fun schiarisciBase(punti: IntArray) = cambia(punti) { rosso, verde, blu ->
    val luce = 0.213f * rosso + 0.715f * verde + 0.072f * blu
    val nuova = luce + LUCE_BASE * luce * (255 - luce) / 255
    val resta = if (tinta(rosso, verde, blu) in 245f..335f) 0f else COLORE_BASE
    fun chiaro(colore: Int) = (nuova + (colore - luce) * resta).toInt().coerceIn(0, 255)
    rgb(chiaro(rosso), chiaro(verde), chiaro(blu))
}

/**
 * Cambia i colori delle immagini di Waymarked Trails: gli itinerari di ogni tipo diventano rosso chiaro.
 *
 * Là ogni tipo ha il suo colore, e quello dei sentieri locali è quasi il viola del percorso: sulla mappa si
 * confondevano. Così viola è solo il percorso, e blu solo la strada fatta.
 *
 * Non cambiano i sentieri del CAI, rosso pieno, che da vicino passano sopra gli itinerari e con il tratto
 * dicono la difficoltà. E nemmeno i colori dei cartellini, che ripetono i segnavia.
 */
fun coloraSentieri(punti: IntArray) = cambia(punti) { rosso, verde, blu ->
    val forte = maxOf(rosso, verde, blu)
    val debole = minOf(rosso, verde, blu)
    if (forte - debole < QUASI_GRIGIO || !diItinerario(tinta(rosso, verde, blu), forte, debole)) {
        rgb(rosso, verde, blu)
    } else {
        // Nelle linee il più debole dei tre non supera 60 e il più forte non scende sotto 170: fuori di lì il
        // colore è mescolato con il bianco o con il nero, come sui bordi, e quella parte resta.
        val bianco = maxOf(0, debole - 60) / 195f
        val luce = minOf(1f, forte / 170f)
        fun mescola(colore: Int) = ((colore + (255 - colore) * bianco) * luce).toInt()
        rgb(
            mescola(ROSSO_ITINERARI shr 16 and 0xFF),
            mescola(ROSSO_ITINERARI shr 8 and 0xFF),
            mescola(ROSSO_ITINERARI and 0xFF),
        )
    }
}

/** Vero per i colori delle linee: i cartellini hanno un blu e un giallo appena diversi, che qui restano fuori. */
private fun diItinerario(tinta: Float, forte: Int, debole: Int) = when {
    // Regionali: arancione.
    tinta > 15 && tinta < 52 -> true
    // Nazionali e locali: blu e viola.
    tinta > 231.6f && tinta < 350 -> true
    // Internazionali: un rosso più scuro di quello del CAI.
    tinta <= 4 || tinta >= 356 -> forte <= 195 && forte - debole >= 0.7f * forte
    else -> false
}

/** Il posto di un colore nell'arcobaleno, in gradi: 0 il rosso, 60 il giallo, 120 il verde, 240 il blu, 300 il magenta. */
private fun tinta(rosso: Int, verde: Int, blu: Int): Float {
    val forte = maxOf(rosso, verde, blu)
    val differenza = (forte - minOf(rosso, verde, blu)).toFloat()
    val gradi = when {
        differenza == 0f -> 0f
        forte == rosso -> 60 * (verde - blu) / differenza
        forte == verde -> 120 + 60 * (blu - rosso) / differenza
        else -> 240 + 60 * (rosso - verde) / differenza
    }
    return if (gradi < 0) gradi + 360 else gradi
}

/** Cambia il colore di ogni punto, tranne dove l'immagine è vuota. La trasparenza resta com'è. */
private inline fun cambia(punti: IntArray, nuovo: (rosso: Int, verde: Int, blu: Int) -> Int) {
    for (i in punti.indices) {
        val punto = punti[i]
        if (punto == 0) continue
        punti[i] = (punto and (0xFF shl 24)) or nuovo(punto shr 16 and 0xFF, punto shr 8 and 0xFF, punto and 0xFF)
    }
}

private fun rgb(rosso: Int, verde: Int, blu: Int) = (rosso shl 16) or (verde shl 8) or blu
