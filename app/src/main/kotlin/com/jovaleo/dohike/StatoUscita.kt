package com.jovaleo.dohike

import android.content.Context
import com.jovaleo.dohike.core.Situazione
import com.jovaleo.dohike.core.Sole
import com.jovaleo.dohike.core.Testi
import com.jovaleo.dohike.core.Traccia
import com.jovaleo.dohike.core.Verso
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Quello che si dice a chi cammina, uguale sulla mappa, nel pannello e nella notifica. */
class StatoUscita(val testo: String, val eAvviso: Boolean) {

    companion object {
        private val ORA: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")
        private const val SALITA_DA_DIRE_M = 10.0

        /** Quello che si dice al posto della strada che manca: che si è arrivati, o quanto si è lontani dal percorso. */
        fun senzaStrada(context: Context, situazione: Situazione): StatoUscita? {
            if (situazione.arrivato) {
                val dove = if (situazione.verso == Verso.PARTENZA) R.string.tornato else R.string.arrivato
                return StatoUscita(context.getString(dove), false)
            }
            if (situazione.sulPercorso) return null
            // Prima di salirci è solo un'informazione: per arrivare alla partenza si passa ovunque.
            val testo = if (situazione.cominciato) R.string.lontano_dal_percorso else R.string.percorso_a
            return StatoUscita(context.getString(testo, Testi.distanza(situazione.lontanoM)), situazione.cominciato)
        }

        /** Quanto manca a dove si sta andando e a che ora ci si sarà, o quanto si è lontani dal percorso. */
        fun avanzamento(context: Context, traccia: Traccia, situazione: Situazione): StatoUscita {
            senzaStrada(context, situazione)?.let { return it }
            val resto = situazione.manca
            val adesso = LocalDateTime.now()
            val arrivo = adesso.plusSeconds(resto.tempo.inWholeSeconds)
            val strada = Testi.distanza(resto.metri)
            val manca = context.getString(
                if (situazione.verso == Verso.PARTENZA) R.string.manca_alla_partenza else R.string.manca,
                if (resto.salitaM < SALITA_DA_DIRE_M) strada
                else context.getString(R.string.strada_e_salita, strada, Testi.quota(resto.salitaM)),
            )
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
