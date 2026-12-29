package com.jovaleo.dohike.core

import java.io.File
import java.io.IOException
import java.time.LocalDate

/** La versione che non si è voluta scaricare, e il giorno in cui lo si è detto. */
data class Rimandata(val numero: Long, val giorno: LocalDate)

/**
 * Una versione di DoHike.
 *
 * @property nome per esempio "1.0.36"
 * @property numero l'ultima parte del nome: lo assegna GitHub Actions, cresce sempre ed è il `versionCode` di Android
 */
data class VersioneApp(val nome: String, val numero: Long) {

    /**
     * Se proporla a chi ha la versione numero [installata].
     * Dopo un «Non ora» si aspetta il giorno dopo, a meno che ne esca una ancora più nuova.
     */
    fun daProporre(installata: Long, rimandata: Rimandata, oggi: LocalDate): Boolean =
        numero > installata && (numero > rimandata.numero || oggi > rimandata.giorno)
}

/** Le release di DoHike su GitHub: una per ogni versione, con l'APK da installare. */
class ReleaseApp(
    private val pagina: String = "https://github.com/jovaleo/DoHike/releases",
    private val attesaMs: Long = 3_000,
) {
    /** L'ultima uscita. Non serve leggere la pagina: il nome sta nell'indirizzo a cui GitHub rimanda. */
    fun ultima(): VersioneApp {
        val collegamento = collegamento("$pagina/latest")
        try {
            collegamento.requestMethod = "HEAD"
            val risposta = collegamento.responseCode
            val (nome, numero) = RELEASE.find(collegamento.url.path)?.destructured
                ?: throw IOException("${collegamento.url}: il server risponde $risposta")
            return VersioneApp(nome, numero.toLong())
        } finally {
            collegamento.disconnect()
        }
    }

    /**
     * Scarica l'APK, riprendendo da dove era se la rete cade. Il file c'è solo quando è completo.
     *
     * @param avanzamento riceve i byte scaricati finora e quanti sono in tutto; se risponde falso ci si ferma
     */
    fun scarica(versione: VersioneApp, file: File, avanzamento: (Long, Long) -> Boolean) = sostituisci(file) { nuovo ->
        val indirizzo = "$pagina/download/v${versione.nome}/DoHike-${versione.nome}.apk"
        var scaricati = 0L
        var totale = 0L
        FlussoConRipresa(indirizzo, attesaMs = attesaMs, continua = { avanzamento(scaricati, totale) }).use { arrivo ->
            copia(arrivo, nuovo) {
                scaricati = arrivo.letti
                totale = arrivo.totale
                avanzamento(scaricati, totale)
            }
            arrivo.modificato
        }
    }

    private companion object {
        /** Come le chiama `.github/workflows/android.yml`. */
        val RELEASE = Regex("""/tag/v((?:\d+\.)*(\d+))$""")
    }
}
