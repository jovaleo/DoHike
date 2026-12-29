package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArchivioPercorsiTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private var ora = 1_798_534_800_000
    private val percorsi by lazy { File(cartella.root, "percorsi") }
    private val archivio by lazy { ArchivioPercorsi(percorsi) { ora } }

    private val tappe = listOf(Punto(44.0230, 10.2870), Punto(44.033512345678, 10.3085))
    private val percorso = Percorso(
        listOf(PuntoPercorso(tappe[0], 0.0, 600.25), PuntoPercorso(Punto(44.0335, 10.3085), 2_100.0, 1_000.0)),
        distanzaM = 2_100.0, salitaM = 412.75, discesaM = 13.0, pezzi = emptyList(),
    )

    private fun salva(nome: String, quale: Percorso = percorso, sovrascrivi: Boolean = false): Boolean {
        ora += 60_000
        return archivio.salva(nome, Itinerario(tappe), quale, sovrascrivi)
    }

    @Test
    fun `un percorso salvato torna con il nome, i punti scelti e i numeri che si vedevano`() {
        assertEquals(emptyList<PercorsoSalvato>(), archivio.elenco())
        assertTrue(salva("Foce di Valli"))
        val salvato = archivio.elenco().single()
        assertEquals("Foce di Valli", salvato.nome)
        assertEquals(Itinerario(tappe), salvato.itinerario)
        assertEquals(percorso.punti.map { it.punto }, salvato.percorso.punti.map { it.punto })
        assertEquals(2_100.0, salvato.percorso.distanzaM, 0.0)
        assertEquals(412.75, salvato.percorso.salitaM, 0.0)
        assertEquals(13.0, salvato.percorso.discesaM, 0.0)
        assertEquals(percorso.tempo, salvato.percorso.tempo)
    }

    @Test
    fun `con i punti salvati si ricalcola lo stesso percorso`() {
        val zone = File(javaClass.getResource("/zone/E10_N40.rd5")!!.toURI()).parentFile
        val motore = MotorePercorsi(zone, File(cartella.root, "regole"))
        // Presi dalla mappa, con più cifre di quelle che usa BRouter.
        val toccati = Itinerario(listOf(Punto(44.02301234567, 10.28704987654), Punto(43.99396549999, 10.3110321), tappe[1]))
        val vero = motore.calcola(toccati)
        archivio.salva("Giro", toccati, vero)
        val salvato = archivio.elenco().single()
        assertEquals(vero, motore.calcola(salvato.itinerario))
        assertEquals(vero.distanzaM, salvato.percorso.distanzaM, 0.0)
    }

    @Test
    fun `si salva anche da dove si torna`() {
        val andata = Itinerario(tappe + Punto(44.0390123456, 10.3060))
        val altrove = Punto(44.0304, 10.3037)
        val diversi = listOf(andata, andata.conRitorno(), andata.conRitorno().aggiungi(altrove), Itinerario(tappe).conRitorno())
        for (uno in diversi) archivio.salva("Giro", uno, percorso, sovrascrivi = true).also {
            assertEquals(uno, archivio.elenco().single().itinerario)
        }
    }

    @Test
    fun `un percorso preso da un file non ha punti scelti, e puo non avere quote`() {
        val piatto = percorso.copy(punti = percorso.punti.map { it.copy(quotaM = null) }, salitaM = 0.0, discesaM = 0.0)
        archivio.salva("Dal file", Itinerario(), piatto)
        val salvato = archivio.elenco().single()
        assertEquals(Itinerario(), salvato.itinerario)
        assertFalse(salvato.percorso.conQuote)
        assertEquals(piatto.tempo, salvato.percorso.tempo)
    }

    @Test
    fun `non sostituisce un percorso con lo stesso nome senza che glielo si dica`() {
        val altro = percorso.copy(distanzaM = 5_000.0)
        assertTrue(salva("Pania"))
        assertTrue(salva("Procinto"))
        assertFalse(salva("PANIA", altro))
        assertEquals(listOf("Procinto", "Pania"), archivio.elenco().map { it.nome })
        assertEquals(2_100.0, archivio.elenco().last().percorso.distanzaM, 0.0)

        assertTrue(salva("PANIA", altro, sovrascrivi = true))
        assertEquals(listOf("PANIA", "Procinto"), archivio.elenco().map { it.nome })
        assertEquals(5_000.0, archivio.elenco().first().percorso.distanzaM, 0.0)
        assertEquals(2, percorsi.list()!!.size)
    }

    @Test
    fun `l'elenco comincia dall'ultimo, e un file rovinato non nasconde gli altri`() {
        for (nome in listOf("uno", "due", "tre")) salva(nome)
        File(percorsi, "${ora + 1}.gpx").writeText("non è un gpx")
        // Un GPX qualunque, che non ha salvato l'app.
        File(percorsi, "${ora + 2}.gpx").writeText(Gpx.scrivi("altro", percorso))
        assertEquals(listOf("tre", "due", "uno"), archivio.elenco().map { it.nome })
        archivio.elimina(archivio.elenco()[1])
        assertEquals(listOf("tre", "uno"), archivio.elenco().map { it.nome })
    }

    @Test
    fun `due percorsi salvati nello stesso momento restano tutti e due`() {
        archivio.salva("uno", Itinerario(tappe), percorso)
        archivio.salva("due", Itinerario(tappe), percorso)
        assertEquals(setOf("uno", "due"), archivio.elenco().map { it.nome }.toSet())
        archivio.salva("due", Itinerario(tappe), percorso, sovrascrivi = true)
        assertEquals(setOf("uno", "due"), archivio.elenco().map { it.nome }.toSet())
    }

    @Test
    fun `il nome puo avere qualunque lettera`() {
        val strani = listOf("Giro <A> & \"B\" / 2", "../fuori", "È più su: 1.859 m 🥾", "con\u0007un\u0000campanello")
        strani.forEach { assertTrue(it, salva(it)) }
        assertEquals(
            listOf("conuncampanello", "È più su: 1.859 m 🥾", "../fuori", "Giro <A> & \"B\" / 2"),
            archivio.elenco().map { it.nome },
        )
        assertEquals(listOf("percorsi"), cartella.root.list()!!.toList())
    }

    @Test
    fun `il file salvato e un GPX che si puo aprire anche altrove`() {
        salva("Foce di Valli")
        val letto = archivio.elenco().single().file.inputStream().use(Gpx::leggiPercorso)
        // Il tracciato, e non la rotta con i soli punti scelti.
        assertEquals(percorso.punti.map { it.punto }, letto.punti.map { it.punto })
    }
}
