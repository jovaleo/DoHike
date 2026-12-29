package com.jovaleo.dohike

import android.content.Context
import com.jovaleo.dohike.core.Punto
import org.mapsforge.core.graphics.Cap
import org.mapsforge.core.graphics.Join
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.overlay.Polyline

/** La linea del percorso con sotto il suo bordo, da mettere sopra la mappa in quest'ordine. */
fun lineePercorso(context: Context): List<Polyline> =
    listOf(linea(context, R.color.bordo_percorso, 9f), linea(context, R.color.percorso, 5f))

private fun linea(context: Context, colore: Int, larghezzaDp: Float): Polyline {
    val pennello = AndroidGraphicFactory.INSTANCE.createPaint()
    pennello.setColor(context.getColor(colore))
    pennello.setStyle(Style.STROKE)
    pennello.setStrokeWidth(larghezzaDp * context.resources.displayMetrics.density)
    pennello.setStrokeCap(Cap.ROUND)
    pennello.setStrokeJoin(Join.ROUND)
    return Polyline(pennello, AndroidGraphicFactory.INSTANCE)
}

fun Punto.suMappa() = LatLong(latitudine, longitudine)
