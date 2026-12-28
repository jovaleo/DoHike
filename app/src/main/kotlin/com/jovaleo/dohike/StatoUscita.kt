package com.jovaleo.dohike

import android.content.Context
import com.jovaleo.dohike.core.Situazione
import com.jovaleo.dohike.core.Sole
import com.jovaleo.dohike.core.Testi
import com.jovaleo.dohike.core.Traccia
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Quello che si dice a chi cammina, uguale sulla mappa e nella notifica. */
class StatoUscita(val testo: String, val eAvviso: Boolean) {

    companion object {
        private val ORA: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")
        private const val SALITA_DA_DIRE_M = 10.0

        /** Quanto manca all'arrivo e a che ora ci si sarà, o quanto si è lontani dal percorso. */
        fun avanzamento(context: Context, traccia: Traccia, situazione: Situazione): StatoUscita {
            if (situazione.arrivato) return StatoUscita(context.getString(R.string.arrivato), false)
            if (!situazione.sulPercorso) {
                // Prima di salirci è solo un'informazione: per arrivare alla partenza si passa ovunque.
                val testo = if (situazione.cominciato) R.string.lontano_dal_percorso else R.string.percorso_a
                return StatoUscita(context.getString(testo, Testi.distanza(situazione.lontanoM)), situazione.cominciato)
            }
            val adesso = LocalDateTime.now()
            val arrivo = adesso.plusSeconds(situazione.mancaTempo.inWholeSeconds)
            val strada = Testi.distanza(situazione.mancaM)
            val manca =
                if (situazione.mancaSalitaM < SALITA_DA_DIRE_M) context.getString(R.string.manca, strada)
                else context.getString(R.string.manca_salita, strada, Testi.quota(situazione.mancaSalitaM))
            val tramonto = tramonto(traccia, adesso)
            if (tramonto != null && adesso < tramonto && arrivo > tramonto) {
                val alBuio = context.getString(R.string.arrivo_al_buio, arrivo.format(ORA), tramonto.format(ORA))
                return StatoUscita(manca + "\n" + alBuio, true)
            }
            return StatoUscita(manca + "\n" + context.getString(R.string.arrivo_alle, arrivo.format(ORA)), false)
        }

        private fun tramonto(traccia: Traccia, adesso: LocalDateTime): LocalDateTime? {
            val qui = traccia.punti.lastOrNull()?.punto ?: return null
            return Sole.tramonto(qui, adesso.toLocalDate())
                ?.let { LocalDateTime.ofInstant(it, ZoneId.systemDefault()) }
        }
    }
}
