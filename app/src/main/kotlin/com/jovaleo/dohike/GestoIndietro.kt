package com.jovaleo.dohike

import android.app.Activity
import android.os.Build
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

/** Il tasto indietro chiude prima quello che è aperto sopra la mappa, e solo dopo esce dall'app. */
class GestoIndietro(private val activity: Activity) {

    private val aperti = LinkedHashMap<String, () -> Unit>()

    // Da Android 13 bisogna dire in anticipo se il gesto lo si vuole per sé.
    private val risposta: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) OnBackInvokedCallback { chiudiUltimo() } else null

    /** Dice se [che] ora è aperto, e come si chiude. */
    fun aggiorna(che: String, aperto: Boolean, chiudi: () -> Unit) {
        val prima = aperti.isNotEmpty()
        if (aperto) aperti[che] = chiudi else aperti.remove(che)
        if (prima != aperti.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val gesti = activity.onBackInvokedDispatcher
            val mia = risposta as OnBackInvokedCallback
            if (prima) gesti.unregisterOnBackInvokedCallback(mia)
            else gesti.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, mia)
        }
    }

    /** Falso se non c'era nulla da chiudere. */
    fun chiudiUltimo(): Boolean {
        val ultimo = aperti.values.lastOrNull() ?: return false
        ultimo()
        return true
    }
}
