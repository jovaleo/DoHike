package com.jovaleo.dohike

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.hypot

/** La parte del pannello che resta sempre in vista. Si trascina da ogni punto, anche partendo da un comando. */
class Testata(context: Context, attributi: AttributeSet?) : LinearLayout(context, attributi) {

    /** Chiamato mentre la si trascina, con vero se si va in su. */
    var alTrascino: (Boolean) -> Unit = {}

    private val scatto = SCATTO_DP * resources.displayMetrics.density
    private var inizioX = 0f
    private var inizioY = 0f
    private var trascinata = false

    override fun dispatchTouchEvent(evento: MotionEvent): Boolean {
        if (evento.actionMasked == MotionEvent.ACTION_DOWN) {
            inizioX = evento.rawX
            inizioY = evento.rawY
            trascinata = false
        }
        val spostato = evento.rawY - inizioY
        if (!trascinata && hypot(evento.rawX - inizioX, spostato) > scatto) {
            trascinata = true
            lascia(evento)
        }
        if (trascinata && abs(spostato) > scatto) alTrascino(spostato < 0)
        return trascinata || super.dispatchTouchEvent(evento)
    }

    /** Quello che c'è sotto il dito crede che lo si stia toccando: gli si dice di no. */
    private fun lascia(evento: MotionEvent) {
        val fine = MotionEvent.obtain(evento).apply { action = MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(fine)
        fine.recycle()
    }

    private companion object {
        const val SCATTO_DP = 16
    }
}
