package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class GpxTest {

    private val percorso = Percorso(
        punti = listOf(
            PuntoPercorso(Punto(44.0, 10.3), 0.0, 500.0),
            PuntoPercorso(Punto(44.01, 10.3), 1112.0, 620.0),
            PuntoPercorso(Punto(44.02, 10.3), 2224.0, 590.0),
        ),
        distanzaM = 2224.0,
        salitaM = 120.0,
        discesaM = 30.0,
        pezzi = listOf(PezzoPercorso(0.0, 2224.0, Grado.T2)),
    )

    @Test
    fun `un percorso esportato si rilegge uguale`() {
        val letto = Gpx.leggiPercorso(Gpx.scrivi("Giro <A> & B", percorso).byteInputStream())
        assertEquals(percorso.punti.map { it.punto }, letto.punti.map { it.punto })
        assertEquals(2224.0, letto.distanzaM, 2.0)
        assertEquals(120.0, letto.salitaM, 0.1)
        assertEquals(30.0, letto.discesaM, 0.1)
        // La difficoltà nel file non c'è: può essere tutto un sentiero da riconoscere.
        assertNull(letto.grado)
        assertEquals(listOf(PezzoPercorso(0.0, letto.distanzaM, Grado.IGNOTO, segnato = true)), letto.pezzi)
        assertEquals(letto.punti, letto.puntiDi(letto.pezzi.single()))
    }

    @Test
    fun `legge le rotte e i file senza quote di altre app`() {
        val rotta = """<gpx version="1.0" xmlns="http://www.topografix.com/GPX/1/0"><rte>
            <rtept lat="44.0" lon="10.3"/><rtept lat="44.01" lon="10.3"/></rte></gpx>"""
        val letto = Gpx.leggiPercorso(rotta.byteInputStream())
        assertEquals(2, letto.punti.size)
        assertNull(letto.punti[0].quotaM)
        assertEquals(0.0, letto.salitaM, 0.0)
    }

    @Test
    fun `rifiuta i file che non sono percorsi`() {
        for (testo in listOf("ciao", "", "<gpx/>", "<gpx><trkpt lat='999' lon='0'/><trkpt lat='x' lon='0'/></gpx>")) {
            assertThrows(IOException::class.java) { Gpx.leggiPercorso(testo.byteInputStream()) }
        }
    }
}
