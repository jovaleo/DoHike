package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImpiantiTest {

    private val impianti = Impianti.leggi()

    @Test
    fun `la funivia della Doganaccia parte da Cutigliano`() {
        val funivia = impianti.single { it.nome == "Cutigliano-Doganaccia" }
        assertEquals(TipoImpianto.FUNIVIA, funivia.tipo)
        val capi = listOf(funivia.punti.first(), funivia.punti.last())
        assertTrue(capi.any { it.distanzaDa(Punto(44.0996, 10.7580)) < 50 })
        assertTrue(capi.any { it.distanzaDa(Punto(44.1218, 10.7768)) < 50 })
    }

    @Test
    fun `ci sono impianti di ogni tipo e nessuno e troppo corto o troppo lungo`() {
        assertEquals(TipoImpianto.entries.toSet(), impianti.map { it.tipo }.toSet())
        for (impianto in impianti) {
            val lungo = impianto.punti.zipWithNext { a, b -> a.distanzaDa(b) }.sum()
            assertTrue("${impianto.nome}: $lungo m", lungo in 50.0..6_000.0)
        }
    }

    @Test
    fun `sceglie quelli del riquadro che si guarda`() {
        val abetone = impianti.filter { it.puoToccare(44.10, 10.60, 44.16, 10.72) }
        assertTrue(abetone.any { it.nome == "Le Regine - Selletta" })
        assertFalse(abetone.any { it.nome == "Cutigliano-Doganaccia" })
    }
}
