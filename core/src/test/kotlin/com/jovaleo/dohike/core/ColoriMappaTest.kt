package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Line2D
import java.awt.image.BufferedImage
import kotlin.math.abs

/** Le mappe usano gli stessi colori dappertutto: provandoli tutti, le prove valgono per ogni posto. */
class ColoriMappaTest {

    @Test
    fun `gli itinerari di ogni tipo diventano rosso chiaro`() {
        for ((tipo, colore) in ITINERARI) assertEquals(tipo, ROSSO_ITINERARI, sentiero(colore))
    }

    @Test
    fun `i sentieri del CAI e i cartellini restano come sono`() {
        for ((che, colore) in CARTELLINI + ("CAI" to ROSSO_CAI)) assertEquals(che, colore, sentiero(colore))
    }

    @Test
    fun `nessun itinerario si confonde con il percorso o con la strada fatta, nemmeno sui bordi`() {
        for ((tipo, colore) in ITINERARI) for (altro in ALTRI) for (parte in 0..100) {
            val punto = mescola(colore, altro, parte / 100.0)
            for (linea in ColoriApp.CHIARI.linee) {
                assertTrue("$tipo, ${scritto(punto)}", distanza(sentiero(punto), linea) > 40)
            }
        }
    }

    @Test
    fun `qualunque colore abbiano le mappe, di viola resta solo il percorso`() {
        val viola = tinta(ColoriApp.CHIARI["percorso"])
        for (colore in TUTTI) for ((mappa, dopo) in listOf("base" to base(colore), "sentieri" to sentiero(colore))) {
            if (differenza(dopo) < 40) continue // quasi grigio o quasi bianco: non sembra una linea
            val lontano = abs(tinta(dopo) - viola).let { minOf(it, 360 - it) }
            assertTrue("$mappa, ${scritto(colore)}", lontano > 35)
        }
    }

    @Test
    fun `dove la difficoltà non si sa il percorso è chiaro, e si vede anche da chi distingue male i colori`() {
        val viola = ColoriApp.CHIARI["percorso"]
        val chiaro = ColoriApp.CHIARI["percorso_ignoto"]
        // Per le scritte serve 4,5, per le parti di un disegno basta 3.
        assertTrue(contrasto(chiaro, viola) >= 3)
        assertTrue(contrasto(chiaro, NERO) > contrasto(viola, NERO))
    }

    @Test
    fun `sopra gli itinerari si vede ancora il tratto che dice la difficoltà`() {
        for ((tipo, colore) in ITINERARI) for ((grado, tratti) in TRATTI) {
            val riga = lineaDelCaiSopra(colore, tratti)
            // In mezzo alla linea si alternano il rosso pieno dei tratti e quello chiaro dell'itinerario.
            val chiaro = riga.map { distanza(it, ROSSO_ITINERARI) < distanza(it, ROSSO_CAI) }
            val cambi = chiaro.zipWithNext().count { (a, b) -> a != b }
            val attesi = 2 * riga.size / tratti.sum()
            assertTrue("$grado su $tipo: $cambi cambi, attesi ${attesi.toInt()}", abs(cambi - attesi) <= 2)
        }
    }

    @Test
    fun `i nomi neri si leggono almeno come prima, su ogni terreno`() {
        assertEquals(NERO, base(NERO))
        for (terreno in TUTTI.filter(::diTerreno)) {
            val prima = contrasto(NERO, terreno)
            val dopo = contrasto(NERO, base(terreno))
            assertTrue("${scritto(terreno)}: da $prima a $dopo", dopo > prima * 0.99)
        }
    }

    @Test
    fun `il bosco resta diverso dal prato, e le curve di livello dal terreno`() {
        // Due colori ben diversi, quali che siano, si distinguono ancora.
        val terreni = TUTTI.filter(::diTerreno).filterIndexed { i, _ -> i % 41 == 0 }
        for (uno in terreni) for (altro in terreni) {
            if (distanza(uno, altro) < 20) continue
            val dopo = distanza(base(uno), base(altro))
            assertTrue("${scritto(uno)} e ${scritto(altro)}: $dopo", dopo > 5)
        }
    }

    @Test
    fun `la trasparenza non cambia`() {
        for (trasparenza in listOf(1, 128, 255)) {
            assertEquals(trasparenza, sentiero((trasparenza shl 24) or 0x8C00DB) ushr 24)
        }
        assertEquals(0, sentiero(0))
    }

    private fun sentiero(colore: Int) = intArrayOf(colore).also(::coloraSentieri)[0]

    private fun base(colore: Int) = intArrayOf(colore).also(::schiarisciBase)[0]

    /** Un itinerario con sopra un sentiero del CAI: la riga di punti in mezzo alla linea. */
    private fun lineaDelCaiSopra(itinerario: Int, tratti: FloatArray): IntArray {
        val disegno = BufferedImage(256, 32, BufferedImage.TYPE_INT_ARGB)
        val penna = disegno.createGraphics()
        penna.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        for ((colore, tratto) in listOf(
            itinerario to BasicStroke(6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND),
            ROSSO_CAI to BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, tratti, 0f),
        )) {
            penna.color = Color(colore)
            penna.stroke = tratto
            penna.draw(Line2D.Float(0f, 16f, 256f, 16f))
        }
        penna.dispose()
        return disegno.getRGB(0, 16, 256, 1, null, 0, 256).also(::coloraSentieri)
    }

    private fun mescola(uno: Int, altro: Int, parte: Double): Int {
        fun canale(posto: Int) = ((uno shr posto and 0xFF) * (1 - parte) + (altro shr posto and 0xFF) * parte).toInt()
        return Color(canale(16), canale(8), canale(0)).rgb
    }

    /** Il posto nell'arcobaleno, in gradi. */
    private fun tinta(colore: Int) = 360 * Color(colore).let { Color.RGBtoHSB(it.red, it.green, it.blue, null)[0] }

    /** Prati, boschi e rocce, con le ombre e le curve di livello: dal marrone al verde, e i grigi. */
    private fun diTerreno(colore: Int) =
        differenza(colore) < 20 || differenza(colore) <= 160 && tinta(colore) in 20f..150f

    private fun differenza(colore: Int) =
        Color(colore).let { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) }

    private fun scritto(colore: Int) = "%06X".format(colore and 0xFFFFFF)

    private companion object {
        const val NERO = 0xFF000000.toInt()
        const val ROSSO_CAI = 0xFFD30000.toInt()

        /** Come li disegna Waymarked Trails, prima da lontano e poi da vicino. */
        val ITINERARI = listOf(
            "locale" to 0xFF8C00DB, "locale" to 0xFF7D31C6,
            "regionale" to 0xFFFEA304, "regionale" to 0xFFFDB23A, "regionale" to 0xFFFFCC00,
            "nazionale" to 0xFF152EEC, "nazionale" to 0xFF2B43F8,
            "internazionale" to 0xFFB20303, "internazionale" to 0xFFAE2929,
        ).map { (tipo, colore) -> tipo to colore.toInt() }

        val CARTELLINI = mapOf(
            "rosso" to 0xFFE0260D, "blu" to 0xFF0833FF, "giallo" to 0xFFE9DC27, "verde" to 0xFF57AD00,
            "bianco" to 0xFFFFFFFF, "nero" to 0xFF000000, "grigio" to 0xFF646464,
        ).mapValues { it.value.toInt() }

        /** Che cosa può stare accanto a un itinerario, e mescolarsi sul bordo: un altro, il CAI, il bianco o il nero. */
        val ALTRI = ITINERARI.map { it.second } + listOf(ROSSO_CAI, 0xFFFFFFFF.toInt(), NERO)

        /** Lunghezza dei tratti e dei vuoti: all'incirca quelli delle immagini, con le ferrate più fitte. */
        val TRATTI = mapOf("E" to floatArrayOf(14f, 4f), "EE" to floatArrayOf(6f, 4f), "EEA" to floatArrayOf(3f, 4f))

        /** Un campione fitto di tutti i colori possibili. */
        val TUTTI = (0..255 step 5).let { passi ->
            passi.flatMap { rosso -> passi.flatMap { verde -> passi.map { blu -> Color(rosso, verde, blu).rgb } } }
        }
    }
}
