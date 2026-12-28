package com.jovaleo.dohike

import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import com.jovaleo.dohike.core.Punto
import org.mapsforge.core.model.Point
import org.mapsforge.map.android.view.MapView
import kotlin.math.hypot

/**
 * Sposta un punto del percorso trascinandolo, dopo che lo si è tenuto premuto.
 *
 * Mentre si trascina il punto sta un po' sopra al dito, che altrimenti lo coprirebbe. Con un secondo dito
 * si rinuncia, e se il dito non si muove il punto resta dov'è.
 */
@SuppressLint("ClickableViewAccessibility")
class TrascinaTappe(
    private val mappa: MapView,
    private val segni: StratoTappe,
    private val spostata: (Int, Punto) -> Unit,
) {
    private val densita = mappa.resources.displayMetrics.density

    /** Il punto che si ha in mano, contando da zero. */
    private var quale: Int? = null
    private var dove: Punto? = null

    // Dov'è il dito, e dov'era quando ha preso il punto.
    private var x = 0f
    private var y = 0f
    private var inizioX = 0f
    private var inizioY = 0f

    init {
        mappa.setOnTouchListener { _, evento -> ascolta(evento) }
    }

    /** Il dito, ancora appoggiato, tiene premuto questo punto. */
    fun comincia(tappa: Int) {
        quale = tappa
        dove = null
        inizioX = x
        inizioY = y
        segni.inMano(tappa, null)
        mappa.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    /** Vero se il movimento serve a trascinare: la mappa non deve seguirlo. */
    private fun ascolta(evento: MotionEvent): Boolean {
        if (evento.actionMasked == MotionEvent.ACTION_DOWN && quale != null) lascia()
        if (evento.actionIndex == 0) {
            x = evento.x
            y = evento.y
        }
        val tappa = quale ?: return false
        when (evento.actionMasked) {
            MotionEvent.ACTION_MOVE -> segui(tappa)
            MotionEvent.ACTION_UP -> {
                val nuovo = dove
                lascia()
                fermaGesti(evento)
                nuovo?.let { spostata(tappa, it) }
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                lascia()
                fermaGesti(evento)
            }
        }
        return true
    }

    private fun segui(tappa: Int) {
        if (dove == null && hypot(x - inizioX, y - inizioY) < SCATTO_DP * densita) return
        dove = suMappa(x.toDouble(), (y - SOPRA_IL_DITO_DP * densita).toDouble()) ?: return
        segni.inMano(tappa, dove)
    }

    private fun lascia() {
        quale = null
        dove = null
        segni.inMano(null, null)
    }

    /** La mappa ha visto il dito scendere ma non salire: glielo si dice, o aspetterebbe ancora. */
    private fun fermaGesti(evento: MotionEvent) {
        val fine = MotionEvent.obtain(evento).apply { action = MotionEvent.ACTION_CANCEL }
        mappa.onTouchEvent(fine)
        fine.recycle()
    }

    /** Il punto della mappa sotto un punto dello schermo, anche con la mappa girata. */
    private fun suMappa(x: Double, y: Double): Punto? {
        val dritto = mappa.mapRotation.rotate(Point(x - mappa.offsetX, y - mappa.offsetY))
        return mappa.mapViewProjection.fromPixels(dritto.x, dritto.y)?.let { Punto(it.latitude, it.longitude) }
    }

    private companion object {
        const val SCATTO_DP = 8
        const val SOPRA_IL_DITO_DP = 48
    }
}
