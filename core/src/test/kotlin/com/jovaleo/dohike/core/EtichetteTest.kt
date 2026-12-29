package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EtichetteTest {

    private fun grado(etichette: String) = Etichette(etichette).grado

    @Test
    fun `legge il grado di difficolta`() {
        assertEquals(Grado.T1, grado("highway=path sac_scale=hiking"))
        assertEquals(Grado.T2, grado("highway=track sac_scale=mountain_hiking"))
        assertEquals(Grado.T3, grado("highway=path sac_scale=demanding_mountain_hiking"))
    }

    @Test
    fun `di un sentiero senza scala SAC non si sa la difficolta`() {
        assertEquals(Grado.IGNOTO, grado("highway=path"))
        assertEquals(Grado.IGNOTO, grado("reversedirection=yes highway=steps surface=ground"))
        assertEquals(Grado.IGNOTO, grado("highway=path sac_scale=yes"))
    }

    @Test
    fun `sulle strade e sui vialetti pavimentati il grado non serve`() {
        assertEquals(Grado.STRADA, grado("highway=residential"))
        assertEquals(Grado.STRADA, grado("highway=track tracktype=grade3"))
        assertEquals(Grado.STRADA, grado("highway=footway surface=asphalt"))
    }

    @Test
    fun `marciapiedi, vialetti e ciclabili non sono sentieri, se niente dice il contrario`() {
        // Un vialetto vero, che faceva comparire l'avviso in pianura.
        assertEquals(Grado.STRADA, grado("reversedirection=yes highway=footway"))
        assertEquals(Grado.STRADA, grado("highway=steps"))
        assertEquals(Grado.STRADA, grado("highway=path foot=designated bicycle=designated"))
        assertEquals(Grado.IGNOTO, grado("highway=footway surface=rock"))
        assertEquals(Grado.IGNOTO, grado("highway=footway trail_visibility=bad"))
        assertEquals(Grado.IGNOTO, grado("highway=footway sac_scale=yes"))
    }

    @Test
    fun `riconosce gli itinerari segnati`() {
        assertTrue(Etichette("highway=path mtb:scale=3 route_hiking_lwn=yes").segnato)
        assertTrue(Etichette("highway=track route_foot_rwn=yes").segnato)
        assertFalse(Etichette("highway=path").segnato)
        // Quelli per le biciclette non contano.
        assertFalse(Etichette("highway=path route_bicycle_lcn=yes").segnato)
    }
}
