package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImpiantiTest {

    private val impianti = Impianti.leggi()

    @Test
    fun `la funivia della Doganaccia sale da Cutigliano`() {
        val funivia = impianti.single { it.nome == "Cutigliano-Doganaccia" }
        assertEquals(TipoImpianto.FUNIVIA, funivia.tipo)
        assertTrue(funivia.punti.first().distanzaDa(Punto(44.0996, 10.7580)) < 50)
        assertTrue(funivia.punti.last().distanzaDa(Punto(44.1218, 10.7768)) < 50)
        assertTrue(funivia.versoCerto)
    }

    @Test
    fun `i punti vanno dal basso in alto anche dove OpenStreetMap li ha al contrario`() {
        fun sale(nome: String, da: Punto, a: Punto) {
            val impianto = impianti.single { it.nome == nome }
            assertTrue(nome, impianto.versoCerto)
            assertTrue(nome, impianto.punti.first().distanzaDa(da) < 100)
            assertTrue(nome, impianto.punti.last().distanzaDa(a) < 100)
        }
        sale("Funivia Trapani Erice", da = Punto(38.0244, 12.5512), a = Punto(38.0365, 12.5824))
        sale("Passo Stelvio - Trincerone", da = Punto(46.5273, 10.4522), a = Punto(46.5179, 10.4584))
        sale("Trincerone - Livrio", da = Punto(46.5179, 10.4584), a = Punto(46.5129, 10.4659))
    }

    @Test
    fun `solo di due non si sa da che parte salgono`() {
        // Il primo è in piano; del secondo le fonti dicono cose diverse.
        assertEquals(
            setOf("Pradüc", "Naifjoch - Passo di Nova II"),
            impianti.filterNot { it.versoCerto }.map { it.nome }.toSet(),
        )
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
