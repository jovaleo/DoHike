package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class TestiTest {

    @Test
    fun `sotto il chilometro si usano i metri`() {
        scritto("850 m", Testi.distanza(853.0))
        scritto("990 m", Testi.distanza(994.0))
        scritto("1,0 km", Testi.distanza(996.0))
        scritto("7,8 km", Testi.distanza(7775.0))
    }

    @Test
    fun `il tempo si arrotonda a cinque minuti`() {
        scritto("5 min", Testi.tempo(1.minutes))
        scritto("35 min", Testi.tempo(36.minutes))
        scritto("1 h", Testi.tempo(58.minutes))
        scritto("3 h 30 min", Testi.tempo(210.minutes))
    }

    @Test
    fun `il tempo passato si scrive al minuto`() {
        scritto("0 min", Testi.durata(30.seconds))
        scritto("59 min", Testi.durata(59.minutes))
        scritto("1 h 05 min", Testi.durata(65.minutes))
    }

    @Test
    fun `il peso si scrive in megabyte o gigabyte`() {
        scritto("81 MB", Testi.peso(80_619_433))
        scritto("1 MB", Testi.peso(1000))
        scritto("1,5 GB", Testi.peso(1_461_000_000))
    }

    @Test
    fun `il giorno è quello di chi legge`() {
        val roma = ZoneId.of("Europe/Rome")
        scritto("4 dicembre 2026", Testi.giorno(Instant.parse("2026-12-04T03:31:43Z"), roma))
        scritto("1 gennaio 2027", Testi.giorno(Instant.parse("2026-12-31T23:30:00Z"), roma))
    }

    @Test
    fun `i sentieri del CAI si scrivono una volta sola, con il grado`() {
        fun pezzo(cai: String, grado: Grado) = PezzoPercorso(0.0, 100.0, grado, segnato = true, cai = cai)
        val pezzi = listOf(pezzo("119", Grado.E), pezzo("SAV", Grado.EE), pezzo("119", Grado.E))
        assertEquals("119\u00A0(E), SAV\u00A0(EE)", Testi.sentieri(pezzi))
        assertEquals("", Testi.sentieri(emptyList()))
    }

    /** Lo spazio tra il numero e l'unità è di quelli che non lasciano andare a capo. */
    private fun scritto(atteso: String, testo: String) = assertEquals(atteso.replace(' ', '\u00A0'), testo)
}
