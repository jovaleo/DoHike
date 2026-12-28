package com.jovaleo.dohike

import android.content.Context
import com.jovaleo.dohike.core.Foto
import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import kotlin.math.hypot

/** Le foto scattate durante l'uscita, nel punto dove si era. Toccandone una si apre. */
class StratoFoto(context: Context, private val alTocco: (Foto) -> Unit) : Layer() {

    private val segno: Bitmap = AndroidGraphicFactory.convertToBitmap(context.getDrawable(R.drawable.segno_foto))

    // La mappa si disegna fuori dalla schermata principale.
    @Volatile
    private var foto: List<Foto> = emptyList()

    /** L'ingrandimento dell'ultimo disegno: serve a capire quale foto si tocca. */
    @Volatile
    private var zoom: Byte? = null

    fun mostra(nuove: List<Foto>) {
        foto = nuove
        requestRedraw()
    }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        zoom = zoomLevel
        for (una in foto) {
            val p = suSchermo(una, zoomLevel, topLeftPoint)
            canvas.dritto(rotation, p) {
                canvas.drawBitmap(segno, (p.x - segno.width / 2).toInt(), (p.y - segno.height / 2).toInt())
            }
        }
    }

    override fun onTap(tapLatLong: LatLong, layerXY: Point?, tapXY: Point?): Boolean {
        val zoom = zoom ?: return false
        val mappa = MercatorProjection.getMapSize(zoom, displayModel.tileSize)
        val tocco = Point(
            MercatorProjection.longitudeToPixelX(tapLatLong.longitude, mappa),
            MercatorProjection.latitudeToPixelY(tapLatLong.latitude, mappa),
        )
        fun distanza(una: Foto) = suSchermo(una, zoom, tocco).let { hypot(it.x, it.y) }
        val vicina = foto.minByOrNull(::distanza) ?: return false
        if (distanza(vicina) > segno.width) return false
        alTocco(vicina)
        return true
    }

    private fun suSchermo(una: Foto, zoom: Byte, origine: Point): Point {
        val mappa = MercatorProjection.getMapSize(zoom, displayModel.tileSize)
        return Point(
            MercatorProjection.longitudeToPixelX(una.punto.longitudine, mappa) - origine.x,
            MercatorProjection.latitudeToPixelY(una.punto.latitudine, mappa) - origine.y,
        )
    }
}
