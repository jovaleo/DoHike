package com.jovaleo.dohike

import android.content.Context
import com.jovaleo.dohike.core.Impianti
import com.jovaleo.dohike.core.Impianto
import com.jovaleo.dohike.core.TipoImpianto
import org.mapsforge.core.graphics.Align
import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Cap
import org.mapsforge.core.graphics.Color
import org.mapsforge.core.graphics.FontFamily
import org.mapsforge.core.graphics.FontStyle
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import kotlin.math.hypot

/** Mette in evidenza funivie, ovovie e seggiovie, che sulle mappe sono linee nere sottili. */
class StratoImpianti(context: Context) : Layer() {

    private val impianti: List<Impianto> by lazy { Impianti.leggi() }

    private val densita = context.resources.displayMetrics.density
    private val colore = context.getColor(R.color.impianti)
    private val bordo = linea(android.graphics.Color.WHITE, 6f)
    private val fune = linea(colore, 3f)
    private val segni: Map<TipoImpianto, Bitmap> = TipoImpianto.entries.associateWith {
        AndroidGraphicFactory.convertToBitmap(context.getDrawable(segno(it)))
    }
    private val alone = scritta().apply {
        setColor(Color.WHITE)
        setStyle(Style.STROKE)
        setStrokeWidth(3 * densita)
    }
    private val nome = scritta().apply { setColor(colore) }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        if (zoomLevel < ZOOM_LINEA) return
        val mappa = MercatorProjection.getMapSize(zoomLevel, displayModel.tileSize)
        val visibili = with(boundingBox) {
            impianti.filter { it.puoToccare(minLatitude, minLongitude, maxLatitude, maxLongitude) }
        }.map { impianto ->
            impianto to impianto.punti.map {
                Point(
                    MercatorProjection.longitudeToPixelX(it.longitudine, mappa) - topLeftPoint.x,
                    MercatorProjection.latitudeToPixelY(it.latitudine, mappa) - topLeftPoint.y,
                )
            }
        }
        for (pennello in listOf(bordo, fune)) {
            for ((_, linea) in visibili) linea.zipWithNext { a, b ->
                canvas.drawLine(a.x.toInt(), a.y.toInt(), b.x.toInt(), b.y.toInt(), pennello)
            }
        }
        if (zoomLevel < ZOOM_SEGNO) return
        for ((impianto, linea) in visibili) {
            val segno = segni.getValue(impianto.tipo)
            for (p in lungo(linea)) canvas.dritto(rotation, p) {
                canvas.drawBitmap(segno, (p.x - segno.width / 2).toInt(), (p.y - segno.height / 2).toInt())
                if (zoomLevel >= ZOOM_NOME && impianto.nome.isNotEmpty()) {
                    val y = (p.y + segno.height / 2 + 14 * densita).toInt()
                    canvas.drawText(impianto.nome, p.x.toInt(), y, alone)
                    canvas.drawText(impianto.nome, p.x.toInt(), y, nome)
                }
            }
        }
    }

    /** I punti della linea dove mettere un segno: uno in mezzo, di più se da vicino è molto lunga. */
    private fun lungo(linea: List<Point>): List<Point> {
        val tratti = linea.zipWithNext()
        val lunghezza = tratti.sumOf { (a, b) -> hypot(b.x - a.x, b.y - a.y) }
        val quanti = (lunghezza / (OGNI_DP * densita)).toInt().coerceAtLeast(1)
        return List(quanti) { i ->
            var resto = lunghezza * (i + 0.5) / quanti
            for ((a, b) in tratti) {
                val lungo = hypot(b.x - a.x, b.y - a.y)
                if (lungo > 0 && resto <= lungo) {
                    return@List Point(a.x + (b.x - a.x) * resto / lungo, a.y + (b.y - a.y) * resto / lungo)
                }
                resto -= lungo
            }
            linea.last()
        }
    }

    private fun linea(colore: Int, larghezzaDp: Float): Paint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(colore)
        setStyle(Style.STROKE)
        setStrokeWidth(larghezzaDp * densita)
        setStrokeCap(Cap.ROUND)
    }

    private fun scritta(): Paint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setTextAlign(Align.CENTER)
        setTextSize(12 * densita)
        setTypeface(FontFamily.DEFAULT, FontStyle.BOLD)
    }

    companion object {
        private const val ZOOM_LINEA = 11
        private const val ZOOM_SEGNO = 13
        private const val ZOOM_NOME = 15
        private const val OGNI_DP = 300

        fun segno(tipo: TipoImpianto): Int = when (tipo) {
            TipoImpianto.FUNIVIA -> R.drawable.segno_funivia
            TipoImpianto.OVOVIA -> R.drawable.segno_ovovia
            TipoImpianto.SEGGIOVIA -> R.drawable.segno_seggiovia
        }
    }
}
