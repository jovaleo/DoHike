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
    val tappe: List<Punto>
        get() = if (!fileTappe.exists()) emptyList() else fileTappe.readLines().mapNotNull { riga ->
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
    fun ricorda(tappe: List<Punto>) {
        filePercorso.delete()
        scrivi(fileTappe, tappe.joinToString("\n") { "${it.latitudine} ${it.longitudine}" })
    }

    fun ricorda(percorso: Percorso) = scrivi(filePercorso, Gpx.scrivi("Percorso", percorso))

    private fun scrivi(file: File, testo: String) {
        file.parentFile?.mkdirs()
        // Prima di lato: se il telefono si spegne a metà resta il file di prima.
        val nuovo = File(file.path + ".nuovo")
        nuovo.writeText(testo)
        if (!nuovo.renameTo(file)) throw IOException("Non riesco a scrivere ${file.name}")
    }
}
