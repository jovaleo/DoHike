package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class GoogleMapsTest {

    @Test
    fun `apre il satellite nel punto giusto anche con il telefono in italiano`() {
        val prima = Locale.getDefault()
        Locale.setDefault(Locale.ITALY)
        try {
            assertEquals(
                "https://www.google.com/maps/@?api=1&map_action=map" +
                    "&center=44.034300%2C10.321600&zoom=15&basemap=satellite",
                GoogleMaps.satellite(Punto(44.0343, 10.3216), 15),
            )
        } finally {
            Locale.setDefault(prima)
        }
    }

    @Test
    fun `manda i punti del percorso nell'ordine in cui si cammina`() {
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&origin=44.000000%2C10.000000&destination=44.300000%2C10.300000" +
                "&waypoints=44.100000%2C10.100000%7C44.200000%2C10.200000&travelmode=walking",
            GoogleMaps.aPiedi(listOf(Punto(44.0, 10.0), Punto(44.1, 10.1), Punto(44.2, 10.2), Punto(44.3, 10.3))),
        )
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&origin=44.000000%2C10.000000&destination=44.300000%2C10.300000" +
                "&travelmode=walking",
            GoogleMaps.aPiedi(listOf(Punto(44.0, 10.0), Punto(44.3, 10.3))),
        )
    }

    @Test
    fun `di tanti punti ne tiene nove in mezzo, in ordine, con partenza e arrivo`() {
        val indirizzo = GoogleMaps.aPiedi(List(500) { Punto(44 + it / 1000.0, 10.0) })
        val intermedi = indirizzo.substringAfter("waypoints=").substringBefore("&").split("%7C")
        assertEquals(9, intermedi.size)
        assertEquals(intermedi.distinct().sorted(), intermedi)
        assertEquals("44.000000%2C10.000000", indirizzo.substringAfter("origin=").substringBefore("&"))
        assertEquals("44.499000%2C10.000000", indirizzo.substringAfter("destination=").substringBefore("&"))
    }

    @Test
    fun `porta alla partenza in auto`() {
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=44.034300%2C10.321600&travelmode=driving",
            GoogleMaps.portamiA(Punto(44.0343, 10.3216)),
        )
    }
}
