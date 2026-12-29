package com.jovaleo.dohike.core

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class ArchivioMappeTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private val diDicembre = Instant.parse("2026-12-04T03:31:43Z")
    private val mappa = mappa(diDicembre)
    private val file = mutableMapOf<String, ByteArray>()
    private val richieste = mutableListOf<String?>()

    /** Quando i file sono arrivati sul server. */
    private var pubblicata = Instant.parse("2026-12-04T07:12:15Z")

    /** Se non è nullo, il server chiude il collegamento dopo tanti byte. */
    private var siInterrompeDopo: Int? = null
    private lateinit var server: HttpServer
    private lateinit var base: String
    private lateinit var archivio: ArchivioMappe

    @Before
    fun accendiServer() {
        pubblica(mappa)
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/") { scambio ->
            val tutto = file[scambio.requestURI.path]
            val range = scambio.requestHeaders.getFirst("Range")
            richieste += range
            scambio.responseHeaders.add("Last-Modified", DATA_HTTP.format(pubblicata))
            if (tutto == null) {
                scambio.sendResponseHeaders(404, -1)
            } else if (scambio.requestMethod == "HEAD") {
                scambio.responseHeaders.add("Content-Length", tutto.size.toString())
                scambio.sendResponseHeaders(200, -1)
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
    fun `scarica la mappa e poi la ritrova`() {
        assertTrue(archivio.presenti().isEmpty())
        var ultimo = 0L
        var tutto = 0L
        archivio.scarica(MappaOffline.ITALIA_NORD) { byte, totale -> ultimo = byte; tutto = totale; true }
        assertEquals(listOf(MappaOffline.ITALIA_NORD), archivio.presenti())
        assertArrayEquals(mappa, archivio.file(MappaOffline.ITALIA_NORD).readBytes())
        assertEquals(file.values.single().size.toLong(), tutto)
        assertTrue(ultimo > 400_000 && ultimo <= tutto)

        archivio.elimina(MappaOffline.ITALIA_NORD)
        assertTrue(archivio.presenti().isEmpty())
    }

    @Test
    fun `se si annulla o il file manca non resta nulla`() {
        assertThrows(IOException::class.java) { archivio.scarica(MappaOffline.ITALIA_NORD) { _, _ -> false } }
        assertThrows(IOException::class.java) { archivio.scarica(MappaOffline.ITALIA_SUD) { _, _ -> true } }
        assertTrue(archivio.presenti().isEmpty())
        assertFalse(cartella.root.listFiles()!!.any { it.name.endsWith(".parziale") })
    }

    @Test
    fun `dice quanto occupa una mappa e di quando sono i dati, non di quando si è scaricata`() {
        archivio.scarica(MappaOffline.ITALIA_NORD) { _, _ -> true }
        assertEquals(Versione(mappa.size.toLong(), diDicembre), archivio.versione(MappaOffline.ITALIA_NORD))
    }

    @Test
    fun `quando ne esce una più nuova lo dice, con il peso e la data`() {
        archivio.scarica(MappaOffline.ITALIA_NORD) { _, _ -> true }
        assertNull(archivio.piuNuova(MappaOffline.ITALIA_NORD))

        val dopo = pubblicaQuellaDiGennaio()
        assertEquals(Versione(dopo.size.toLong(), pubblicata), archivio.piuNuova(MappaOffline.ITALIA_NORD))
    }

    @Test
    fun `vale anche per le mappe scaricate dalle versioni vecchie dell'app, che hanno la data dello scaricamento`() {
        val file = archivio.file(MappaOffline.ITALIA_NORD).apply { writeBytes(mappa) }
        file.setLastModified(pubblicata.plus(Duration.ofDays(20)).toEpochMilli())
        assertNull(archivio.piuNuova(MappaOffline.ITALIA_NORD))
        assertEquals(diDicembre, archivio.versione(MappaOffline.ITALIA_NORD).data)

        pubblicaQuellaDiGennaio()
        assertNotNull(archivio.piuNuova(MappaOffline.ITALIA_NORD))
    }

    @Test
    fun `aggiornandola quella vecchia resta finché la nuova non è completa`() {
        archivio.scarica(MappaOffline.ITALIA_NORD) { _, _ -> true }
        val file = archivio.file(MappaOffline.ITALIA_NORD)
        val nuova = mappa(DI_GENNAIO)
        pubblica(nuova)
        pubblicata = DI_GENNAIO

        var volte = 0
        archivio.scarica(MappaOffline.ITALIA_NORD) { _, _ ->
            volte++
            assertArrayEquals(mappa, file.readBytes())
            true
        }
        assertTrue(volte > 1)
        assertArrayEquals(nuova, file.readBytes())
        assertEquals(DI_GENNAIO, archivio.versione(MappaOffline.ITALIA_NORD).data)
        assertNull(archivio.piuNuova(MappaOffline.ITALIA_NORD))
    }

    @Test
    fun `se l'aggiornamento non va bene resta quella di prima`() {
        archivio.scarica(MappaOffline.ITALIA_NORD) { _, _ -> true }
        pubblicata = DI_GENNAIO
        val buona = mappa(DI_GENNAIO)
        val rovinate = mapOf(
            "non è una mappa" to Random(2).nextBytes(500_000),
            "non è intera" to buona.copyOf(400_000),
            "è vuota" to ByteArray(0),
        )
        for ((perche, rovinata) in rovinate) {
            pubblica(rovinata)
            assertThrows(perche, IOException::class.java) { archivio.scarica(MappaOffline.ITALIA_NORD) { _, _ -> true } }
            assertArrayEquals(perche, mappa, archivio.file(MappaOffline.ITALIA_NORD).readBytes())
        }
        pubblica(mappa(DI_GENNAIO, formato = 6))
        assertThrows(DatiTroppoNuovi::class.java) { archivio.scarica(MappaOffline.ITALIA_NORD) { _, _ -> true } }
        pubblica(buona)
        assertThrows(IOException::class.java) { archivio.scarica(MappaOffline.ITALIA_NORD) { byte, _ -> byte < 200_000 } }

        assertArrayEquals(mappa, archivio.file(MappaOffline.ITALIA_NORD).readBytes())
        assertEquals(listOf("Italy-North.map"), cartella.root.list()!!.toList())
        assertNotNull("si può ancora riprovare", archivio.piuNuova(MappaOffline.ITALIA_NORD))
    }

    @Test
    fun `di una mappa rovinata dice almeno quando è arrivata`() {
        val file = archivio.file(MappaOffline.ITALIA_SUD).apply { writeText("niente di buono") }
        file.setLastModified(diDicembre.toEpochMilli())
        assertEquals(diDicembre.epochSecond, archivio.versione(MappaOffline.ITALIA_SUD).data.epochSecond)
    }

    @Test
    fun `toglie il vecchio tema e gli scaricamenti a metà, ma non le mappe`() {
        val tema = File(cartella.root, "tema/ele-res").apply { mkdirs() }
        File(tema, "a.svg").writeText("simbolo")
        archivio.file(MappaOffline.ITALIA_SUD).writeText("mappa")
        for (nome in listOf("Italy-North.parziale", "Italy-South.map.parziale")) {
            File(cartella.root, nome).run {
                writeText("metà")
                setLastModified(System.currentTimeMillis() - 2 * 60 * 60 * 1000)
            }
        }
        val inArrivo = File(cartella.root, "Italy-North.map.parziale").apply { writeText("sta arrivando") }

        archivio.riordina()
        assertEquals(setOf("Italy-South.map", inArrivo.name), cartella.root.list()!!.toSet())
        assertEquals(listOf(MappaOffline.ITALIA_SUD), archivio.presenti())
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

    private fun pubblicaQuellaDiGennaio(): ByteArray {
        pubblicata = DI_GENNAIO.plus(Duration.ofHours(4))
        return pubblica(mappa(DI_GENNAIO))
    }

    private fun pubblica(mappa: ByteArray): ByteArray =
        zip("Italy-North_oam.osm.map" to mappa).also { file["/mapsV5/europe/Italy-North.zip"] = it }

    /** Una mappa finta, che però comincia come quelle vere. */
    private fun mappa(data: Instant, formato: Int = 5, byte: Int = 500_000): ByteArray {
        val inizio = ByteArrayOutputStream()
        DataOutputStream(inizio).run {
            write("mapsforge binary OSM".toByteArray())
            writeInt(1_000)
            writeInt(formato)
            writeLong(byte.toLong())
            writeLong(data.toEpochMilli())
        }
        return inizio.toByteArray() + Random(data.toEpochMilli()).nextBytes(byte - inizio.size())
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

    private companion object {
        val DI_GENNAIO: Instant = Instant.parse("2027-01-08T03:00:00Z")
        val DATA_HTTP: DateTimeFormatter = DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC)
    }
}
