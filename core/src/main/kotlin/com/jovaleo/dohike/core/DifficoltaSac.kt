package com.jovaleo.dohike.core

/**
 * La scala svizzera (SAC) della difficoltà dei sentieri.
 *
 * @property etichetta come si scrive in OpenStreetMap
 */
enum class DifficoltaSac(val grado: Int, val etichetta: String) {
    T1(1, "hiking"),
    T2(2, "mountain_hiking"),
    T3(3, "demanding_mountain_hiking"),
    T4(4, "alpine_hiking"),
    T5(5, "demanding_alpine_hiking"),
    T6(6, "difficult_alpine_hiking");

    companion object {
        /** Oltre T2 cominciano i sentieri per escursionisti esperti (EE) e i tratti con corde o catene. */
        val MASSIMA_DI_PARTENZA = T2
    }
}
