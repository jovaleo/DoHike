package com.jovaleo.dohike.core

/**
 * Un pezzo di percorso tutto uguale, in metri dalla partenza. Comincia e finisce su un punto del percorso.
 *
 * @property grado quello di OpenStreetMap o, dove manca, quello del CAI
 * @property segnato falso se di sicuro non ci passa nessun itinerario segnato
 * @property cai se il grado è del CAI, il sentiero che lo ha: vedi [SentieriCai]
 */
data class PezzoPercorso(
    val daM: Double,
    val aM: Double,
    val grado: Grado,
    val segnato: Boolean = false,
    val cai: String? = null,
) {
    val lungoM: Double get() = aM - daM

    /** Un sentiero a cui OpenStreetMap non dà un grado. */
    internal val senzaGradoSuo: Boolean get() = cai != null || grado == Grado.IGNOTO
}

/** Unisce i pezzi uno dopo l'altro che sono uguali. */
internal fun List<PezzoPercorso>.uniti(): List<PezzoPercorso> {
    val uniti = mutableListOf<PezzoPercorso>()
    for (pezzo in this) {
        val prima = uniti.lastOrNull()
        if (prima != null && prima.copy(daM = pezzo.daM, aM = pezzo.aM) == pezzo) {
            uniti[uniti.lastIndex] = prima.copy(aM = pezzo.aM)
        } else {
            uniti += pezzo
        }
    }
    return uniti
}
