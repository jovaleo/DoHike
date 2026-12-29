package com.jovaleo.dohike

import android.content.Context
import android.util.TypedValue
import com.jovaleo.dohike.core.Impianti
import com.jovaleo.dohike.core.Impianto
import com.jovaleo.dohike.core.TipoImpianto
import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Cap
import org.mapsforge.core.graphics.Color
import org.mapsforge.core.graphics.Display
import org.mapsforge.core.graphics.FontFamily
import org.mapsforge.core.graphics.FontStyle
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Position
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.mapelements.MapElementContainer
import org.mapsforge.core.mapelements.SymbolContainer
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import kotlin.math.hypot

private val impianti: List<Impianto> by lazy { Impianti.leggi() }

/** Mette in evidenza funivie, ovovie e seggiovie, che sulle mappe sono linee nere sottili. */
class StratoImpianti(context: Context) : Layer() {

    private val densita = context.resources.displayMetrics.density
    private val bordo = linea(android.graphics.Color.WHITE, 6f)
    private val fune = linea(context.getColor(R.color.impianti), 3f)

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        if (zoomLevel < ZOOM_LINEA) return
        val mappa = MercatorProjection.getMapSize(zoomLevel, displayModel.tileSize)
        val visibili = visibili(boundingBox).map { impianto ->
            impianto.linea(mappa).map { it.offset(-topLeftPoint.x, -topLeftPoint.y) }
        }
        for (pennello in listOf(bordo, fune)) {
            for (linea in visibili) linea.zipWithNext { a, b ->
                canvas.drawLine(a.x.toInt(), a.y.toInt(), b.x.toInt(), b.y.toInt(), pennello)
            }
        }
    }

    private fun linea(colore: Int, larghezzaDp: Float): Paint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(colore)
        setStyle(Style.STROKE)
        setStrokeWidth(larghezzaDp * densita)
        setStrokeCap(Cap.ROUND)
    }

    private companion object {
        const val ZOOM_LINEA = 11
    }
}

/** I segni che dicono che impianto è, e da vicino il nome. Li disegna [StratoNomi], insieme ai nomi della mappa. */
class SegniImpianti(context: Context) {

    private val schermo = context.resources.displayMetrics
    private val segni: Map<TipoImpianto, Bitmap> = TipoImpianto.entries.associateWith {
        AndroidGraphicFactory.convertToBitmap(context.getDrawable(segno(it)))
    }
    private val alone = scritta().apply {
        setColor(Color.WHITE)
        setStyle(Style.STROKE)
        setStrokeWidth(3 * schermo.density)
    }
    private val nome = scritta().apply { setColor(context.getColor(R.color.impianti)) }

    /** Quelli da disegnare tra due quadrati della mappa, il primo in alto a sinistra e l'ultimo in basso a destra. */
    fun tra(primo: Tile, ultimo: Tile): List<MapElementContainer> {
        if (primo.zoomLevel < ZOOM_SEGNO) return emptyList()
        return visibili(Tile.getBoundingBox(primo, ultimo)).flatMap { impianto ->
            val segno = segni.getValue(impianto.tipo)
            lungo(impianto.linea(primo.mapSize)).flatMap { dove ->
                listOfNotNull(
                    SymbolContainer(dove, Display.IFSPACE, PRIORITA_SEGNO, null, segno, true),
                    if (primo.zoomLevel < ZOOM_NOME || impianto.nome.isEmpty()) null
                    else AndroidGraphicFactory.INSTANCE.createPointTextContainer(
                        dove, 0.0, segno.height / 2 + 2.0 * schermo.density, Display.IFSPACE, PRIORITA_NOME,
                        impianto.nome, nome, alone, null, Position.BELOW, (LARGO_DP * schermo.density).toInt(),
                    ),
                )
            }
        }
    }

    /** I punti della linea dove mettere un segno: uno in mezzo, di più se da vicino è molto lunga. */
    private fun lungo(linea: List<Point>): List<Point> {
        val tratti = linea.zipWithNext()
        val lunghezza = tratti.sumOf { (a, b) -> hypot(b.x - a.x, b.y - a.y) }
        val quanti = (lunghezza / (OGNI_DP * schermo.density)).toInt().coerceAtLeast(1)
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

    private fun scritta(): Paint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, schermo))
        setTypeface(FontFamily.DEFAULT, FontStyle.BOLD)
    }

    companion object {
        private const val ZOOM_SEGNO = 13
        private const val ZOOM_NOME = 15
        private const val OGNI_DP = 300
        private const val LARGO_DP = 160

        // Se manca il posto vengono prima i rifugi, e il nome dell'impianto lascia passare anche paesi e cime:
        // le precedenze degli altri sono in `sentieri.xml`.
        private const val PRIORITA_SEGNO = 45
        private const val PRIORITA_NOME = 30

        fun segno(tipo: TipoImpianto): Int = when (tipo) {
            TipoImpianto.FUNIVIA -> R.drawable.segno_funivia
            TipoImpianto.OVOVIA -> R.drawable.segno_ovovia
            TipoImpianto.SEGGIOVIA -> R.drawable.segno_seggiovia
        }
    }
}

private fun visibili(riquadro: BoundingBox) = with(riquadro) {
    impianti.filter { it.puoToccare(minLatitude, minLongitude, maxLatitude, maxLongitude) }
}

/** I punti dell'impianto su una mappa del mondo larga così. */
private fun Impianto.linea(mappa: Long) = punti.map {
    Point(MercatorProjection.longitudeToPixelX(it.longitudine, mappa), MercatorProjection.latitudeToPixelY(it.latitudine, mappa))
}
