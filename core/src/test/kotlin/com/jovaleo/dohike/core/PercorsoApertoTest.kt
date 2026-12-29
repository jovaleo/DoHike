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
        1_900.0, 100.0, 0.0, emptyList(), null,
    )

    @Test
    fun `alla riapertura ritrova punti e tracciato`() {
        PercorsoAperto(cartella.root).apply {
            ricorda(this@PercorsoApertoTest.tappe)
            ricorda(this@PercorsoApertoTest.percorso)
        }
        val riaperto = PercorsoAperto(cartella.root)
        assertEquals(tappe, riaperto.tappe)
        assertEquals(tappe, riaperto.percorso?.punti?.map { it.punto })
    }

    @Test
    fun `cambiando i punti il tracciato di prima non vale piu`() {
        val aperto = PercorsoAperto(cartella.root)
        assertTrue(aperto.maiUsato)
        assertNull(aperto.percorso)
        aperto.ricorda(percorso)
        aperto.ricorda(emptyList())
        assertNull(aperto.percorso)
        assertEquals(emptyList<Punto>(), aperto.tappe)
        assertFalse(aperto.maiUsato)
    }
}
