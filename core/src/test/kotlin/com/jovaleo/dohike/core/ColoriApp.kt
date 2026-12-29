package com.jovaleo.dohike.core

import java.io.File
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/** I colori delle linee che l'app disegna sulla mappa, letti da dove li prende l'app. */
internal object ColoriApp {

    private val colori = File("../app/src/main/res/values/colori.xml").readText()

    val percorso = colore("percorso")
    val stradaFatta = colore("blu_posizione")

    private fun colore(nome: String): Int {
        val trovato = requireNotNull(Regex("""<color name="$nome">#([0-9A-F]{6})</color>""").find(colori)) { "Manca $nome" }
        return (0xFF000000 or trovato.groupValues[1].toLong(16)).toInt()
    }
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
