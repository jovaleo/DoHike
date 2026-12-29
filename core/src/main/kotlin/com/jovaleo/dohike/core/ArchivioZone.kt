package com.jovaleo.dohike.core

import btools.codec.DataBuffers
import btools.mapaccess.PhysicalFile
import java.io.File
import java.time.Instant
import kotlin.math.floor

/** Un quadrato di 5 gradi di dati dei sentieri, chiamato come fa BRouter: per esempio E10_N40. */
data class Zona(val nome: String)

/**
 * I dati dei sentieri salvati sul telefono, una zona per file.
 *
 * Li prepara BRouter su un server di volontari: si scarica solo la zona che serve, e di nuovo solo se lo si chiede.
 */
class ArchivioZone(
    val cartella: File,
    private val server: String = "https://brouter.de/brouter/segments4/",
    private val attesaMs: Long = 3_000,
) {
    /** Le zone che servono per collegare questi punti e che non sono ancora sul telefono. */
    fun mancanti(punti: List<Punto>): List<Zona> = necessarie(punti).filterNot { file(it).exists() }

    private fun presenti(): List<Zona> =
        cartella.list().orEmpty().filter { it.endsWith(TIPO) }.sorted().map { Zona(it.removeSuffix(TIPO)) }

    /** Quanto pesa la zona sul server, in byte. */
    fun dimensione(zona: Zona): Long = chiediVersione(indirizzo(zona)).byte

    /** Quanto occupano tutte le zone sul telefono e di quando sono le più vecchie. Nullo se non ce ne sono. */
    fun versione(): Versione? {
        val file = presenti().map(::file).ifEmpty { return null }
        return Versione(
            file.sumOf { it.length() },
            // Di un file rovinato si sa solo quando è arrivato.
            file.minOf { runCatching { data(it) }.getOrElse { _ -> Instant.ofEpochMilli(it.lastModified()) } },
        )
    }

    /** Quanto pesano e di quando sono, sul server, le zone più nuove di quelle sul telefono. Nullo se non ce ne sono. */
    fun piuNuova(): Versione? = daAggiornare().values.ifEmpty { null }?.let(::insieme)

    /**
     * Riscarica le zone che sul server sono più nuove, una alla volta.
     * Di ognuna restano i dati di prima finché i nuovi non sono completi.
     *
     * @param avanzamento riceve i byte scaricati finora e quanti sono in tutto; se risponde falso ci si ferma
     */
    fun aggiorna(avanzamento: (Long, Long) -> Boolean) {
        val nuove = daAggiornare()
        val totale = insieme(nuove.values).byte
        var finiti = 0L
        for ((zona, nuova) in nuove) {
            scarica(zona) { avanzamento(finiti + it, totale) }
            finiti += nuova.byte
        }
    }

    private fun daAggiornare(): Map<Zona, Versione> =
        presenti().associateWith { chiediVersione(indirizzo(it)) }.filter { (zona, nuova) -> nuova.piuNuovaDi(file(zona)) }

    /** Toglie gli scaricamenti lasciati a metà. */
    fun riordina() = eliminaParziali(cartella)

    /**
     * Scarica la zona, riprendendo da dove era se la rete cade.
     * Se c'è già restano i dati di prima finché i nuovi non sono completi.
     *
     * @param avanzamento riceve i byte scaricati finora; se risponde falso lo scaricamento si ferma
     */
    fun scarica(zona: Zona, avanzamento: (Long) -> Boolean) = sostituisci(file(zona)) { nuova ->
        var scaricati = 0L
        FlussoConRipresa(indirizzo(zona), attesaMs = attesaMs, continua = { avanzamento(scaricati) }).use { arrivo ->
            copia(arrivo, nuova) {
                scaricati = arrivo.letti
                avanzamento(scaricati)
            }
            data(nuova)
            arrivo.modificato
        }
    }

    /** Quando BRouter ha preparato i dati. Li apre come fa il motore e dà errore se il motore non li saprebbe leggere. */
    private fun data(file: File): Instant {
        val formato = PhysicalFile.checkVersionIntegrity(file)
        if (formato > FORMATO) throw DatiTroppoNuovi("${file.name} è nel formato $formato")
        val aperto = PhysicalFile(file, DataBuffers(), FORMATO, -1)
        aperto.close()
        return Instant.ofEpochMilli(aperto.creationTime)
    }

    private fun file(zona: Zona) = File(cartella, zona.nome + TIPO)

    private fun indirizzo(zona: Zona) = server + zona.nome + TIPO

    companion object {
        private const val TIPO = ".rd5"
        private const val LATO = 5

        /** Quello che il motore sa leggere: è scritto nella prima riga della tabella di BRouter. */
        private val FORMATO: Int by lazy {
            ArchivioZone::class.java.getResourceAsStream("/percorsi/lookups.dat")!!.bufferedReader()
                .use { it.readLine() }.substringAfter(':').trim().toInt()
        }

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

        private fun insieme(zone: Collection<Versione>) =
            Versione(zone.sumOf { it.byte }, zone.minOfOrNull { it.data } ?: Instant.EPOCH)

        private fun inizio(gradi: Double) = floor(gradi / LATO).toInt() * LATO

        private fun nome(lon: Int, lat: Int): String {
            val x = if (lon < 0) "W${-lon}" else "E$lon"
            val y = if (lat < 0) "S${-lat}" else "N$lat"
            return "${x}_$y"
        }
    }
}
