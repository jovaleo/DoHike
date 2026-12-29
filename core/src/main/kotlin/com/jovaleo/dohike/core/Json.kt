package com.jovaleo.dohike.core

import java.io.IOException

/** Legge le risposte in JSON dei servizi in rete. Android ha già un lettore, ma `core` si prova senza Android. */
internal class Json private constructor(private val testo: String) {

    private var qui = 0

    private fun valore(): Any? {
        saltaSpazi()
        return when (testo.getOrNull(qui)) {
            '{' -> oggetto()
            '[' -> elenco()
            '"' -> scritta()
            't' -> parola("true", true)
            'f' -> parola("false", false)
            'n' -> parola("null", null)
            else -> numero()
        }
    }

    private fun oggetto() = buildMap {
        finoA('}') {
            saltaSpazi()
            val nome = scritta()
            saltaSpazi()
            prendi(':')
            put(nome, valore())
        }
    }

    private fun elenco() = buildList { finoA(']') { add(valore()) } }

    /** Le voci tra una parentesi e l'altra, separate da virgole. */
    private fun finoA(chiusa: Char, voce: () -> Unit) {
        qui++
        saltaSpazi()
        if (testo.getOrNull(qui) == chiusa) {
            qui++
            return
        }
        while (true) {
            voce()
            saltaSpazi()
            if (testo.getOrNull(qui) != ',') break
            qui++
        }
        prendi(chiusa)
    }

    private fun scritta(): String {
        prendi('"')
        return buildString {
            while (true) {
                when (val c = prossimo()) {
                    '"' -> break
                    '\\' -> append(speciale())
                    else -> append(c)
                }
            }
        }
    }

    private fun speciale(): Char = when (val c = prossimo()) {
        'b' -> '\b'
        'f' -> '\u000C'
        'n' -> '\n'
        'r' -> '\r'
        't' -> '\t'
        'u' -> {
            val codice = testo.substring(qui, minOf(qui + 4, testo.length)).toIntOrNull(16) ?: sbagliato()
            qui += 4
            codice.toChar()
        }
        else -> c
    }

    private fun numero(): Double {
        val inizio = qui
        while (testo.getOrNull(qui)?.let { it.isDigit() || it in "+-.eE" } == true) qui++
        return testo.substring(inizio, qui).toDoubleOrNull() ?: sbagliato()
    }

    private fun <T> parola(parola: String, valore: T): T {
        if (!testo.startsWith(parola, qui)) sbagliato()
        qui += parola.length
        return valore
    }

    private fun saltaSpazi() {
        while (testo.getOrNull(qui)?.isWhitespace() == true) qui++
    }

    private fun prossimo(): Char = testo.getOrNull(qui++) ?: sbagliato()

    private fun prendi(atteso: Char) {
        if (prossimo() != atteso) sbagliato()
    }

    private fun sbagliato(): Nothing = throw IOException("JSON non leggibile dopo $qui lettere")

    companion object {
        /** Gli oggetti diventano Map, gli elenchi List, i numeri Double. */
        fun leggi(testo: String): Any? {
            val lettore = Json(testo)
            val valore = lettore.valore()
            lettore.saltaSpazi()
            if (lettore.qui < testo.length) lettore.sbagliato()
            return valore
        }
    }
}
