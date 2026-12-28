package com.jovaleo.dohike.core

import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Stima quanto ci mette chi va a piedi, con la regola della norma DIN 33466.
 *
 * Calcola a parte il tempo in piano e quello per salita e discesa,
 * poi al più lungo dei due somma metà del più corto.
 *
 * Esempio: 10 km con 600 m di salita sono 2 ore e mezza in piano e 2 ore di salita,
 * quindi 2,5 + 1 = 3 ore e mezza.
 */
class StimaTempi(
    private val kmOraInPiano: Double = 4.0,
    private val metriOraInSalita: Double = 300.0,
    private val metriOraInDiscesa: Double = 500.0,
) {
    fun calcola(distanzaKm: Double, salitaM: Double, discesaM: Double = 0.0): Duration {
        require(distanzaKm >= 0 && salitaM >= 0 && discesaM >= 0) {
            "Distanza e dislivelli non possono essere negativi"
        }
        val inPiano = distanzaKm / kmOraInPiano
        val inDislivello = salitaM / metriOraInSalita + discesaM / metriOraInDiscesa
        return (max(inPiano, inDislivello) + min(inPiano, inDislivello) / 2).hours
    }
}
