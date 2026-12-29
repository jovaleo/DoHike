package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface.BUTTON_POSITIVE
import android.util.Log
import android.view.View
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
import android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
import android.widget.EditText
import android.widget.Toast
import com.jovaleo.dohike.core.ArchivioPercorsi
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.PercorsoSalvato
import com.jovaleo.dohike.core.Testi
import java.io.File
import java.util.concurrent.Executors

/** Salva con un nome il percorso che si vede sulla mappa e riapre quelli salvati. */
class Percorsi(private val activity: Activity, private val pianifica: PianificaPercorso) {

    private val archivio = ArchivioPercorsi(File(activity.filesDir, "percorsi"))
    private val lavori = Executors.newSingleThreadExecutor()
    private var finestra: AlertDialog? = null

    /** Chiede come chiamare il percorso che si vede, e lo salva. */
    fun salva() {
        val (itinerario, percorso) = pianifica.attuale ?: return avvisa(R.string.niente_da_salvare)
        chiediNome(activity.nomeDi(percorso)) { nome, sovrascrivi ->
            archivio.salva(nome, itinerario, percorso, sovrascrivi)
        }
    }

    /** @param archivia lo scrive con il nome scelto; falso se quel nome c'è già e non si è detto di sovrascriverlo */
    private fun chiediNome(proposto: String, archivia: (String, Boolean) -> Boolean) {
        val vista = View.inflate(activity, R.layout.salva_percorso, null)
        val nome: EditText = vista.findViewById(R.id.nome_percorso)
        nome.setText(proposto)
        val nuova = apri(
            AlertDialog.Builder(activity)
                .setTitle(R.string.salva_percorso)
                .setView(vista)
                .setPositiveButton(R.string.salva) { _, _ ->
                    scrivi(nome.text.trim().toString().ifEmpty { proposto }, false, archivia)
                }
                .setNegativeButton(R.string.annulla, null),
        )
        nome.setOnEditorActionListener { _, _, _ -> nuova.getButton(BUTTON_POSITIVE).performClick() }
        nuova.window?.setSoftInputMode(SOFT_INPUT_STATE_VISIBLE or SOFT_INPUT_ADJUST_RESIZE)
        nome.requestFocus()
    }

    private fun scrivi(nome: String, sovrascrivi: Boolean, archivia: (String, Boolean) -> Boolean) {
        inDisparte({ archivia(nome, sovrascrivi) }) { esito ->
            when (esito.getOrNull()) {
                true -> avvisa(R.string.percorso_salvato)
                false -> chiediSeSostituire(nome, archivia)
                null -> avvisa(R.string.percorso_non_salvato)
            }
        }
    }

    private fun chiediSeSostituire(nome: String, archivia: (String, Boolean) -> Boolean) = apri(
        AlertDialog.Builder(activity)
            .setMessage(activity.getString(R.string.sostituire_percorso, nome))
            .setPositiveButton(R.string.sostituisci) { _, _ -> scrivi(nome, true, archivia) }
            .setNegativeButton(R.string.cambia_nome) { _, _ -> chiediNome(nome, archivia) },
    )

    /** I percorsi salvati, da rimettere sulla mappa o da eliminare. */
    fun mostraElenco() = inDisparte(archivio::elenco) { esito ->
        val salvati = esito.getOrDefault(emptyList())
        val elenco = AlertDialog.Builder(activity)
            .setTitle(R.string.percorsi_salvati)
            .setNegativeButton(R.string.chiudi, null)
        if (salvati.isEmpty()) {
            elenco.setMessage(R.string.nessun_percorso)
        } else {
            val righe = salvati.map { it.nome + "\n" + stradaETempo(it.percorso) }
            elenco.setItems(righe.toTypedArray()) { _, quale -> apri(salvati[quale]) }
        }
        apri(elenco)
    }

    private fun apri(salvato: PercorsoSalvato) = apri(
        AlertDialog.Builder(activity)
            .setTitle(salvato.nome)
            .setMessage(numeri(salvato.percorso))
            .setPositiveButton(R.string.mostra) { _, _ -> pianifica.riapri(salvato) }
            .setNegativeButton(R.string.elimina) { _, _ -> chiediElimina(salvato) }
            .setNeutralButton(R.string.chiudi, null),
    )

    private fun chiediElimina(salvato: PercorsoSalvato) = apri(
        AlertDialog.Builder(activity)
            .setMessage(activity.getString(R.string.eliminare_percorso, salvato.nome))
            .setPositiveButton(R.string.elimina) { _, _ -> archivio.elimina(salvato) }
            .setNegativeButton(R.string.annulla, null),
    )

    fun chiudi() {
        finestra?.dismiss()
        lavori.shutdown()
    }

    private fun stradaETempo(percorso: Percorso) =
        activity.getString(R.string.riepilogo, Testi.distanza(percorso.distanzaM), Testi.tempo(percorso.tempo))

    private fun numeri(percorso: Percorso) =
        if (!percorso.conQuote) stradaETempo(percorso)
        else activity.getString(
            R.string.numeri_uscita,
            Testi.distanza(percorso.distanzaM),
            Testi.tempo(percorso.tempo),
            Testi.quota(percorso.salitaM),
            Testi.quota(percorso.discesaM),
        )

    private fun apri(nuova: AlertDialog.Builder): AlertDialog {
        finestra?.dismiss()
        return nuova.show().also { finestra = it }
    }

    private fun <T> inDisparte(lavoro: () -> T, alTermine: (Result<T>) -> Unit) {
        lavori.execute {
            val esito = runCatching(lavoro)
            esito.onFailure { Log.w("DoHike", "Percorsi salvati", it) }
            activity.runOnUiThread { if (!activity.isDestroyed) alTermine(esito) }
        }
    }

    private fun avvisa(testo: Int) = Toast.makeText(activity, testo, Toast.LENGTH_LONG).show()
}

/** Come si chiama un percorso finché non gli si dà un nome. */
internal fun Activity.nomeDi(percorso: Percorso): String =
    getString(R.string.nome_percorso, Testi.distanza(percorso.distanzaM)).replace('\u00A0', ' ')
