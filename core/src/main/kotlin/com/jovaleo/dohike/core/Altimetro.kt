package com.jovaleo.dohike.core

/**
 * Decide la quota da scrivere nella traccia.
 *
 * In altezza il GPS sbaglia di 5-15 metri, e l'errore va alla deriva: a sommarlo, una passeggiata in
 * piano diventerebbe centinaia di metri di salita. Sul percorso si usa la quota dei sentieri; altrove
 * quella del GPS, che si muove solo quando cambia più del suo errore.
 */
class Altimetro {

    /** Quanto il GPS segna in più del vero. */
    private var scarto = GEOIDE_M
    private var calibrato = false
    private var quota: Double? = null

    /**
     * @param gpsM la quota del GPS, se c'è
     * @param erroreM di quanto può sbagliare
     * @param sentieroM la quota del percorso dove si è, o nulla se si è altrove
     */
    fun aggiorna(gpsM: Double?, erroreM: Double, sentieroM: Double?): Double? {
        if (sentieroM != null) {
            if (gpsM != null) {
                val misurato = gpsM - sentieroM
                scarto = if (calibrato) scarto + (misurato - scarto) * CORREZIONE else misurato
                calibrato = true
            }
            quota = sentieroM
            return sentieroM
        }
        if (gpsM == null) return null
        val letta = gpsM - scarto
        val gioco = (erroreM * 1.2).coerceIn(4.0, 25.0)
        return (quota?.coerceIn(letta - gioco, letta + gioco) ?: letta).also { quota = it }
    }

    private companion object {
        /** Android misura la quota da una superficie teorica, che in Italia sta circa 47 metri sotto il mare. */
        const val GEOIDE_M = 47.0
        const val CORREZIONE = 0.1
    }
}
