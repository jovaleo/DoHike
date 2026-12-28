package com.jovaleo.dohike.core

import java.util.Locale

/** I collegamenti che aprono Google Maps, nella forma pubblica documentata da Google: senza chiave. */
object GoogleMaps {

    /** La vista satellite centrata su un punto. */
    fun satellite(centro: Punto, zoom: Int): String = String.format(
        Locale.ROOT,
        "https://www.google.com/maps/@?api=1&map_action=map&center=%.6f%%2C%.6f&zoom=%d&basemap=satellite",
        centro.latitudine,
        centro.longitudine,
        zoom.coerceIn(0, 21),
    )

    /**
     * Le indicazioni a piedi per questi punti, dalla partenza all'arrivo.
     *
     * Il tracciato lo ricalcola Google. Accetta pochi punti intermedi: se sono di più se ne prendono
     * alcuni, distribuiti lungo il percorso.
     */
    fun aPiedi(punti: List<Punto>): String {
        require(punti.size >= 2) { "Servono almeno partenza e arrivo" }
        val intermedi = diradati(punti.subList(1, punti.lastIndex))
        val tappe = if (intermedi.isEmpty()) "" else "&waypoints=" + intermedi.joinToString("%7C", transform = ::gradi)
        return "$INDICAZIONI&origin=${gradi(punti.first())}&destination=${gradi(punti.last())}$tappe&travelmode=walking"
    }

    /** Le indicazioni in auto da dove si è fino a questo punto. */
    fun portamiA(punto: Punto): String = "$INDICAZIONI&destination=${gradi(punto)}&travelmode=driving"

    private fun diradati(punti: List<Punto>): List<Punto> =
        if (punti.size <= MASSIMO_INTERMEDI) punti
        else List(MASSIMO_INTERMEDI) { punti[((it + 0.5) * punti.size / MASSIMO_INTERMEDI).toInt()] }

    private fun gradi(punto: Punto) =
        String.format(Locale.ROOT, "%.6f%%2C%.6f", punto.latitudine, punto.longitudine)

    private const val INDICAZIONI = "https://www.google.com/maps/dir/?api=1"
    private const val MASSIMO_INTERMEDI = 9
}
