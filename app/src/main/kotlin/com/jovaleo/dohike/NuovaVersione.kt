package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import android.widget.Toast
import com.jovaleo.dohike.core.ReleaseApp
import com.jovaleo.dohike.core.Rimandata
import com.jovaleo.dohike.core.VersioneApp
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Quando esce una versione nuova di DoHike chiede se scaricarla, e la passa ad Android che la installa.
 *
 * @param occupata se ora l'app non va chiusa, per esempio perché registra un'uscita: aggiornandola Android la chiude
 */
class NuovaVersione(
    private val activity: Activity,
    private val memoria: SharedPreferences,
    private val occupata: () -> Boolean,
) {
    private val release = ReleaseApp()
    private val installata = activity.packageManager.getPackageInfo(activity.packageName, 0)
    private val apk = File(CartellaCondivisa.cartella(activity), "DoHike.apk")
    private val lavori = Executors.newSingleThreadExecutor()
    private var finestra: AlertDialog? = null

    /** Cambia a ogni ricerca: le risposte vecchie si buttano. */
    @Volatile private var richiesta = 0
    private var scaricamento: AtomicBoolean? = null

    val staScaricando get() = scaricamento != null

    /** Da fuori Android non lascia aprire finestre: quello che si scarica intanto si installa quando si torna. */
    private var inVista = false
    private var daInstallare = false

    init {
        // Si toglie solo quello già installato: l'altro Android potrebbe leggerlo proprio adesso.
        lavori.execute {
            val scaricato = activity.packageManager.getPackageArchiveInfo(apk.path, 0)
            if (scaricato == null || scaricato.longVersionCode <= installata.longVersionCode) apk.delete()
        }
    }

    /** Da chiamare quando si apre l'app o ci si torna. Senza rete non succede nulla. */
    fun cerca() {
        inVista = true
        if (daInstallare) return installa()
        if (occupata()) return
        val mia = ++richiesta
        lavori.execute {
            if (mia != richiesta) return@execute
            val esito = runCatching { release.ultima() }
            esito.onFailure { Log.w("DoHike", "Versione nuova non cercata", it) }
            esito.onSuccess { activity.runOnUiThread { proponi(it, mia) } }
        }
    }

    fun nascosta() {
        inVista = false
        richiesta++
    }

    fun chiudi() {
        richiesta++
        scaricamento?.set(true)
        scaricamento = null
        finestra?.dismiss()
        lavori.shutdown()
    }

    /** Se c'è già qualcosa di aperto, per esempio l'avvertenza della prima volta, aspetta che si chiuda. */
    private fun proponi(nuova: VersioneApp, mia: Int) {
        val rimandata = Rimandata(memoria.getLong(RIMANDATA, 0), LocalDate.ofEpochDay(memoria.getLong(RIMANDATA_IL, 0)))
        if (mia != richiesta || occupata()) return
        if (!nuova.daProporre(installata.longVersionCode, rimandata, LocalDate.now())) return
        if (activity.hasWindowFocus()) chiedi(nuova)
        else activity.window.decorView.postDelayed({ proponi(nuova, mia) }, UN_SECONDO)
    }

    private fun chiedi(nuova: VersioneApp) {
        apri(
            AlertDialog.Builder(activity)
                .setTitle(R.string.versione_uscita)
                .setMessage(activity.getString(R.string.scaricare_versione, nuova.nome, installata.versionName))
                .setPositiveButton(R.string.scarica) { _, _ -> scarica(nuova) }
                .setNegativeButton(R.string.non_ora) { questa, _ -> questa.cancel() }
                .setOnCancelListener { rimanda(nuova) },
        )
        // Compare da sola: un tocco che era per la mappa non deve valere come risposta.
        finestra?.setCanceledOnTouchOutside(false)
    }

    private fun rimanda(nuova: VersioneApp) = memoria.edit()
        .putLong(RIMANDATA, nuova.numero)
        .putLong(RIMANDATA_IL, LocalDate.now().toEpochDay())
        .apply()

    private fun scarica(nuova: VersioneApp) {
        val annullato = AtomicBoolean()
        scaricamento = annullato
        fun avanzamento(percento: Long) = activity.getString(R.string.scarico_versione, nuova.nome, percento)
        val attesa = apri(
            AlertDialog.Builder(activity)
                .setMessage(avanzamento(0))
                .setCancelable(false)
                .setNegativeButton(R.string.annulla) { _, _ -> annullato.set(true) },
        )
        attesa.window?.addFlags(FLAG_KEEP_SCREEN_ON)
        lavori.execute {
            var ultimo = 0L
            val esito = runCatching {
                release.scarica(nuova, apk) { byte, tutti ->
                    val percento = if (tutti > 0) byte * 100 / tutti else 0
                    if (percento != ultimo) {
                        ultimo = percento
                        activity.runOnUiThread { if (attesa.isShowing) attesa.setMessage(avanzamento(percento)) }
                    }
                    !annullato.get()
                }
            }
            activity.runOnUiThread {
                // Se la schermata si sta chiudendo non c'è più nulla da mostrare.
                if (scaricamento !== annullato) return@runOnUiThread
                scaricamento = null
                attesa.dismiss()
                esito.onSuccess { installa() }.onFailure {
                    if (!annullato.get()) {
                        Log.w("DoHike", "Versione nuova non scaricata", it)
                        nonRiuscito(nuova)
                    }
                }
            }
        }
    }

    private fun nonRiuscito(nuova: VersioneApp) = apri(
        AlertDialog.Builder(activity)
            .setMessage(R.string.non_aggiornata)
            .setPositiveButton(R.string.riprova) { _, _ -> scarica(nuova) }
            .setNegativeButton(R.string.chiudi, null),
    )

    /**
     * Apre la finestra di Android che chiede se aggiornare. La prima volta spiega come permetterlo a DoHike.
     * Un APK firmato con un'altra chiave Android non lo installa.
     */
    private fun installa() {
        daInstallare = !inVista
        if (daInstallare) return
        try {
            activity.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(CartellaCondivisa.indirizzo(apk), CartellaCondivisa.APK)
                    // Android chiude le finestre dell'app che aggiorna: quella dell'installazione sta a parte.
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: ActivityNotFoundException) {
            Log.w("DoHike", "Versione nuova non installabile", e)
            Toast.makeText(activity, R.string.versione_non_installabile, Toast.LENGTH_LONG).show()
        }
    }

    private fun apri(nuova: AlertDialog.Builder): AlertDialog {
        finestra?.dismiss()
        return nuova.show().also { finestra = it }
    }

    private companion object {
        const val RIMANDATA = "versione-rimandata"
        const val RIMANDATA_IL = "versione-rimandata-il"
        const val UN_SECONDO = 1_000L
    }
}
