package com.jovaleo.dohike.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ColoriSentieriTest {

    private fun rosso(argb: Long): Long {
        val punti = intArrayOf(argb.toInt())
        sentieriRossi(punti)
        return punti[0].toLong() and 0xFFFFFFFF
    }

    @Test
    fun `gli itinerari di ogni tipo diventano rossi`() {
        assertEquals("locale", 0xFFDB0000, rosso(0xFF8C00DB))
        assertEquals("regionale", 0xFFFC0505, rosso(0xFFFCA305))
        assertEquals("nazionale", 0xFFEB1414, rosso(0xFF142EEB))
    }

    @Test
    fun `i sentieri del CAI, i cartellini e le scritte restano come sono`() {
        for (colore in listOf(0xFFD00000, 0xFFFFFFFF, 0xFF000000, 0xFF808080)) assertEquals(colore, rosso(colore))
    }

    @Test
    fun `la trasparenza non cambia`() {
        assertEquals(0x80DB0000, rosso(0x808C00DB))
        assertEquals(0x00000000, rosso(0x00000000))
    }

    @Test
    fun `su un'immagine già rossa non c'è più niente da cambiare`() {
        val caso = Random(1)
        val punti = IntArray(1000) { caso.nextInt() }
        assertTrue(sentieriRossi(punti))
        val rossi = punti.copyOf()
        assertFalse(sentieriRossi(punti))
        assertArrayEquals(rossi, punti)
    }
}
