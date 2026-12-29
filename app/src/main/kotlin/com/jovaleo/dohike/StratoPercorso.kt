package com.jovaleo.dohike

import android.content.Context
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.PuntoPercorso
import org.mapsforge.core.graphics.Cap
import org.mapsforge.core.graphics.Join
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.GroupLayer
import org.mapsforge.map.layer.overlay.Polyline

/**
 * La linea del percorso sulla mappa, viola. Dove non si sa quanto è difficile il sentiero dentro è chiara: di viola
 * restano solo i lati, perché si veda bene su ogni terreno. La legenda, in [Legenda], ripete colori e misure.
 */
class StratoPercorso(context: Context) : GroupLayer() {

    private val densita = context.resources.displayMetrics.density
    private val bordo = pennello(context.getColor(R.color.bordo_percorso), 9f)
    private val viola = pennello(context.getColor(R.color.percorso), 5f)
    private val chiaro = pennello(context.getColor(R.color.percorso_ignoto), 3f)

    fun mostra(percorso: Percorso?) {
        val linee: List<Polyline> = if (percorso == null) emptyList() else buildList {
            add(linea(percorso.punti, bordo))
            add(linea(percorso.punti, viola))
            percorso.senzaDifficolta.forEach { add(linea(it, chiaro)) }
        }
        // La mappa si disegna fuori dalla schermata principale: non deve trovare l'elenco a metà.
        synchronized(this) {
            layers.clear()
            layers.addAll(linee)
            setDisplayModel(displayModel)
        }
        requestRedraw()
    }

    private fun linea(punti: List<PuntoPercorso>, pennello: Paint) =
        Polyline(pennello, AndroidGraphicFactory.INSTANCE).apply {
            addPoints(punti.map { LatLong(it.punto.latitudine, it.punto.longitudine) })
        }

    private fun pennello(colore: Int, larghezzaDp: Float): Paint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(colore)
        setStyle(Style.STROKE)
        setStrokeWidth(larghezzaDp * densita)
        setStrokeCap(Cap.ROUND)
        setStrokeJoin(Join.ROUND)
    }
}
