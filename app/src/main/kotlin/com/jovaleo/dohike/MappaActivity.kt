package com.jovaleo.dohike

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.content.res.Configuration
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.Toast
import com.jovaleo.dohike.core.ArchivioZone
import com.jovaleo.dohike.core.GoogleMaps
import com.jovaleo.dohike.core.Punto
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.MapPosition
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.layers.MyLocationOverlay
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.download.TileDownloadLayer
import org.mapsforge.map.layer.download.tilesource.OnlineTileSource
import org.mapsforge.map.layer.overlay.Circle
import org.mapsforge.map.layer.overlay.Marker
import org.mapsforge.map.scalebar.DefaultMapScaleBar
import org.mapsforge.map.scalebar.MapScaleBar
import org.mapsforge.map.view.InputListener
import java.io.File

/** La schermata principale: la mappa con i sentieri e la posizione di chi cammina. */
class MappaActivity : Activity(), LocationListener {

    private lateinit var mappa: MapView
    private lateinit var vista: Vista
    private lateinit var strati: List<TileDownloadLayer>
    private lateinit var pianifica: PianificaPercorso
    private lateinit var percorsi: Percorsi
    private lateinit var cerca: CercaPosto
    private lateinit var uscite: Uscite
    private lateinit var file: FileGpx
    private lateinit var mappe: Mappe
    private lateinit var informazioni: Informazioni
    private lateinit var nuovaVersione: NuovaVersione
    private lateinit var immagine: ImmaginePercorso
    private lateinit var rotazione: Rotazione
    private lateinit var segnoPosizione: MyLocationOverlay
    private lateinit var pulsantePosizione: ImageButton
    private lateinit var gps: LocationManager
    private lateinit var memoria: SharedPreferences

    private val indietro = GestoIndietro(this)
    private var menu: PopupMenu? = null
    private var ultimaPosizione: LatLong? = null
    private var oraUltimoGps: Long? = null

    /** Con quale tema sono fatti i riquadri che si vedono. */
    private var temaScuro = false

    /** Se è vero la mappa resta centrata su chi cammina, finché non la si sposta a mano. */
    private var segui = false
        set(valore) {
            field = valore
            pulsantePosizione.isActivated = valore
        }

    /**
     * Mapsforge richiede un'immagine non scaricata solo quando ridisegna la mappa.
     * Ridisegnandola ogni tanto, i pezzi mancanti compaiono da soli appena torna la rete.
     */
    private val riprovaImmaginiMancanti = object : Runnable {
        override fun run() {
            mappa.layerManager.redrawLayers()
            uscite.mostraStato()
            if (hasWindowFocus()) seguiTema()
            mappa.postDelayed(this, DIECI_SECONDI)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        temaScuro = resources.configuration.isNightModeActive
        setContentView(R.layout.schermata_mappa)

        gps = getSystemService(LocationManager::class.java)
        memoria = getSharedPreferences("mappa", Context.MODE_PRIVATE)
        mappa = findViewById(R.id.mappa)
        vista = Vista(this, mappa)
        // Si riscaricano: non devono finire nella copia di sicurezza di Android.
        val datiSentieri = ArchivioZone(File(noBackupFilesDir, "zone"))
        pulsantePosizione = findViewById(R.id.pulsante_posizione)

        pianifica = PianificaPercorso(
            this, mappa, findViewById(R.id.pannello), datiSentieri, indietro, vista::scopri, ::inquadra, { file },
        ) { immagine }
        percorsi = Percorsi(this, pianifica)
        file = FileGpx(this) { percorso ->
            pianifica.mostraImportato(percorso)
            inquadra(percorso.punti.map { it.punto })
        }
        uscite = Uscite(this, file, indietro, ::inquadra, ::tieniAlCentro, pianifica::segnaDoveSono)
        preparaMappa(datiSentieri)
        pianifica.riprendi()
        uscite.riprendi(savedInstanceState)
        disponiPannello(resources.configuration)
        usaTuttoLoSchermo(findViewById(R.id.comandi))
        ascoltaSpazio()
        pulsantePosizione.setOnClickListener { mostraDoveSono() }
        cerca = CercaPosto(this, { vista.centro }, ::mostraPosto, pianifica::aggiungi)
        nuovaVersione = NuovaVersione(this, memoria) { uscite.inCorso || staScaricando }
        findViewById<View>(R.id.pulsante_menu).setOnClickListener(::apriMenu)
        spiegaPulsanti(findViewById(R.id.comandi))
        // Se l'app si era chiusa durante un'uscita si torna a seguire chi cammina.
        segui = savedInstanceState?.getBoolean(SEGUI) ?: uscite.inCorso
        informazioni = Informazioni(this, memoria)
        informazioni.chiediDiAccettare()
    }

    override fun onStart() {
        super.onStart()
        nuovaVersione.cerca()
    }

    override fun onResume() {
        super.onResume()
        strati.forEach { it.onResume() }
        mappa.postDelayed(riprovaImmaginiMancanti, DIECI_SECONDI)
        if (haPermesso()) ascoltaGps()
        uscite.riprendi()
        pianifica.aggiorna()
    }

    override fun onPause() {
        gps.removeUpdates(this)
        mappa.removeCallbacks(riprovaImmaginiMancanti)
        strati.forEach { it.onPause() }
        ricordaDoveGuardavo()
        super.onPause()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        disponiPannello(newConfig)
        seguiTema()
    }

    private val staScaricando
        get() = mappe.staScaricando || pianifica.staScaricando || nuovaVersione.staScaricando

    /**
     * I riquadri prendono i colori del tema quando si creano: se il telefono lo cambia si rifà la schermata.
     * Non a metà di uno scaricamento, che andrebbe ricominciato: in quel caso si aspetta la fine.
     */
    private fun seguiTema() {
        val cambiato = resources.configuration.isNightModeActive != temaScuro
        if (cambiato && !staScaricando) recreate()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(SEGUI, segui)
        uscite.salva(outState)
    }

    @Deprecated("L'alternativa sta in una libreria che l'app non usa")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        file.esito(requestCode, resultCode, data)
        uscite.fotoScattata(requestCode, resultCode)
    }

    override fun onStop() {
        uscite.nascosta()
        nuovaVersione.nascosta()
        super.onStop()
    }

    override fun onDestroy() {
        chiudiMenu()
        immagine.chiudi()
        cerca.chiudi()
        mappe.chiudi()
        informazioni.chiudi()
        nuovaVersione.chiudi()
        uscite.chiudi()
        percorsi.chiudi()
        file.chiudi()
        pianifica.chiudi()
        mappa.destroyAll()
        AndroidGraphicFactory.clearResourceMemoryCache()
        super.onDestroy()
    }

    // Mappa

    private fun preparaMappa(datiSentieri: ArchivioZone) {
        mappa.setBuiltInZoomControls(false)
        mappa.mapScaleBar.isVisible = true
        mappa.mapScaleBar.scaleBarPosition = MapScaleBar.ScaleBarPosition.TOP_LEFT
        (mappa.mapScaleBar as DefaultMapScaleBar).scaleBarMode = DefaultMapScaleBar.ScaleBarMode.SINGLE
        mappa.setZoomLevelMin(FontiMappa.ZOOM_MINIMO)
        mappa.setZoomLevelMax(FontiMappa.ZOOM_MASSIMO)
        mappa.model.mapViewPosition.mapPosition = doveGuardavo()

        strati = listOf(
            creaStrato("base", FontiMappa.base),
            creaStrato("sentieri", FontiMappa.sentieriSegnati),
        )
        segnoPosizione = creaSegnoPosizione()
        mappa.addLayer(Fondo())
        strati.forEach { mappa.addLayer(it) }
        mappa.addLayer(StratoImpianti(this))
        // La strada fatta copre il percorso: così si vede a che punto si è.
        mappa.addLayer(pianifica.linea)
        mappa.addLayer(uscite.strato)
        mappa.addLayer(pianifica.segni)
        mappa.addLayer(uscite.foto)
        mappa.addLayer(segnoPosizione)
        mappe = Mappe(this, mappa, strati, memoria, datiSentieri)
        immagine = ImmaginePercorso(this, mappa.model.displayModel, mappe::fonte)
        rotazione = Rotazione(mappa, findViewById(R.id.pulsante_bussola))

        mappa.addInputListener(object : InputListener {
            override fun onMoveEvent() {
                segui = false
            }

            override fun onZoomEvent() = Unit
        })
    }

    private fun creaStrato(nome: String, fonte: OnlineTileSource): TileDownloadLayer {
        // Sono grandi come vuole lo schermo: se si cambia la dimensione di tutto, quelle di prima non combaciano.
        val lato = mappa.model.displayModel.tileSize
        if (LATO !in memoria) memoria.edit().putInt(LATO, lato).apply()
        val cartella = if (memoria.getInt(LATO, lato) == lato) nome else "$nome-$lato"
        val immaginiSalvate = mappa.memoriaImmagini(this, cartella, conserva = true)
        return TileDownloadLayer(
            immaginiSalvate,
            mappa.model.mapViewPosition,
            fonte,
            ImmaginiIntere,
        ).also { it.cacheTimeToLive = DURATA_IMMAGINI }
    }

    private fun creaSegnoPosizione(): MyLocationOverlay {
        val colore = getColor(R.color.alone_posizione)
        val alone = AndroidGraphicFactory.INSTANCE.createPaint()
        alone.setColor(colore)
        alone.setStyle(Style.FILL)

        val punto = AndroidGraphicFactory.convertToBitmap(getDrawable(R.drawable.segno_posizione))
        return MyLocationOverlay(Marker(null, punto, 0, 0), Circle(null, 0f, alone, null))
    }

    /** Alla prima apertura la mappa parte dalle Apuane, poi da dove la si era lasciata. */
    private fun doveGuardavo() = MapPosition(
        LatLong(
            memoria.getFloat("latitudine", 44.03f).toDouble(),
            memoria.getFloat("longitudine", 10.32f).toDouble(),
        ),
        memoria.getInt("zoom", 11).toByte(),
    )

    private fun ricordaDoveGuardavo() {
        val vista = mappa.model.mapViewPosition.mapPosition
        memoria.edit()
            .putFloat("latitudine", vista.latLong.latitude.toFloat())
            .putFloat("longitudine", vista.latLong.longitude.toFloat())
            .putInt("zoom", vista.zoomLevel.toInt())
            .apply()
    }

    /** Il pannello del percorso sta in basso, o a destra se il telefono è in orizzontale. */
    private fun disponiPannello(configurazione: Configuration) {
        val diLato = configurazione.orientation == Configuration.ORIENTATION_LANDSCAPE
        val margine = resources.getDimensionPixelSize(R.dimen.margine)

        findViewById<LinearLayout>(R.id.comandi).orientation =
            if (diLato) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        findViewById<View>(R.id.sopra_mappa).layoutParams =
            if (diLato) LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)
            else LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)

        val larghezza =
            if (diLato) resources.getDimensionPixelSize(R.dimen.pannello_di_lato)
            else (configurazione.screenWidthDp * resources.displayMetrics.density).toInt() - 2 * margine
        findViewById<View>(R.id.pannello).layoutParams =
            LinearLayout.LayoutParams(if (diLato) larghezza else MATCH_PARENT, WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM
                setMargins(margine, 0, margine, margine)
            }
        pianifica.disponi(larghezza)

        // In orizzontale l'altezza è poca: con la bussola i pulsanti a destra possono arrivare accanto ai numeri dell'uscita.
        val inAlto = findViewById<View>(R.id.in_alto)
        inAlto.layoutParams = (inAlto.layoutParams as ViewGroup.MarginLayoutParams).apply {
            marginEnd = if (diLato) resources.getDimensionPixelSize(R.dimen.colonna_pulsanti) else 0
        }
    }

    /**
     * La scala sta sotto i numeri dell'uscita, quando ci sono. I pulsanti si nascondono solo se il
     * pannello aperto non lascia abbastanza posto.
     */
    private fun ascoltaSpazio() {
        val comandi = findViewById<View>(R.id.comandi)
        val inAlto = findViewById<View>(R.id.in_alto)
        val pulsanti = findViewById<View>(R.id.pulsanti)
        var prima = vista.libera
        findViewById<View>(R.id.sopra_mappa).addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            mappa.mapScaleBar.marginVertical = comandi.paddingTop + inAlto.bottom
            mappa.mapScaleBar.marginHorizontal = comandi.paddingLeft + inAlto.paddingLeft
            val diLato = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val ciStanno = diLato || !pianifica.aperto || pulsanti.top >= inAlto.bottom
            pulsanti.visibility = if (ciStanno) View.VISIBLE else View.INVISIBLE
            if (vista.libera != prima) {
                prima = vista.libera
                if (segui) ultimaPosizione?.let(vista::centra)
                mappa.invalidate()
            }
        }
    }

    /** Tenendo premuto un pulsante senza scritta compare che cosa fa. */
    private fun spiegaPulsanti(tutti: View) {
        if (tutti is ImageButton) tutti.tooltipText = tutti.contentDescription
        if (tutti is ViewGroup) for (i in 0 until tutti.childCount) spiegaPulsanti(tutti.getChildAt(i))
    }

    /** La mappa occupa tutto lo schermo; pulsanti e scritte restano fuori dalle barre di sistema. */
    private fun usaTuttoLoSchermo(comandi: View) {
        window.setDecorFitsSystemWindows(false)
        val velo = findViewById<View>(R.id.velo)
        comandi.setOnApplyWindowInsetsListener { _, margini ->
            val barre = margini.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            comandi.setPadding(barre.left, barre.top, barre.right, barre.bottom)
            velo.layoutParams = velo.layoutParams.apply { height = barre.top }
            margini
        }
    }

    /** I comandi che non stanno sulla mappa, per non coprirla. Un tocco fuori o il tasto indietro lo chiude. */
    private fun apriMenu(pulsante: View) {
        menu = PopupMenu(this, pulsante).apply {
            inflate(R.menu.comandi)
            setForceShowIcon(true)
            menu.findItem(R.id.menu_registra).isVisible = Registrazione.traccia == null
            setOnMenuItemClickListener { voce ->
                when (voce.itemId) {
                    R.id.menu_registra -> uscite.comincia()
                    R.id.menu_uscite_salvate -> uscite.mostraElenco()
                    R.id.menu_salva_percorso -> percorsi.salva()
                    R.id.menu_percorsi_salvati -> percorsi.mostraElenco()
                    R.id.menu_cerca -> cerca.apri()
                    R.id.menu_mappe -> mappe.apri()
                    R.id.menu_google_maps -> scegliGoogleMaps()
                    R.id.menu_informazioni -> informazioni.apri()
                }
                true
            }
            show()
        }
    }

    /** I sottomenu sono finestre a parte: chiudere il menu non basta. */
    private fun chiudiMenu() {
        val aperto = menu ?: return
        aperto.dismiss()
        for (i in 0 until aperto.menu.size()) aperto.menu.getItem(i).subMenu?.close()
    }

    private fun mostraPosto(punto: Punto) {
        segui = false
        pianifica.segnaPosto(punto)
        vista.avvicina(LatLong(punto.latitudine, punto.longitudine))
    }

    private fun inquadra(punti: List<Punto>) {
        segui = false
        rotazione.nordInAlto()
        vista.inquadra(punti)
    }

    /** Senza un percorso si va subito al satellite; altrimenti si sceglie che cosa portare in Google Maps. */
    private fun scegliGoogleMaps() {
        val punti = pianifica.punti()
        val satellite = GoogleMaps.satellite(vista.centro, mappa.model.mapViewPosition.zoomLevel.toInt())
        if (punti.isEmpty()) {
            apriGoogleMaps(satellite)
            return
        }
        val scelte = buildList {
            add(R.string.satellite_qui to satellite)
            if (punti.size > 1) add(R.string.punti_a_piedi to GoogleMaps.aPiedi(punti))
            add(R.string.portami_alla_partenza to GoogleMaps.portamiA(punti.first()))
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.google_maps)
            .setItems(scelte.map { getString(it.first) }.toTypedArray()) { _, quale -> apriGoogleMaps(scelte[quale].second) }
            .setNegativeButton(R.string.chiudi, null)
            .show()
    }

    /** Apre Google Maps, o il browser se l'app non c'è. */
    private fun apriGoogleMaps(collegamento: String) {
        val indirizzo = Uri.parse(collegamento)
        for (app in listOf(APP_GOOGLE_MAPS, null)) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, indirizzo).setPackage(app))
                return
            } catch (_: ActivityNotFoundException) {
                // Si prova con il prossimo.
            }
        }
        avvisa(R.string.google_maps_non_si_apre)
    }

    // Posizione

    private fun mostraDoveSono() {
        if (!haPermesso()) {
            requestPermissions(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION), 0)
            return
        }
        // Se la posizione è spenta, la mappa ci va da sola quando la si accende.
        tieniAlCentro()
        if (!ascoltaGps()) {
            mandaAlleImpostazioni(R.string.posizione_spenta, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        } else if (ultimaPosizione == null) {
            avvisa(R.string.cerco_posizione)
        }
    }

    /** Porta la mappa su chi cammina, appena si sa dov'è, e lo segue. */
    private fun tieniAlCentro() {
        segui = true
        ultimaPosizione?.let(vista::avvicina)
    }

    private fun haPermesso() = checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // Vuoto se la domanda si è chiusa senza una risposta.
        if (grantResults.isEmpty()) return
        if (requestCode == Uscite.RICHIESTA) {
            if (!uscite.permessiDecisi()) spiegaPermesso(R.string.serve_posizione_precisa)
        } else {
            if (haPermesso()) mostraDoveSono() else spiegaPermesso(R.string.posizione_negata)
        }
    }

    /** Dopo due rifiuti Android non lo chiede più, e il permesso si può dare solo dalle impostazioni. */
    private fun spiegaPermesso(perche: Int) {
        if (shouldShowRequestPermissionRationale(ACCESS_FINE_LOCATION)) {
            avvisa(perche)
        } else {
            val scheda = Uri.fromParts("package", packageName, null)
            mandaAlleImpostazioni(perche, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, scheda))
        }
    }

    private fun mandaAlleImpostazioni(perche: Int, dove: Intent) {
        AlertDialog.Builder(this)
            .setMessage(perche)
            .setPositiveButton(R.string.impostazioni) { _, _ -> startActivity(dove) }
            .setNegativeButton(R.string.chiudi, null)
            .show()
    }

    /**
     * Chiede la posizione ai sensori: quelli spenti cominciano a darla appena li si accende.
     * Risponde falso se la posizione del telefono è spenta.
     */
    @SuppressLint("MissingPermission")
    private fun ascoltaGps(): Boolean {
        val sensori = gps.getProviders(false).filter {
            it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER
        }
        gps.removeUpdates(this)
        sensori.forEach { gps.requestLocationUpdates(it, 2_000L, 5f, this) }
        return sensori.any(gps::isProviderEnabled)
    }

    override fun onLocationChanged(location: Location) {
        if (location.provider == LocationManager.GPS_PROVIDER) {
            oraUltimoGps = location.elapsedRealtimeNanos
        } else if (gpsRecente(location)) {
            // La posizione presa dalla rete è meno precisa: con il GPS attivo si ignora.
            return
        }

        val punto = LatLong(location.latitude, location.longitude)
        val primaVolta = ultimaPosizione == null
        ultimaPosizione = punto
        segnoPosizione.setPosition(punto.latitude, punto.longitude, location.accuracy)
        Registrazione.guarda(location)
        if (segui) {
            if (primaVolta) vista.avvicina(punto) else vista.centra(punto)
        }
    }

    private fun gpsRecente(location: Location): Boolean {
        val ora = oraUltimoGps ?: return false
        return location.elapsedRealtimeNanos - ora < VENTI_SECONDI
    }

    /** Questi messaggi hanno solo due righe: i testi devono stare entro 45 lettere. */
    private fun avvisa(testo: Int) = Toast.makeText(this, testo, Toast.LENGTH_LONG).show()

    private companion object {
        const val APP_GOOGLE_MAPS = "com.google.android.apps.maps"
        const val SEGUI = "segui"
        const val LATO = "lato-immagini"
        const val DIECI_SECONDI = 10_000L
        const val VENTI_SECONDI = 20_000_000_000L // in nanosecondi, come le ore del GPS
    }
}
