package com.jovaleo.dohike

import android.app.Activity
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

/** Il tasto indietro chiude prima quello che è aperto sopra la mappa, e solo dopo esce dall'app. */
class GestoIndietro(private val activity: Activity) {

    private val aperti = LinkedHashMap<String, () -> Unit>()

    // Ad Android bisogna dire in anticipo se il gesto lo si vuole per sé.
    private val risposta = OnBackInvokedCallback { aperti.values.lastOrNull()?.invoke() }

    /** Dice se [che] ora è aperto, e come si chiude. */
    fun aggiorna(che: String, aperto: Boolean, chiudi: () -> Unit) {
        val prima = aperti.isNotEmpty()
        if (aperto) aperti[che] = chiudi else aperti.remove(che)
        if (prima != aperti.isNotEmpty()) {
            val gesti = activity.onBackInvokedDispatcher
            if (prima) gesti.unregisterOnBackInvokedCallback(risposta)
            else gesti.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, risposta)
        }
    }
}
