package com.jovaleo.dohike

import android.app.Activity
import android.graphics.Rect
import android.view.View
import com.jovaleo.dohike.core.Punto
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Dimension
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.MapPosition
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.LatLongUtils
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.view.MapView

/** Muove la mappa tenendo conto della barra in alto e del pannello, che ne coprono una parte. */
class Vista(activity: Activity, private val mappa: MapView) {

    private val sopra: View = activity.findViewById(R.id.sopra_mappa)
    private val inAlto: View = activity.findViewById(R.id.in_alto)
    private val fonti: View = activity.findViewById(R.id.fonti)
    private val pannello: View = activity.findViewById(R.id.pannello)
    private val bordo = activity.resources.getDimensionPixelSize(R.dimen.bordo_vista)
    private val posizione = mappa.model.mapViewPosition

    /** La parte di mappa che si vede, in pixel dello schermo. */
    val libera: Rect
        get() = Rect(sopra.left, sopra.top + inAlto.bottom, sopra.right, sopra.bottom - fonti.height)

    /** Il punto della mappa in mezzo alla parte che si vede. */
    val centro: Punto
        get() {
            val scarto = scarto()
            val centro = accanto(posizione.center, posizione.zoomLevel, scarto.x, scarto.y)
            return Punto(centro.latitude, centro.longitude)
        }

    /** Porta un punto in mezzo alla parte che si vede. */
    fun centra(punto: LatLong) {
        val scarto = scarto()
        posizione.center = accanto(punto, posizione.zoomLevel, -scarto.x, -scarto.y)
    }

    /** Lo porta in mezzo anche da più vicino, se la mappa mostra una zona più grande di così. */
    fun avvicina(punto: LatLong, zoom: Byte = maxOf(posizione.zoomLevel, ZOOM_CAMMINO)) {
        val scarto = scarto()
        val centro = accanto(punto, zoom, -scarto.x, -scarto.y)
        posizione.mapPosition = MapPosition(centro, zoom.toDouble(), mappa.mapRotation)
    }

    /** Mostra per intero una traccia. */
    fun inquadra(punti: List<Punto>) {
        val riquadro = BoundingBox(
            punti.minOf { it.latitudine },
            punti.minOf { it.longitudine },
            punti.maxOf { it.latitudine },
            punti.maxOf { it.longitudine },
        )
        // Barra e pannello possono essere appena cambiati: si aspetta che abbiano preso posto.
        mappa.post {
            val libera = libera
            val spazio = Dimension(maxOf(libera.width() - 2 * bordo, bordo), maxOf(libera.height() - 2 * bordo, bordo))
            val zoom = LatLongUtils.zoomForBounds(spazio, riquadro, mappa.model.displayModel.tileSize)
            avvicina(riquadro.centerPoint, minOf(zoom, ZOOM_CAMMINO))
        }
    }

    /** Se la barra o il pannello coprono il punto appena scelto, sposta la mappa quanto basta per vederlo. */
    fun scopri(punto: Punto) {
        mappa.post {
            val dove = mappa.mapViewProjection.toPixels(LatLong(punto.latitudine, punto.longitudine), true)
            val libera = libera.apply { inset(0, bordo) }
            if (dove == null || !dentro(dove) || libera.isEmpty) return@post

            val diLato = pannello.left >= sopra.right
            val sottoIlPannello = pannello.visibility == View.VISIBLE &&
                dove.y > pannello.top - bordo && dove.x > pannello.left - bordo
            if (dove.y >= libera.top && !sottoIlPannello) return@post
            val dx = if (diLato && sottoIlPannello) minOf(0.0, libera.right - bordo - dove.x) else 0.0
            val dy = if (diLato && sottoIlPannello) 0.0 else dove.y.coerceIn(libera.top.toDouble(), libera.bottom.toDouble()) - dove.y
            val sposta = inMappa(dx, dy)
            posizione.moveCenter(sposta.x, sposta.y)
        }
    }

    private fun dentro(p: Point) = p.x >= 0 && p.y >= 0 && p.x < mappa.width && p.y < mappa.height

    /** Dal centro dello schermo al centro della parte che si vede, in pixel della mappa. */
    private fun scarto(): Point {
        val libera = libera
        if (mappa.width == 0 || libera.isEmpty) return Point(0.0, 0.0)
        return inMappa(libera.exactCenterX() - mappa.width / 2.0, libera.exactCenterY() - mappa.height / 2.0)
    }

    /** Uno spostamento sullo schermo visto dalla mappa, che può essere girata. */
    private fun inMappa(dx: Double, dy: Double): Point = Rotation(mappa.mapRotation.degrees, 0f, 0f).rotate(dx, dy)

    private fun accanto(punto: LatLong, zoom: Byte, dx: Double, dy: Double): LatLong {
        val lato = MercatorProjection.getMapSize(zoom, mappa.model.displayModel.tileSize)
        val x = MercatorProjection.longitudeToPixelX(punto.longitude, lato) + dx
        val y = MercatorProjection.latitudeToPixelY(punto.latitude, lato) + dy
        return LatLong(
            MercatorProjection.pixelYToLatitude(y.coerceIn(0.0, lato.toDouble()), lato),
            MercatorProjection.pixelXToLongitude(x.coerceIn(0.0, lato.toDouble()), lato),
        )
    }

    private companion object {
        const val ZOOM_CAMMINO: Byte = 15
    }
}
