package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EtichetteTest {

    @Test
    fun `un sentiero senza scala SAC e da segnalare`() {
        assertTrue(Etichette("highway=path").senzaDifficolta)
        assertTrue(Etichette("reversedirection=yes highway=steps surface=ground").senzaDifficolta)
        assertTrue(Etichette("highway=path sac_scale=yes").senzaDifficolta)
    }

    @Test
    fun `se la difficolta c'e non si segnala`() {
        assertFalse(Etichette("highway=path sac_scale=hiking").senzaDifficolta)
        assertFalse(Etichette("highway=path sac_scale=mountain_hiking").senzaDifficolta)
    }

    @Test
    fun `legge il grado di difficolta`() {
        assertEquals(DifficoltaSac.T1, Etichette("highway=path sac_scale=hiking").difficolta)
        assertEquals(DifficoltaSac.T3, Etichette("highway=path sac_scale=demanding_mountain_hiking").difficolta)
        assertNull(Etichette("highway=path").difficolta)
        assertNull(Etichette("highway=path sac_scale=yes").difficolta)
    }

    @Test
    fun `strade e vialetti pavimentati non si segnalano`() {
        assertFalse(Etichette("highway=residential").senzaDifficolta)
        assertFalse(Etichette("highway=track tracktype=grade3").senzaDifficolta)
        assertFalse(Etichette("highway=footway surface=asphalt").senzaDifficolta)
    }

    @Test
    fun `marciapiedi, vialetti e ciclabili non sono sentieri, se niente dice il contrario`() {
        // Un vialetto vero, che faceva comparire l'avviso in pianura.
        assertFalse(Etichette("reversedirection=yes highway=footway").senzaDifficolta)
        assertFalse(Etichette("highway=steps").senzaDifficolta)
        assertFalse(Etichette("highway=path foot=designated bicycle=designated").senzaDifficolta)
        assertTrue(Etichette("highway=footway surface=rock").senzaDifficolta)
        assertTrue(Etichette("highway=footway trail_visibility=bad").senzaDifficolta)
        assertTrue(Etichette("highway=footway sac_scale=yes").senzaDifficolta)
    }
}
