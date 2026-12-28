package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

class ArchivioUsciteTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private val roma = ZoneId.of("Europe/Rome")
    private val archivio by lazy { ArchivioUscite(cartella.root, roma) }
    private val nove = Instant.parse("2026-12-27T08:15:00Z").toEpochMilli()
    private val a = PuntoTraccia(Punto(44.0, 10.3), 612.5, nove)
    private val b = PuntoTraccia(Punto(44.001, 10.301), null, nove + 60_000)

    @Test
    fun `registra, salva e rilegge un'uscita`() {
        assertFalse(archivio.registra)
        archivio.comincia()
        archivio.aggiungi(a)
        archivio.aggiungi(b)
        assertTrue(archivio.registra)
        assertEquals(Traccia(listOf(a, b)), archivio.tracciaInCorso())

        val uscita = archivio.finisci()!!
        assertFalse(archivio.registra)
        assertEquals("2026-12-27_09-15.gpx", uscita.file.name)
        assertEquals("27 dicembre 2026, 9:15", archivio.titolo(uscita.traccia))
        assertEquals(listOf(uscita), archivio.elenco())

        archivio.aggiungi(b)
        assertFalse(archivio.registra)
    }

    @Test
    fun `se l'app si chiude l'uscita riprende, senza la riga scritta a meta`() {
        archivio.comincia()
        archivio.aggiungi(a)
        File(cartella.root, "in-corso.txt").appendText("\n44.001;10.301;;17668")
        val dopo = ArchivioUscite(cartella.root, roma)
        assertTrue(dopo.registra)
        assertEquals(listOf(a), dopo.tracciaInCorso().punti)
        dopo.aggiungi(b)
        assertEquals(listOf(a, b), dopo.tracciaInCorso().punti)
    }

    @Test
    fun `le foto restano con l'uscita`() {
        val foto = Foto(Punto(44.0, 10.3), "content://media/external/images/media/12?a=1&b=2", nove + 1000)
        archivio.comincia()
        archivio.aggiungi(a)
        archivio.aggiungi(foto)
        archivio.aggiungi(b)
        assertEquals(Traccia(listOf(a, b), listOf(foto)), archivio.tracciaInCorso())
        archivio.finisci()
        assertEquals(Traccia(listOf(a, b), listOf(foto)), archivio.elenco().single().traccia)
    }

    @Test
    fun `non si comincia due volte e un'uscita vuota non si salva`() {
        archivio.comincia()
        assertThrows(IOException::class.java) { archivio.comincia() }
        archivio.aggiungi(a)
        assertNull(archivio.finisci())
        assertFalse(archivio.registra)
        assertTrue(archivio.elenco().isEmpty())
    }

    @Test
    fun `due uscite nello stesso minuto non si sovrascrivono e si possono eliminare`() {
        repeat(2) {
            archivio.comincia()
            archivio.aggiungi(a)
            archivio.aggiungi(b)
            archivio.finisci()
        }
        File(cartella.root, "rotto.gpx").writeText("non è un gpx")
        assertEquals(2, archivio.elenco().size)
        archivio.elimina(archivio.elenco().first())
        assertEquals(1, archivio.elenco().size)
    }
}
