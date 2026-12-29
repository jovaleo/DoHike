package com.jovaleo.dohike.core

import java.io.File

/**
 * Un percorso messo da parte con un nome.
 *
 * @property itinerario i punti scelti sulla mappa; nessuno se il percorso veniva da un file
 * @property percorso com'era quando lo si è salvato, senza le difficoltà che il file non sa dire
 */
data class PercorsoSalvato(val file: File, val nome: String, val itinerario: Itinerario, val percorso: Percorso)

/** I percorsi messi da parte, uno per file GPX. Con lo stesso nome ce n'è uno solo. */
class ArchivioPercorsi(private val cartella: File, private val adesso: () -> Long = System::currentTimeMillis) {

    /** Dall'ultimo salvato. Un file illeggibile non impedisce di vedere gli altri. */
    fun elenco(): List<PercorsoSalvato> = cartella.listFiles { f -> f.extension == "gpx" }.orEmpty()
        .mapNotNull { runCatching { Gpx.leggiSalvato(it) }.getOrNull() }
        .sortedByDescending { it.file.name }

    /**
     * Risponde falso, e non salva, se c'è già un percorso con questo nome: maiuscole e minuscole non contano.
     *
     * @param sovrascrivi con vero prende invece il posto di quello che c'è già
     */
    fun salva(nome: String, itinerario: Itinerario, percorso: Percorso, sovrascrivi: Boolean = false): Boolean {
        val vecchi = elenco().filter { it.nome.equals(nome, ignoreCase = true) }
        if (vecchi.isNotEmpty() && !sovrascrivi) return false
        // Il file si chiama come l'ora: dà l'ordine dell'elenco, e il nome del percorso può avere qualunque lettera.
        val file = generateSequence(adesso()) { it + 1 }.map { File(cartella, "$it.gpx") }.first { !it.exists() }
        sostituisci(file) { nuovo ->
            nuovo.writeText(Gpx.scriviSalvato(nome, itinerario, percorso))
            adesso()
        }
        // Solo adesso: se il telefono si spegne prima, quello vecchio c'è ancora.
        vecchi.forEach(::elimina)
        return true
    }

    fun elimina(salvato: PercorsoSalvato) {
        salvato.file.delete()
    }
}
