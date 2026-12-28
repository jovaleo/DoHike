package com.jovaleo.dohike

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.jovaleo.dohike.core.Foto
import com.jovaleo.dohike.core.Punto
import com.jovaleo.dohike.core.Situazione
import com.jovaleo.dohike.core.Testi
import com.jovaleo.dohike.core.Traccia
import com.jovaleo.dohike.core.Uscita
import org.mapsforge.core.graphics.Cap
import org.mapsforge.core.graphics.Join
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.overlay.Polyline
import java.io.IOException
import java.util.concurrent.Executors

/** Comincia e finisce le uscite, le disegna sulla mappa e mostra quelle salvate. */
class Uscite(
    private val activity: Activity,
    private val file: FileGpx,
    private val indietro: GestoIndietro,
    private val inquadra: (List<Punto>) -> Unit,
    private val segui: () -> Unit,
    private val segna: (Situazione?) -> Unit,
) {
    private val riquadro: View = activity.findViewById(R.id.riquadro_uscita)
    private val testo: TextView = activity.findViewById(R.id.testo_uscita)
    private val stato: TextView = activity.findViewById(R.id.stato_uscita)
    private val chiudi: Button = activity.findViewById(R.id.chiudi_uscita)
    private val scatta: View = activity.findViewById(R.id.scatta_foto)
    private val registra: View = activity.findViewById(R.id.pulsante_registra)
    private val barra: View = activity.findViewById(R.id.barra)
    private val cerca: View = activity.findViewById(R.id.pulsante_cerca)

    private val archivio = Registrazione.archivio(activity)
    private val batteria = Batteria(activity)
    private val lavori = Executors.newSingleThreadExecutor()
    private var finestra: AlertDialog? = null

    /** L'uscita salvata che si sta guardando. */
    private var guardata: Uscita? = null

    /** Se l'uscita in corso è cominciata qui: il servizio ci mette un momento ad avviarsi. */
    private var appenaAvviata = false

    /** La foto che si sta scattando con l'app della fotocamera. */
    private var inAttesa: Uri? = null

    /** Le foto dell'uscita: vanno sopra a tutto, per poterle toccare. */
    val foto = StratoFoto(activity, ::apriFoto)

    /** La linea della strada fatta, da mettere sopra la mappa. */
    val strato = Polyline(
        AndroidGraphicFactory.INSTANCE.createPaint().apply {
            setColor(activity.getColor(R.color.blu_posizione))
            setStyle(Style.STROKE)
            setStrokeWidth(4 * activity.resources.displayMetrics.density)
            setStrokeCap(Cap.ROUND)
            setStrokeJoin(Join.ROUND)
        },
        AndroidGraphicFactory.INSTANCE,
    )

    /** A schermo spento non serve ridisegnare la mappa: si risparmia batteria. */
    private var inVista = false
    private val alCambio = { if (inVista) aggiorna() }
    private val alSegnale = { if (inVista) mostraStato() }

    init {
        registra.setOnClickListener { comincia() }
        scatta.setOnClickListener { scatta() }
        activity.findViewById<View>(R.id.pulsante_uscite).setOnClickListener { mostraElenco() }
        Registrazione.alCambio = alCambio
        Registrazione.alSegnale = alSegnale
    }

    /** Vero se c'è un'uscita cominciata e non finita. */
    val inCorso: Boolean get() = archivio.registra

    /** Quando si torna nell'app: un'uscita rimasta aperta riprende da sola. */
    fun riprendi() {
        inVista = true
        if (archivio.registra && haPosizionePrecisa()) {
            val ferma = Registrazione.traccia == null
            // Anche se registra già: partita mentre lo schermo si spegneva, da Android 11 avrebbe la posizione
            // solo con l'app aperta. Chiederlo da qui le ridà il permesso.
            Registrazione.avvia(activity)
            if (ferma && !appenaAvviata) dopoUnaFermata()
        }
        aggiorna()
    }

    fun nascosta() {
        inVista = false
    }

    fun salva(stato: Bundle) = stato.putString(CHIAVE_FOTO, inAttesa?.toString())

    fun riprendi(stato: Bundle?) {
        inAttesa = stato?.getString(CHIAVE_FOTO)?.let(Uri::parse)
    }

    fun chiudi() {
        // Se la schermata è stata ricreata, qui c'è già quella nuova.
        if (Registrazione.alCambio === alCambio) Registrazione.alCambio = {}
        if (Registrazione.alSegnale === alSegnale) Registrazione.alSegnale = {}
        // Se si chiude tutto con la fotocamera aperta, nella galleria resterebbe un'immagine vuota.
        if (activity.isFinishing) inAttesa?.let(::togli)
        finestra?.dismiss()
        lavori.shutdown()
    }

    /**
     * Dopo la risposta ai permessi chiesti da [comincia]: falso se manca la posizione precisa.
     * Senza notifiche si registra lo stesso.
     */
    fun permessiDecisi(): Boolean {
        if (!haPosizionePrecisa()) return false
        avvia()
        return true
    }

    private fun comincia() {
        val mancanti = buildList {
            if (!haPosizionePrecisa()) {
                add(ACCESS_FINE_LOCATION)
                add(android.Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                activity.checkSelfPermission(POST_NOTIFICATIONS) != PERMISSION_GRANTED
            ) {
                add(POST_NOTIFICATIONS)
            }
        }
        if (mancanti.isEmpty()) avvia() else activity.requestPermissions(mancanti.toTypedArray(), RICHIESTA)
    }

    private fun avvia() {
        try {
            if (!archivio.registra) archivio.comincia()
        } catch (e: IOException) {
            Log.w("DoHike", "Uscita non cominciata", e)
            avvisa(R.string.uscita_non_salvata)
            return
        }
        guardata = null
        appenaAvviata = true
        Registrazione.avvia(activity)
        segui()
        if (batteria.limitaApp && !batteria.chiesto) chiediBatteria(R.string.spiega_batteria)
        else avvisa(R.string.uscita_cominciata)
    }

    /** Il telefono ha chiuso l'app durante l'uscita: nella traccia manca un pezzo, ed è giusto saperlo. */
    private fun dopoUnaFermata() {
        if (batteria.limitaApp) chiediBatteria(R.string.spiega_batteria_dopo) else avvisa(R.string.uscita_ripresa)
    }

    private fun chiediBatteria(perche: Int) {
        batteria.chiesto = true
        apri(
            AlertDialog.Builder(activity)
                .setMessage(perche)
                .setPositiveButton(R.string.continua) { _, _ -> batteria.togliLimite() }
                .setNegativeButton(R.string.non_ora, null),
        )
    }

    private fun finisci() {
        Registrazione.ferma(activity)
        val uscita = try {
            archivio.finisci()
        } catch (e: IOException) {
            Log.w("DoHike", "Uscita non salvata", e)
            avvisa(R.string.uscita_non_salvata)
            return
        }
        if (uscita == null) {
            avvisa(R.string.uscita_vuota)
        } else {
            mostra(uscita)
            avvisa(R.string.uscita_salvata)
        }
    }

    // Riquadro in alto

    private fun aggiorna() {
        val inCorso = Registrazione.traccia
        val traccia = inCorso ?: guardata?.traccia
        // Il riquadro prende il posto della barra di ricerca, che diventa un pulsante.
        riquadro.visibility = if (traccia == null) View.GONE else View.VISIBLE
        cerca.visibility = riquadro.visibility
        barra.visibility = if (traccia == null) View.VISIBLE else View.GONE
        registra.visibility = if (inCorso == null) View.VISIBLE else View.GONE
        // Prima di Android 10 per salvare nella galleria servirebbe un altro permesso.
        scatta.visibility =
            if (inCorso != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) View.VISIBLE else View.GONE
        foto.mostra(traccia?.foto.orEmpty())
        strato.clear()
        if (traccia != null) {
            strato.addPoints(traccia.punti.map { LatLong(it.punto.latitudine, it.punto.longitudine) })
            testo.text = numeri(traccia)
        }
        strato.requestRedraw()
        mostraStato()

        chiudi.setText(if (inCorso != null) R.string.fine else R.string.nascondi)
        chiudi.setOnClickListener {
            if (inCorso != null) {
                apri(
                    AlertDialog.Builder(activity)
                        .setMessage(R.string.finire_uscita)
                        .setPositiveButton(R.string.fine) { _, _ -> finisci() }
                        .setNegativeButton(R.string.continua, null),
                )
            } else {
                nascondi()
            }
        }
        indietro.aggiorna("uscita", inCorso == null && traccia != null, ::nascondi)
    }

    private fun nascondi() {
        guardata = null
        aggiorna()
    }

    /** Durante l'uscita: che cosa non va o quanto manca all'arrivo. */
    fun mostraStato() {
        val traccia = Registrazione.traccia
        segna(Registrazione.situazione)
        val nuovo = if (traccia == null) null
        else problema(traccia) ?: Registrazione.situazione?.let { StatoUscita.avanzamento(activity, traccia, it) }
        stato.visibility = if (nuovo == null) View.GONE else View.VISIBLE
        if (nuovo == null) return
        stato.text = nuovo.testo
        stato.setTextColor(activity.getColor(if (nuovo.eAvviso) R.color.avviso else R.color.testo_pannello))
    }

    private fun problema(traccia: Traccia): StatoUscita? {
        val gps = activity.getSystemService(LocationManager::class.java)
        val silenzio = SystemClock.elapsedRealtime() - Registrazione.ultimoSegnale
        return when {
            !gps.isProviderEnabled(LocationManager.GPS_PROVIDER) -> StatoUscita(activity.getString(R.string.gps_spento), true)
            traccia.punti.isEmpty() -> StatoUscita(activity.getString(R.string.aspetto_gps), false)
            silenzio > SENZA_SEGNALE_MS -> StatoUscita(activity.getString(R.string.gps_perso), true)
            batteria.spegneGps -> StatoUscita(activity.getString(R.string.risparmio_ferma_gps), true)
            else -> null
        }
    }

    private fun numeri(traccia: Traccia): String = activity.getString(
        R.string.numeri_uscita,
        Testi.distanza(traccia.distanzaM),
        Testi.durata(traccia.inCammino),
        Testi.quota(traccia.salitaM),
        Testi.quota(traccia.discesaM),
    )

    private fun mostra(uscita: Uscita) {
        guardata = uscita
        aggiorna()
        inquadra(uscita.traccia.punti.map { it.punto })
    }

    // Foto

    private fun scatta() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (Registrazione.traccia?.punti.isNullOrEmpty()) {
            avvisa(R.string.aspetta_posizione)
            return
        }
        val scheda = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "DoHike-${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/DoHike")
        }
        val dove = preparaPosto(scheda)
        if (dove == null) {
            avvisa(R.string.niente_fotocamera)
            return
        }
        inAttesa = dove
        try {
            activity.startActivityForResult(
                Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                    .putExtra(MediaStore.EXTRA_OUTPUT, dove)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION),
                SCATTA,
            )
        } catch (_: ActivityNotFoundException) {
            fotoScattata(SCATTA, Activity.RESULT_CANCELED)
            avvisa(R.string.niente_fotocamera)
        }
    }

    /** Da chiamare quando si torna dalla fotocamera. */
    fun fotoScattata(richiesta: Int, risultato: Int) {
        if (richiesta != SCATTA) return
        val dove = inAttesa ?: return
        inAttesa = null
        if (risultato == Activity.RESULT_OK) {
            Registrazione.aggiungiFoto(activity, dove.toString())
        } else if (!togli(dove)) {
            avvisa(R.string.foto_non_salvata)
        }
    }

    /**
     * Prepara nella galleria il posto della foto, con un file ancora vuoto: quelli senza file Android li
     * toglie quando la ricontrolla, per esempio poco dopo l'accensione, e la foto andrebbe persa.
     */
    private fun preparaPosto(scheda: ContentValues): Uri? = try {
        activity.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, scheda)
            ?.also { activity.contentResolver.openOutputStream(it)?.close() }
    } catch (e: Exception) {
        // Se la galleria non è pronta risponde con errori di molti tipi.
        Log.w("DoHike", "Posto della foto non preparato", e)
        null
    }

    /** Toglie dalla galleria il posto di una foto non scattata. Falso se non c'era già più. */
    private fun togli(dove: Uri): Boolean = try {
        activity.contentResolver.delete(dove, null, null) > 0
    } catch (e: RuntimeException) {
        // Da Android 11 un posto che non c'è più risulta vietato.
        Log.w("DoHike", "Posto della foto già tolto", e)
        false
    }

    private fun apriFoto(una: Foto) {
        try {
            activity.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(Uri.parse(una.indirizzo), "image/jpeg")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        } catch (e: ActivityNotFoundException) {
            avvisa(R.string.foto_non_trovata)
        } catch (e: SecurityException) {
            // Dopo aver reinstallato l'app le foto di prima non risultano più sue.
            Log.w("DoHike", "Foto non apribile", e)
            avvisa(R.string.foto_non_trovata)
        }
    }

    // Archivio

    private fun mostraElenco() {
        lavori.execute {
            val uscite = archivio.elenco()
            activity.runOnUiThread { if (!activity.isDestroyed) apriElenco(uscite) }
        }
    }

    private fun apriElenco(uscite: List<Uscita>) {
        val finestra = AlertDialog.Builder(activity)
            .setTitle(R.string.uscite_salvate)
            .setNeutralButton(R.string.importa_gpx) { _, _ -> file.importa() }
            .setNegativeButton(R.string.chiudi, null)
        if (uscite.isEmpty()) {
            finestra.setMessage(R.string.nessuna_uscita)
        } else {
            val righe = uscite.map {
                archivio.titolo(it.traccia) + "\n" + activity.getString(
                    R.string.riepilogo,
                    Testi.distanza(it.traccia.distanzaM),
                    Testi.durata(it.traccia.inCammino),
                )
            }
            finestra.setItems(righe.toTypedArray()) { _, quale -> apriUscita(uscite[quale]) }
        }
        apri(finestra)
    }

    private fun apriUscita(uscita: Uscita) {
        val conLeSoste = Testi.durata(uscita.traccia.durata)
        val soste =
            if (conLeSoste == Testi.durata(uscita.traccia.inCammino)) ""
            else "\n" + activity.getString(R.string.durata_con_soste, conLeSoste)
        apri(
            AlertDialog.Builder(activity)
                .setTitle(archivio.titolo(uscita.traccia))
                .setMessage(numeri(uscita.traccia) + soste)
                .setPositiveButton(R.string.mostra) { _, _ ->
                    if (Registrazione.traccia == null) mostra(uscita) else avvisa(R.string.prima_finisci)
                }
                .setNegativeButton(R.string.elimina) { _, _ -> chiediElimina(uscita) }
                .setNeutralButton(R.string.esporta) { _, _ ->
                    file.esporta(uscita.file.nameWithoutExtension, uscita.file.readText())
                },
        )
    }

    private fun chiediElimina(uscita: Uscita) {
        apri(
            AlertDialog.Builder(activity)
                .setMessage(activity.getString(R.string.eliminare_uscita, archivio.titolo(uscita.traccia)))
                .setPositiveButton(R.string.elimina) { _, _ ->
                    archivio.elimina(uscita)
                    if (guardata == uscita) guardata = null
                    aggiorna()
                }
                .setNegativeButton(R.string.annulla, null),
        )
    }

    private fun apri(nuova: AlertDialog.Builder) {
        finestra?.dismiss()
        finestra = nuova.show()
    }

    private fun haPosizionePrecisa() =
        activity.checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED

    private fun avvisa(testo: Int) = Toast.makeText(activity, testo, Toast.LENGTH_LONG).show()

    companion object {
        /** Distingue i permessi chiesti qui da quelli per mostrare la posizione. */
        const val RICHIESTA = 1
        private const val SCATTA = 12
        private const val SENZA_SEGNALE_MS = 60_000L
        private const val CHIAVE_FOTO = "foto"
    }
}
