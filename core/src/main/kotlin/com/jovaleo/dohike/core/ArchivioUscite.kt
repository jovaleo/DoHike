package com.jovaleo.dohike.core

import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Un'uscita finita e salvata. */
data class Uscita(val file: File, val traccia: Traccia)

/**
 * Le uscite registrate, una per file GPX, e quella in corso.
 *
 * L'uscita in corso si scrive un punto alla volta: se il telefono si spegne non si perde nulla.
 */
class ArchivioUscite(private val cartella: File, private val fuso: ZoneId = ZoneId.systemDefault()) {

    private val inCorso = File(cartella, "in-corso.txt")

    /** Vero se c'è un'uscita cominciata e non ancora finita. */
    val registra: Boolean get() = inCorso.exists()

    fun comincia() {
        cartella.mkdirs()
        if (!inCorso.createNewFile()) throw IOException("C'è già un'uscita in corso")
    }

    fun aggiungi(p: PuntoTraccia) {
        // Un'ultima posizione può arrivare quando si è appena finito: non deve riaprire l'uscita.
        if (!registra) return
        // Ogni punto comincia a capo: se l'ultima riga era rimasta a metà non si mescola con questa.
        inCorso.appendText("\n${p.punto.latitudine};${p.punto.longitudine};${p.quotaM ?: ""};${p.ora};$FINE")
    }

    fun aggiungi(foto: Foto) {
        if (!registra) return
        inCorso.appendText("\n${foto.punto.latitudine};${foto.punto.longitudine};${foto.ora};foto;${foto.indirizzo};$FINE")
    }

    /** I punti dell'uscita in corso; una riga scritta a metà si salta. */
    fun tracciaInCorso(): Traccia {
        if (!registra) return Traccia()
        val righe = inCorso.readLines()
        return Traccia(righe.mapNotNull(::punto), righe.mapNotNull(::foto))
    }

    /** Salva l'uscita in corso. Con meno di due punti non c'è nulla da salvare e risponde nulla. */
    fun finisci(): Uscita? {
        val traccia = tracciaInCorso()
        val uscita = if (traccia.punti.size < 2) null else salva(traccia)
        inCorso.delete()
        return uscita
    }

    /** Dalla più recente. Un file illeggibile non impedisce di vedere gli altri. */
    fun elenco(): List<Uscita> = cartella.listFiles { f -> f.extension == "gpx" }.orEmpty()
        .mapNotNull { file -> runCatching { Uscita(file, file.inputStream().use(Gpx::leggiTraccia)) }.getOrNull() }
        .filter { it.traccia.punti.isNotEmpty() }
        .sortedByDescending { it.traccia.punti.first().ora }

    fun elimina(uscita: Uscita) {
        uscita.file.delete()
    }

    /** Per esempio "27 dicembre 2026, 9:15". */
    fun titolo(traccia: Traccia): String = TITOLO.format(Instant.ofEpochMilli(traccia.punti.first().ora).atZone(fuso))

    private fun salva(traccia: Traccia): Uscita {
        val base = NOME.format(Instant.ofEpochMilli(traccia.punti.first().ora).atZone(fuso))
        val file = generateSequence(1) { it + 1 }
            .map { File(cartella, if (it == 1) "$base.gpx" else "$base-$it.gpx") }
            .first { !it.exists() }
        val parziale = File(cartella, "$base.parziale")
        parziale.writeText(Gpx.scrivi(titolo(traccia), traccia))
        if (!parziale.renameTo(file)) throw IOException("Non riesco a salvare l'uscita")
        return Uscita(file, traccia)
    }

    private fun punto(riga: String): PuntoTraccia? {
        val campi = riga.split(';')
        if (campi.size != 5 || campi[4] != FINE) return null
        return PuntoTraccia(
            Punto(campi[0].toDoubleOrNull() ?: return null, campi[1].toDoubleOrNull() ?: return null),
            campi[2].toDoubleOrNull(),
            campi[3].toLongOrNull() ?: return null,
        )
    }

    private fun foto(riga: String): Foto? {
        val campi = riga.split(';')
        if (campi.size != 6 || campi[3] != "foto" || campi[5] != FINE) return null
        return Foto(
            Punto(campi[0].toDoubleOrNull() ?: return null, campi[1].toDoubleOrNull() ?: return null),
            campi[4],
            campi[2].toLongOrNull() ?: return null,
        )
    }

    private companion object {
        /** Chiude ogni riga: se manca, la riga è stata scritta a metà. */
        const val FINE = "."

        val NOME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm", Locale.ROOT)
        val TITOLO: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy, H:mm", Locale.ITALIAN)
    }
}
