package com.jovaleo.dohike.core

import java.io.File
import java.io.IOException
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.roundToLong
import kotlin.math.sinh
import kotlin.math.tan

/**
 * Riconosce i sentieri del CAI lungo un percorso, per sapere il loro grado dove manca quello SAC.
 *
 * OpenStreetMap scrive il grado del CAI sull'itinerario e non sui sentieri che lo compongono, quindi i dati di BRouter
 * non ce l'hanno. Lo dà Waymarked Trails, tenuto da volontari: si chiede solo se serve, un riquadro di 7 km alla volta,
 * e la risposta resta sul telefono, dove vale anche senza rete.
 */
class SentieriCai(
    private val cartella: File,
    private val indirizzo: String = "https://hiking.waymarkedtrails.org/api/v1",
    private val adesso: () -> Long = System::currentTimeMillis,
) {
    /**
     * Completa il percorso con i sentieri riconosciuti. Se servono la rete e il server ci mette qualche secondo:
     * va chiamato fuori dalla schermata principale.
     *
     * @param continua si chiede prima di ogni riquadro da scaricare: falso se intanto il percorso è cambiato
     */
    fun riconosci(percorso: Percorso, continua: () -> Boolean = { true }): Percorso {
        val riquadri = percorso.pezzi.filter { it.senzaGradoSuo && it.segnato }
            .flatMap(percorso::puntiDi)
            .map { Riquadro.intorno(it.punto) }
            .distinct()
        if (riquadri.isEmpty()) return percorso
        var errore: IOException? = null
        var scaricati = 0
        val sentieri = riquadri.mapNotNull { riquadro ->
            val file = File(cartella, "${riquadro.colonna}-${riquadro.riga}.json")
            val vecchio = adesso() - file.lastModified() > UN_MESE
            if (vecchio && errore == null && scaricati < MASSIMO_RIQUADRI && continua()) {
                try {
                    scarica(riquadro, file)
                    scaricati++
                } catch (e: IOException) {
                    // Vale la risposta di prima, se c'è. Agli altri riquadri è inutile provare adesso.
                    errore = e
                }
            }
            try {
                if (file.exists()) leggi(file.readText()) else null
            } catch (e: IOException) {
                file.delete()
                errore = e
                null
            }
        }
        if (sentieri.isEmpty()) errore?.let { throw it }
        return percorso.conGradiCai(sentieri.flatten())
    }

    private fun scarica(riquadro: Riquadro, file: File) {
        val elenco = chiediTesto("$indirizzo/list/by_area?bbox=${riquadro.confini}&limit=$MASSIMO_SENTIERI")
        val gradi = capisci { gradi(Json.leggi(elenco)) }
        val linee = if (gradi.isEmpty()) """{"features":[]}""" else chiediTesto(
            "$indirizzo/list/segments?bbox=${riquadro.confini}&relations=${gradi.keys.joinToString(",")}",
        )
        val risposta = "[$elenco,$linee]"
        // Si salva solo quello che poi si riesce a leggere.
        leggi(risposta)
        sostituisci(file) { nuovo ->
            nuovo.writeText(risposta)
            adesso()
        }
    }

    /**
     * Un riquadro della griglia delle mappe online al livello 12, largo 7 km in Toscana.
     * La griglia è fissa: percorsi diversi nella stessa zona usano le stesse risposte.
     */
    private data class Riquadro(val colonna: Int, val riga: Int) {

        /** Ovest, sud, est e nord, con un po' di margine: un sentiero può correre proprio lungo il bordo. */
        val confini: String
            get() = listOf(
                colonna * LATO - MEZZO_MONDO - MARGINE,
                MEZZO_MONDO - (riga + 1) * LATO - MARGINE,
                (colonna + 1) * LATO - MEZZO_MONDO + MARGINE,
                MEZZO_MONDO - riga * LATO + MARGINE,
            ).joinToString(",") { it.roundToLong().toString() }

        companion object {
            private const val LATO = 2 * MEZZO_MONDO / 4096
            private const val MARGINE = 100.0

            fun intorno(punto: Punto): Riquadro {
                val x = Math.toRadians(punto.longitudine) * RAGGIO
                val y = ln(tan(PI / 4 + Math.toRadians(punto.latitudine) / 2)) * RAGGIO
                return Riquadro(((x + MEZZO_MONDO) / LATO).toInt(), ((MEZZO_MONDO - y) / LATO).toInt())
            }
        }
    }

    internal companion object {
        private const val UN_MESE = 30L * 24 * 60 * 60 * 1000

        /** Quanti riquadri nuovi si chiedono per un percorso: bastano per più di 50 km. */
        private const val MASSIMO_RIQUADRI = 12
        private const val MASSIMO_SENTIERI = 500

        /** Come Waymarked Trails chiama i gradi del CAI. */
        private val GRUPPI = mapOf("AL1" to Grado.T, "AL2" to Grado.E, "AL3" to Grado.EE, "AL4" to Grado.EEA)

        // La proiezione delle mappe online, EPSG:3857, in metri.
        private const val RAGGIO = 6_378_137.0
        private const val MEZZO_MONDO = PI * RAGGIO

        /** I sentieri del CAI di una risposta salvata: prima l'elenco, poi le linee. */
        fun leggi(risposta: String): List<LineaCai> = capisci {
            val (elenco, linee) = Json.leggi(risposta) as List<*>
            val gradi = gradi(elenco)
            voci(linee, "features").mapNotNull { voce ->
                gradi[numero(voce)]?.let { (nome, grado) -> LineaCai(nome, grado, linee(voce["geometry"] as Map<*, *>)) }
            }
        }

        /** Una risposta fatta in un modo che non si conosce vale come nessuna risposta. */
        private fun <T> capisci(lettura: () -> T): T = try {
            lettura()
        } catch (e: RuntimeException) {
            throw IOException("Waymarked Trails risponde in un modo diverso dal solito", e)
        }

        /** Nome e grado dei sentieri che ne hanno uno del CAI, secondo il numero che OpenStreetMap dà all'itinerario. */
        private fun gradi(elenco: Any?): Map<Long, Pair<String, Grado>> = buildMap {
            for (voce in voci(elenco, "results")) {
                val grado = GRUPPI[voce["group"]] ?: continue
                // Il numero scritto sui segnavia o, se non c'è, il nome intero.
                val nome = voce["ref"] ?: voce["name"] ?: (voce["itinerary"] as List<*>?)?.joinToString(" – ")
                put(numero(voce), (nome ?: "senza nome") as String to grado)
            }
        }

        private fun voci(risposta: Any?, nome: String) =
            ((risposta as Map<*, *>)[nome] as List<*>).map { it as Map<*, *> }

        private fun numero(voce: Map<*, *>) = (voce["id"] as Double).toLong()

        private fun linee(forma: Map<*, *>): List<List<Punto>> = when (forma["type"]) {
            "LineString" -> listOf(punti(forma["coordinates"]))
            "MultiLineString" -> (forma["coordinates"] as List<*>).map(::punti)
            "GeometryCollection" -> (forma["geometries"] as List<*>).flatMap { linee(it as Map<*, *>) }
            // Il sentiero tocca il bordo del riquadro in un punto solo.
            else -> emptyList()
        }

        private fun punti(coordinate: Any?): List<Punto> = (coordinate as List<*>).map { coppia ->
            val (x, y) = (coppia as List<*>).map { it as Double / RAGGIO }
            Punto(latitudine = Math.toDegrees(atan(sinh(y))), longitudine = Math.toDegrees(x))
        }
    }
}
