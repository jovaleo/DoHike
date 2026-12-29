package com.jovaleo.dohike

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import com.jovaleo.dohike.core.Altimetro
import com.jovaleo.dohike.core.ArchivioUscite
import com.jovaleo.dohike.core.Avanzamento
import com.jovaleo.dohike.core.FiltroGps
import com.jovaleo.dohike.core.Foto
import com.jovaleo.dohike.core.GuardiaPercorso
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.PercorsoAperto
import com.jovaleo.dohike.core.Punto
import com.jovaleo.dohike.core.PuntoTraccia
import com.jovaleo.dohike.core.Situazione
import com.jovaleo.dohike.core.Testi
import com.jovaleo.dohike.core.Traccia
import java.io.File
import java.io.IOException

/**
 * Registra l'uscita anche a schermo spento.
 *
 * Android lo permette solo con una notifica sempre visibile. I punti si salvano subito: se il
 * telefono si spegne, alla riapertura dell'app l'uscita riprende da dove era.
 */
class Registrazione : Service(), LocationListener {

    private lateinit var archivio: ArchivioUscite
    private lateinit var gps: LocationManager
    private val filtro = FiltroGps()
    private val altimetro = Altimetro()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        archivio = archivio(this)
        gps = getSystemService(LocationManager::class.java)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CANALE,
                getString(R.string.registrazione),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CANALE_AVVISI,
                getString(R.string.avvisi_uscita),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { enableVibration(true) },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (traccia != null) return START_STICKY
        // Se Android ha chiuso l'app, il percorso da seguire si riprende dal telefono.
        if (percorso == null) percorso = percorsoAperto(this).percorso
        try {
            val iniziale = archivio.tracciaInCorso()
            startForeground(NOTIFICA, notifica(iniziale), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            if (!archivio.registra) {
                stopSelf()
                return START_NOT_STICKY
            }
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2_000L, 0f, this)
            ultimoSegnale = SystemClock.elapsedRealtime()
            aggiorna(iniziale)
            // Ripresa a metà, sa già quanto manca.
            getSystemService(NotificationManager::class.java).notify(NOTIFICA, notifica(iniziale))
            getSystemService(NotificationManager::class.java).cancel(NOTIFICA_FERMA)
        } catch (e: SecurityException) {
            return rinuncia(e)
        } catch (e: IllegalStateException) {
            return rinuncia(e)
        }
        return START_STICKY
    }

    /**
     * Manca il permesso, o Android ha riavviato il servizio con l'app chiusa e non glielo lascia fare.
     * L'uscita resta salvata e riprende quando si riapre l'app.
     */
    private fun rinuncia(motivo: Exception): Int {
        Log.w("DoHike", "Registrazione non avviata", motivo)
        if (archivio.registra) avverti(NOTIFICA_FERMA, R.string.registrazione_ferma, getString(R.string.tocca_per_riprendere))
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        gps.removeUpdates(this)
        getSystemService(NotificationManager::class.java).cancel(NOTIFICA_FUORI)
        aggiorna(null)
        super.onDestroy()
    }

    override fun onLocationChanged(location: Location) {
        val finora = traccia ?: return
        controllaPercorso(location)
        if (location.accuracy <= PRECISIONE_UTILE_M) {
            ultimoSegnale = SystemClock.elapsedRealtime()
            segui(location)
        }
        alSegnale()
        val nuovo = PuntoTraccia(
            Punto(location.latitude, location.longitude),
            altimetro.aggiorna(
                gpsM = if (location.hasAltitude()) location.altitude else null,
                erroreM = (if (location.hasVerticalAccuracy()) location.verticalAccuracyMeters else location.accuracy * 1.5f).toDouble(),
                sentieroM = quotaSulPercorso(),
            ),
            location.time,
        )
        val velocita = if (location.hasSpeed()) location.speed else null
        if (!filtro.daTenere(finora.punti.lastOrNull(), nuovo, location.accuracy, velocita)) return
        try {
            archivio.aggiungi(nuovo)
        } catch (e: IOException) {
            Log.w("DoHike", "Punto non salvato", e)
        }
        val adesso = finora.copy(punti = finora.punti + nuovo)
        aggiorna(adesso)
        getSystemService(NotificationManager::class.java).notify(NOTIFICA, notifica(adesso))
    }

    /** La quota del percorso, se ci si è proprio sopra. */
    private fun quotaSulPercorso(): Double? =
        situazione?.takeIf { it.lontanoM <= SOPRA_IL_PERCORSO_M }?.let { percorso?.quotaA(it.fattiM) }

    private fun controllaPercorso(location: Location) {
        val notifiche = getSystemService(NotificationManager::class.java)
        val guardia = guardia
        if (guardia == null) {
            notifiche.cancel(NOTIFICA_FUORI)
            return
        }
        val qui = Punto(location.latitude, location.longitude)
        when (guardia.controlla(qui, location.accuracy)) {
            GuardiaPercorso.Avviso.USCITO -> avverti(
                NOTIFICA_FUORI,
                R.string.fuori_percorso,
                getString(R.string.quanto_fuori, Testi.distanza(guardia.distanza(qui))),
            )
            GuardiaPercorso.Avviso.RIENTRATO -> notifiche.cancel(NOTIFICA_FUORI)
            null -> Unit
        }
    }

    private fun apriApp(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MappaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    override fun onProviderEnabled(provider: String) = alSegnale()
    override fun onProviderDisabled(provider: String) = alSegnale()

    /** Si legge anche a schermo bloccato: la strada fatta e quella che manca. */
    private fun notifica(traccia: Traccia): Notification {
        val stato = situazione?.let { StatoUscita.avanzamento(this, traccia, it).testo }
        return Notification.Builder(this, CANALE)
            .setSmallIcon(R.drawable.ic_registra)
            .setContentTitle(
                getString(R.string.riepilogo, Testi.distanza(traccia.distanzaM), Testi.durata(traccia.inCammino)),
            )
            .setContentText(stato ?: getString(R.string.registro_uscita))
            .setStyle(Notification.BigTextStyle().bigText(stato ?: getString(R.string.registro_uscita)))
            .setContentIntent(apriApp())
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun avverti(quale: Int, titolo: Int, testo: String) {
        getSystemService(NotificationManager::class.java).notify(
            quale,
            Notification.Builder(this, CANALE_AVVISI)
                .setSmallIcon(R.drawable.ic_registra)
                .setContentTitle(getString(titolo))
                .setContentText(testo)
                .setContentIntent(apriApp())
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .build(),
        )
    }

    companion object {
        private const val CANALE = "registrazione"
        private const val CANALE_AVVISI = "fuori-percorso"
        private const val NOTIFICA = 1
        private const val PRECISIONE_UTILE_M = 50f
        private const val SOPRA_IL_PERCORSO_M = 25.0
        private const val NOTIFICA_FUORI = 2
        private const val NOTIFICA_FERMA = 3

        /** Dopo tanto tempo senza posizioni è un'altra camminata: in un anello si può essere di nuovo all'inizio. */
        private const val ALTRA_CAMMINATA_MS = 3 * 3_600_000L

        private var guardia: GuardiaPercorso? = null
        private var avanzamento: Avanzamento? = null
        private var ultimaPosizione: Location? = null

        /** Dove si è lungo il percorso sulla mappa e quanto manca, anche senza registrare. */
        var situazione: Situazione? = null
            private set

        /** L'ora del GPS, in millisecondi dal 1970: quella del telefono può essere sbagliata. */
        val adesso: Long
            get() = ultimaPosizione?.let { it.time + SystemClock.elapsedRealtime() - it.elapsedRealtimeMillis }
                ?: System.currentTimeMillis()

        /** Quando è arrivata l'ultima posizione utile del GPS, da quando il telefono è acceso, in millisecondi. */
        var ultimoSegnale = 0L
            private set

        /** Il percorso scelto sulla mappa: si dice quanto manca, e durante un'uscita si avvisa quando ci si allontana. */
        var percorso: Percorso? = null
            set(valore) {
                if (valore == field) return
                field = valore
                guardia = valore?.let { p -> GuardiaPercorso(p.punti.map { it.punto }) }
                ripercorri()
                // Mentre se ne calcola uno nuovo resta scritto quanto mancava con quello di prima.
                if (valore != null) alSegnale()
            }

        /** L'uscita che si sta registrando, o nulla. Si legge e si cambia solo dalla schermata principale. */
        var traccia: Traccia? = null
            private set

        /** Chiamato a ogni punto nuovo e quando si comincia o si smette. */
        var alCambio: () -> Unit = {}

        /** Chiamato a ogni posizione, anche da fermi, quando cambia il percorso e quando si accende o si spegne il GPS. */
        var alSegnale: () -> Unit = {}

        private fun aggiorna(nuova: Traccia?) {
            val comincia = traccia == null && nuova != null
            traccia = nuova
            if (comincia) ripercorri()
            alCambio()
        }

        /** Una posizione vista dalla mappa: serve a chi cammina senza registrare. Durante l'uscita bastano quelle del servizio. */
        fun guarda(location: Location) {
            if (traccia != null || location.accuracy > PRECISIONE_UTILE_M) return
            segui(location)
            alSegnale()
        }

        private fun segui(location: Location) {
            val prima = ultimaPosizione
            ultimaPosizione = location
            if (prima != null && location.time - prima.time > ALTRA_CAMMINATA_MS) ripercorri()
            situazione = quanto(location)
        }

        /** Rifà in fretta la strada già fatta, per sapere a che punto si è anche in un giro ad anello. */
        private fun ripercorri() {
            avanzamento = percorso?.let(::Avanzamento)
            // Senza registrare c'è solo l'ultima posizione: da fermi non ne arrivano altre.
            situazione = avanzamento?.ripercorri(traccia?.punti.orEmpty()) ?: ultimaPosizione?.let(::quanto)
        }

        private fun quanto(location: Location): Situazione? = avanzamento?.aggiorna(
            PuntoTraccia(Punto(location.latitude, location.longitude), null, location.time),
            location.accuracy,
            if (location.hasSpeed()) location.speed else null,
        )

        /** Aggiunge la foto appena scattata, dove si era con l'ultima posizione buona. */
        fun aggiungiFoto(context: Context, indirizzo: String) {
            val archivio = archivio(context)
            // Se intanto Android ha chiuso l'app, tra un attimo la registrazione riprende da quello che c'è qui.
            val finora = traccia ?: archivio.tracciaInCorso()
            val dove = finora.punti.lastOrNull()?.punto ?: return
            val foto = Foto(dove, indirizzo, System.currentTimeMillis())
            try {
                archivio.aggiungi(foto)
            } catch (e: IOException) {
                Log.w("DoHike", "Foto non salvata", e)
            }
            if (traccia != null) aggiorna(finora.copy(foto = finora.foto + foto))
        }

        fun percorsoAperto(context: Context) = PercorsoAperto(File(context.filesDir, "percorso"))

        fun archivio(context: Context) = ArchivioUscite(File(context.filesDir, "uscite"))

        /** Avvia il servizio per l'uscita già cominciata nell'archivio. Serve il permesso della posizione precisa. */
        fun avvia(context: Context) {
            if (context.checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED) {
                context.startForegroundService(Intent(context, Registrazione::class.java))
            }
        }

        fun ferma(context: Context) {
            context.stopService(Intent(context, Registrazione::class.java))
        }
    }
}
