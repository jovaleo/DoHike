package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.time.LocalDateTime

class MeteoTest {

    // Scritta secondo la documentazione di Open-Meteo.
    private val risposta = """
        latitude,longitude,elevation,utc_offset_seconds,timezone,timezone_abbreviation
        44.04,10.32,1200.0,3600,Europe/Rome,CET

        time,temperature_2m (°C),precipitation_probability (%),weather_code (wmo code),wind_gusts_10m (km/h)
        2026-12-27T09:00,-0.6,0,1,20.2
        2026-12-27T10:00,2.4,35,61,44.6
        2026-12-27T11:00,3.0,NaN,3,30.0
        2026-12-27T12:00,NaN,10,3,30.0

        time,sunset (iso8601)
        2026-12-27,2026-12-27T16:48
        2026-12-28,2026-12-28T16:49
    """.trimIndent()

    private val previsioni = Meteo.leggi(risposta)

    private fun alle(ora: Int, minuto: Int = 0) = LocalDateTime.of(2026, 12, 27, ora, minuto)

    @Test
    fun `legge ore e tramonti e salta le righe incomplete`() {
        assertEquals(3, previsioni.ore.size)
        assertEquals(OraMeteo(alle(10), 2.4, 35.0, 44.6, 61), previsioni.ore[1])
        assertNull(previsioni.ore[2].probabilitaPioggia)
        assertEquals(alle(16, 48), previsioni.prossimoTramonto(alle(9)))
        assertEquals(LocalDateTime.of(2026, 12, 28, 16, 49), previsioni.prossimoTramonto(alle(17)))
    }

    @Test
    fun `prende solo le ore dell'uscita e riassume le peggiori`() {
        val ore = previsioni.tra(alle(9, 30), alle(10, 30))
        assertEquals(listOf(alle(9), alle(10)), ore.map { it.ora })
        assertEquals("pioggia, da -1° a 2°, pioggia 35%, raffiche 45 km/h", Meteo.riassunto(ore))
    }

    @Test
    fun `la riga di un'ora e corta e salta i dati che mancano`() {
        assertEquals("pioggia, 2°, 35%, 45 km/h", Meteo.riga(previsioni.ore[1]))
        assertEquals("coperto, 3°, 30 km/h", Meteo.riga(previsioni.ore[2]))
    }

    @Test
    fun `una risposta senza previsioni e un errore`() {
        assertThrows(IOException::class.java) { Meteo.leggi("""{"error":true}""") }
    }
}
