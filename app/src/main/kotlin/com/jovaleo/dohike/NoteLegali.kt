package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import com.jovaleo.dohike.core.Componente

/** L'avvertenza per chi usa l'app e le licenze delle parti di cui è fatta. */
class NoteLegali(private val activity: Activity, private val memoria: SharedPreferences) {

    private var finestra: AlertDialog? = null

    /** La prima volta l'avvertenza va accettata: altrimenti l'app si chiude, e la volta dopo la richiede. */
    fun chiediDiAccettare() {
        if (memoria.getBoolean(ACCETTATA, false)) return
        apri(
            AlertDialog.Builder(activity)
                .setTitle(R.string.avvertenza)
                .setMessage(R.string.testo_avvertenza)
                .setCancelable(false)
                .setPositiveButton(R.string.accetto) { _, _ -> memoria.edit().putBoolean(ACCETTATA, true).apply() }
                .setNegativeButton(R.string.esci) { _, _ -> activity.finish() },
        )
    }

    fun apriElenco() {
        val righe = mutableListOf<Pair<String, () -> Unit>>()
        val avvertenza = activity.getString(R.string.avvertenza)
        righe += avvertenza to { leggi(avvertenza, activity.getString(R.string.testo_avvertenza)) }
        for (parte in Componente.entries) {
            righe += activity.getString(R.string.nome_e_licenza, parte.nome, parte.licenza) to
                { leggi(parte.nome, parte.testo()) }
        }
        apri(
            AlertDialog.Builder(activity)
                .setTitle(R.string.note_legali)
                .setItems(righe.map { it.first }.toTypedArray()) { _, quale -> righe[quale].second() }
                .setNegativeButton(R.string.chiudi, null),
        )
    }

    /** Chiudendo il testo, anche con il tasto indietro, si torna all'elenco. */
    private fun leggi(titolo: String, testo: String) = apri(
        AlertDialog.Builder(activity)
            .setTitle(titolo)
            .setMessage(testo)
            .setPositiveButton(R.string.chiudi) { questa, _ -> questa.cancel() }
            .setOnCancelListener { apriElenco() },
    )

    fun chiudi() {
        finestra?.dismiss()
    }

    private fun apri(nuova: AlertDialog.Builder) {
        finestra?.dismiss()
        finestra = nuova.show()
    }

    private companion object {
        const val ACCETTATA = "avvertenza-accettata"
    }
}
