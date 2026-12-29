package com.jovaleo.dohike.core

/** Quanto impegna un pezzo di percorso. Dà il colore al profilo. */
enum class Impegno { FACILE, MEDIO, DIFFICILE, IGNOTO, STRADA }

/** Quanto è carico il colore sotto la linea del profilo: non di più, perché ci si scrive sopra il grado. */
const val COLORE_PROFILO = 0.65f

/**
 * Che cosa si sa della difficoltà di un pezzo di percorso: il grado svizzero o, dove manca, quello del CAI.
 *
 * Sono in ordine di difficoltà, ognuno del CAI subito prima dello svizzero a cui somiglia. Dove tra Toscana e Appennino
 * OpenStreetMap ha tutte e due le scale, dei sentieri E sta entro T2 il 97% della strada, di quelli EE solo il 67%.
 */
enum class Grado(val impegno: Impegno) {
    T(Impegno.FACILE),
    T1(Impegno.FACILE),
    E(Impegno.MEDIO),
    T2(Impegno.MEDIO),
    EE(Impegno.DIFFICILE),
    T3(Impegno.DIFFICILE),
    EEA(Impegno.DIFFICILE),
    T4(Impegno.DIFFICILE),
    T5(Impegno.DIFFICILE),
    T6(Impegno.DIFFICILE),

    /** Un sentiero di cui non si sa la difficoltà. */
    IGNOTO(Impegno.IGNOTO),

    /** Strade, strade forestali, piste ciclabili e vialetti, dove il grado non serve. */
    STRADA(Impegno.STRADA),
}
