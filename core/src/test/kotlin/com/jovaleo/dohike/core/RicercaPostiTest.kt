package com.jovaleo.dohike.core

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Locale

class RicercaPostiTest {

    private val versilia = Punto(44.0, 10.3)
    private val richieste = mutableListOf<String>()
    private var stato = 200
    private var risposta = ""
    private lateinit var server: HttpServer
    private lateinit var ricerca: RicercaPosti

    @Before
    fun accendiServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { scambio ->
            richieste += scambio.requestURI.rawQuery
            val corpo = risposta.toByteArray()
            scambio.sendResponseHeaders(stato, corpo.size.toLong())
            scambio.responseBody.write(corpo)
            scambio.close()
        }
        server.start()
        ricerca = RicercaPosti("http://127.0.0.1:${server.address.port}/search")
    }

    @After
    fun spegniServer() = server.stop(0)

    @Test
    fun `legge una risposta vera e unisce i tratti dello stesso torrente`() {
        val posti = javaClass.getResourceAsStream("/posti/mosceta.xml")!!.use(RicercaPosti::leggi)
        val dove = "Levigliani, Stazzema, Lucca, Toscana"
        assertEquals(
            listOf(
                Luogo("Foce di Mosceta", "passo", dove, Punto(44.0327287, 10.3083292)),
                Luogo("Fosso di Mosceta", "corso d'acqua", dove, Punto(44.0354480, 10.3084036)),
            ),
            posti,
        )
    }

    @Test
    fun `mette prima i posti vicini`() {
        risposta = "<r>" + posto("Lontano, Aosta", 45.9, 7.7) + posto("Vicino, Lucca", 44.1, 10.4) + "</r>"
        assertEquals(listOf("Vicino", "Lontano"), ricerca.cerca("x", versilia).map { it.nome })
    }

    @Test
    fun `la citta viene prima della provincia con lo stesso nome`() {
        risposta = "<r>" + confine("Lucca, Toscana, Italia", 12, 44.02, 10.45) +
            confine("Lucca, Toscana, 55100, Italia", 16, 43.84, 10.50) + "</r>"
        val trovati = ricerca.cerca("lucca", versilia)
        assertEquals(listOf("Lucca" to "comune", "Lucca" to "provincia"), trovati.map { it.nome to it.tipo })
        assertEquals(43.84, trovati[0].punto.latitudine, 1e-6)
    }

    @Test
    fun `scrive la via prima del numero`() {
        risposta = "<r>" + posto("12, Via Roma, Lucca, Toscana, 55100, Italia", 43.84, 10.5) + "</r>"
        val trovato = ricerca.cerca("via roma 12", versilia).single()
        assertEquals("Via Roma 12", trovato.nome)
        assertEquals("Lucca, Toscana", trovato.dove)
    }

    @Test
    fun `la richiesta regge accenti e telefono in italiano`() {
        val prima = Locale.getDefault()
        Locale.setDefault(Locale.ITALY)
        try {
            risposta = "<r/>"
            assertTrue(ricerca.cerca(" Pò & Città ", versilia).isEmpty())
        } finally {
            Locale.setDefault(prima)
        }
        assertEquals(
            "q=P%C3%B2+%26+Citt%C3%A0&format=xml&limit=10&accept-language=it" +
                "&viewbox=9.9000,44.3000,10.7000,43.7000",
            richieste.single(),
        )
    }

    @Test
    fun `non ripete la stessa ricerca e fa passare un secondo tra due diverse`() {
        risposta = "<r/>"
        val inizio = System.nanoTime()
        ricerca.cerca("uno", versilia)
        ricerca.cerca("uno", versilia)
        ricerca.cerca("due", versilia)
        assertEquals(2, richieste.size)
        assertTrue(System.nanoTime() - inizio >= 1_000_000_000L)
    }

    @Test
    fun `se il server rifiuta lo dice e si puo riprovare`() {
        stato = 503
        assertThrows(IOException::class.java) { ricerca.cerca("uno", versilia) }
        stato = 200
        risposta = "<r/>"
        assertTrue(ricerca.cerca("uno", versilia).isEmpty())
    }

    private fun posto(nome: String, lat: Double, lon: Double) =
        """<place lat="$lat" lon="$lon" display_name="$nome" class="x" type="y"/>"""

    /** Un comune o una provincia, che Nominatim distingue solo dal grado. */
    private fun confine(nome: String, grado: Int, lat: Double, lon: Double) =
        """<place lat="$lat" lon="$lon" display_name="$nome" place_rank="$grado" class="boundary" type="administrative"/>"""
}
