package com.jovaleo.dohike.core

import java.io.IOException

enum class TipoImpianto { FUNIVIA, OVOVIA, SEGGIOVIA }

/**
 * Un impianto a fune che porta persone. Il nome è vuoto se OpenStreetMap non lo dice.
 *
 * @param punti dalla stazione bassa a quella alta
 * @param versoCerto falso se è quasi in piano, o se le fonti non sono d'accordo su quale stazione è la più alta
 */
data class Impianto(
    val tipo: TipoImpianto,
    val nome: String,
    val punti: List<Punto>,
    val versoCerto: Boolean = true,
) {

    private val sud = punti.minOf { it.latitudine }
    private val nord = punti.maxOf { it.latitudine }
    private val ovest = punti.minOf { it.longitudine }
    private val est = punti.maxOf { it.longitudine }

    /** Falso solo se è di sicuro fuori dal riquadro. */
    fun puoToccare(sud: Double, ovest: Double, nord: Double, est: Double): Boolean =
        this.nord >= sud && this.sud <= nord && this.est >= ovest && this.ovest <= est
}

/** Gli impianti d'Italia e dei dintorni, dentro l'app: si vedono anche senza rete. Vedi `strumenti/impianti`. */
object Impianti {

    fun leggi(): List<Impianto> {
        val file = Impianti::class.java.getResourceAsStream("/impianti/impianti.txt")
            ?: throw IOException("Manca l'elenco degli impianti")
        return file.bufferedReader().useLines { righe -> righe.map(::impianto).toList() }
    }

    /** Tipo, nome e punti, separati da tabulazioni. In fondo c'è «?» se non è certo da che parte sale. */
    private fun impianto(riga: String): Impianto {
        val parti = riga.split('\t')
        val (tipo, nome, punti) = parti
        return Impianto(
            TipoImpianto.valueOf(tipo.uppercase()),
            nome,
            punti.split(' ').map { Punto(it.substringBefore(',').toDouble(), it.substringAfter(',').toDouble()) },
            versoCerto = parti.last() != "?",
        )
    }
}
