package com.jovaleo.dohike

import android.content.Context
import android.util.TypedValue
import com.jovaleo.dohike.core.Impianti
import com.jovaleo.dohike.core.Impianto
import com.jovaleo.dohike.core.LineaImpianto
import com.jovaleo.dohike.core.PuntoLinea
import com.jovaleo.dohike.core.TipoImpianto
import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Cap
import org.mapsforge.core.graphics.Color
import org.mapsforge.core.graphics.Display
import org.mapsforge.core.graphics.FontFamily
import org.mapsforge.core.graphics.FontStyle
import org.mapsforge.core.graphics.Join
import org.mapsforge.core.graphics.Matrix
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Position
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.mapelements.MapElementContainer
import org.mapsforge.core.mapelements.SymbolContainer
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rectangle
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer

private val impianti: List<Impianto> by lazy { Impianti.leggi() }

/** Mette in evidenza funivie, ovovie e seggiovie, che sulle mappe sono linee nere sottili. */
class StratoImpianti(context: Context) : Layer() {

    private val densita = context.resources.displayMetrics.density
    private val bordo = linea(android.graphics.Color.WHITE, 6f)
    private val fune = linea(context.getColor(R.color.impianti), 3f)
    private val freccia = FrecciaImpianto(context)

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
            impianto to impianto.linea(mappa).map { it.offset(-topLeftPoint.x, -topLeftPoint.y) }
        }
        for (pennello in listOf(bordo, fune)) {
            for ((_, linea) in visibili) linea.zipWithNext { a, b ->
                canvas.drawLine(a.x.toInt(), a.y.toInt(), b.x.toInt(), b.y.toInt(), pennello)
            }
        }
        if (zoomLevel < ZOOM_SEGNO) return
        for ((impianto, linea) in visibili) {
            impianto.frecce(linea.perSegni(densita)).forEach { freccia.disegna(canvas, it) }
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

/** La punta di freccia che dice da che parte sale un impianto: la stessa sulla mappa e nella legenda. */
class FrecciaImpianto(context: Context) {

    private val densita = context.resources.displayMetrics.density
    private val bordo = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(Color.WHITE)
        setStyle(Style.STROKE)
        setStrokeWidth(3 * densita)
        setStrokeJoin(Join.ROUND)
    }
    private val dentro = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(context.getColor(R.color.impianti))
        setStyle(Style.FILL)
    }

    fun disegna(canvas: Canvas, dove: PuntoLinea) {
        val sagoma = AndroidGraphicFactory.INSTANCE.createPath()
        for ((i, vertice) in VERTICI.withIndex()) {
            val (avanti, lato) = vertice
            val x = (dove.x + (dove.versoX * avanti - dove.versoY * lato) * densita).toFloat()
            val y = (dove.y + (dove.versoY * avanti + dove.versoX * lato) * densita).toFloat()
            if (i == 0) sagoma.moveTo(x, y) else sagoma.lineTo(x, y)
        }
        sagoma.close()
        canvas.drawPath(sagoma, bordo)
        canvas.drawPath(sagoma, dentro)
    }

    private companion object {
        /** Quanto stanno avanti e di lato rispetto al centro, in dp: la punta, un'ala, l'incavo dietro e l'altra ala. */
        val VERTICI = (LineaImpianto.FRECCIA / 2).let { mezza ->
            listOf(mezza to 0.0, -mezza to 6.0, -mezza / 2 to 0.0, -mezza to -6.0)
        }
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
            val linea = impianto.linea(primo.mapSize).perSegni(schermo.density)
            val segno = segni.getValue(impianto.tipo)
            val conNome = primo.zoomLevel >= ZOOM_NOME && impianto.nome.isNotEmpty()
            linea.segni().flatMap { dove ->
                listOfNotNull(
                    SymbolContainer(Point(dove.x, dove.y), Display.IFSPACE, PRIORITA_SEGNO, null, segno, true),
                    if (conNome) scrivi(impianto, dove, segno) else null,
                )
            } + impianto.frecce(linea).map { PostoFreccia(Point(it.x, it.y), schermo.density) }
        }
    }

    /** Il nome sta sotto al segno, ma se la freccia va da quella parte sta sopra, per non coprirla. */
    private fun scrivi(impianto: Impianto, dove: PuntoLinea, segno: Bitmap): MapElementContainer {
        val sopra = impianto.versoCerto && dove.versoY > 0
        val distanza = segno.height / 2 + 2.0 * schermo.density
        return AndroidGraphicFactory.INSTANCE.createPointTextContainer(
            Point(dove.x, dove.y), 0.0, if (sopra) -distanza else distanza, Display.IFSPACE, PRIORITA_NOME,
            impianto.nome, nome, alone, null, if (sopra) Position.ABOVE else Position.BELOW,
            (LARGO_DP * schermo.density).toInt(),
        )
    }

    /**
     * Tiene libero il posto di una freccia, che disegna [StratoImpianti]: i numeri dei sentieri si ripetono e possono
     * stare un po' più in là. I nomi invece passano davanti.
     */
    private class PostoFreccia(dove: Point, densita: Float) :
        MapElementContainer(dove, Display.IFSPACE, PRIORITA_FRECCIA) {

        private val mezzo = LineaImpianto.FRECCIA / 2 * densita

        override fun getBoundary() = Rectangle(-mezzo, -mezzo, mezzo, mezzo)

        override fun draw(canvas: Canvas, origin: Point, matrix: Matrix, rotation: Rotation) = Unit
    }

    private fun scritta(): Paint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, schermo))
        setTypeface(FontFamily.DEFAULT, FontStyle.BOLD)
    }

    companion object {
        private const val ZOOM_NOME = 15
        private const val LARGO_DP = 160

        // Se manca il posto vengono prima i rifugi, e il nome dell'impianto lascia passare anche paesi e cime:
        // le precedenze degli altri sono in `sentieri.xml`.
        private const val PRIORITA_SEGNO = 45
        private const val PRIORITA_NOME = 30
        private const val PRIORITA_FRECCIA = 17

        fun segno(tipo: TipoImpianto): Int = when (tipo) {
            TipoImpianto.FUNIVIA -> R.drawable.segno_funivia
            TipoImpianto.OVOVIA -> R.drawable.segno_ovovia
            TipoImpianto.SEGGIOVIA -> R.drawable.segno_seggiovia
        }
    }
}

/** Da qui in su ci sono i segni e le frecce: più da lontano la linea è troppo corta. */
private const val ZOOM_SEGNO = 13

private fun visibili(riquadro: BoundingBox) = with(riquadro) {
    impianti.filter { it.puoToccare(minLatitude, minLongitude, maxLatitude, maxLongitude) }
}

private fun Impianto.frecce(linea: LineaImpianto) = if (versoCerto) linea.frecce() else emptyList()

private fun List<Point>.perSegni(densita: Float) = LineaImpianto(map { it.x to it.y }, densita.toDouble())

/** I punti dell'impianto su una mappa del mondo larga così. */
private fun Impianto.linea(mappa: Long) = punti.map {
    Point(MercatorProjection.longitudeToPixelX(it.longitudine, mappa), MercatorProjection.latitudeToPixelY(it.latitudine, mappa))
}
