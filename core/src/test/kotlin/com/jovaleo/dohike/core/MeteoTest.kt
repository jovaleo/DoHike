package com.jovaleo.dohike.core

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.LocalDateTime
import java.time.ZoneId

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
    fun `le ore sono quelle del posto, e se il fuso manca quelle del telefono`() {
        assertEquals(ZoneId.of("Europe/Rome"), previsioni.fuso)
        assertEquals(ZoneId.of("Asia/Kathmandu"), Meteo.leggi(risposta.replace("Europe/Rome", "Asia/Kathmandu")).fuso)
        val senzaPosto = risposta.substringAfter("\n\n")
        assertEquals(ZoneId.systemDefault(), Meteo.leggi(senzaPosto).fuso)
        assertEquals(previsioni.ore, Meteo.leggi(senzaPosto).ore)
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
    fun `avvisa di temporali, neve e vento forte`() {
        fun ora(codice: Int, raffiche: Double?) = OraMeteo(alle(9), 5.0, null, raffiche, codice)
        assertNull(Meteo.pericolo(previsioni.ore))
        assertNull(Meteo.pericolo(emptyList()))
        assertEquals("raffiche 77 km/h", Meteo.pericolo(listOf(ora(3, 77.4), ora(3, 20.0))))
        assertEquals("temporali", Meteo.pericolo(listOf(ora(73, 30.0), ora(96, null))))
        assertEquals("rovesci di neve, raffiche 60 km/h", Meteo.pericolo(listOf(ora(85, 60.0))))
    }

    @Test
    fun `mostra il resto di oggi e il giorno di domani, senza la notte`() {
        val ore = List(48) { OraMeteo(LocalDateTime.of(2026, 12, 27, 0, 0).plusHours(it.toLong()), 5.0, null, null, 0) }
        val righe = Meteo.oreDaMostrare(Previsioni(ore, emptyList()), alle(20, 30)).lines()
        assertEquals(listOf("Oggi", "20:00  sereno, 5°", "21:00  sereno, 5°", "", "Domani", "5:00  sereno, 5°"), righe.take(6))
        assertEquals("21:00  sereno, 5°", righe.last())
        assertEquals("Domani", Meteo.oreDaMostrare(Previsioni(ore, emptyList()), alle(23)).lines().first())
    }

    @Test
    fun `chiede una volta l'ora, e senza rete tiene le previsioni di prima`() {
        var richieste = 0
        var minuti = 0L
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { scambio ->
            richieste++
            val corpo = risposta.toByteArray()
            scambio.sendResponseHeaders(200, corpo.size.toLong())
            scambio.responseBody.write(corpo)
            scambio.close()
        }
        server.start()
        val meteo = Meteo("http://127.0.0.1:${server.address.port}/") { minuti * 60_000_000_000 }
        val cima = Punto(44.04, 10.32)
        assertEquals(previsioni, meteo.previsioni(cima, 1200.0))
        minuti = 59
        meteo.previsioni(cima, 1200.0)
        assertEquals(1, richieste)
        minuti = 61
        meteo.previsioni(cima, 1200.0)
        assertEquals(2, richieste)

        server.stop(0)
        minuti = 200
        assertEquals(previsioni, meteo.previsioni(cima, 1200.0))
        assertThrows(IOException::class.java) { meteo.previsioni(Punto(45.0, 11.0), 100.0) }
    }

    @Test
    fun `una risposta senza previsioni e un errore`() {
        assertThrows(IOException::class.java) { Meteo.leggi("""{"error":true}""") }
    }
}
