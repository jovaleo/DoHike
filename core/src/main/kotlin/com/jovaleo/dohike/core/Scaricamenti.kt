package com.jovaleo.dohike.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/** Quanto pesano, in byte, e di quando sono dei dati: quelli sul telefono o quelli sul server. */
data class Versione(val byte: Long, val data: Instant)

/** I dati sono preparati in un modo più nuovo di quello che l'app sa leggere: prima va aggiornata l'app. */
class DatiTroppoNuovi(dettaglio: String) : IOException(dettaglio)

internal const val PEZZO = 64 * 1024

private const val PARZIALE = ".parziale"

/** @param intero Android di suo può chiedere la risposta compressa, e la dimensione non torna: con vero non lo fa */
internal fun collegamento(indirizzo: String, intero: Boolean = true): HttpURLConnection =
    (URL(indirizzo).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "DoHike (app personale per Android)")
        if (intero) setRequestProperty("Accept-Encoding", "identity")
    }

/** Chiede un testo a un servizio in rete. */
internal fun chiediTesto(indirizzo: String): String {
    val collegamento = collegamento(indirizzo, intero = false)
    try {
        val risposta = collegamento.responseCode
        if (risposta != HttpURLConnection.HTTP_OK) throw IOException("Il server risponde $risposta")
        return collegamento.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
    } finally {
        collegamento.disconnect()
    }
}

/** Chiede al server quanto pesa un file e di quando è, senza scaricarlo. */
internal fun chiediVersione(indirizzo: String): Versione {
    val collegamento = collegamento(indirizzo)
    try {
        collegamento.requestMethod = "HEAD"
        val risposta = collegamento.responseCode
        if (risposta != HttpURLConnection.HTTP_OK) throw IOException("$indirizzo: il server risponde $risposta")
        return Versione(collegamento.contentLengthLong, Instant.ofEpochMilli(collegamento.lastModified))
    } finally {
        collegamento.disconnect()
    }
}

/** Se sul server c'è qualcosa di più nuovo. I file sul telefono hanno la data che avevano sul server: vedi [sostituisci]. */
internal fun Versione.piuNuovaDi(file: File) = data > Instant.ofEpochMilli(file.lastModified())

/**
 * Prepara un file a parte e lo mette al posto di quello vecchio solo quando è completo.
 * Se qualcosa va storto resta quello di prima, o niente se non c'era.
 *
 * @param scrivi riempie il file nuovo, lo controlla e risponde con la data che ha sul server, in millisecondi
 */
internal fun sostituisci(file: File, scrivi: (File) -> Long) {
    file.parentFile?.mkdirs()
    val parziale = File(file.path + PARZIALE)
    try {
        val data = scrivi(parziale)
        if (data > 0) parziale.setLastModified(data)
        if (!parziale.renameTo(file)) throw IOException("Non riesco a salvare ${file.name}")
    } finally {
        parziale.delete()
    }
}

/**
 * Toglie i file lasciati a metà quando il telefono ha chiuso l'app durante uno scaricamento.
 * Solo quelli fermi da un'ora: gli altri potrebbero essere ancora in arrivo.
 */
internal fun eliminaParziali(cartella: File) {
    val unOraFa = System.currentTimeMillis() - 60 * 60 * 1000
    cartella.listFiles { _, nome -> nome.endsWith(PARZIALE) }
        ?.filter { it.lastModified() < unOraFa }
        ?.forEach { it.delete() }
}

/** @param continua si chiede dopo ogni pezzo: falso se intanto si è annullato */
internal fun copia(da: InputStream, a: File, continua: () -> Boolean) {
    a.outputStream().use { uscita ->
        val pezzo = ByteArray(PEZZO)
        while (true) {
            val letti = da.read(pezzo)
            if (letti < 0) break
            uscita.write(pezzo, 0, letti)
            if (!continua()) throw InterruptedIOException("Scaricamento annullato")
        }
    }
}
