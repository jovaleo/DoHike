package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.util.Log
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import android.widget.TextView
import android.widget.Toast
import com.jovaleo.dohike.core.ArchivioMappe
import com.jovaleo.dohike.core.MappaOffline
import com.jovaleo.dohike.core.StileMappa
import com.jovaleo.dohike.core.Testi
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.datastore.MultiMapDataStore
import org.mapsforge.map.layer.download.TileDownloadLayer
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.StreamRenderTheme
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Sceglie tra la mappa online e quella salvata sul telefono, e scarica le zone. */
class Mappe(
    private val activity: Activity,
    private val mappa: MapView,
    private val online: List<TileDownloadLayer>,
    private val memoria: SharedPreferences,
) {
    // Le mappe si riscaricano: non devono finire nella copia di sicurezza di Android.
    private val archivio = ArchivioMappe(File(activity.noBackupFilesDir, "mappe"))
    private val lavori = Executors.newSingleThreadExecutor()
    private var finestra: AlertDialog? = null
    private var scaricamento: AtomicBoolean? = null

    val staScaricando get() = scaricamento != null

    /** Si aprono dallo stesso elenco delle mappe. */
    val noteLegali = NoteLegali(activity, memoria)

    /** La mappa disegnata dal telefono, se la si sta usando. */
    private var salvata: TileRendererLayer? = null
    private var nomi: StratoNomi? = null

    private var senzaRete: Boolean
        get() = memoria.getBoolean(SENZA_RETE, false)
        set(valore) = memoria.edit().putBoolean(SENZA_RETE, valore).apply()

    init {
        lavori.execute { archivio.eliminaVecchioTema() }
        mostra()
    }

    /** La mappa che si sta usando, per disegnarla anche fuori dallo schermo. */
    fun fonte(): FonteImmagini {
        val (base, sentieri) = online
        return salvata?.let { FonteSalvata(it, mappa.model.displayModel) } ?: FonteOnline(base, sentieri)
    }

    fun chiudi() {
        scaricamento?.set(true)
        scaricamento = null
        finestra?.dismiss()
        noteLegali.chiudi()
        lavori.shutdown()
    }

    /** Mostra la mappa scelta: quella salvata prende il posto di quella online, sotto a tutto il resto. */
    private fun mostra() {
        val strati = mappa.layerManager.layers
        salvata?.let {
            strati.remove(it)
            it.onDestroy()
        }
        salvata = null
        if (senzaRete) {
            try {
                salvata = creaSalvata()?.also { strati.add(strati.indexOf(online.first()), it) }
            } catch (e: Exception) {
                // Un file rovinato non deve impedire di aprire l'app: si torna alla mappa online.
                Log.w("DoHike", "Mappa salvata non leggibile", e)
                avvisa(R.string.mappa_illeggibile)
            }
        }
        nomi?.let { strati.remove(it) }
        // Sopra al percorso, che altrimenti copre proprio il numero del sentiero da seguire.
        nomi = StratoNomi(activity, salvata?.labelStore).also { nuovi ->
            strati.add(strati.indexOfFirst { it is StratoTappe }, nuovi)
        }
        online.forEach { it.setVisible(salvata == null) }
        activity.findViewById<TextView>(R.id.fonti)
            .setText(if (salvata == null) R.string.fonti_mappa else R.string.fonti_mappa_salvata)
        mappa.layerManager.redrawLayers()
    }

    private fun creaSalvata(): TileRendererLayer? {
        val presenti = archivio.presenti()
        if (presenti.isEmpty()) return null

        val dati = MultiMapDataStore(MultiMapDataStore.DataPolicy.RETURN_ALL)
        presenti.forEach { dati.addMapDataStore(MapFile(archivio.file(it)), false, false) }
        val immagini = mappa.memoriaImmagini(activity, "salvata", conserva = false)
        // I nomi non si scrivono qui, ma in StratoNomi.
        val strato = TileRendererLayer(
            immagini,
            dati,
            mappa.model.mapViewPosition,
            /* isTransparent = */ false,
            /* renderLabels = */ false,
            /* cacheLabels = */ true,
            AndroidGraphicFactory.INSTANCE,
        )
        // Mapsforge conserva i simboli già disegnati anche se un aggiornamento dell'app li cambia.
        AndroidGraphicFactory.clearResourceFileCache()
        strato.setXmlRenderTheme(StreamRenderTheme(StileMappa.CARTELLA, StileMappa.apri("sentieri.xml")))
        // Nomi e numeri sono grandi come vuole chi guarda, come le scritte del resto dell'app.
        strato.textScale = activity.resources.configuration.fontScale
        return strato
    }

    // Scelta

    /** L'elenco delle mappe: quale usare, quali scaricare o eliminare. */
    fun apri() {
        val presenti = archivio.presenti()
        val righe = mutableListOf<Pair<String, () -> Unit>>()
        righe += segnata(R.string.mappa_online, salvata == null) to { usa(false) }
        if (presenti.isNotEmpty()) {
            righe += segnata(R.string.mappa_senza_rete, salvata != null) to { usa(true) }
        }
        for (zona in MappaOffline.entries) {
            val nome = activity.getString(nome(zona))
            righe +=
                if (zona in presenti) {
                    activity.getString(R.string.elimina_mappa, nome, Testi.peso(zona.sulTelefono)) to { chiediElimina(zona) }
                } else {
                    activity.getString(R.string.scarica_mappa, nome, Testi.peso(zona.daScaricare)) to { chiediScarica(zona) }
                }
        }
        righe += activity.getString(R.string.legenda) to {
            finestra = Legenda(activity).apri(mappaSalvata = salvata != null)
        }
        righe += activity.getString(R.string.note_legali) to { noteLegali.apriElenco() }
        apri(
            AlertDialog.Builder(activity)
                .setTitle(R.string.mappe)
                .setItems(righe.map { it.first }.toTypedArray()) { _, quale -> righe[quale].second() }
                .setNegativeButton(R.string.chiudi, null),
        )
    }

    private fun segnata(testo: Int, scelta: Boolean) = (if (scelta) "● " else "○ ") + activity.getString(testo)

    private fun usa(salvate: Boolean) {
        senzaRete = salvate
        mostra()
    }

    private fun nome(zona: MappaOffline) = when (zona) {
        MappaOffline.ITALIA_NORD -> R.string.italia_nord
        MappaOffline.ITALIA_SUD -> R.string.italia_sud
    }

    private fun chiediElimina(zona: MappaOffline) = apri(
        AlertDialog.Builder(activity)
            .setMessage(activity.getString(R.string.eliminare_mappa, activity.getString(nome(zona))))
            .setPositiveButton(R.string.elimina) { _, _ ->
                archivio.elimina(zona)
                mostra()
            }
            .setNegativeButton(R.string.annulla, null),
    )

    // Scaricamento

    private fun chiediScarica(zona: MappaOffline) {
        if (activity.noBackupFilesDir.usableSpace < zona.sulTelefono + RISERVA) {
            avvisa(R.string.poco_spazio)
            return
        }
        apri(
            AlertDialog.Builder(activity)
                .setTitle(nome(zona))
                .setMessage(
                    activity.getString(
                        R.string.scaricare_mappa,
                        Testi.peso(zona.daScaricare),
                        Testi.peso(zona.sulTelefono),
                    ),
                )
                .setPositiveButton(R.string.scarica) { _, _ -> scarica(zona) }
                .setNegativeButton(R.string.annulla, null),
        )
    }

    private fun scarica(zona: MappaOffline) {
        val annullato = AtomicBoolean()
        scaricamento = annullato
        apri(
            AlertDialog.Builder(activity)
                .setTitle(nome(zona))
                .setMessage(avanzamento(0, zona))
                .setCancelable(false)
                .setNegativeButton(R.string.annulla) { _, _ -> annullato.set(true) },
        )
        val questa = finestra
        activity.window.addFlags(FLAG_KEEP_SCREEN_ON)
        lavori.execute {
            var ultimi = 0L
            val esito = runCatching {
                archivio.scarica(zona) { byte ->
                    if (byte - ultimi >= OGNI_BYTE) {
                        ultimi = byte
                        activity.runOnUiThread { if (questa?.isShowing == true) questa.setMessage(avanzamento(byte, zona)) }
                    }
                    !annullato.get()
                }
            }
            activity.runOnUiThread {
                // Se la schermata si sta chiudendo non c'è più nulla da mostrare.
                if (scaricamento !== annullato) return@runOnUiThread
                scaricamento = null
                activity.window.clearFlags(FLAG_KEEP_SCREEN_ON)
                questa?.dismiss()
                esito.onSuccess {
                    usa(true)
                    avvisa(R.string.mappa_pronta)
                }.onFailure {
                    if (!annullato.get()) {
                        Log.w("DoHike", "Mappa non scaricata", it)
                        chiediRiprova(zona)
                    }
                }
            }
        }
    }

    /** Una finestra che resta: mentre la mappa si scarica, il telefono di solito è appoggiato da qualche parte. */
    private fun chiediRiprova(zona: MappaOffline) = apri(
        AlertDialog.Builder(activity)
            .setTitle(nome(zona))
            .setMessage(R.string.mappa_non_scaricata)
            .setPositiveButton(R.string.riprova) { _, _ -> scarica(zona) }
            .setNegativeButton(R.string.chiudi, null),
    )

    private fun avanzamento(byte: Long, zona: MappaOffline) =
        activity.getString(R.string.scarico_mappa, Testi.peso(byte), Testi.peso(zona.daScaricare))

    private fun apri(nuova: AlertDialog.Builder) {
        finestra?.dismiss()
        finestra = nuova.show()
    }

    private fun avvisa(testo: Int) = Toast.makeText(activity, testo, Toast.LENGTH_LONG).show()

    private companion object {
        const val SENZA_RETE = "senza-rete"
        const val RISERVA = 200_000_000L
        const val OGNI_BYTE = 5_000_000L
    }
}
