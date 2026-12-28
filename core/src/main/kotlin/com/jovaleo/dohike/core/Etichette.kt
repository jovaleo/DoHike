package com.jovaleo.dohike.core

/** Le etichette di OpenStreetMap di un tratto, come le scrive BRouter: "highway=path sac_scale=hiking". */
internal class Etichette(testo: String) {

    private val valori = testo.split(' ').associate { it.substringBefore('=') to it.substringAfter('=', "") }

    /**
     * Vero se è un sentiero di cui OpenStreetMap non dice la difficoltà, che quindi può superare il limite.
     *
     * Strade, strade forestali, piste ciclabili e vialetti non contano: lì la difficoltà di solito
     * non si indica perché non serve.
     */
    val senzaDifficolta: Boolean
        get() = eSentiero &&
            // "yes" dice che è un sentiero escursionistico, ma non quanto è difficile.
            valori["sac_scale"] in listOf(null, "yes")

    private val eSentiero: Boolean
        get() = when (valori["highway"]) {
            "path", "bridleway" -> valori["surface"] !in PAVIMENTATI && valori["bicycle"] != "designated"
            // Quasi sempre sono marciapiedi e vialetti: contano solo se qualcosa dice che sono sentieri.
            "footway", "steps" ->
                valori["surface"] in NATURALI || "trail_visibility" in valori || "sac_scale" in valori
            else -> false
        }

    /** Il grado indicato per questo tratto, se c'è. */
    val difficolta: DifficoltaSac?
        get() = DifficoltaSac.entries.find { it.etichetta == valori["sac_scale"] }

    private companion object {
        val PAVIMENTATI = setOf("paved", "asphalt", "concrete", "paving_stones", "sett")
        val NATURALI = setOf(
            "unpaved", "ground", "dirt", "earth", "grass", "gravel", "pebblestone", "sand", "mud", "clay", "rock", "stone",
        )
    }
}
