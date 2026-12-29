package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CronologiaTest {

    private val storia = Cronologia("").apply {
        cambia("a")
        cambia("ab")
    }

    @Test
    fun `si annulla e si rimette un cambiamento alla volta`() {
        storia.annulla()
        assertEquals("a", storia.attuale)
        storia.annulla()
        assertEquals("", storia.attuale)
        assertFalse(storia.puoAnnullare)
        storia.ripeti()
        storia.ripeti()
        assertEquals("ab", storia.attuale)
        assertFalse(storia.puoRipetere)
        assertTrue(storia.puoAnnullare)
    }

    @Test
    fun `dopo un cambiamento nuovo quello annullato non torna`() {
        storia.annulla()
        storia.cambia("ac")
        assertFalse(storia.puoRipetere)
        storia.annulla()
        assertEquals("a", storia.attuale)
    }

    @Test
    fun `senza niente da annullare o rimettere non succede nulla`() {
        val nuova = Cronologia("")
        nuova.annulla()
        nuova.ripeti()
        nuova.cambia("")
        assertEquals("", nuova.attuale)
        assertFalse(nuova.puoAnnullare)
        assertFalse(nuova.puoRipetere)
    }

    @Test
    fun `ricorda molti cambiamenti ma non tutti`() {
        val lunga = Cronologia(0)
        for (i in 1..1000) lunga.cambia(i)
        while (lunga.puoAnnullare) lunga.annulla()
        assertEquals(800, lunga.attuale)
    }
}
