package com.jovaleo.dohike

import android.content.Context
import com.jovaleo.dohike.core.Punto
import org.mapsforge.core.graphics.Align
import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Color
import org.mapsforge.core.graphics.FontFamily
import org.mapsforge.core.graphics.FontStyle
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer

/**
 * Disegna partenza, punti intermedi e arrivo, numerati nell'ordine in cui si percorrono, e il posto
 * cercato. Avvisa quando si tocca la mappa.
 *
 * Il numero sta di lato, così si vede che cosa c'è nel punto.
 */
class StratoTappe(
    context: Context,
    private val alTocco: (Punto) -> Unit,
    private val tenendoPremuto: (Punto) -> Unit,
) : Layer() {

    private val partenza = segno(context, R.drawable.segno_partenza)
    private val arrivo = segno(context, R.drawable.segno_arrivo)
    private val intermedio = segno(context, R.drawable.segno_intermedio)

    private val pallino = segno(context, R.drawable.segno_punto)
    private val spillo = segno(context, R.drawable.segno_cercato)

    private val densita = context.resources.displayMetrics.density
    private val numeri: Paint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(Color.WHITE)
        setTextAlign(Align.CENTER)
        setTextSize(13 * densita)
        setTypeface(FontFamily.DEFAULT, FontStyle.BOLD)
    }

    // La mappa si disegna fuori dalla schermata principale.
    @Volatile
    private var tappe: List<Punto> = emptyList()

    /** Il posto trovato con la ricerca, indicato da uno spillo. */
    @Volatile
    var cercato: Punto? = null
        set(valore) {
            field = valore
            requestRedraw()
        }

    fun mostra(nuove: List<Punto>) {
        tappe = nuove
        requestRedraw()
    }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val mappa = MercatorProjection.getMapSize(zoomLevel, displayModel.tileSize)
        fun dove(punto: Punto) = Point(
            MercatorProjection.longitudeToPixelX(punto.longitudine, mappa) - topLeftPoint.x,
            MercatorProjection.latitudeToPixelY(punto.latitudine, mappa) - topLeftPoint.y,
        )
        val daDisegnare = tappe.map(::dove)
        for (p in daDisegnare) {
            canvas.drawBitmap(pallino, (p.x - pallino.width / 2).toInt(), (p.y - pallino.height / 2).toInt())
        }
        daDisegnare.forEachIndexed { i, p ->
            canvas.dritto(rotation, p) {
                val eArrivo = i > 0 && i == daDisegnare.lastIndex
                val segno = if (i == 0) partenza else if (eArrivo) arrivo else intermedio
                canvas.drawBitmap(segno, (if (eArrivo) p.x - segno.width else p.x).toInt(), p.y.toInt())

                val numero = (i + 1).toString()
                val centro = CENTRO_DP * densita
                canvas.drawText(
                    numero,
                    (if (eArrivo) p.x - centro else p.x + centro).toInt(),
                    (p.y + centro + numeri.getTextHeight(numero) / 2).toInt(),
                    numeri,
                )
            }
        }
        cercato?.let(::dove)?.let { p ->
            canvas.dritto(rotation, p) {
                canvas.drawBitmap(spillo, (p.x - spillo.width / 2).toInt(), (p.y - spillo.height).toInt())
            }
        }
    }

    override fun onTap(tapLatLong: LatLong, layerXY: Point?, tapXY: Point?): Boolean {
        alTocco(Punto(tapLatLong.latitude, tapLatLong.longitude))
        return true
    }

    override fun onLongPress(tapLatLong: LatLong, layerXY: Point?, tapXY: Point?): Boolean {
        tenendoPremuto(Punto(tapLatLong.latitude, tapLatLong.longitude))
        return true
    }

    private fun segno(context: Context, disegno: Int): Bitmap =
        AndroidGraphicFactory.convertToBitmap(context.getDrawable(disegno))

    private companion object {
        /** Dal punto al centro del tondo, in orizzontale e in verticale, come nei disegni dei segni. */
        const val CENTRO_DP = 18
    }
}
