package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.util.Log
import android.view.View
import android.view.View.MeasureSpec.UNSPECIFIED
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.jovaleo.dohike.core.ArchivioZone
import com.jovaleo.dohike.core.Cronologia
import com.jovaleo.dohike.core.DatiTroppoNuovi
import com.jovaleo.dohike.core.DifficoltaSac
import com.jovaleo.dohike.core.Gpx
import com.jovaleo.dohike.core.Itinerario
import com.jovaleo.dohike.core.Meteo
import com.jovaleo.dohike.core.MotivoFallimento
import com.jovaleo.dohike.core.MotorePercorsi
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.PercorsoAperto
import com.jovaleo.dohike.core.PercorsoNonTrovato
import com.jovaleo.dohike.core.PercorsoSalvato
import com.jovaleo.dohike.core.PezzoPercorso
import com.jovaleo.dohike.core.Previsioni
import com.jovaleo.dohike.core.Punto
import com.jovaleo.dohike.core.SentieriCai
import com.jovaleo.dohike.core.Situazione
import com.jovaleo.dohike.core.Testi
import com.jovaleo.dohike.core.Zona
import org.mapsforge.map.android.view.MapView
import java.io.File
import java.io.IOException
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Sceglie il percorso toccando la mappa, un punto dopo l'altro nell'ordine in cui si cammina.
 * Il risultato compare sulla mappa e nel pannello in basso.
 */
class PianificaPercorso(
    private val activity: Activity,
    mappa: MapView,
    private val pannello: View,
    private val archivio: ArchivioZone,
    private val indietro: GestoIndietro,
    private val scopri: (Punto) -> Unit,
    private val inquadra: (List<Punto>) -> Unit,
    private val file: () -> FileGpx,
    private val immagine: () -> ImmaginePercorso,
) {
    private val testata: Testata = pannello.findViewById(R.id.testata)
    private val maniglia: View = pannello.findViewById(R.id.maniglia)
    private val dettagli: View = pannello.findViewById(R.id.dettagli)
    private val risultato: View = pannello.findViewById(R.id.risultato)
    private val numeri: View = pannello.findViewById(R.id.numeri)
    private val distanza: TextView = pannello.findViewById(R.id.distanza)
    private val tempo: TextView = pannello.findViewById(R.id.tempo)
    private val salita: TextView = pannello.findViewById(R.id.salita)
    private val discesa: TextView = pannello.findViewById(R.id.discesa)
    private val difficolta: TextView = pannello.findViewById(R.id.difficolta)
    private val inverti: Button = pannello.findViewById(R.id.inverti)
    private val ritorno: Button = pannello.findViewById(R.id.ritorno)
    private val suggerimento: TextView = pannello.findViewById(R.id.suggerimento)
    private val messaggio: TextView = pannello.findViewById(R.id.messaggio)
    private val avviso: TextView = pannello.findViewById(R.id.avviso)
    private val avvisoBreve: TextView = pannello.findViewById(R.id.avviso_breve)
    private val gradiCai: TextView = pannello.findViewById(R.id.gradi_cai)
    private val profilo: ProfiloView = pannello.findViewById(R.id.profilo)
    private val posizione: LineaPosizione = pannello.findViewById(R.id.linea_posizione)
    private val chilometri: TextView = pannello.findViewById(R.id.chilometri)
    private val esporta: View = pannello.findViewById(R.id.esporta)
    private val cancella: View = pannello.findViewById(R.id.cancella)
    private val condividi: View = pannello.findViewById(R.id.condividi)
    private val annulla: View = activity.findViewById(R.id.pulsante_indietro)
    private val ripeti: View = activity.findViewById(R.id.pulsante_avanti)
    private val rigaMeteo: TextView = pannello.findViewById(R.id.meteo)
    private val azione: Button = pannello.findViewById(R.id.azione)

    /** I punti scelti, che vanno sopra le linee. */
    val segni: StratoTappe = StratoTappe(activity, ::toccato, ::aggiungi) { trascina.comincia(it) }

    private val trascina: TrascinaTappe = TrascinaTappe(mappa, segni) { quale, dove ->
        cambia(Scelta(itinerario.sposta(quale, dove)))
        scopri(dove)
    }

    /** La linea del percorso, da mettere sopra la mappa. */
    val linea = StratoPercorso(activity)

    private val motore = MotorePercorsi(archivio.cartella, File(activity.noBackupFilesDir, "regole"))
    private val ricordo = Registrazione.percorsoAperto(activity)
    private val lavori = Executors.newSingleThreadExecutor()
    // Si richiedono: non devono finire nella copia di sicurezza di Android.
    private val sentieri = SentieriCai(File(activity.noBackupFilesDir, "cai"))
    private val lavoriSentieri = Executors.newSingleThreadExecutor()
    private val meteo = Meteo()
    private val lavoriMeteo = Executors.newSingleThreadExecutor()
    private val colori = ColoriGradi(activity)
    private var finestra: AlertDialog? = null

    private val limite = DifficoltaSac.MASSIMA_DI_PARTENZA.name

    /**
     * Che cosa c'è sulla mappa: i punti scelti oppure un percorso preso da un file.
     *
     * @property soloAndata com'era il percorso del file prima di aggiungergli il ritorno, se ce l'ha
     */
    private data class Scelta(
        val itinerario: Itinerario = Itinerario(),
        val importato: Percorso? = null,
        val soloAndata: Percorso? = null,
    ) {
        val conRitorno get() = itinerario.ritorno != null || soloAndata != null
        val stessaStrada get() = itinerario.stessaStrada || soloAndata != null

        fun inverti() =
            if (importato == null) Scelta(itinerario.inverti()) else Scelta(importato = importato.inverti())

        fun aggiungiRitorno() =
            if (importato == null) Scelta(itinerario.conRitorno())
            else Scelta(importato = importato.conRitorno(), soloAndata = importato)

        fun togliRitorno() =
            if (importato == null) Scelta(itinerario.senzaRitorno()) else Scelta(importato = soloAndata)
    }

    private val storia = Cronologia(Scelta())
    private val itinerario get() = storia.attuale.itinerario

    private var consiglio: Toast? = null

    /** Quanto è larga la riga con i numeri e i comandi. */
    private var larghezzaRiga = Int.MAX_VALUE

    /** Se il pannello mostra anche i dettagli del percorso. */
    var aperto = false
        private set

    /** Il percorso che si vede nel pannello, se c'è. */
    private var daEsportare: Percorso? = null

    /** Se il percorso che si sta calcolando è uno appena riaperto: quando c'è va inquadrato tutto. */
    private var riaperto = false

    /** Se si è appena aggiunto il ritorno, e va detto come si cambia strada. */
    private var appenaDiRitorno = false

    /** Le cose da sapere anche con il pannello chiuso. */
    private var difficoltaIncerta: String? = null
    private var maltempo: String? = null

    /** Cambia a ogni richiesta: le risposte alle richieste vecchie si buttano. */
    @Volatile
    private var richiesta = 0

    /** Lo scaricamento in corso, se c'è: messo a vero si ferma. */
    private var scaricamento: AtomicBoolean? = null
        set(valore) {
            field = valore
            pannello.keepScreenOn = valore != null
        }

    val staScaricando get() = scaricamento != null

    init {
        annulla.setOnClickListener {
            chiediSeInUscita(R.string.annullare_cambiamento) {
                storia.annulla()
                applica()
            }
        }
        ripeti.setOnClickListener {
            chiediSeInUscita(R.string.rimettere_cambiamento) {
                storia.ripeti()
                applica()
            }
        }
        inverti.setOnClickListener {
            chiediSeInUscita(R.string.invertire_percorso) { cambia(storia.attuale.inverti()) }
        }
        ritorno.setOnClickListener {
            if (storia.attuale.conRitorno) {
                chiediSeInUscita(R.string.togliere_ritorno) { cambia(storia.attuale.togliRitorno()) }
            } else {
                chiediSeInUscita(R.string.aggiungere_ritorno, ::aggiungiRitorno)
            }
        }
        condividi.setOnClickListener { daEsportare?.let(::condividi) }
        esporta.setOnClickListener { daEsportare?.let(::esporta) }
        testata.setOnClickListener { apri(!aperto) }
        testata.alTrascino = ::apri
        cancella.setOnClickListener { cancella() }
    }

    /** Rimette sulla mappa il percorso dell'ultima volta. La prima volta di tutte spiega come si fa. */
    fun riprendi() {
        if (ricordo.maiUsato) {
            scrivi(activity.getString(R.string.tocca_partenza), R.string.ho_capito) {
                pannello.visibility = View.GONE
                ricorda { ricorda(Itinerario()) }
            }
            pannello.visibility = View.VISIBLE
            return
        }
        val ultimo = ricordo.itinerario
        if (ultimo.andata.isNotEmpty()) {
            // Così la freccia indietro toglie i punti uno alla volta anche dopo aver riaperto l'app.
            ultimo.passi.forEach { storia.cambia(Scelta(it)) }
            applica()
        } else {
            ricordo.percorso?.let(::mostraImportato)
        }
    }

    /** Segna nel pannello dove si è lungo il percorso e quanto manca, anche senza registrare. Da lontano non serve. */
    fun segnaDoveSono(situazione: Situazione?) {
        val dove = situazione?.takeIf { it.lontanoM <= TROPPO_LONTANO_M }?.let { DoveSono(it, it.daDire(Registrazione.adesso)) }
        profilo.doveSono = dove
        posizione.doveSono = dove
        mostraPosizione()
    }

    /** Quando si vede il profilo la posizione è lì. */
    private fun mostraPosizione() {
        val serve = daEsportare != null && posizione.doveSono != null && profilo.visibility != View.VISIBLE
        posizione.visibility = if (serve) View.VISIBLE else View.GONE
    }

    /** Mette un segno sul posto cercato, finché non si cambia il percorso o si preme indietro. */
    fun segnaPosto(punto: Punto?) {
        segni.cercato = punto
        indietro.aggiorna("posto", punto != null) { segnaPosto(null) }
    }

    /** Quando si riapre l'app: le previsioni partono da adesso, e se prima mancava la rete si riprova con i sentieri. */
    fun aggiorna() {
        val percorso = daEsportare ?: return
        appenaDiRitorno = false
        mettiInVista()
        chiediMeteo(percorso)
        riconosciSentieri(percorso, itinerario.tappe)
    }

    /**
     * Camminando un tocco involontario non deve cambiare il percorso, e nemmeno sostituire quello preso
     * da un file: in questi casi bisogna tenere premuto.
     */
    private fun toccato(punto: Punto) {
        if (storia.attuale.importato == null && Registrazione.traccia == null) {
            aggiungi(punto)
            return
        }
        consiglio?.cancel()
        consiglio = Toast.makeText(activity, R.string.tieni_premuto, Toast.LENGTH_SHORT).also { it.show() }
    }

    /** Per sbaglio si rimedia con la freccia indietro: si chiede conferma solo camminando. */
    private fun cancella() {
        if (Registrazione.traccia == null) cambia(Scelta())
        else chiedi(R.string.cancellare_percorso, R.string.cancella, R.string.annulla) { cambia(Scelta()) }
    }

    /** Prima per la stessa strada; poi toccando la mappa si sceglie da dove si torna. */
    private fun aggiungiRitorno() {
        cambia(storia.attuale.aggiungiRitorno())
        appenaDiRitorno = storia.attuale.importato == null
    }

    private fun chiediSeInUscita(domanda: Int, azione: () -> Unit) {
        if (Registrazione.traccia == null) azione() else chiedi(domanda, R.string.si, R.string.no, azione)
    }

    private fun chiedi(domanda: Int, conferma: Int, rinuncia: Int, azione: () -> Unit) {
        finestra?.dismiss()
        finestra = AlertDialog.Builder(activity)
            .setMessage(domanda)
            .setPositiveButton(conferma) { _, _ -> azione() }
            .setNegativeButton(rinuncia, null)
            .show()
    }

    private fun ricorda(che: PercorsoAperto.() -> Unit) = try {
        ricordo.che()
    } catch (e: IOException) {
        Log.w("DoHike", "Percorso non conservato", e)
        Unit
    }

    /** I punti scelti, o tutto il tracciato se il percorso viene da un file. */
    fun punti(): List<Punto> =
        itinerario.passaggi.ifEmpty { daEsportare?.punti.orEmpty().map { it.punto } }

    /** Prosegue il percorso fino a questo punto, come se lo si toccasse sulla mappa. */
    fun aggiungi(punto: Punto) {
        cambia(Scelta(itinerario.aggiungi(punto)))
        scopri(punto)
    }

    /** Mostra un percorso già fatto, per esempio letto da un file. Toccando la mappa se ne comincia un altro. */
    fun mostraImportato(percorso: Percorso) = cambia(Scelta(importato = percorso))

    /** Il percorso che si vede e i punti da cui viene, nessuno se è di un file. Nullo se non c'è niente da salvare. */
    val attuale: Pair<Itinerario, Percorso>?
        get() = daEsportare?.takeIf { it.punti.size > 1 }?.let { itinerario to it }

    /** Rimette sulla mappa un percorso salvato. Se ha i suoi punti si ricalcola: così ha le difficoltà e si può cambiare. */
    fun riapri(salvato: PercorsoSalvato) {
        val conPunti = salvato.itinerario.andata.isNotEmpty()
        if (conPunti) cambia(Scelta(salvato.itinerario)) else mostraImportato(salvato.percorso)
        inquadra(salvato.percorso.punti.map { it.punto })
        riaperto = conPunti
    }

    fun chiudi() {
        richiesta++
        fermaScaricamento()
        motore.interrompi()
        lavori.shutdown()
        lavoriSentieri.shutdown()
        lavoriMeteo.shutdown()
        finestra?.dismiss()
    }

    /** Da chiamare quando cambia la larghezza del pannello. */
    fun disponi(larghezza: Int) {
        larghezzaRiga = larghezza - pannello.paddingLeft - pannello.paddingRight
        scriviComandi()
    }

    /** Se accanto ai numeri le scritte dei comandi non ci stanno, come in orizzontale, restano solo i disegni. */
    private fun scriviComandi() {
        for (conScritte in listOf(true, false)) {
            for ((comando, scritta) in listOf(inverti to R.string.inverti, ritorno to R.string.ritorno)) {
                comando.text = if (conScritte) activity.getString(scritta) else ""
                comando.compoundDrawablePadding =
                    if (conScritte) activity.resources.getDimensionPixelSize(R.dimen.spazio_disegno) else 0
            }
            risultato.measure(UNSPECIFIED, UNSPECIFIED)
            if (risultato.measuredWidth <= larghezzaRiga) return
        }
    }

    /**
     * Con un percorso il pannello si apre e si chiude, e da chiuso mostra solo i numeri.
     * Senza percorso c'è solo un messaggio, e resta tutto in vista.
     */
    private fun mettiInVista() {
        val percorso = daEsportare
        val intero = aperto || percorso == null
        testata.visibility = if (percorso == null) View.GONE else View.VISIBLE
        val daCancellare = percorso != null || itinerario.tappe.isNotEmpty()
        dettagli.visibility = if (intero && daCancellare) View.VISIBLE else View.GONE
        profilo.visibility = if (percorso?.conQuote == true && intero) View.VISIBLE else View.GONE
        mostraPosizione()
        suggerimento.visibility = if (appenaDiRitorno) View.VISIBLE else View.GONE
        // Dove sopra o sotto il messaggio non c'è altro, lo spazio dal bordo lo mette lui.
        val spazio = activity.resources.getDimensionPixelSize(R.dimen.spazio_pannello)
        messaggio.setPadding(0, if (percorso == null) spazio else 0, 0, if (intero) 0 else spazio)
        avvisoBreve.text = listOfNotNull(maltempo, difficoltaIncerta).joinToString("\n")
        avvisoBreve.visibility = if (intero || avvisoBreve.text.isEmpty()) View.GONE else View.VISIBLE
        maniglia.contentDescription = activity.getString(if (aperto) R.string.chiudi_dettagli else R.string.apri_dettagli)
        indietro.aggiorna("dettagli", aperto && percorso != null) { apri(false) }
    }

    private fun apri(quanto: Boolean) {
        if (aperto == quanto) return
        aperto = quanto
        TransitionManager.beginDelayedTransition(pannello.parent as ViewGroup, AutoTransition().setDuration(150))
        mettiInVista()
    }

    private fun cambia(nuova: Scelta) {
        storia.cambia(nuova)
        applica()
    }

    /** Mostra la scelta attuale e, se ci sono i punti, ne calcola il percorso. */
    private fun applica() {
        val (nuovo, importato) = storia.attuale
        richiesta++
        riaperto = false
        appenaDiRitorno = false
        motore.interrompi()
        segni.mostra(nuovo)
        segnaPosto(null)
        linea.mostra(null)
        Registrazione.percorso = null
        ricorda { ricorda(nuovo) }
        annulla.visibility = if (storia.puoAnnullare) View.VISIBLE else View.GONE
        ripeti.visibility = if (storia.puoRipetere) View.VISIBLE else View.GONE
        pannello.visibility = if (nuovo.tappe.isEmpty() && importato == null) View.GONE else View.VISIBLE

        if (importato != null) {
            fermaScaricamento()
            mostra(importato, emptyList())
        } else if (!nuovo.completo) {
            fermaScaricamento()
            scrivi(activity.getString(if (Registrazione.traccia == null) R.string.tocca_arrivo else R.string.tieni_premuto_arrivo))
        } else if (scaricamento == null) {
            cercaPercorso()
        }
        // Se i dati si stanno scaricando si continua: alla fine si calcola con i punti nuovi.
    }

    private fun cercaPercorso() {
        val mancanti = archivio.mancanti(itinerario.tappe)
        if (mancanti.isEmpty()) calcola() else chiediDati(mancanti)
    }

    // Calcolo

    private fun calcola() {
        val scelto = itinerario
        scrivi(activity.getString(R.string.calcolo))
        inDisparte({ mia ->
            val trovato = motore.calcola(scelto, annullato = { mia != richiesta })
            // Senza rete, con quello che è già sul telefono: di solito il risultato compare subito completo.
            runCatching { sentieri.riconosci(trovato) { false } }.getOrDefault(trovato)
        }) { esito ->
            esito.onSuccess { mostra(it, scelto.tappe) }.onFailure { scrivi(spiega(it)) }
        }
    }

    private fun mostra(percorso: Percorso, tappe: List<Punto>) {
        Registrazione.percorso = percorso
        val fuori = if (tappe.isEmpty()) 0.0 else percorso.distanzaDalleTappe(tappe)
        scrivi(
            when {
                fuori >= LONTANO_M -> activity.getString(R.string.fuori_dai_sentieri, Testi.distanza(fuori))
                !percorso.conQuote -> activity.getString(R.string.senza_quote)
                else -> ""
            },
        )
        ricorda { ricorda(percorso) }
        esporta.visibility = View.VISIBLE
        condividi.visibility = View.VISIBLE
        disegna(percorso, tappe)
        // Con i numeri il pannello copre più mappa di prima.
        if (riaperto) inquadra(percorso.punti.map { it.punto }) else itinerario.ultimo?.let(scopri)
        riaperto = false
        chiediMeteo(percorso)
        riconosciSentieri(percorso, tappe)
    }

    /** La linea, i numeri, il profilo e gli avvisi: si rifanno se poi si riconoscono i sentieri del CAI. */
    private fun disegna(percorso: Percorso, tappe: List<Punto>) {
        daEsportare = percorso
        linea.mostra(percorso)
        mostraNumeri(percorso)
        mostraComandi(percorso)
        mostraDifficolta(percorso)
        profilo.mostra(percorso, tappe)
        posizione.mostra(percorso, tappe)
        mettiInVista()
    }

    /**
     * Cerca il grado del CAI per i sentieri che non hanno quello svizzero. Finché non arriva, e se manca la rete, restano
     * senza difficoltà indicata.
     */
    private fun riconosciSentieri(percorso: Percorso, tappe: List<Punto>) {
        val mia = richiesta
        lavoriSentieri.execute {
            if (mia != richiesta) return@execute
            val esito = runCatching { sentieri.riconosci(percorso) { mia == richiesta } }
            esito.onFailure { Log.w("DoHike", "Sentieri del CAI non riconosciuti", it) }
            val trovato = esito.getOrNull() ?: return@execute
            activity.runOnUiThread { if (mia == richiesta && trovato != daEsportare) disegna(trovato, tappe) }
        }
    }

    /** Gli avvisi sui pezzi che possono superare il limite, e quali sentieri del CAI si sono riconosciuti. */
    private fun mostraDifficolta(percorso: Percorso) {
        fun metri(pezzi: List<PezzoPercorso>) =
            pezzi.sumOf { it.lungoM }.takeIf { it >= MINIMO_DA_SEGNALARE_M }?.let(Testi::distanza)
        val ignoti = metri(percorso.ignoti)
        val perEsperti = metri(percorso.perEsperti)
        val oltre = listOfNotNull(
            ignoti?.let { activity.getString(R.string.senza_difficolta, it) },
            perEsperti?.let { activity.getString(R.string.per_esperti, it, Testi.sentieri(percorso.perEsperti)) },
        ).joinToString(" e ")
        avviso.scrivi(if (oltre.isEmpty()) "" else activity.getString(R.string.avviso_difficolta, oltre, limite))
        gradiCai.scrivi(
            metri(percorso.entroIlLimite)
                ?.let { activity.getString(R.string.gradi_cai, it, Testi.sentieri(percorso.entroIlLimite), limite) }
                .orEmpty(),
        )
        difficoltaIncerta = listOfNotNull(
            ignoti?.let { activity.getString(R.string.senza_difficolta_breve, it) },
            perEsperti?.let { activity.getString(R.string.per_esperti_breve, it) },
        ).joinToString("\n").ifEmpty { null }
        colori.scriviChilometri(chilometri, percorso)
    }

    /** Le previsioni per il punto più alto, dove il tempo è peggiore. Senza rete non compare nulla. */
    private fun chiediMeteo(percorso: Percorso) {
        val cima = percorso.punti.maxByOrNull { it.quotaM ?: 0.0 } ?: return
        val mia = richiesta
        lavoriMeteo.execute {
            if (mia != richiesta) return@execute
            val esito = runCatching { meteo.previsioni(cima.punto, cima.quotaM) }
            esito.onFailure { Log.w("DoHike", "Meteo non disponibile", it) }
            val previsioni = esito.getOrNull() ?: return@execute
            activity.runOnUiThread { if (mia == richiesta) mostraMeteo(previsioni, percorso, cima.quotaM) }
        }
    }

    private fun mostraMeteo(previsioni: Previsioni, percorso: Percorso, quotaM: Double?) {
        val adesso = previsioni.adesso()
        val ore = previsioni.tra(adesso, adesso.plusMinutes(maxOf(60, percorso.tempo.inWholeMinutes)))
        if (ore.isEmpty()) return
        val tramonto = previsioni.prossimoTramonto(adesso)?.format(ORA).orEmpty()
        val pericolo = Meteo.pericolo(ore)
        rigaMeteo.text = activity.getString(R.string.meteo_ora, Meteo.riassunto(ore), tramonto)
        rigaMeteo.setTextColor(activity.getColor(if (pericolo == null) R.color.testo_pannello else R.color.avviso))
        rigaMeteo.visibility = View.VISIBLE
        maltempo = pericolo?.let { activity.getString(R.string.maltempo, it) }
        mettiInVista()
        rigaMeteo.setOnClickListener {
            val righe = Meteo.oreDaMostrare(previsioni, previsioni.adesso())
            finestra?.dismiss()
            finestra = AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.meteo_titolo, Testi.quota(quotaM ?: 0.0)))
                .setMessage(
                    listOf(activity.getString(R.string.meteo_legenda), righe, activity.getString(R.string.fonte_meteo))
                        .joinToString("\n\n"),
                )
                .setPositiveButton(R.string.chiudi, null)
                .show()
        }
    }

    private fun esporta(percorso: Percorso) {
        val nome = activity.nomeDi(percorso)
        file().esporta(nome, Gpx.scrivi(nome, percorso))
    }

    /** Un percorso preso da un file non ha punti scelti: si segnano partenza e arrivo. */
    private fun condividi(percorso: Percorso) {
        val segni = itinerario.tappe.ifEmpty { listOf(percorso.punti.first().punto, percorso.punti.last().punto) }
        immagine().condividi(percorso, segni)
    }

    private fun mostraNumeri(percorso: Percorso) {
        val lungo = Testi.distanza(percorso.distanzaM)
        val dura = Testi.tempo(percorso.tempo)
        val su = Testi.quota(percorso.salitaM)
        val giu = Testi.quota(percorso.discesaM)
        distanza.text = conUnitaPiccole(lungo)
        tempo.text = conUnitaPiccole(dura)
        salita.text = activity.getString(R.string.salita, su)
        discesa.text = activity.getString(R.string.discesa, giu)
        salita.visibility = if (percorso.conQuote) View.VISIBLE else View.GONE
        discesa.visibility = salita.visibility
        difficolta.scrivi(percorso.grado?.name.orEmpty())
        percorso.grado?.let { difficolta.backgroundTintList = ColorStateList.valueOf(colori.leggero(it.impegno)) }

        // Chi usa la lettura dello schermo sente una frase sola invece di numeri sparsi.
        numeri.contentDescription = listOfNotNull(
            activity.getString(R.string.riepilogo, lungo, dura),
            if (percorso.conQuote) activity.getString(R.string.dislivelli, su, giu) else null,
            percorso.grado?.let { activity.getString(R.string.fino_a_difficolta, it.name) },
        ).joinToString(". ")
    }

    /** Quelli che non servirebbero a niente sono spenti. */
    private fun mostraComandi(percorso: Percorso) {
        val conRitorno = storia.attuale.conRitorno
        inverti.isEnabled = !storia.attuale.stessaStrada
        ritorno.isEnabled = conRitorno || !percorso.chiuso
        ritorno.isActivated = conRitorno
        ritorno.contentDescription = activity.getString(if (conRitorno) R.string.togli_ritorno else R.string.aggiungi_ritorno)
        ritorno.tooltipText = ritorno.contentDescription
        suggerimento.setText(if (Registrazione.traccia == null) R.string.tocca_ritorno else R.string.tieni_premuto_ritorno)
        scriviComandi()
    }

    /** In "3 h 30 min" fa risaltare i numeri. */
    private fun conUnitaPiccole(testo: String) = SpannableString(testo).apply {
        for (unita in Regex("[a-z]+").findAll(testo)) {
            setSpan(
                RelativeSizeSpan(0.6f),
                unita.range.first,
                unita.range.last + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
    }

    private fun spiega(errore: Throwable): String {
        Log.w("DoHike", "Percorso non calcolato", errore)
        val testo = when ((errore as? PercorsoNonTrovato)?.motivo) {
            MotivoFallimento.LONTANO_DAI_SENTIERI -> R.string.errore_lontano
            MotivoFallimento.NESSUN_COLLEGAMENTO -> R.string.errore_collegamento
            MotivoFallimento.TROPPO_LUNGO -> R.string.errore_troppo_lungo
            else -> R.string.errore_percorso
        }
        return activity.getString(testo, limite)
    }

    // Dati dei sentieri

    private fun chiediDati(zone: List<Zona>) {
        scrivi(activity.getString(R.string.controllo_dati))
        inDisparte({ zone.sumOf { archivio.dimensione(it) } }) { esito ->
            esito.onSuccess { byte ->
                scrivi(activity.getString(R.string.servono_dati, Testi.peso(byte)), R.string.scarica) {
                    scarica(zone, byte)
                }
            }.onFailure { datiNonRaggiungibili(it) }
        }
    }

    private fun scarica(zone: List<Zona>, totale: Long) {
        val annullato = AtomicBoolean()
        scaricamento = annullato
        avanzamento(0, totale)
        lavori.execute {
            val esito = runCatching {
                var finite = 0L
                var ultimoMega = 0L
                for (zona in zone) {
                    var diQuesta = 0L
                    archivio.scarica(zona) { byte ->
                        diQuesta = byte
                        val mega = (finite + byte) / 1_000_000
                        if (mega != ultimoMega) {
                            ultimoMega = mega
                            activity.runOnUiThread {
                                if (scaricamento === annullato) avanzamento(finite + byte, totale)
                            }
                        }
                        !annullato.get()
                    }
                    finite += diQuesta
                }
            }
            activity.runOnUiThread {
                if (scaricamento === annullato) {
                    scaricamento = null
                    esito.onSuccess { cercaPercorso() }.onFailure { datiNonRaggiungibili(it) }
                }
            }
        }
    }

    private fun avanzamento(byte: Long, totale: Long) {
        scrivi(activity.getString(R.string.scarico_dati, Testi.peso(byte), Testi.peso(totale)))
    }

    private fun fermaScaricamento() {
        scaricamento?.set(true)
        scaricamento = null
    }

    private fun datiNonRaggiungibili(errore: Throwable) {
        Log.w("DoHike", "Dati dei sentieri non scaricati", errore)
        val perche = if (errore is DatiTroppoNuovi) R.string.dati_troppo_nuovi else R.string.dati_non_raggiungibili
        scrivi(activity.getString(perche), R.string.riprova) { cercaPercorso() }
    }

    // Schermata

    /** Scrive nel pannello, che resta senza percorso e, se non serve, senza il pulsante a destra. */
    private fun scrivi(testo: String, pulsante: Int? = null, alTocco: () -> Unit = {}) {
        messaggio.scrivi(testo)
        avviso.visibility = View.GONE
        gradiCai.visibility = View.GONE
        chilometri.visibility = View.GONE
        rigaMeteo.visibility = View.GONE
        esporta.visibility = View.GONE
        condividi.visibility = View.GONE
        difficoltaIncerta = null
        maltempo = null
        daEsportare = null
        profilo.mostra(null)
        mettiInVista()
        azione.visibility = if (pulsante == null) View.GONE else View.VISIBLE
        pulsante?.let(azione::setText)
        azione.setOnClickListener { alTocco() }
    }

    /** Una riga senza niente da dire non prende posto. */
    private fun TextView.scrivi(testo: String) {
        text = testo
        visibility = if (testo.isEmpty()) View.GONE else View.VISIBLE
    }

    /** Fa un lavoro lungo e ne riporta l'esito, se intanto non è arrivata un'altra richiesta. */
    private fun <T> inDisparte(lavoro: (Int) -> T, alTermine: (Result<T>) -> Unit) {
        val mia = ++richiesta
        lavori.execute {
            if (mia != richiesta) return@execute
            val esito = runCatching { lavoro(mia) }
            activity.runOnUiThread { if (mia == richiesta) alTermine(esito) }
        }
    }

    companion object {
        private val ORA: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")
        private const val LONTANO_M = 250.0

        /** Un'ora di cammino: oltre, quanto manca lungo il percorso non interessa ancora. */
        private const val TROPPO_LONTANO_M = 4_000.0

        /** Sotto i 5 metri la distanza si scriverebbe "0 m". */
        const val MINIMO_DA_SEGNALARE_M = 5.0
    }
}
