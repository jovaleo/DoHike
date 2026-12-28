package com.jovaleo.dohike.core

import kotlin.math.exp

/**
 * Sceglie quali posizioni del GPS tenere.
 *
 * Da fermi il segnale vaga anche di 20 metri: senza questo filtro una sosta allungherebbe la strada
 * e conterebbe come cammino. La velocità che misura il satellite invece resta buona, e dice se ci si muove.
 */
class FiltroGps {

    private var velocitaMedia: Double? = null
    private var ultimaOra = 0L

    /** @param velocita in metri al secondo, o nulla se il telefono non la dà */
    fun daTenere(ultimo: PuntoTraccia?, nuovo: PuntoTraccia, precisioneM: Float, velocita: Float? = null): Boolean {
        val media = media(velocita, nuovo.ora)
        if (precisioneM > PRECISIONE_MINIMA_M) return false
        if (ultimo == null) return true
        val secondi = (nuovo.ora - ultimo.ora) / 1000.0
        if (secondi <= 0) return false
        val passo =
            if (media != null && media < VELOCITA_DA_FERMI) maxOf(PASSO_DA_FERMI_M, precisioneM * 2.5)
            else maxOf(PASSO_M, precisioneM * 0.6)
        val metri = ultimo.punto.distanzaDa(nuovo.punto)
        return metri >= passo && metri / secondi <= VELOCITA_MASSIMA
    }

    /** La velocità degli ultimi 20 secondi circa: una lettura sola sbaglia troppo. */
    private fun media(velocita: Float?, ora: Long): Double? {
        if (velocita == null) return null
        val prima = velocitaMedia ?: velocita.toDouble()
        val secondi = ((ora - ultimaOra) / 1000.0).coerceAtLeast(0.0)
        ultimaOra = ora
        return (prima + (velocita - prima) * (1 - exp(-secondi / 20))).also { velocitaMedia = it }
    }

    private companion object {
        const val PRECISIONE_MINIMA_M = 35f
        const val PASSO_M = 6.0

        /** Su una salita ripida si va piano quasi come da fermi: con passi più lunghi i punti si salvano lo stesso. */
        const val PASSO_DA_FERMI_M = 12.0
        const val VELOCITA_DA_FERMI = 0.5

        /** In metri al secondo: a piedi non si va più veloci, quindi è un errore del GPS. */
        const val VELOCITA_MASSIMA = 8.0
    }
}
