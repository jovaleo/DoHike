package com.jovaleo.dohike.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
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
 * Le mappe salvate sul telefono, da vedere senza rete, e il tema che dice come disegnarle.
 *
 * Vengono da OpenAndroMaps, un progetto di volontari: si scarica solo quello che si sceglie.
 */
class ArchivioMappe(
    private val cartella: File,
    private val server: String = "https://ftp.gwdg.de/pub/misc/openstreetmap/openandromaps",
) {
    private val cartellaTema = File(cartella, "tema")

    /** Il file che dice a Mapsforge come disegnare le mappe. */
    val tema = File(cartellaTema, "Elevate.xml")

    fun file(mappa: MappaOffline) = File(cartella, "${mappa.file}.map")

    fun presenti(): List<MappaOffline> = MappaOffline.entries.filter { file(it).exists() && tema.exists() }

    fun elimina(mappa: MappaOffline) {
        file(mappa).delete()
    }

    /**
     * Scarica la mappa e la scompatta mentre arriva, per non occupare il doppio dello spazio.
     * Il file compare solo quando è completo: se qualcosa va storto non resta nulla.
     *
     * @param avanzamento riceve i byte scaricati finora; se risponde falso lo scaricamento si ferma
     */
    fun scarica(mappa: MappaOffline, avanzamento: (Long) -> Boolean) {
        cartella.mkdirs()
        if (!tema.exists()) scaricaTema()

        val parziale = File(cartella, "${mappa.file}.parziale")
        try {
            var scaricati = 0L
            val file = "$server/mapsV5/europe/${mappa.file}.zip"
            FlussoConRipresa(file, continua = { avanzamento(scaricati) }).use { arrivo ->
                val zip = ZipInputStream(arrivo.buffered(PEZZO))
                generateSequence { zip.nextEntry }.firstOrNull { it.name.endsWith(".map") }
                    ?: throw IOException("Nel file scaricato non c'è la mappa")
                parziale.outputStream().use { uscita ->
                    copia(zip, uscita) {
                        scaricati = arrivo.letti
                        if (!avanzamento(scaricati)) throw InterruptedIOException("Scaricamento annullato")
                    }
                }
            }
            if (!parziale.renameTo(file(mappa))) throw IOException("Non riesco a salvare la mappa")
        } finally {
            parziale.delete()
        }
    }

    private fun scaricaTema() {
        val parziale = File(cartella, "tema.parziale")
        parziale.deleteRecursively()
        try {
            FlussoConRipresa("$server/themes/elevate/Elevate.zip").use { arrivo ->
                val zip = ZipInputStream(arrivo.buffered(PEZZO))
                for (voce in generateSequence { zip.nextEntry }) {
                    val file = File(parziale, voce.name)
                    // Un nome come "../altro" scriverebbe fuori dalla cartella.
                    if (!file.canonicalPath.startsWith(parziale.canonicalPath + File.separator)) {
                        throw IOException("Nome non valido nel tema: ${voce.name}")
                    }
                    if (voce.isDirectory) {
                        file.mkdirs()
                    } else {
                        file.parentFile?.mkdirs()
                        file.outputStream().use { copia(zip, it) {} }
                    }
                }
            }
            if (!File(parziale, tema.name).exists()) throw IOException("Il tema scaricato non è completo")
            cartellaTema.deleteRecursively()
            if (!parziale.renameTo(cartellaTema)) throw IOException("Non riesco a salvare il tema")
        } finally {
            parziale.deleteRecursively()
        }
    }

    private fun copia(da: InputStream, a: OutputStream, dopoOgniPezzo: () -> Unit) {
        val pezzo = ByteArray(PEZZO)
        while (true) {
            val letti = da.read(pezzo)
            if (letti < 0) break
            a.write(pezzo, 0, letti)
            dopoOgniPezzo()
        }
    }

    private companion object {
        const val PEZZO = 64 * 1024
    }
}
