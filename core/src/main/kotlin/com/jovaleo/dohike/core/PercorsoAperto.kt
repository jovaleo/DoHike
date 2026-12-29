package com.jovaleo.dohike.core

import java.io.File
import java.io.IOException

/** Tiene sul telefono il percorso che si vede sulla mappa: se l'app si chiude, alla riapertura è ancora lì. */
class PercorsoAperto(cartella: File) {

    private val fileTappe = File(cartella, "tappe.txt")
    private val filePercorso = File(cartella, "percorso.gpx")

    /** Vero finché non si è mai scelto un percorso. */
    val maiUsato: Boolean get() = !fileTappe.exists()

    /** I punti scelti sulla mappa; nessuno se il percorso viene da un file. */
    val itinerario: Itinerario
        get() {
            val righe = if (fileTappe.exists()) fileTappe.readLines() else emptyList()
            val andata = righe.takeWhile { it != RITORNO }
            return Itinerario(punti(andata), if (RITORNO in righe) punti(righe.drop(andata.size + 1)) else null)
        }

    private fun punti(righe: List<String>) = righe.mapNotNull { riga ->
        val gradi = riga.split(' ').mapNotNull { it.toDoubleOrNull() }
        if (gradi.size == 2) Punto(gradi[0], gradi[1]) else null
    }

    /** Il tracciato, senza le difficoltà che il file non sa dire. */
    val percorso: Percorso?
        get() = try {
            if (filePercorso.exists()) filePercorso.inputStream().use { Gpx.leggiPercorso(it) } else null
        } catch (_: IOException) {
            null
        }

    /** Cambia i punti e dimentica il tracciato di prima. */
    fun ricorda(itinerario: Itinerario) {
        filePercorso.delete()
        val ritorno = itinerario.ritorno?.let { listOf(RITORNO) + righe(it) }.orEmpty()
        scrivi(fileTappe, (righe(itinerario.andata) + ritorno).joinToString("\n"))
    }

    private fun righe(punti: List<Punto>) = punti.map { "${it.latitudine} ${it.longitudine}" }

    fun ricorda(percorso: Percorso) = scrivi(filePercorso, Gpx.scrivi("Percorso", percorso))

    private fun scrivi(file: File, testo: String) {
        file.parentFile?.mkdirs()
        // Prima di lato: se il telefono si spegne a metà resta il file di prima.
        val nuovo = File(file.path + ".nuovo")
        nuovo.writeText(testo)
        if (!nuovo.renameTo(file)) throw IOException("Non riesco a scrivere ${file.name}")
    }

    private companion object {
        /** La riga tra i punti dell'andata e quelli del ritorno. */
        const val RITORNO = "ritorno"
    }
}
