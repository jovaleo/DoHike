package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PercorsoTest {

    /** Un punto ogni 0,001 gradi di latitudine, circa 111 metri. */
    private fun su(passi: Int, fuori: Double = 0.0) = Punto(44.03 + passi * 0.001, 10.32 + fuori)

    private fun percorso(punti: List<Punto>): Percorso {
        var metri = 0.0
        val conMetri = punti.mapIndexed { i, punto ->
            if (i > 0) metri += punto.distanzaDa(punti[i - 1])
            PuntoPercorso(punto, metri, 1000.0)
        }
        return Percorso(conMetri, metri, 0.0, 0.0, emptyList(), null)
    }

    private fun controlla(attesi: List<Double>, percorso: Percorso, tappe: List<Punto>) {
        val trovati = percorso.metriDelleTappe(tappe)
        assertEquals(attesi.size, trovati.size)
        attesi.zip(trovati).forEach { (atteso, trovato) -> assertEquals(atteso * PASSO_M, trovato, 2.0) }
    }

    private val salita = percorso((0..10).map { su(it) })
    private val andataERitorno = percorso(((0..10) + (9 downTo 0)).map { su(it) })

    @Test
    fun `le tappe stanno dove il percorso ci passa piu vicino`() {
        controlla(listOf(0.0, 3.5, 7.0, 10.0), salita, listOf(su(0), Punto(44.0335, 10.3205), su(7, 0.0005), su(10)))
    }

    @Test
    fun `partenza e arrivo stanno ai capi, anche se coincidono`() {
        controlla(emptyList(), salita, emptyList())
        controlla(listOf(0.0), salita, listOf(su(0)))
        controlla(listOf(0.0, 10.0), salita, listOf(su(0), su(10)))
        controlla(listOf(0.0, 10.0, 20.0), andataERitorno, listOf(su(0), su(10), su(0)))
    }

    @Test
    fun `nell'andata e ritorno conta l'ordine delle tappe`() {
        controlla(listOf(0.0, 4.0, 10.0, 20.0), andataERitorno, listOf(su(0), su(4), su(10), su(0)))
        controlla(listOf(0.0, 10.0, 16.0, 20.0), andataERitorno, listOf(su(0), su(10), su(4), su(0)))
        controlla(listOf(0.0, 4.0, 10.0, 16.0, 20.0), andataERitorno, listOf(su(0), su(4), su(10), su(4), su(0)))
    }

    @Test
    fun `la stessa tappa due volte di fila sta nello stesso posto`() {
        controlla(listOf(0.0, 4.0, 4.0, 10.0), salita, listOf(su(0), su(4), su(4), su(10)))
    }

    private companion object {
        const val PASSO_M = 111.195
    }
}
