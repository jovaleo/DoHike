package com.jovaleo.dohike.core

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress

class ArchivioZoneTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private val dati = ByteArray(200_000) { it.toByte() }
    private val toscana = Punto(44.03, 10.32)
    private val zona = Zona("E10_N40")
    private lateinit var server: HttpServer
    private lateinit var archivio: ArchivioZone

    /** Dopo quanti byte il server chiude ogni collegamento, come quando cade la rete. */
    private var siInterrompeDopo = Int.MAX_VALUE
    private var richieste = 0

    @Before
    fun accendiServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { richiesta ->
            val esiste = richiesta.requestURI.path == "/E10_N40.rd5"
            when {
                !esiste -> richiesta.sendResponseHeaders(404, -1)
                richiesta.requestMethod == "HEAD" -> {
                    richiesta.responseHeaders.add("Content-Length", dati.size.toString())
                    richiesta.sendResponseHeaders(200, -1)
                }
                else -> {
                    richieste++
                    val da = richiesta.requestHeaders.getFirst("Range")?.removeSurrounding("bytes=", "-")?.toInt() ?: 0
                    richiesta.sendResponseHeaders(if (da > 0) 206 else 200, (dati.size - da).toLong())
                    richiesta.responseBody.write(dati, da, minOf(siInterrompeDopo, dati.size - da))
                }
            }
            richiesta.close()
        }
        server.start()
        archivio = ArchivioZone(cartella.root, "http://127.0.0.1:${server.address.port}/", attesaMs = 1)
    }

    @After
    fun spegniServer() = server.stop(0)

    @Test
    fun `trova le zone che servono`() {
        assertEquals(listOf(zona), ArchivioZone.necessarie(listOf(toscana)))
        assertEquals(listOf(Zona("W75_S15")), ArchivioZone.necessarie(listOf(Punto(-13.2, -72.0))))
        assertEquals(emptyList<Zona>(), ArchivioZone.necessarie(emptyList()))
    }

    @Test
    fun `vicino al confine serve anche la zona accanto`() {
        assertEquals(
            setOf(Zona("E5_N40"), Zona("E10_N40")),
            ArchivioZone.necessarie(listOf(Punto(44.2, 10.01))).toSet(),
        )
    }

    @Test
    fun `scarica la zona una volta sola`() {
        assertEquals(listOf(zona), archivio.mancanti(listOf(toscana)))
        assertEquals(dati.size.toLong(), archivio.dimensione(zona))
        var ultimo = 0L
        archivio.scarica(zona) { ultimo = it; true }
        assertEquals(dati.size.toLong(), ultimo)
        assertArrayEquals(dati, File(cartella.root, "E10_N40.rd5").readBytes())
        assertEquals(emptyList<Zona>(), archivio.mancanti(listOf(toscana)))
    }

    @Test
    fun `se si annulla non resta nulla`() {
        assertThrows(IOException::class.java) { archivio.scarica(zona) { false } }
        assertTrue(cartella.root.list()!!.isEmpty())
    }

    @Test
    fun `se la rete cade riprende da dove era`() {
        siInterrompeDopo = 70_000
        archivio.scarica(zona) { true }
        assertArrayEquals(dati, File(cartella.root, "E10_N40.rd5").readBytes())
        assertEquals(3, richieste)
    }

    @Test
    fun `se si annulla mentre manca la rete non riprova`() {
        siInterrompeDopo = 0
        assertThrows(IOException::class.java) { archivio.scarica(zona) { richieste < 2 } }
        assertEquals(2, richieste)
        assertTrue(cartella.root.list()!!.isEmpty())
    }

    @Test
    fun `se il server non ha la zona non resta nulla`() {
        assertThrows(IOException::class.java) { archivio.scarica(Zona("E0_N0")) { true } }
        assertTrue(cartella.root.list()!!.isEmpty())
    }
}
