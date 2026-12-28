package com.jovaleo.dohike.core

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class ArchivioMappeTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private val mappa = Random(1).nextBytes(500_000)
    private val file = mutableMapOf<String, ByteArray>()
    private val richieste = mutableListOf<String?>()

    /** Se non è nullo, il server chiude il collegamento dopo tanti byte. */
    private var siInterrompeDopo: Int? = null
    private lateinit var server: HttpServer
    private lateinit var base: String
    private lateinit var archivio: ArchivioMappe

    @Before
    fun accendiServer() {
        file["/mapsV5/europe/Italy-North.zip"] = zip("Italy-North_oam.osm.map" to mappa)
        file["/themes/elevate/Elevate.zip"] = zip("Elevate.xml" to "tema".toByteArray(), "ele-res/a.svg" to byteArrayOf(1))
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/") { scambio ->
            val tutto = file[scambio.requestURI.path]
            val range = scambio.requestHeaders.getFirst("Range")
            richieste += range
            if (tutto == null) {
                scambio.sendResponseHeaders(404, -1)
            } else {
                val inizio = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
                scambio.sendResponseHeaders(if (range == null) 200 else 206, (tutto.size - inizio).toLong())
                val fine = minOf(tutto.size, inizio + (siInterrompeDopo ?: tutto.size))
                scambio.responseBody.write(tutto, inizio, fine - inizio)
                scambio.responseBody.flush()
            }
            scambio.close()
        }
        server.start()
        base = "http://127.0.0.1:${server.address.port}"
        archivio = ArchivioMappe(cartella.root, base)
    }

    @After
    fun spegniServer() = server.stop(0)

    @Test
    fun `scarica mappa e tema e poi li ritrova`() {
        assertTrue(archivio.presenti().isEmpty())
        var ultimo = 0L
        archivio.scarica(MappaOffline.ITALIA_NORD) { ultimo = it; true }
        assertEquals(listOf(MappaOffline.ITALIA_NORD), archivio.presenti())
        assertArrayEquals(mappa, archivio.file(MappaOffline.ITALIA_NORD).readBytes())
        assertEquals("tema", archivio.tema.readText())
        assertTrue(File(cartella.root, "tema/ele-res/a.svg").exists())
        assertTrue(ultimo > 400_000)

        archivio.elimina(MappaOffline.ITALIA_NORD)
        assertTrue(archivio.presenti().isEmpty())
    }

    @Test
    fun `se si annulla o il file manca non resta nulla`() {
        assertThrows(IOException::class.java) { archivio.scarica(MappaOffline.ITALIA_NORD) { false } }
        assertThrows(IOException::class.java) { archivio.scarica(MappaOffline.ITALIA_SUD) { true } }
        assertTrue(archivio.presenti().isEmpty())
        assertFalse(cartella.root.listFiles()!!.any { it.name.endsWith(".parziale") })
    }

    @Test
    fun `un tema con nomi pericolosi si rifiuta`() {
        file["/themes/elevate/Elevate.zip"] = zip("../fuori.xml" to byteArrayOf(1))
        assertThrows(IOException::class.java) { archivio.scarica(MappaOffline.ITALIA_NORD) { true } }
        assertFalse(File(cartella.root, "fuori.xml").exists())
    }

    @Test
    fun `se la rete cade riprende da dove era`() {
        siInterrompeDopo = 200_000
        val letto = FlussoConRipresa("$base/mapsV5/europe/Italy-North.zip", attesaMs = 1).use { it.readBytes() }
        assertArrayEquals(file["/mapsV5/europe/Italy-North.zip"], letto)
        assertTrue(richieste.size >= 3)
        assertTrue(richieste.drop(1).all { it != null })
    }

    @Test
    fun `se la rete non torna smette di provare`() {
        siInterrompeDopo = 0
        assertThrows(IOException::class.java) {
            FlussoConRipresa("$base/mapsV5/europe/Italy-North.zip", tentativi = 3, attesaMs = 1).use { it.readBytes() }
        }
        assertEquals(3, richieste.size)
    }

    private fun zip(vararg voci: Pair<String, ByteArray>): ByteArray {
        val uscita = ByteArrayOutputStream()
        ZipOutputStream(uscita).use { zip ->
            for ((nome, contenuto) in voci) {
                zip.putNextEntry(ZipEntry(nome))
                zip.write(contenuto)
            }
        }
        return uscita.toByteArray()
    }
}
