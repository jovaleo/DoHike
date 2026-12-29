package com.jovaleo.dohike.core

import java.awt.Color
import java.io.File
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/** I colori dell'app con il tema chiaro o con quello scuro, letti da dove li prende l'app. */
internal enum class ColoriApp(vararg cartelle: String) {
    CHIARI("values"),
    SCURI("values", "values-night"),
    ;

    private val valori = cartelle.map(::leggi).reduce { prima, poi -> prima + poi }

    /** Le linee che l'app disegna sulla mappa. */
    val linee get() = listOf(get("percorso"), get("percorso_ignoto"), get("blu_posizione"))

    operator fun get(nome: String): Int {
        val valore = requireNotNull(valori[nome]) { "Manca $nome" }
        if (valore.startsWith("@color/")) return get(valore.removePrefix("@color/"))
        return valore.removePrefix("#").padStart(8, 'F').toLong(16).toInt()
    }

    private fun leggi(cartella: String): Map<String, String> =
        Regex("""<color name="(\w+)">([^<]+)</color>""")
            .findAll(File("../app/src/main/res/$cartella/colori.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2] }
}

/** Che colore si vede mettendone uno, anche un po' trasparente, sopra un altro. */
internal fun sopra(colore: Int, fondo: Int): Int {
    val copre = colore ushr 24
    fun canale(posto: Int) = ((colore shr posto and 0xFF) * copre + (fondo shr posto and 0xFF) * (255 - copre)) / 255
    return Color(canale(16), canale(8), canale(0)).rgb
}

/** Quanto due colori sembrano diversi all'occhio (CIE 1976): sotto 30 due linee si possono scambiare. */
internal fun distanza(uno: Int, altro: Int): Double {
    val a = lab(uno)
    val b = lab(altro)
    return sqrt(a.indices.sumOf { (a[it] - b[it]).pow(2) })
}

/** Quanto si legge una scritta di un colore sull'altro (WCAG): da 1 a 21, sotto 4,5 si fa fatica. */
internal fun contrasto(uno: Int, altro: Int): Double {
    val (chiaro, scuro) = listOf(luminosita(uno), luminosita(altro)).sortedDescending()
    return (chiaro + 0.05) / (scuro + 0.05)
}

private fun luminosita(colore: Int) =
    0.2126 * luce(colore shr 16) + 0.7152 * luce(colore shr 8) + 0.0722 * luce(colore)

private fun luce(canale: Int): Double {
    val c = (canale and 0xFF) / 255.0
    return if (c > 0.04045) ((c + 0.055) / 1.055).pow(2.4) else c / 12.92
}

private fun lab(colore: Int): DoubleArray {
    fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
    val rosso = luce(colore shr 16)
    val verde = luce(colore shr 8)
    val blu = luce(colore)
    val x = f((0.4124 * rosso + 0.3576 * verde + 0.1805 * blu) / 0.95047)
    val y = f(luminosita(colore))
    val z = f((0.0193 * rosso + 0.1192 * verde + 0.9505 * blu) / 1.08883)
    return doubleArrayOf(116 * y - 16, 500 * (x - y), 200 * (y - z))
}
