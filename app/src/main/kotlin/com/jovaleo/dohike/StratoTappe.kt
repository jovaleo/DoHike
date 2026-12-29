package com.jovaleo.dohike

import android.content.Context
import com.jovaleo.dohike.core.Itinerario
import com.jovaleo.dohike.core.Punto
import com.jovaleo.dohike.core.Scarto
import com.jovaleo.dohike.core.tappaToccata
import org.mapsforge.core.graphics.Align
import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Color
import org.mapsforge.core.graphics.FontFamily
import org.mapsforge.core.graphics.FontStyle
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer

/**
 * Disegna partenza, punti intermedi e arrivo, numerati nell'ordine in cui si percorrono, e il posto
 * cercato. Avvisa quando si tocca la mappa, e quando si tiene premuto uno dei punti.
 *
 * Il numero sta di lato, così si vede che cosa c'è nel punto.
 */
class StratoTappe(
    context: Context,
    private val alTocco: (Punto) -> Unit,
    private val tenendoPremuto: (Punto) -> Unit,
    private val tappaPremuta: (Int) -> Unit,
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
    private var itinerario = Itinerario()

    /** Il punto che si sta trascinando, con il posto dove è arrivato se si è già mosso. */
    private class InMano(val quale: Int, val dove: Punto?)

    @Volatile
    private var inMano: InMano? = null
    private val alone: Paint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(context.getColor(R.color.alone_tappa))
        setStyle(Style.FILL)
    }

    /** Com'era la mappa nell'ultimo disegno: serve a capire quale punto si preme. */
    private class Disegnata(val zoom: Byte, val rotazione: Rotation)

    @Volatile
    private var disegnata: Disegnata? = null

    /** Il posto trovato con la ricerca, indicato da uno spillo. */
    @Volatile
    var cercato: Punto? = null
        set(valore) {
            field = valore
            requestRedraw()
        }

    fun mostra(nuovo: Itinerario) {
        inMano = null
        itinerario = nuovo
        requestRedraw()
    }

    /** Mette in evidenza il punto che si trascina, e lo disegna dov'è arrivato. */
    fun inMano(quale: Int?, dove: Punto?) {
        inMano = quale?.let { InMano(it, dove) }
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
        disegnata = Disegnata(zoomLevel, rotation)
        val presa = inMano
        val spostato = presa?.dove?.let { itinerario.sposta(presa.quale, it) } ?: itinerario
        val daDisegnare = spostato.tappe.map(::dove)
        presa?.let { daDisegnare.getOrNull(it.quale) }?.let { p ->
            canvas.drawCircle(p.x.toInt(), p.y.toInt(), (ALONE_DP * densita).toInt(), alone)
        }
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
        val premuta = sotto(tapLatLong)
        if (premuta != null) tappaPremuta(premuta)
        else tenendoPremuto(Punto(tapLatLong.latitude, tapLatLong.longitude))
        return true
    }

    /** La tappa sotto il dito, se c'è. */
    private fun sotto(dito: LatLong): Int? {
        val ora = disegnata ?: return null
        val mappa = MercatorProjection.getMapSize(ora.zoom, displayModel.tileSize)
        val x = MercatorProjection.longitudeToPixelX(dito.longitude, mappa)
        val y = MercatorProjection.latitudeToPixelY(dito.latitude, mappa)
        // I tondi restano dritti anche se la mappa è girata: le distanze si guardano sullo schermo.
        val giro = Rotation(ora.rotazione.degrees, 0f, 0f)
        val scarti = itinerario.tappe.map {
            val scarto = giro.rotate(
                MercatorProjection.longitudeToPixelX(it.longitudine, mappa) - x,
                MercatorProjection.latitudeToPixelY(it.latitudine, mappa) - y,
                true,
            )
            Scarto(scarto.x / densita, scarto.y / densita)
        }
        return tappaToccata(scarti, CENTRO_DP.toDouble(), DITO_DP)
    }

    private fun segno(context: Context, disegno: Int): Bitmap =
        AndroidGraphicFactory.convertToBitmap(context.getDrawable(disegno))

    private companion object {
        /** Dal punto al centro del tondo, in orizzontale e in verticale, come nei disegni dei segni. */
        const val CENTRO_DP = 18

        /** Quanto può essere lontano il dito dal punto o dal tondo che vuole premere. */
        const val DITO_DP = 24.0
        const val ALONE_DP = 26
    }
}
