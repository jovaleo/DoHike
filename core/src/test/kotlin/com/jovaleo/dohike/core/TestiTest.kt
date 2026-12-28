package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class TestiTest {

    @Test
    fun `sotto il chilometro si usano i metri`() {
        assertEquals("850 m", Testi.distanza(853.0))
        assertEquals("990 m", Testi.distanza(994.0))
        assertEquals("1,0 km", Testi.distanza(996.0))
        assertEquals("7,8 km", Testi.distanza(7775.0))
    }

    @Test
    fun `il tempo si arrotonda a cinque minuti`() {
        assertEquals("5 min", Testi.tempo(1.minutes))
        assertEquals("35 min", Testi.tempo(36.minutes))
        assertEquals("1 h", Testi.tempo(58.minutes))
        assertEquals("3 h 30 min", Testi.tempo(210.minutes))
    }

    @Test
    fun `il tempo passato si scrive al minuto`() {
        assertEquals("0 min", Testi.durata(30.seconds))
        assertEquals("59 min", Testi.durata(59.minutes))
        assertEquals("1 h 05 min", Testi.durata(65.minutes))
    }

    @Test
    fun `il peso si scrive in megabyte o gigabyte`() {
        assertEquals("81 MB", Testi.peso(80_619_433))
        assertEquals("1 MB", Testi.peso(1000))
        assertEquals("1,5 GB", Testi.peso(1_461_000_000))
    }
}
