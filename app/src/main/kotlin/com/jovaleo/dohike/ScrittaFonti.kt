package com.jovaleo.dohike

import android.view.View
import android.widget.TextView

/**
 * La scritta con le fonti della mappa. Si vede quando si apre l'app e quando si cambia mappa, poi lascia libera la mappa:
 * da lì in poi le fonti si leggono in [Informazioni]. OpenStreetMap lo permette dopo cinque secondi.
 */
class ScrittaFonti(private val scritta: TextView) {

    private val nascondi = Runnable {
        scritta.animate().alpha(0f).withEndAction { scritta.visibility = View.GONE }
    }

    init {
        // Con una finestra davanti, come l'avvertenza della prima volta, non si legge: il tempo riparte quando si chiude.
        scritta.viewTreeObserver.addOnWindowFocusChangeListener { aspetta() }
    }

    fun mostra(testo: Int) {
        scritta.animate().cancel()
        scritta.setText(testo)
        scritta.alpha = 1f
        scritta.visibility = View.VISIBLE
        aspetta()
    }

    private fun aspetta() {
        scritta.removeCallbacks(nascondi)
        if (scritta.hasWindowFocus()) scritta.postDelayed(nascondi, SETTE_SECONDI)
    }

    private companion object {
        const val SETTE_SECONDI = 7_000L
    }
}
