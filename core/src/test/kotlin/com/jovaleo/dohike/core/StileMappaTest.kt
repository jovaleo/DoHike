package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Tag
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.awt.graphics.AwtGraphicFactory
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.Way
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.renderer.DatabaseRenderer
import org.mapsforge.map.layer.renderer.RendererJob
import org.mapsforge.map.model.DisplayModel
import org.mapsforge.map.rendertheme.StreamRenderTheme
import org.mapsforge.map.rendertheme.rule.RenderThemeFuture
import org.w3c.dom.Element
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Disegna vie finte con lo stile della mappa salvata e guarda che segno lasciano.
 *
 * Qui disegna Java e non Android, ma lo stile lo legge lo stesso Mapsforge del telefono.
 */
class StileMappaTest {

    private enum class Segno { NIENTE, PUNTINI, TRATTI, CONTINUO }

    private val schermo = DisplayModel().apply {
        setFixedTileSize(LATO)
        setUserScaleFactor(PUNTI_PER_DP)
    }
    private val stile = leggi()

    @Test
    fun `lo stile si legge senza avvisi e non manca nessun simbolo`() {
        val avvisi = mutableListOf<String>()
        val ascolta = object : Handler() {
            override fun publish(avviso: LogRecord) {
                if (avviso.level.intValue() >= Level.WARNING.intValue()) avvisi += avviso.message
            }

            override fun flush() = Unit
            override fun close() = Unit
        }
        val registro = Logger.getLogger("org.mapsforge")
        registro.addHandler(ascolta)
        try {
            assertNotNull(leggi().get())
        } finally {
            registro.removeHandler(ascolta)
        }
        assertEquals(emptyList<String>(), avvisi)
    }

    @Test
    fun `una via difficile non sembra mai facile`() {
        for (via in SENTIERI + FERRATE + STRADE) for (grado in GRADI) for (aiuto in AIUTI) for (zoom in listOf(12, 13, 14, 16)) {
            val tag = listOfNotNull("highway=$via", grado?.let { "sac_scale=$it" }, aiuto)
            val ferrata = via in FERRATE || aiuto == "via_ferrata_flag=set"
            val difficile = ferrata || aiuto != null || grado in listOf("T3", "T4", "T5", "T6")

            val segnata = when {
                ferrata || grado in listOf("T4", "T5", "T6") -> Segno.PUNTINI
                difficile -> Segno.TRATTI
                via in SENTIERI -> Segno.CONTINUO
                else -> Segno.NIENTE // le strade hanno il rosso solo sui bordi
            }
            assertEquals("$zoom $tag, segnata", segnata, segno(zoom, ROSSO, tag + "hknetwork=lwn"))

            if (zoom == 12) continue // quelle non segnate compaiono da 13
            val nonSegnata = when {
                difficile -> Segno.PUNTINI
                via in SENTIERI -> Segno.TRATTI
                else -> Segno.NIENTE
            }
            assertEquals("$zoom $tag, non segnata", nonSegnata, segno(zoom, GRIGIO, tag))
        }
    }

    @Test
    fun `nessuna linea si confonde con il percorso o con la strada fatta`() {
        val colori = elementi("line").map { it.colore("stroke") }.toSet()
        assertTrue("$colori", colori.size > 10)
        for (colore in colori) for (linea in listOf(ColoriApp.percorso, ColoriApp.stradaFatta)) {
            assertTrue("%06X".format(colore), distanza(colore, linea) > 30)
        }
    }

    @Test
    fun `ogni scritta si legge, su qualunque terreno`() {
        for (scritta in scritte) {
            val quale = with(scritta) { "${getAttribute("k")} ${getAttribute("fill")} su ${getAttribute("stroke")}" }
            // Intorno alle lettere c'è un bordo chiaro, che le stacca da quello che c'è sotto.
            assertTrue(quale, contrasto(scritta.colore("fill"), scritta.colore("stroke")) >= 4.5)
            assertTrue(quale, scritta.numero("stroke-width") >= 2)
            assertTrue(quale, scritta.numero("font-size") >= 9)
        }
    }

    @Test
    fun `i numeri dei sentieri, che si ripetono, lasciano il posto ai nomi`() {
        val numeri = scritte.single { it.getAttribute("k") == "ref_hike" }
        for (posto in listOf("alpine_hut", "wilderness_hut", "peak|volcano", "saddle|yes", "village", "hamlet|suburb|quarter", "water")) {
            val nomi = scritte.filter { it.getAttribute("k") == "name" && it.dentro(posto) }
            assertTrue(posto, nomi.isNotEmpty() && nomi.all { it.numero("priority") > numeri.numero("priority") })
        }
    }

    private val documento = StileMappa.apri("sentieri.xml").use { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it) }
    private val scritte = elementi("caption") + elementi("pathText")

    private fun elementi(nome: String) = documento.getElementsByTagName(nome).let { n -> List(n.length) { n.item(it) as Element } }

    private fun Element.numero(nome: String) = getAttribute(nome).toFloat()

    private fun Element.colore(nome: String) = getAttribute(nome).takeLast(6).toInt(16)

    /** Vero se vale per questo tipo di posto. */
    private fun Element.dentro(posto: String) =
        generateSequence(parentNode) { it.parentNode }.any { it is Element && it.getAttribute("v") == posto }

    private fun leggi() = RenderThemeFuture(
        AwtGraphicFactory.INSTANCE,
        StreamRenderTheme(StileMappa.CARTELLA, StileMappa.apri("sentieri.xml")),
        schermo,
    ).also { it.run() }

    /** Disegna una via da un lato all'altro e guarda quanto è lungo il pezzo più lungo di quel colore, in mezzo alla linea. */
    private fun segno(zoom: Int, colore: Int, tag: List<String>): Segno {
        val livello = zoom.toByte()
        val riquadro = Tile(
            MercatorProjection.longitudeToTileX(10.3213, livello),
            MercatorProjection.latitudeToTileY(44.0343, livello),
            livello,
            LATO,
        )
        val meta = MercatorProjection.pixelYToLatitude(riquadro.origin.y + LATO / 2.0, MercatorProjection.getMapSize(livello, LATO))
        val via = with(riquadro.boundingBox) {
            val oltre = maxLongitude - minLongitude
            arrayOf(LatLong(meta, minLongitude - oltre), LatLong(meta, maxLongitude + oltre))
        }
        val dati = UnaVia(Way(5, tag.map(::Tag), arrayOf(via), null))
        val disegno = DatabaseRenderer(dati, AwtGraphicFactory.INSTANCE, InMemoryTileCache(1), null, false, false, null)
            .executeJob(RendererJob(riquadro, dati, stile, schermo, 1f, false, false))
        val riga = AwtGraphicFactory.getBitmap(disegno).getRGB(0, LATO / 2, LATO, 1, null, 0, LATO)

        var pezzo = 0
        var lungo = 0
        for (punto in riga) {
            pezzo = if (punto == colore) pezzo + 1 else 0
            lungo = maxOf(lungo, pezzo)
        }
        return when {
            lungo == 0 -> Segno.NIENTE
            lungo == LATO -> Segno.CONTINUO
            lungo > 3 * PUNTI_PER_DP -> Segno.TRATTI
            else -> Segno.PUNTINI
        }
    }

    /** Una mappa con dentro una via sola. */
    private class UnaVia(private val via: Way) : MapDataStore() {
        override fun readMapData(tile: Tile) = MapReadResult().apply { ways.add(via) }
        override fun readPoiData(tile: Tile) = MapReadResult()
        override fun boundingBox() = BoundingBox(-85.0, -180.0, 85.0, 180.0)
        override fun getDataTimestamp(tile: Tile) = 0L
        override fun startPosition(): LatLong? = null
        override fun startZoomLevel(): Byte? = null
        override fun supportsTile(tile: Tile) = true
        override fun supportsFullTile(tile: Tile) = true
        override fun supportsArea(boundingBox: BoundingBox, zoomLevel: Byte) = true
        override fun supportsFullArea(boundingBox: BoundingBox, zoomLevel: Byte) = true
        override fun close() = Unit
    }

    private companion object {
        const val LATO = 256
        const val PUNTI_PER_DP = 4f
        const val ROSSO = 0xFFD2232A.toInt()
        const val GRIGIO = 0xFF6B6158.toInt()

        val SENTIERI = listOf("path", "footway", "steps", "bridleway", "cycleway")
        val FERRATE = listOf("via_ferrata", "ladder")
        val STRADE = listOf("track", "service", "residential", "unclassified", "tertiary", "primary")
        val GRADI = listOf(null, "T1", "T2", "T3", "T4", "T5", "T6")
        val AIUTI = listOf(null, "safety_rope=sr_yes", "ladder=ld_yes", "rungs=rn_yes", "via_ferrata_flag=set")
    }
}
