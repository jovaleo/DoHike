package com.jovaleo.dohike

import android.content.Context
import com.jovaleo.dohike.core.LineaDritta
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Display
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Path
import org.mapsforge.core.mapelements.MapElementContainer
import org.mapsforge.core.mapelements.PointTextContainer
import org.mapsforge.core.mapelements.SymbolContainer
import org.mapsforge.core.mapelements.WayTextContainer
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.labels.LabelLayer
import org.mapsforge.map.layer.labels.LabelStore

/**
 * I nomi e i numeri della mappa salvata e i segni degli impianti, sopra alle linee e scelti tutti insieme per lo
 * schermo intero: così nessuno copre l'altro.
 *
 * Da solo Mapsforge scrive i nomi quadrato per quadrato, e perde quelli che stanno a cavallo di due: circa un
 * rifugio su quattro.
 *
 * @param nomi quelli della mappa salvata; nella mappa online sono già nelle immagini
 */
class StratoNomi(context: Context, nomi: LabelStore?) :
    LabelLayer(AndroidGraphicFactory.INSTANCE, NomiESegni(nomi, SegniImpianti(context))) {

    override fun draw(canvas: Canvas, topLeftPoint: Point, rotation: Rotation) {
        for (nome in elementsToDraw) {
            val tela = if (nome is WayTextContainer) ScritteDritte(canvas, nome, topLeftPoint, rotation) else canvas
            nome.draw(tela, topLeftPoint, matrix, rotation)
        }
    }

    private class NomiESegni(private val nomi: LabelStore?, private val impianti: SegniImpianti) : LabelStore {

        override fun clear() {
            nomi?.clear()
        }

        override fun getVersion() = nomi?.version ?: 0

        override fun getVisibleItems(upperLeft: Tile, lowerRight: Tile): List<MapElementContainer> {
            val tutti = nomi?.getVisibleItems(upperLeft, lowerRight).orEmpty()
            val simboli = tutti.filterIsInstance<SymbolContainer>().map { it.point }
            // Mapsforge riordina l'elenco che riceve.
            val elenco = tutti.toMutableList()
            elenco.replaceAll { nome -> if (nome is PointTextContainer) aPosto(nome, simboli) else nome }
            elenco += impianti.tra(upperLeft, lowerRight)
            return elenco
        }

        /**
         * Rimette sotto al simbolo i nomi dei rifugi disegnati come edifici.
         *
         * La distanza dal simbolo Mapsforge la conta due volte, e metà la gira insieme alla mappa: il nome finiva
         * sul simbolo e non si vedeva più. Qui la conta tutta dopo, e a mappa dritta non cambia niente.
         */
        private fun aPosto(nome: PointTextContainer, simboli: List<Point>): MapElementContainer {
            val destra = nome.horizontalOffset
            val sotto = nome.verticalOffset
            if (destra == 0.0 && sotto == 0.0) return nome
            val simbolo = simboli.find { it.offset(destra, sotto).distance(nome.point) < 0.5 } ?: return nome
            return AndroidGraphicFactory.INSTANCE.createPointTextContainer(
                simbolo, 2 * destra, 2 * sotto, Display.IFSPACE, nome.priority, nome.text,
                nome.paintFront, nome.paintBack, nome.symbolContainer, nome.position, nome.maxTextWidth,
            )
        }
    }

    /**
     * Scrive dritti i numeri dei sentieri e le quote delle curve.
     *
     * Mapsforge segue la linea girando una cifra alla volta, e un 1 inclinato sembra un 7: 1500 diventava 7500.
     * I nomi lunghi restano sulla linea, che dritti la perderebbero.
     */
    private class ScritteDritte(
        private val tela: Canvas,
        private val scritta: WayTextContainer,
        private val angolo: Point,
        private val rotazione: Rotation,
    ) : Canvas by tela {

        override fun drawPathText(text: String, path: Path, paint: Paint) {
            if (text.length > CORTA) return tela.drawPathText(text, path, paint)
            val mezzo = scritta.getClashRect(Rotation.NULL_ROTATION).center
            val linea = LineaDritta.lungo(
                scritta.point.x - angolo.x,
                scritta.point.y - angolo.y,
                mezzo.x - angolo.x,
                mezzo.y - angolo.y,
                paint.getTextWidth(text) + 1.0,
                rotazione.radians,
            )
            val dritta = AndroidGraphicFactory.INSTANCE.createPath()
            dritta.moveTo(linea.inizioX.toFloat(), linea.inizioY.toFloat())
            dritta.lineTo(linea.fineX.toFloat(), linea.fineY.toFloat())
            tela.drawPathText(text, dritta, paint)
        }
    }

    private companion object {
        /** Quante lettere hanno al massimo i numeri dei sentieri, sigle comprese. */
        const val CORTA = 6
    }
}
