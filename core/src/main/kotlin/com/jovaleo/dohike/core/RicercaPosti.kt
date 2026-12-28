package com.jovaleo.dohike.core

import org.w3c.dom.Element
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs

/**
 * Un posto trovato per nome.
 *
 * @property tipo che cos'è, per esempio "cima"; vuoto se non si sa
 * @property dove comune, provincia e regione
 */
data class Luogo(val nome: String, val tipo: String, val dove: String, val punto: Punto)

/**
 * Cerca i posti per nome con Nominatim, il servizio di ricerca di OpenStreetMap.
 *
 * Lo tengono dei volontari: si cerca solo quando lo si chiede, non a ogni lettera,
 * mai più di una volta al secondo, e la stessa ricerca non si ripete.
 */
class RicercaPosti(
    private val indirizzo: String = "https://nominatim.openstreetmap.org/search",
) {
    private var ultima: Long? = null
    private val giaTrovati = HashMap<String, List<Luogo>>()

    /** I posti con questo nome, prima quelli entro una trentina di chilometri da [vicinoA], in fondo province e regioni. */
    @Synchronized
    fun cerca(testo: String, vicinoA: Punto): List<Luogo> {
        val richiesta = richiesta(testo, vicinoA)
        return giaTrovati.getOrPut(richiesta) {
            aspettaIlTurno()
            chiedi(richiesta).sortedWith(
                compareBy({ it.tipo in ZONE }, { !vicini(it.punto, vicinoA) }),
            )
        }
    }

    private fun chiedi(richiesta: String): List<Luogo> {
        val collegamento = URL(richiesta).openConnection() as HttpURLConnection
        collegamento.connectTimeout = 15_000
        collegamento.readTimeout = 15_000
        collegamento.setRequestProperty("User-Agent", "DoHike (app personale per Android)")
        try {
            val risposta = collegamento.responseCode
            if (risposta != HttpURLConnection.HTTP_OK) throw IOException("Il server risponde $risposta")
            return collegamento.inputStream.use(::leggi)
        } finally {
            collegamento.disconnect()
        }
    }

    private fun aspettaIlTurno() {
        ultima?.let { prima ->
            val manca = UN_SECONDO - (System.nanoTime() - prima) / 1_000_000
            if (manca > 0) Thread.sleep(manca)
        }
        ultima = System.nanoTime()
    }

    private fun richiesta(testo: String, vicinoA: Punto): String {
        val riquadro = String.format(
            Locale.ROOT,
            "%.4f,%.4f,%.4f,%.4f",
            vicinoA.longitudine - LARGO,
            vicinoA.latitudine + ALTO,
            vicinoA.longitudine + LARGO,
            vicinoA.latitudine - ALTO,
        )
        val nome = URLEncoder.encode(testo.trim(), "UTF-8")
        return "$indirizzo?q=$nome&format=xml&limit=10&accept-language=it&viewbox=$riquadro"
    }

    internal companion object {
        private const val UN_SECONDO = 1_000L

        // Mezzo lato del riquadro da preferire, in gradi: circa 30 km.
        private const val ALTO = 0.3
        private const val LARGO = 0.4

        private val TIPI = mapOf(
            "peak" to "cima",
            "saddle" to "passo",
            "spring" to "sorgente",
            "cave_entrance" to "grotta",
            "alpine_hut" to "rifugio",
            "wilderness_hut" to "bivacco",
            "drinking_water" to "acqua potabile",
            "viewpoint" to "punto panoramico",
            "parking" to "parcheggio",
        )

        /** Il centro di una provincia può essere un bosco: chi scrive "Lucca" di solito vuole la città. */
        private val ZONE = setOf("provincia", "regione")

        private val GRUPPI = mapOf(
            "mountain_pass" to "passo",
            "waterway" to "corso d'acqua",
            "place" to "località",
            "highway" to "strada",
        )

        private fun vicini(a: Punto, b: Punto) =
            abs(a.latitudine - b.latitudine) <= ALTO && abs(a.longitudine - b.longitudine) <= LARGO

        fun leggi(risposta: InputStream): List<Luogo> {
            val posti = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(risposta)
                .getElementsByTagName("place")
            return (0 until posti.length)
                .mapNotNull { luogo(posti.item(it) as Element) }
                // Un torrente è spesso diviso in più tratti con lo stesso nome.
                .distinctBy { Triple(it.nome, it.tipo, it.dove) }
        }

        /** Città, provincia e regione possono avere lo stesso nome: le distingue il grado dato da Nominatim. */
        private fun confine(posto: Element): String? {
            if (posto.getAttribute("class") != "boundary" || posto.getAttribute("type") != "administrative") return null
            val grado = posto.getAttribute("place_rank").toIntOrNull() ?: return null
            return when {
                grado <= 8 -> "regione"
                grado <= 12 -> "provincia"
                grado <= 16 -> "comune"
                else -> "località"
            }
        }

        private fun luogo(posto: Element): Luogo? {
            val latitudine = posto.getAttribute("lat").toDoubleOrNull() ?: return null
            val longitudine = posto.getAttribute("lon").toDoubleOrNull() ?: return null
            val parti = posto.getAttribute("display_name").split(", ").filter { it.isNotBlank() }
            if (parti.isEmpty()) return null

            // Di un indirizzo Nominatim scrive prima il numero civico e poi la via.
            val civico = parti.size > 1 && parti[0].first().isDigit()
            val nome = if (civico) "${parti[1]} ${parti[0]}" else parti[0]
            val dove = parti.drop(if (civico) 2 else 1).filterNot { parte ->
                parte == "Italia" || parte.startsWith("Unione dei comuni") || parte.all { it.isDigit() }
            }
            val tipo = confine(posto) ?: TIPI[posto.getAttribute("type")] ?: GRUPPI[posto.getAttribute("class")] ?: ""
            return Luogo(nome, tipo, dove.joinToString(", "), Punto(latitudine, longitudine))
        }
    }
}
