package com.jovaleo.dohike

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.jovaleo.dohike.core.Gpx
import com.jovaleo.dohike.core.Percorso
import java.io.IOException
import java.util.concurrent.Executors

/** Salva e apre file GPX dove vuole chi usa l'app, con la finestra dei file di Android. */
class FileGpx(private val activity: Activity, private val importato: (Percorso) -> Unit) {

    private val lavori = Executors.newSingleThreadExecutor()
    private var daSalvare: String? = null

    fun esporta(nome: String, contenuto: String) {
        daSalvare = contenuto
        chiedi(
            Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/gpx+xml")
                .putExtra(Intent.EXTRA_TITLE, "$nome.gpx"),
            ESPORTA,
        )
    }

    fun importa() {
        // Molte app non dicono che un GPX è un GPX: si lascia scegliere qualunque file.
        chiedi(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), IMPORTA)
    }

    /** Da chiamare con la risposta della finestra dei file. */
    fun esito(richiesta: Int, risultato: Int, dati: Intent?) {
        val file = dati?.data
        if (risultato != Activity.RESULT_OK || file == null) return
        when (richiesta) {
            ESPORTA -> {
                val contenuto = daSalvare ?: return avvisa(R.string.gpx_non_salvato)
                daSalvare = null
                inDisparte({
                    val uscita = activity.contentResolver.openOutputStream(file) ?: throw IOException("File non apribile")
                    uscita.use { it.write(contenuto.toByteArray()) }
                }) { esito ->
                    avvisa(if (esito.isSuccess) R.string.gpx_salvato else R.string.gpx_non_salvato)
                }
            }
            IMPORTA -> inDisparte({
                val arrivo = activity.contentResolver.openInputStream(file) ?: throw IOException("File non apribile")
                arrivo.use(Gpx::leggiPercorso)
            }) { esito ->
                esito.onSuccess(importato).onFailure { avvisa(R.string.gpx_non_letto) }
            }
        }
    }

    fun chiudi() = lavori.shutdown()

    private fun chiedi(intento: Intent, richiesta: Int) {
        try {
            activity.startActivityForResult(intento, richiesta)
        } catch (_: ActivityNotFoundException) {
            avvisa(R.string.niente_file)
        }
    }

    private fun <T> inDisparte(lavoro: () -> T, alTermine: (Result<T>) -> Unit) {
        lavori.execute {
            val esito = runCatching(lavoro)
            esito.onFailure { Log.w("DoHike", "File GPX", it) }
            activity.runOnUiThread { if (!activity.isDestroyed) alTermine(esito) }
        }
    }

    private fun avvisa(testo: Int) = Toast.makeText(activity, testo, Toast.LENGTH_LONG).show()

    private companion object {
        const val ESPORTA = 10
        const val IMPORTA = 11
    }
}
