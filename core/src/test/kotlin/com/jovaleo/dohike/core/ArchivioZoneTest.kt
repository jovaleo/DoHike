package com.jovaleo.dohike.core

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import java.nio.ByteBuffer
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class ArchivioZoneTest {

    @get:Rule
    val cartella = TemporaryFolder()

    /** Dati veri della Pania, preparati da BRouter il 27 dicembre 2026. */
    private val dati = javaClass.getResource("/zone/E10_N40.rd5")!!.readBytes()
    private val preparati = Instant.parse("2026-12-27T02:45:28.511Z")

    /** Quello che c'è sul server, e quando ci è arrivato. */
    private val file = mutableMapOf("/E10_N40.rd5" to dati)
    private var pubblicati = Instant.parse("2026-12-27T01:30:00Z")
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
            val dati = file[richiesta.requestURI.path]
            richiesta.responseHeaders.add("Last-Modified", DATA_HTTP.format(pubblicati))
            when {
                dati == null -> richiesta.sendResponseHeaders(404, -1)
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
    fun `dice quanto occupano i dati e di quando sono i più vecchi`() {
        assertNull(archivio.versione())
        archivio.scarica(zona) { true }
        assertEquals(Versione(dati.size.toLong(), preparati), archivio.versione())

        val vecchi = Instant.parse("2026-10-01T00:00:00Z")
        File(cartella.root, "E5_N45.rd5").writeBytes(preparati(vecchi))
        assertEquals(Versione(2L * dati.size, vecchi), archivio.versione())
    }

    @Test
    fun `aggiorna solo le zone di cui sono usciti dati più nuovi`() {
        archivio.scarica(zona) { true }
        assertNull(archivio.piuNuova())

        // Un'altra zona sul telefono, più vecchia di quella sul server.
        val altra = File(cartella.root, "E5_N45.rd5").apply { writeBytes(preparati(Instant.EPOCH)) }
        altra.setLastModified(Instant.parse("2026-10-01T00:00:00Z").toEpochMilli())
        file["/E5_N45.rd5"] = dati
        assertEquals(Versione(dati.size.toLong(), pubblicati), archivio.piuNuova())

        richieste = 0
        val passi = mutableListOf<Pair<Long, Long>>()
        archivio.aggiorna { byte, totale -> passi += byte to totale; true }
        assertEquals(1, richieste)
        assertEquals(dati.size.toLong() to dati.size.toLong(), passi.last())
        assertArrayEquals(dati, altra.readBytes())
        assertNull(archivio.piuNuova())
        assertEquals(preparati, archivio.versione()!!.data)
    }

    @Test
    fun `aggiornando più zone il conto va avanti, e se ci si ferma restano i dati di prima`() {
        file["/E5_N45.rd5"] = dati
        for (nome in listOf("E10_N40", "E5_N45")) {
            File(cartella.root, "$nome.rd5").run {
                writeBytes(preparati(Instant.EPOCH))
                setLastModified(Instant.parse("2026-10-01T00:00:00Z").toEpochMilli())
            }
        }
        val tutto = 2L * dati.size
        assertEquals(tutto, archivio.piuNuova()!!.byte)

        val passi = mutableListOf<Long>()
        // Si annulla a metà della seconda: la prima è già a posto.
        assertThrows(IOException::class.java) {
            archivio.aggiorna { byte, totale -> passi += byte; totale == tutto && byte < tutto * 3 / 4 }
        }
        assertEquals(passi.sorted(), passi)
        assertArrayEquals(dati, File(cartella.root, "E10_N40.rd5").readBytes())
        assertArrayEquals(preparati(Instant.EPOCH), File(cartella.root, "E5_N45.rd5").readBytes())
        assertEquals("resta solo l'altra", dati.size.toLong(), archivio.piuNuova()!!.byte)

        archivio.aggiorna { _, totale -> totale == dati.size.toLong() }
        assertNull(archivio.piuNuova())
        assertEquals(setOf("E10_N40.rd5", "E5_N45.rd5"), cartella.root.list()!!.toSet())
    }

    @Test
    fun `non sostituisce dati buoni con altri che il motore non sa leggere`() {
        archivio.scarica(zona) { true }
        pubblicati = Instant.parse("2027-03-01T00:00:00Z")
        val diUnFormatoNuovo = dati.copyOf().also { it[1] = 12 }
        file["/E10_N40.rd5"] = diUnFormatoNuovo
        assertNotNull(archivio.piuNuova())
        assertThrows(DatiTroppoNuovi::class.java) { archivio.aggiorna { _, _ -> true } }

        for (rovinati in listOf(ByteArray(200_000) { it.toByte() }, dati.copyOf(150_000), ByteArray(10))) {
            file["/E10_N40.rd5"] = rovinati
            assertThrows(IOException::class.java) { archivio.aggiorna { _, _ -> true } }
        }
        assertArrayEquals(dati, File(cartella.root, "E10_N40.rd5").readBytes())
        assertEquals(1, cartella.root.list()!!.size)
    }

    @Test
    fun `toglie gli scaricamenti lasciati a metà`() {
        archivio.scarica(zona) { true }
        for (nome in listOf("E10_N40.parziale", "E10_N40.rd5.parziale")) {
            File(cartella.root, nome).run {
                writeText("metà")
                setLastModified(System.currentTimeMillis() - 2 * 60 * 60 * 1000)
            }
        }
        val inArrivo = File(cartella.root, "E5_N45.rd5.parziale").apply { writeText("sta arrivando") }
        archivio.riordina()
        assertEquals(setOf("E10_N40.rd5", inArrivo.name), cartella.root.list()!!.toSet())
    }

    @Test
    fun `se il server non ha la zona non resta nulla`() {
        assertThrows(IOException::class.java) { archivio.scarica(Zona("E0_N0")) { true } }
        assertTrue(cartella.root.list()!!.isEmpty())
    }

    /** Gli stessi dati, con un'altra data: sta dopo l'ultimo pezzo, il cui posto è scritto nell'indice all'inizio. */
    private fun preparati(quando: Instant): ByteArray {
        val altri = ByteBuffer.wrap(dati.copyOf())
        val fine = (altri.getLong(24 * 8) and 0xffffffffffffL).toInt()
        return altri.putLong(fine, quando.toEpochMilli()).array()
    }

    private companion object {
        val DATA_HTTP: DateTimeFormatter = DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC)
    }
}
