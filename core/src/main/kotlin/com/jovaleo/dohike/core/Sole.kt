package com.jovaleo.dohike.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Calcola il tramonto senza rete, con le formule approssimate del NOAA: sbaglia di un paio di minuti. */
object Sole {

    /** Quando tramonta il sole quel giorno, o nulla dove non tramonta. Le montagne intorno lo nascondono prima. */
    fun tramonto(dove: Punto, giorno: LocalDate): Instant? {
        val angolo = 2 * Math.PI / giorno.lengthOfYear() * (giorno.dayOfYear - 1 + 0.25)
        val minutiEquazione = 229.18 * (
            0.000075 + 0.001868 * cos(angolo) - 0.032077 * sin(angolo) -
                0.014615 * cos(2 * angolo) - 0.040849 * sin(2 * angolo)
            )
        val declinazione = 0.006918 - 0.399912 * cos(angolo) + 0.070257 * sin(angolo) -
            0.006758 * cos(2 * angolo) + 0.000907 * sin(2 * angolo) -
            0.002697 * cos(3 * angolo) + 0.00148 * sin(3 * angolo)
        val latitudine = Math.toRadians(dove.latitudine)
        val coseno = cos(Math.toRadians(90.833)) / (cos(latitudine) * cos(declinazione)) - tan(latitudine) * tan(declinazione)
        if (coseno !in -1.0..1.0) return null
        val minuti = 720 - 4 * (dove.longitudine - Math.toDegrees(acos(coseno))) - minutiEquazione
        return giorno.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds((minuti * 60).toLong())
    }
}
