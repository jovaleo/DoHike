package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PercorsoApertoTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private val tappe = listOf(Punto(44.0343, 10.3216), Punto(44.05, 10.33))
    private val percorso = Percorso(
        listOf(PuntoPercorso(tappe[0], 0.0, 900.0), PuntoPercorso(tappe[1], 1_900.0, 1_000.0)),
        1_900.0, 100.0, 0.0, emptyList(),
    )

    @Test
    fun `alla riapertura ritrova punti e tracciato`() {
        PercorsoAperto(cartella.root).apply {
            ricorda(Itinerario(tappe))
            ricorda(this@PercorsoApertoTest.percorso)
        }
        val riaperto = PercorsoAperto(cartella.root)
        assertEquals(Itinerario(tappe), riaperto.itinerario)
        assertEquals(tappe, riaperto.percorso?.punti?.map { it.punto })
    }

    @Test
    fun `alla riapertura ritrova anche il ritorno`() {
        val andata = Itinerario(tappe + Punto(44.06123456789, 10.34))
        val altrove = Punto(44.04, 10.35)
        for (uno in listOf(andata, andata.conRitorno(), andata.conRitorno().aggiungi(altrove), Itinerario(tappe).conRitorno())) {
            PercorsoAperto(cartella.root).ricorda(uno)
            assertEquals(uno, PercorsoAperto(cartella.root).itinerario)
        }
    }

    @Test
    fun `legge i punti lasciati dalle versioni di prima`() {
        cartella.root.resolve("tappe.txt").writeText("44.0343 10.3216\n44.05 10.33")
        assertEquals(Itinerario(tappe), PercorsoAperto(cartella.root).itinerario)
    }

    @Test
    fun `cambiando i punti il tracciato di prima non vale piu`() {
        val aperto = PercorsoAperto(cartella.root)
        assertTrue(aperto.maiUsato)
        assertNull(aperto.percorso)
        aperto.ricorda(percorso)
        aperto.ricorda(Itinerario())
        assertNull(aperto.percorso)
        assertEquals(Itinerario(), aperto.itinerario)
        assertFalse(aperto.maiUsato)
    }
}
