package com.jovaleo.dohike.core

import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.floor

/** Un quadrato di 5 gradi di dati dei sentieri, chiamato come fa BRouter: per esempio E10_N40. */
data class Zona(val nome: String)

/**
 * I dati dei sentieri salvati sul telefono, una zona per file.
 *
 * Li prepara BRouter su un server di volontari: si scarica solo la zona che serve, una volta.
 */
class ArchivioZone(
    private val cartella: File,
    private val indirizzo: String = "https://brouter.de/brouter/segments4/",
) {
    /** Le zone che servono per collegare questi punti e che non sono ancora sul telefono. */
    fun mancanti(punti: List<Punto>): List<Zona> = necessarie(punti).filterNot { file(it).exists() }

    /** Quanto pesa la zona sul server, in byte. */
    fun dimensione(zona: Zona): Long {
        val collegamento = apri(zona)
        try {
            collegamento.requestMethod = "HEAD"
            controlla(collegamento, zona)
            return collegamento.contentLengthLong
        } finally {
            collegamento.disconnect()
        }
    }

    /**
     * Scarica la zona. Il file compare solo quando è completo: se qualcosa va storto non resta nulla.
     *
     * @param avanzamento riceve i byte scaricati finora; se risponde falso lo scaricamento si ferma
     */
    fun scarica(zona: Zona, avanzamento: (Long) -> Boolean) {
        cartella.mkdirs()
        val parziale = File(cartella, "${zona.nome}.parziale")
        val collegamento = apri(zona)
        try {
            controlla(collegamento, zona)
            val attesi = collegamento.contentLengthLong
            var scaricati = 0L
            collegamento.inputStream.use { arrivo ->
                parziale.outputStream().use { uscita ->
                    val pezzo = ByteArray(64 * 1024)
                    while (true) {
                        val letti = arrivo.read(pezzo)
                        if (letti < 0) break
                        uscita.write(pezzo, 0, letti)
                        scaricati += letti
                        if (!avanzamento(scaricati)) throw InterruptedIOException("Scaricamento annullato")
                    }
                }
            }
            if (attesi >= 0 && scaricati != attesi) throw IOException("Scaricamento incompleto: $scaricati di $attesi")
            if (!parziale.renameTo(file(zona))) throw IOException("Non riesco a salvare ${zona.nome}")
        } finally {
            collegamento.disconnect()
            parziale.delete()
        }
    }

    private fun file(zona: Zona) = File(cartella, "${zona.nome}.rd5")

    private fun apri(zona: Zona): HttpURLConnection {
        val collegamento = URL("$indirizzo${zona.nome}.rd5").openConnection() as HttpURLConnection
        collegamento.connectTimeout = 15_000
        collegamento.readTimeout = 30_000
        collegamento.setRequestProperty("User-Agent", "DoHike (app personale per Android)")
        // Senza, Android può comprimere la risposta e la dimensione non torna.
        collegamento.setRequestProperty("Accept-Encoding", "identity")
        return collegamento
    }

    private fun controlla(collegamento: HttpURLConnection, zona: Zona) {
        val risposta = collegamento.responseCode
        if (risposta != HttpURLConnection.HTTP_OK) throw IOException("${zona.nome}: il server risponde $risposta")
    }

    companion object {
        private const val LATO = 5

        /** Circa 2 km: vicino al confine un sentiero può passare per la zona accanto. */
        private const val MARGINE = 0.02

        /** Tutte le zone toccate dal rettangolo che contiene i punti. */
        fun necessarie(punti: List<Punto>): List<Zona> {
            if (punti.isEmpty()) return emptyList()
            val ovest = inizio(punti.minOf { it.longitudine } - MARGINE)
            val est = inizio(punti.maxOf { it.longitudine } + MARGINE)
            val sud = inizio(punti.minOf { it.latitudine } - MARGINE)
            val nord = inizio(punti.maxOf { it.latitudine } + MARGINE)
            return (ovest..est step LATO).flatMap { lon ->
                (sud..nord step LATO).map { lat -> Zona(nome(lon, lat)) }
            }
        }

        private fun inizio(gradi: Double) = floor(gradi / LATO).toInt() * LATO

        private fun nome(lon: Int, lat: Int): String {
            val x = if (lon < 0) "W${-lon}" else "E$lon"
            val y = if (lat < 0) "S${-lat}" else "N$lat"
            return "${x}_$y"
        }
    }
}
