package com.jovaleo.dohike.core

/** Le etichette di OpenStreetMap di un tratto, come le scrive BRouter: "highway=path sac_scale=hiking". */
internal class Etichette(testo: String) {

    private val valori = testo.split(' ').associate { it.substringBefore('=') to it.substringAfter('=', "") }

    /** Il grado indicato per questo tratto. Se manca può essere un sentiero, e allora non si sa quant'è difficile. */
    val grado: Grado
        get() {
            // "yes" dice che è un sentiero escursionistico, ma non quanto è difficile.
            val indicato = DifficoltaSac.entries.find { it.etichetta == valori["sac_scale"] }
            return indicato?.let { Grado.valueOf(it.name) } ?: if (eSentiero) Grado.IGNOTO else Grado.STRADA
        }

    /** Vero se ci passa un itinerario segnato, del CAI o di altri. Quale, e di che grado, BRouter non lo sa. */
    val segnato: Boolean
        get() = valori.keys.any { it.startsWith("route_hiking_") || it.startsWith("route_foot_") }

    private val eSentiero: Boolean
        get() = when (valori["highway"]) {
            "path", "bridleway" -> valori["surface"] !in PAVIMENTATI && valori["bicycle"] != "designated"
            // Quasi sempre sono marciapiedi e vialetti: contano solo se qualcosa dice che sono sentieri.
            "footway", "steps" ->
                valori["surface"] in NATURALI || "trail_visibility" in valori || "sac_scale" in valori
            else -> false
        }

    private companion object {
        val PAVIMENTATI = setOf("paved", "asphalt", "concrete", "paving_stones", "sett")
        val NATURALI = setOf(
            "unpaved", "ground", "dirt", "earth", "grass", "gravel", "pebblestone", "sand", "mud", "clay", "rock", "stone",
        )
    }
}
