package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface.BUTTON_POSITIVE
import android.content.SharedPreferences
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.view.View
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import com.jovaleo.dohike.core.ArchivioMappe
import com.jovaleo.dohike.core.ArchivioZone
import com.jovaleo.dohike.core.DatiTroppoNuovi
import com.jovaleo.dohike.core.MappaOffline
import com.jovaleo.dohike.core.StileMappa
import com.jovaleo.dohike.core.Testi
import com.jovaleo.dohike.core.Versione
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.datastore.MultiMapDataStore
import org.mapsforge.map.layer.download.TileDownloadLayer
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.StreamRenderTheme
import java.io.File
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Sceglie tra la mappa online e quella salvata sul telefono, e scarica e aggiorna quello che serve senza rete. */
class Mappe(
    private val activity: Activity,
    private val mappa: MapView,
    private val online: List<TileDownloadLayer>,
    private val memoria: SharedPreferences,
    private val datiSentieri: ArchivioZone,
) {
    // Le mappe si riscaricano: non devono finire nella copia di sicurezza di Android.
    private val archivio = ArchivioMappe(File(activity.noBackupFilesDir, "mappe"))
    private val lavori = Executors.newSingleThreadExecutor()
    private val controlli = Executors.newSingleThreadExecutor()
    private var finestra: AlertDialog? = null

    /** Riscrive la finestra aperta quando un server dice se c'è una versione nuova. */
    private var allaRisposta: () -> Unit = {}

    /** Quello che sta nell'elenco aperto per ultimo. */
    @Volatile private var daControllare = emptyList<Salvato>()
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
        lavori.execute {
            archivio.riordina()
            datiSentieri.riordina()
        }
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
        controlli.shutdown()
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

    /** L'elenco delle mappe: quale usare, che cosa c'è sul telefono e di quando è, che cosa si può scaricare. */
    fun apri() {
        val presenti = archivio.presenti()
        val salvati = presenti.map(::mappaSalvata) + listOfNotNull(datiSalvati())
        val righe = mutableListOf<Riga>()
        righe += Riga({ segnata(R.string.mappa_online, salvata == null) }) { usa(false) }
        if (presenti.isNotEmpty()) {
            righe += Riga({ segnata(R.string.mappa_senza_rete, salvata != null) }) { usa(true) }
        }
        salvati.mapTo(righe) { salvato -> Riga({ descrizione(salvato) }) { apri(salvato) } }
        for (zona in MappaOffline.entries - presenti.toSet()) {
            val testo = activity.getString(
                R.string.scarica_mappa, activity.getString(nome(zona)), Testi.peso(zona.daScaricare),
            )
            righe += Riga({ testo }) { chiediScarica(zona) }
        }
        righe += Riga({ activity.getString(R.string.legenda) }) {
            finestra = Legenda(activity).apri(mappaSalvata = salvata != null)
        }
        righe += Riga({ activity.getString(R.string.note_legali) }) { noteLegali.apriElenco() }

        val costruita = AlertDialog.Builder(activity)
        val elenco = ArrayAdapter<CharSequence>(costruita.context, R.layout.riga_mappe)
        elenco.addAll(righe.map { it.testo() })
        apri(
            costruita
                .setTitle(R.string.mappe)
                .setAdapter(elenco) { _, quale -> righe[quale].alTocco() }
                .setNegativeButton(R.string.chiudi, null),
        )
        allaRisposta = {
            elenco.setNotifyOnChange(false)
            elenco.clear()
            elenco.addAll(righe.map { it.testo() })
            elenco.notifyDataSetChanged()
        }
        controlla(salvati)
    }

    private class Riga(val testo: () -> CharSequence, val alTocco: () -> Unit)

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

    // Quello che sta sul telefono

    /** Una mappa, o i dati dei sentieri: ogni tanto ne esce una versione nuova. */
    private class Salvato(
        val nome: Int,
        val versione: Versione,
        /** Di quanto dev'essere più nuova quella sul server perché valga la pena di dirlo già nell'elenco. */
        val segnalaDopo: Duration,
        val chiedi: () -> Versione?,
        val scarico: Scarico,
        val elimina: (() -> Unit)? = null,
    ) {
        /** Quella più nuova, se c'è, o l'errore. Nullo finché il server non risponde. */
        var risposta: Result<Versione?>? = null

        val nuova get() = risposta?.getOrNull()
        val daSegnalare get() = nuova?.let { Duration.between(versione.data, it.data) >= segnalaDopo } == true
    }

    private fun mappaSalvata(zona: MappaOffline) = Salvato(
        nome(zona),
        archivio.versione(zona),
        segnalaDopo = Duration.ZERO,
        chiedi = { archivio.piuNuova(zona) },
        scarico = Scarico(
            nome(zona), R.string.scarico_mappa, R.string.non_aggiornata, zona.sulTelefono,
            scarica = { archivio.scarica(zona, it) },
            // Quella di prima è ancora aperta: se si usano le mappe salvate si ricomincia con la nuova.
            fatto = {
                if (senzaRete) mostra()
                avvisa(R.string.aggiornata)
            },
        ),
        elimina = { chiediElimina(zona) },
    )

    private fun datiSalvati(): Salvato? {
        val versione = datiSentieri.versione() ?: return null
        return Salvato(
            R.string.dati_sentieri,
            versione,
            // BRouter li rifà molto spesso: ci sarebbe sempre qualcosa da dire.
            segnalaDopo = Duration.ofDays(90),
            chiedi = datiSentieri::piuNuova,
            scarico = Scarico(
                R.string.dati_sentieri, R.string.scarico_dati, R.string.non_aggiornata, versione.byte,
                scarica = datiSentieri::aggiorna,
                fatto = { avvisa(R.string.aggiornata) },
            ),
        )
    }

    private fun descrizione(salvato: Salvato): CharSequence {
        val testo = SpannableStringBuilder(activity.getString(salvato.nome))
        fun aggiungi(riga: String, colore: Int) = testo.append('\n')
            .append(riga, ForegroundColorSpan(activity.getColor(colore)), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val (byte, data) = salvato.versione
        aggiungi(activity.getString(R.string.riepilogo, Testi.giorno(data), Testi.peso(byte)), R.color.testo_secondario)
        if (salvato.daSegnalare) aggiungi(activity.getString(R.string.versione_nuova), R.color.avviso)
        return testo
    }

    private fun apri(salvato: Salvato) {
        val costruita = AlertDialog.Builder(activity)
            .setTitle(salvato.nome)
            .setMessage(stato(salvato))
            .setPositiveButton(R.string.aggiorna) { _, _ -> scarica(salvato.scarico, salvato.nuova?.byte ?: 0) }
            .setNegativeButton(R.string.chiudi, null)
        salvato.elimina?.let { costruita.setNeutralButton(R.string.elimina) { _, _ -> it() } }
        apri(costruita)
        allaRisposta = {
            finestra?.setMessage(stato(salvato))
            finestra?.getButton(BUTTON_POSITIVE)?.visibility = if (salvato.nuova == null) View.GONE else View.VISIBLE
        }
        allaRisposta()
    }

    private fun stato(salvato: Salvato): String {
        fun scrivi(testo: Int, versione: Versione) =
            activity.getString(testo, Testi.giorno(versione.data), Testi.peso(versione.byte))
        val risposta = salvato.risposta
        val nuova = salvato.nuova
        val righe = listOfNotNull(
            scrivi(R.string.sul_telefono, salvato.versione),
            nuova?.let { scrivi(R.string.versione_da_scaricare, it) },
        )
        val spiegazione = when {
            risposta == null -> R.string.controllo_versione
            risposta.isFailure -> R.string.versione_senza_rete
            nuova == null -> R.string.versione_ultima
            else -> R.string.quando_aggiornare
        }
        return righe.joinToString("\n") + "\n\n" + activity.getString(spiegazione)
    }

    /** Chiede ai server se c'è di più nuovo: domande leggere, e solo quando si apre l'elenco. */
    private fun controlla(salvati: List<Salvato>) {
        daControllare = salvati
        controlli.execute {
            for (salvato in salvati) {
                // Se intanto l'elenco è stato riaperto, servono solo le risposte per quello nuovo.
                if (daControllare !== salvati) break
                val risposta = runCatching { salvato.chiedi() }
                activity.runOnUiThread {
                    salvato.risposta = risposta
                    if (finestra?.isShowing == true) allaRisposta()
                }
            }
        }
    }

    // Scaricamento

    /** Qualcosa da scaricare: i testi da mostrare, quanto posto ci vuole e che cosa fare alla fine. */
    private class Scarico(
        val nome: Int,
        val avanzamento: Int,
        val errore: Int,
        val posto: Long,
        val scarica: ((Long, Long) -> Boolean) -> Unit,
        val fatto: () -> Unit,
    )

    private fun chiediScarica(zona: MappaOffline) {
        val scarico = Scarico(
            nome(zona), R.string.scarico_mappa, R.string.mappa_non_scaricata, zona.sulTelefono,
            scarica = { archivio.scarica(zona, it) },
            fatto = {
                usa(true)
                avvisa(R.string.mappa_pronta)
            },
        )
        if (!cePosto(scarico)) return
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
                .setPositiveButton(R.string.scarica) { _, _ -> scarica(scarico, zona.daScaricare) }
                .setNegativeButton(R.string.annulla, null),
        )
    }

    private fun cePosto(scarico: Scarico): Boolean {
        val serve = scarico.posto + RISERVA
        if (activity.noBackupFilesDir.usableSpace >= serve) return true
        Toast.makeText(activity, activity.getString(R.string.poco_spazio, Testi.peso(serve)), Toast.LENGTH_LONG).show()
        return false
    }

    /** @param totale quanti byte sono, finché non lo dice il server */
    private fun scarica(scarico: Scarico, totale: Long) {
        if (!cePosto(scarico)) return
        fun avanzamento(byte: Long, tutti: Long) =
            activity.getString(scarico.avanzamento, Testi.peso(byte), Testi.peso(tutti))
        val annullato = AtomicBoolean()
        scaricamento = annullato
        apri(
            AlertDialog.Builder(activity)
                .setTitle(scarico.nome)
                .setMessage(avanzamento(0, totale))
                .setCancelable(false)
                .setNegativeButton(R.string.annulla) { _, _ -> annullato.set(true) },
        )
        val questa = finestra
        activity.window.addFlags(FLAG_KEEP_SCREEN_ON)
        lavori.execute {
            var ultimi = 0L
            val esito = runCatching {
                scarico.scarica { byte, tutti ->
                    if (byte - ultimi >= OGNI_BYTE) {
                        ultimi = byte
                        activity.runOnUiThread { if (questa?.isShowing == true) questa.setMessage(avanzamento(byte, tutti)) }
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
                esito.onSuccess { scarico.fatto() }.onFailure {
                    if (!annullato.get()) {
                        Log.w("DoHike", "Scaricamento non riuscito", it)
                        nonRiuscito(scarico, totale, it)
                    }
                }
            }
        }
    }

    /** Una finestra che resta: mentre si scarica, il telefono di solito è appoggiato da qualche parte. */
    private fun nonRiuscito(scarico: Scarico, totale: Long, errore: Throwable) {
        val costruita = AlertDialog.Builder(activity).setTitle(scarico.nome).setNegativeButton(R.string.chiudi, null)
        if (errore is DatiTroppoNuovi) {
            costruita.setMessage(R.string.dati_troppo_nuovi)
        } else {
            costruita.setMessage(scarico.errore).setPositiveButton(R.string.riprova) { _, _ -> scarica(scarico, totale) }
        }
        apri(costruita)
    }

    private fun apri(nuova: AlertDialog.Builder) {
        allaRisposta = {}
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
