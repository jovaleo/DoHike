package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.text.method.LinkMovementMethod
import android.widget.TextView
import com.jovaleo.dohike.core.Componente

/** Da dove vengono le mappe e i dati, l'avvertenza per chi usa l'app e le licenze delle parti di cui è fatta. */
class Informazioni(private val activity: Activity, private val memoria: SharedPreferences) {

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

    fun apri() {
        val righe = mutableListOf<Pair<String, () -> Unit>>()
        fun aggiungi(titolo: Int, testo: Int) {
            val scritto = activity.getString(titolo)
            righe += scritto to { leggi(scritto, activity.getText(testo)) }
        }
        aggiungi(R.string.fonti, R.string.testo_fonti)
        aggiungi(R.string.avvertenza, R.string.testo_avvertenza)
        for (parte in Componente.entries) {
            righe += activity.getString(R.string.nome_e_licenza, parte.nome, parte.licenza) to
                { leggi(parte.nome, parte.testo()) }
        }
        val versione = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
        apri(
            AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.nome_e_versione, versione))
                .setItems(righe.map { it.first }.toTypedArray()) { _, quale -> righe[quale].second() }
                .setNegativeButton(R.string.chiudi, null),
        )
    }

    /** Chiudendo il testo, anche con il tasto indietro, si torna all'elenco. */
    private fun leggi(titolo: String, testo: CharSequence) {
        apri(
            AlertDialog.Builder(activity)
                .setTitle(titolo)
                .setMessage(testo)
                .setPositiveButton(R.string.chiudi) { questa, _ -> questa.cancel() }
                .setOnCancelListener { apri() },
        )
        // I collegamenti si aprono con un tocco.
        finestra?.findViewById<TextView>(android.R.id.message)?.movementMethod = LinkMovementMethod.getInstance()
    }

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
