package com.jovaleo.dohike.core

import com.sun.net.httpserver.HttpExchange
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
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.LocalDate
import kotlin.random.Random

class ReleaseAppTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private val nuova = VersioneApp("1.0.36", 36)
    private val apk = Random(36).nextBytes(300_000)

    /** A quale pagina GitHub rimanda chi chiede l'ultima release. */
    private var rimando = "/releases/tag/v1.0.36"

    /** Dopo quanti byte il server chiude ogni collegamento, come quando cade la rete. */
    private var siInterrompeDopo = Int.MAX_VALUE
    private val richieste = mutableListOf<String>()
    private lateinit var server: HttpServer
    private lateinit var release: ReleaseApp
    private lateinit var file: File

    @Before
    fun accendiServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { scambio ->
            val dove = scambio.requestURI.path
            richieste += "${scambio.requestMethod} $dove"
            when (dove) {
                "/releases/latest" -> scambio.rimanda(rimando)
                rimando -> scambio.sendResponseHeaders(200, -1)
                // I file stanno su un altro server, a cui GitHub rimanda ogni volta.
                "/releases/download/v1.0.36/DoHike-1.0.36.apk" -> scambio.rimanda("/deposito")
                "/deposito" -> {
                    val da = scambio.requestHeaders.getFirst("Range")?.removeSurrounding("bytes=", "-")?.toInt() ?: 0
                    scambio.sendResponseHeaders(if (da > 0) 206 else 200, (apk.size - da).toLong())
                    scambio.responseBody.write(apk, da, minOf(siInterrompeDopo, apk.size - da))
                }
                else -> scambio.sendResponseHeaders(404, -1)
            }
            scambio.close()
        }
        server.start()
        release = ReleaseApp("http://127.0.0.1:${server.address.port}/releases", attesaMs = 1)
        file = File(cartella.root, "condivisi/DoHike.apk")
    }

    @After
    fun spegniServer() = server.stop(0)

    @Test
    fun `trova l'ultima release senza scaricare niente`() {
        assertEquals(nuova, release.ultima())
        assertTrue(richieste.toString(), richieste.all { it.startsWith("HEAD ") })
    }

    @Test
    fun `se non trova una release con un numero lo dice`() {
        // Senza release GitHub rimanda all'elenco vuoto.
        for (altro in listOf("/releases", "/releases/tag/prova", "/releases/tag/v1.0.36-beta")) {
            rimando = altro
            assertThrows(altro, IOException::class.java) { release.ultima() }
        }
        server.stop(0)
        assertThrows(IOException::class.java) { release.ultima() }
    }

    @Test
    fun `le release si chiamano come le cerca l'app`() {
        // Se cambiano nome, le app già installate non si accorgono più di quelle nuove.
        val flusso = File("../.github/workflows/android.yml").readText().replace("\${{ github.run_number }}", "36")
        assertTrue("tag_name: v1.0.36\n" in flusso)
        assertTrue("\"pubblica/DoHike-1.0.36.apk\"" in flusso)
    }

    @Test
    fun `propone solo una versione più nuova di quella installata`() {
        assertTrue(nuova.daProporre(35, MAI, OGGI))
        assertTrue(nuova.daProporre(9, MAI, OGGI))
        assertFalse(nuova.daProporre(36, MAI, OGGI))
        assertFalse(nuova.daProporre(37, MAI, OGGI))
    }

    @Test
    fun `dopo un «Non ora» aspetta il giorno dopo o una versione ancora più nuova`() {
        assertFalse(nuova.daProporre(34, Rimandata(36, OGGI), OGGI))
        assertTrue(nuova.daProporre(34, Rimandata(36, OGGI), OGGI.plusDays(1)))
        assertTrue(nuova.daProporre(34, Rimandata(35, OGGI), OGGI))
        assertFalse("intanto si è installata", nuova.daProporre(36, Rimandata(36, OGGI), OGGI.plusDays(1)))
    }

    @Test
    fun `scarica l'APK e dice a che punto è`() {
        val passi = mutableListOf<Pair<Long, Long>>()
        release.scarica(nuova, file) { byte, totale ->
            assertFalse("il file c'è solo quando è completo", file.exists())
            passi += byte to totale
            true
        }
        assertArrayEquals(apk, file.readBytes())
        assertTrue(passi.size > 1)
        assertTrue(passi.all { it.second == apk.size.toLong() })
        assertEquals(apk.size.toLong(), passi.last().first)
    }

    @Test
    fun `se la rete cade riprende da dove era`() {
        siInterrompeDopo = 120_000
        release.scarica(nuova, file) { _, _ -> true }
        assertArrayEquals(apk, file.readBytes())
        assertEquals(3, richieste.count { it == "GET /deposito" })
    }

    @Test
    fun `se si annulla o la release non c'è più non resta nulla`() {
        assertThrows(IOException::class.java) { release.scarica(nuova, file) { byte, _ -> byte < 100_000 } }
        assertThrows(IOException::class.java) { release.scarica(VersioneApp("1.0.40", 40), file) { _, _ -> true } }
        assertEquals(emptyList<String>(), file.parentFile.list()!!.toList())
    }

    private fun HttpExchange.rimanda(dove: String) {
        responseHeaders.add("Location", dove)
        sendResponseHeaders(302, -1)
    }

    private companion object {
        val OGGI: LocalDate = LocalDate.of(2026, 12, 29)

        /** Quello che c'è sul telefono se non si è mai detto «Non ora». */
        val MAI = Rimandata(0, LocalDate.EPOCH)
    }
}
