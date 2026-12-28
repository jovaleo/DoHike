package com.jovaleo.dohike

import android.graphics.Bitmap
import android.view.View
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.input.TouchGestureHandler
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer

/** Lascia girare la mappa con due dita; la bussola compare quando il nord non è più in alto e ce lo riporta. */
class Rotazione(private val mappa: MapView, private val bussola: View) {

    init {
        // Mapsforge butta i movimenti più fitti di così, e sugli schermi veloci la mappa resterebbe indietro.
        TouchGestureHandler.DELTA_TIME = 0
        mappa.touchGestureHandler.isRotationEnabled = true
        mappa.model.mapViewPosition.addObserver { bussola.post(::aggiorna) }
        bussola.setOnClickListener { nordInAlto() }
        aggiorna()
    }

    fun nordInAlto() {
        mappa.rotate(Rotation.NULL_ROTATION)
        mappa.layerManager.redrawLayers()
        aggiorna()
    }

    private fun aggiorna() {
        val rotazione = mappa.mapRotation
        bussola.rotation = rotazione.degrees
        bussola.visibility = if (Rotation.noRotation(rotazione)) View.GONE else View.VISIBLE
    }
}

/**
 * Lo strato sotto a tutti gli altri: fa disegnare le immagini della mappa grandi come sono.
 *
 * Mapsforge riusa gli sfondi già fatti e Android, se nel frattempo è cambiata la dimensione dello schermo,
 * rimpicciolisce le immagini che ci si disegnano sopra: tra una e l'altra resterebbero dei buchi.
 */
class Fondo : Layer() {
    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        AndroidGraphicFactory.getCanvas(canvas).density = Bitmap.DENSITY_NONE
    }
}

/** Disegna intorno a un punto senza seguire la rotazione della mappa, così numeri e segni restano dritti. */
inline fun Canvas.dritto(rotazione: Rotation, punto: Point, disegna: () -> Unit) {
    val x = punto.x.toFloat()
    val y = punto.y.toFloat()
    rotate(Rotation(-rotazione.degrees, x, y))
    disegna()
    rotate(Rotation(rotazione.degrees, x, y))
}
