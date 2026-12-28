package com.jovaleo.dohike

import android.content.Context
import android.content.res.Configuration
import android.util.AttributeSet
import android.widget.LinearLayout

/** Lascia sempre in vista un pezzo di mappa: oltre una certa altezza il contenuto scorre. */
class Pannello(context: Context, attributi: AttributeSet?) : LinearLayout(context, attributi) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val spazio = MeasureSpec.getSize(heightMeasureSpec)
        val diLato = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val massima = if (diLato) spazio else (spazio * PARTE_MASSIMA).toInt()
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(massima, MeasureSpec.AT_MOST))
    }

    private companion object {
        const val PARTE_MASSIMA = 0.6
    }
}
