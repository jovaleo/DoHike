package com.jovaleo.dohike.core

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection

/**
 * Legge un file da internet e, se la rete cade, si ricollega e continua da dove era.
 * Serve per i file grandi, che altrimenti andrebbero ricominciati da capo.
 *
 * @param continua si chiede prima di ogni nuovo tentativo: falso se intanto si è annullato
 */
class FlussoConRipresa(
    private val indirizzo: String,
    private val tentativi: Int = 10,
    private val attesaMs: Long = 3_000,
    private val continua: () -> Boolean = { true },
) : InputStream() {

    private var collegamento: HttpURLConnection? = null
    private var flusso: InputStream? = null

    /** Quanti byte sono in tutto: negativo finché non si comincia a leggere, o se il server non lo dice. */
    var totale = -1L
        private set

    /** Quanti byte sono arrivati finora. */
    var letti = 0L
        private set

    /** Di quando è il file sul server, in millisecondi: zero finché non si comincia a leggere, o se il server non lo dice. */
    var modificato = 0L
        private set

    override fun read(): Int {
        val uno = ByteArray(1)
        return if (read(uno, 0, 1) < 0) -1 else uno[0].toInt() and 0xff
    }

    override fun read(pezzo: ByteArray, inizio: Int, quanti: Int): Int {
        if (quanti == 0) return 0
        var falliti = 0
        while (true) {
            try {
                val arrivati = (flusso ?: collega()).read(pezzo, inizio, quanti)
                if (arrivati < 0 && letti < totale) throw IOException("Collegamento chiuso a $letti di $totale")
                if (arrivati > 0) letti += arrivati
                return arrivati
            } catch (e: Rifiutato) {
                throw e
            } catch (e: IOException) {
                close()
                if (++falliti >= tentativi || !continua()) throw e
                Thread.sleep(attesaMs)
            }
        }
    }

    private fun collega(): InputStream {
        val nuovo = collegamento(indirizzo)
        collegamento = nuovo
        if (letti > 0) nuovo.setRequestProperty("Range", "bytes=$letti-")

        val risposta = nuovo.responseCode
        val attesa = if (letti > 0) HttpURLConnection.HTTP_PARTIAL else HttpURLConnection.HTTP_OK
        if (risposta != attesa) {
            val dettaglio = "Il server risponde $risposta"
            // Un errore del server può passare; un file che non c'è o non riprende, no.
            throw if (risposta >= 500) IOException(dettaglio) else Rifiutato(dettaglio)
        }
        val lunghezza = nuovo.contentLengthLong
        if (letti == 0L) {
            totale = lunghezza
            modificato = nuovo.lastModified
        } else if (lunghezza >= 0 && letti + lunghezza != totale) {
            throw Rifiutato("Il file sul server è cambiato")
        }
        return nuovo.inputStream.also { flusso = it }
    }

    override fun close() {
        collegamento?.disconnect()
        collegamento = null
        flusso = null
    }

    private class Rifiutato(dettaglio: String) : IOException(dettaglio)
}
