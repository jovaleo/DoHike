package com.jovaleo.dohike.core

import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.zip.ZipInputStream

/**
 * Le mappe di OpenAndroMaps che si possono scaricare.
 *
 * @property file il nome sul server
 * @property daScaricare quanto pesa lo scaricamento, in byte, all'incirca
 * @property sulTelefono quanto occupa dopo, in byte, all'incirca
 */
enum class MappaOffline(val file: String, val daScaricare: Long, val sulTelefono: Long) {
    ITALIA_NORD("Italy-North", 1_461_000_000, 1_884_000_000),
    ITALIA_SUD("Italy-South", 982_000_000, 1_289_000_000),
}

/**
 * Le mappe salvate sul telefono, da vedere senza rete. Come si disegnano lo dice [StileMappa].
 *
 * Vengono da OpenAndroMaps, un progetto di volontari: si scarica solo quello che si sceglie.
 */
class ArchivioMappe(
    private val cartella: File,
    private val server: String = "https://ftp.gwdg.de/pub/misc/openstreetmap/openandromaps",
) {
    fun file(mappa: MappaOffline) = File(cartella, "${mappa.file}.map")

    fun presenti(): List<MappaOffline> = MappaOffline.entries.filter { file(it).exists() }

    fun elimina(mappa: MappaOffline) {
        file(mappa).delete()
    }

    /** Quanto occupa quella sul telefono e di quando è, che sta scritto nel file. */
    fun versione(mappa: MappaOffline): Versione {
        val file = file(mappa)
        // Di un file rovinato si sa solo quando è arrivato.
        val data = runCatching { data(file) }.getOrElse { Instant.ofEpochMilli(file.lastModified()) }
        return Versione(file.length(), data)
    }

    /** Quella sul server, se è più nuova di quella sul telefono. */
    fun piuNuova(mappa: MappaOffline): Versione? =
        chiediVersione(indirizzo(mappa)).takeIf { it.piuNuovaDi(file(mappa)) }

    /**
     * Toglie quello che non serve più: gli scaricamenti lasciati a metà e il tema Elevate, che le prime versioni
     * dell'app scaricavano insieme alla mappa.
     */
    fun riordina() {
        eliminaParziali(cartella)
        File(cartella, "tema").deleteRecursively()
    }

    /**
     * Scarica la mappa e la scompatta mentre arriva, per non occupare il doppio dello spazio.
     * Se ce n'è già una resta quella finché la nuova non è completa.
     *
     * @param avanzamento riceve i byte scaricati finora e quanti sono in tutto; se risponde falso ci si ferma
     */
    fun scarica(mappa: MappaOffline, avanzamento: (Long, Long) -> Boolean) = sostituisci(file(mappa)) { nuova ->
        var scaricati = 0L
        var totale = mappa.daScaricare
        FlussoConRipresa(indirizzo(mappa), continua = { avanzamento(scaricati, totale) }).use { arrivo ->
            val zip = ZipInputStream(arrivo.buffered(PEZZO))
            generateSequence { zip.nextEntry }.firstOrNull { it.name.endsWith(".map") }
                ?: throw IOException("Nel file scaricato non c'è la mappa")
            copia(zip, nuova) {
                scaricati = arrivo.letti
                if (arrivo.totale > 0) totale = arrivo.totale
                avanzamento(scaricati, totale)
            }
            data(nuova)
            arrivo.modificato
        }
    }

    private fun indirizzo(mappa: MappaOffline) = "$server/mapsV5/europe/${mappa.file}.zip"

    /** Di quando sono i dati, come sta scritto all'inizio del file. Dà errore se non è una mappa, o se non è intera. */
    private fun data(file: File): Instant = DataInputStream(file.inputStream().buffered()).use {
        val firma = ByteArray(FIRMA.size).also(it::readFully)
        if (!firma.contentEquals(FIRMA)) throw IOException("${file.name} non è una mappa")
        it.readInt() // la lunghezza di questa parte del file
        val formato = it.readInt()
        if (formato > FORMATO_MASSIMO) throw DatiTroppoNuovi("${file.name} è nel formato $formato")
        if (it.readLong() != file.length()) throw IOException("${file.name} non è intera")
        Instant.ofEpochMilli(it.readLong())
    }

    private companion object {
        val FIRMA = "mapsforge binary OSM".toByteArray()

        /** L'ultimo che Mapsforge sa leggere. */
        const val FORMATO_MASSIMO = 5
    }
}
