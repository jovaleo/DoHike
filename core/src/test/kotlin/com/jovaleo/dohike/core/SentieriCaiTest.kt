package com.jovaleo.dohike.core

import com.sun.net.httpserver.HttpServer
import org.junit.After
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
import kotlin.math.cos

/** Prova con le risposte vere di Waymarked Trails, sui percorsi calcolati intorno alla Pania della Croce. */
class SentieriCaiTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private val zone = File(javaClass.getResource("/zone/E10_N40.rd5")!!.toURI()).parentFile
    private val motore by lazy { MotorePercorsi(zone, File(cartella.root, "regole")) }

    private val stazzema = Punto(43.9940, 10.3110)
    private val foceDiValli = Punto(44.0335, 10.3085)
    private val percorso by lazy { motore.calcola(listOf(stazzema, foceDiValli)) }

    /** Lo stesso percorso preso da un file, che non dice nemmeno dove sono i sentieri. */
    private val importato by lazy { Gpx.leggiPercorso(Gpx.scrivi("Giro", percorso).byteInputStream()) }

    /** I riquadri dove passa, con i confini che si chiedono al server. */
    private val riquadri = mapOf(
        "1144621,5469122,1154605,5479106" to "2165-1488",
        "1144621,5459338,1154605,5469322" to "2165-1489",
    )

    private var risposta: (String, Map<String, String>) -> String? = { che, campi ->
        riquadri[campi["bbox"]]?.let { leggi("$it-${if (che.endsWith("by_area")) "elenco" else "linee"}.json") }
    }
    private val richieste = mutableListOf<String>()
    private lateinit var server: HttpServer
    private lateinit var sentieri: SentieriCai
    private var adesso = 1_800_000_000_000

    @Before
    fun accendiServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { scambio ->
            val campi = scambio.requestURI.rawQuery.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            richieste += scambio.requestURI.toString()
            val corpo = risposta(scambio.requestURI.path, campi)?.toByteArray()
            scambio.sendResponseHeaders(if (corpo == null) 404 else 200, corpo?.size?.toLong() ?: -1)
            corpo?.let { scambio.responseBody.write(it) }
            scambio.close()
        }
        server.start()
        sentieri = SentieriCai(File(cartella.root, "cai"), "http://127.0.0.1:${server.address.port}") { adesso }
    }

    @After
    fun spegniServer() = server.stop(0)

    private fun leggi(nome: String) = javaClass.getResource("/sentieri/$nome")!!.readText()

    private fun Percorso.metriIgnoti() = ignoti.sumOf { it.lungoM }

    private fun Percorso.pezzoA(luogo: Punto): PezzoPercorso {
        val metri = punti.minBy { it.punto.distanzaDa(luogo) }.distanzaM
        return pezzi.first { metri <= it.aM }
    }

    @Test
    fun `riconosce i sentieri del CAI dove manca il grado svizzero`() {
        val trovato = sentieri.riconosci(percorso)
        val mulattiera = Punto(44.00022, 10.30772)
        assertEquals(Grado.IGNOTO, percorso.pezzoA(mulattiera).grado)
        assertEquals(Grado.EE, trovato.pezzoA(mulattiera).grado)
        assertEquals("SAV", trovato.pezzoA(mulattiera).cai)
        // Restano senza grado solo i pezzi dove non passa nessun itinerario segnato.
        assertEquals(1806.0, percorso.metriIgnoti(), 1.0)
        assertEquals(162.0, trovato.metriIgnoti(), 1.0)
        assertTrue(trovato.ignoti.none { it.segnato })
    }

    @Test
    fun `quello che si sapeva gia non cambia`() {
        val trovato = sentieri.riconosci(percorso)
        assertEquals(percorso.punti, trovato.punti)
        assertEquals(percorso.tempo, trovato.tempo)
        for (grado in listOf(Grado.T1, Grado.T2, Grado.STRADA)) {
            assertEquals(percorso.pezzi.filter { it.grado == grado }, trovato.pezzi.filter { it.grado == grado })
        }
        assertEquals(percorso.pezzi.last().aM, trovato.pezzi.last().aM, 0.0)
        assertTrue(trovato.pezzi.zipWithNext().all { (prima, dopo) -> prima.aM == dopo.daM })
        assertEquals(trovato, sentieri.riconosci(trovato))
    }

    @Test
    fun `riconosce anche un percorso preso da un file`() {
        val trovato = sentieri.riconosci(importato)
        assertEquals("SAV", trovato.pezzoA(Punto(44.00022, 10.30772)).cai)
        // La salita a Foce di Valli, che per la scala svizzera è T2.
        assertEquals(Grado.E, trovato.pezzoA(Punto(44.02582, 10.31667)).grado)
        assertTrue(trovato.metriIgnoti() < 0.3 * importato.distanzaM)
    }

    @Test
    fun `chiede solo i riquadri dove manca un grado`() {
        sentieri.riconosci(percorso)
        assertEquals(listOf("2165-1489.json"), File(cartella.root, "cai").list()?.toList())
        assertEquals(2, richieste.size)
        sentieri.riconosci(importato)
        assertEquals(4, richieste.size)
        assertEquals(richieste.size, richieste.distinct().size)
    }

    @Test
    fun `le risposte le conserva un mese`() {
        val trovato = sentieri.riconosci(percorso)
        richieste.clear()
        assertEquals(trovato, sentieri.riconosci(percorso))
        adesso += 29 * UN_GIORNO
        assertEquals(trovato, sentieri.riconosci(percorso))
        assertEquals(emptyList<String>(), richieste)

        adesso += 2 * UN_GIORNO
        // Anche se ormai sono tutti riconosciuti: il CAI può cambiare un grado.
        assertEquals(trovato, sentieri.riconosci(trovato))
        assertEquals(2, richieste.size)
    }

    @Test
    fun `senza rete vale quello che e sul telefono, anche vecchio`() {
        val trovato = sentieri.riconosci(importato)
        adesso += 400 * UN_GIORNO
        risposta = { _, _ -> null }
        richieste.clear()
        assertEquals(trovato, sentieri.riconosci(importato))
        // Dopo il primo errore non insiste.
        assertEquals(1, richieste.size)
    }

    @Test
    fun `se il percorso intanto e cambiato non chiede niente`() {
        assertEquals(percorso, sentieri.riconosci(percorso) { false })
        assertEquals(emptyList<String>(), richieste)
        val trovato = sentieri.riconosci(percorso)
        assertEquals(trovato, sentieri.riconosci(percorso) { false })
    }

    @Test
    fun `se manca un riquadro solo riconosce il resto`() {
        sentieri.riconosci(percorso)
        risposta = { _, _ -> null }
        val meta = sentieri.riconosci(importato)
        assertEquals("SAV", meta.pezzoA(Punto(44.00022, 10.30772)).cai)
        assertEquals(Grado.IGNOTO, meta.pezzi.last().grado)
    }

    @Test
    fun `le risposte che non si capiscono non si salvano`() {
        val rovinate = listOf<(String) -> String?>(
            { null },
            { "<html>Torniamo subito</html>" },
            { """{"results": 3, "features": 3}""" },
            { che -> if ("by_area" in che) leggi("2165-1488-elenco.json") else """{"features": [{"id": "x"}]}""" },
        )
        for (rovinata in rovinate) {
            risposta = { che, _ -> rovinata(che) }
            assertThrows(IOException::class.java) { sentieri.riconosci(percorso) }
        }
        assertFalse(File(cartella.root, "cai").walk().any { it.isFile })
    }

    @Test
    fun `un file rovinato si butta e si richiede`() {
        val trovato = sentieri.riconosci(percorso)
        val salvato = File(cartella.root, "cai/2165-1489.json")
        salvato.writeText(salvato.readText().take(1000))
        salvato.setLastModified(adesso)
        assertThrows(IOException::class.java) { sentieri.riconosci(percorso) }
        assertEquals(trovato, sentieri.riconosci(percorso))
    }

    @Test
    fun `dove non ci sono sentieri del CAI non chiede le linee`() {
        risposta = { _, _ -> """{"results": [{"type": "relation", "id": 1, "name": "Via Francigena", "group": "INT"}]}""" }
        assertEquals(importato, sentieri.riconosci(importato))
        assertEquals(2, richieste.size)
        assertTrue(richieste.all { "by_area" in it })
    }

    @Test
    fun `se il grado c'e dappertutto non chiede niente`() {
        val noto = percorso.copy(pezzi = listOf(PezzoPercorso(0.0, percorso.punti.last().distanzaM, Grado.T2, segnato = true)))
        assertEquals(noto, sentieri.riconosci(noto))
        val senzaSegnavia = noto.copy(pezzi = noto.pezzi.map { it.copy(grado = Grado.IGNOTO, segnato = false) })
        assertEquals(senzaSegnavia, sentieri.riconosci(senzaSegnavia))
        assertEquals(emptyList<String>(), richieste)
    }

    // Il confronto, su un percorso dritto verso nord lungo un chilometro.

    private fun nord(metri: Int, aLato: Int = 0) =
        Punto(44.0 + metri / METRI_PER_GRADO, 10.3 + aLato / (METRI_PER_GRADO * cos(Math.toRadians(44.0))))

    private val dritto = Percorso(
        (0..1000 step 50).map { PuntoPercorso(nord(it), it.toDouble(), 500.0) },
        1000.0, 0.0, 0.0, listOf(PezzoPercorso(0.0, 1000.0, Grado.IGNOTO, segnato = true)),
    )

    private fun linea(nome: String, grado: Grado, vararg punti: Punto) = LineaCai(nome, grado, listOf(punti.toList()))

    private fun Percorso.scritto() = pezzi.joinToString { "${it.daM.toInt()}-${it.aM.toInt()} ${it.grado} ${it.cai}" }

    @Test
    fun `segue la linea anche se e un po' spostata`() {
        val vicina = linea("1", Grado.E, nord(0, aLato = 25), nord(1000, aLato = 25))
        assertEquals("0-1000 E 1", dritto.conGradiCai(listOf(vicina)).scritto())
        val lontana = linea("1", Grado.E, nord(0, aLato = 40), nord(1000, aLato = 40))
        assertEquals("0-1000 IGNOTO null", dritto.conGradiCai(listOf(lontana)).scritto())
    }

    @Test
    fun `un sentiero che incrocia il percorso non conta`() {
        val incrocia = linea("7", Grado.T, nord(500, aLato = -400), nord(500, aLato = 400))
        assertEquals("0-1000 IGNOTO null", dritto.conGradiCai(listOf(incrocia)).scritto())
    }

    @Test
    fun `dove ne passano due vale il grado piu basso, e a pari grado quello piu lungo`() {
        val tutto = linea("SAV", Grado.EE, nord(0), nord(1000))
        val meta = linea("4", Grado.E, nord(0), nord(500))
        val pezzetto = linea("5", Grado.E, nord(200), nord(400))
        assertEquals("0-500 E 4, 500-1000 EE SAV", dritto.conGradiCai(listOf(pezzetto, tutto, meta)).scritto())
    }

    @Test
    fun `dove non passa nessun itinerario segnato resta ignoto`() {
        val mezzo = listOf(PezzoPercorso(0.0, 500.0, Grado.IGNOTO, segnato = true), PezzoPercorso(500.0, 1000.0, Grado.IGNOTO))
        val tutto = linea("1", Grado.E, nord(0), nord(1000))
        assertEquals("0-500 E 1, 500-1000 IGNOTO null", dritto.copy(pezzi = mezzo).conGradiCai(listOf(tutto)).scritto())
    }

    private companion object {
        const val UN_GIORNO = 24L * 60 * 60 * 1000
        const val METRI_PER_GRADO = 111_195.0
    }
}
