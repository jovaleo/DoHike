package com.jovaleo.dohike

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.jovaleo.dohike.core.Situazione
import com.jovaleo.dohike.core.Testi
import com.jovaleo.dohike.core.Verso

/**
 * Dove si è lungo il percorso, da mostrare nel pannello.
 *
 * @property estremita quelle di cui si dice quanto manca: una sola quando si è capito da che parte si va
 */
data class DoveSono(val situazione: Situazione, val estremita: List<Verso>) {

    /** Da che parte si va: quello che resta alle spalle si spegne. */
    val verso: Verso? get() = estremita.singleOrNull()

    /** Dove si è, o dove si è lasciato il percorso, in metri dalla partenza. Nullo se non ci si è mai saliti. */
    val metri: Double? get() = situazione.fattiM.takeIf { situazione.sulPercorso || situazione.cominciato }
}

/** Disegna dove si è e scrive quanto manca: allo stesso modo sul profilo e sulla linea del pannello chiuso. */
class DisegnoPosizione(private val context: Context) {

    private val densita = context.resources.displayMetrics.density
    private val grande = context.resources.getDimension(R.dimen.scritte_posizione)
    private val piccola = context.resources.getDimension(R.dimen.scritte_posizione_piccole)

    /** Quanto posto prende la riga con quanto manca. */
    val altezza = grande * 0.75f + dp(SOTTO_LA_RIGA)

    private val testo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val tratto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = context.getColor(R.color.linea_posizione)
    }
    private val tondo = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Il punto dove si è, o un tondino vuoto dove si è lasciato il percorso. */
    fun segna(canvas: Canvas, dove: DoveSono, x: Float, y: Float) {
        if (dove.situazione.sulPercorso) {
            tondo.color = context.getColor(android.R.color.white)
            canvas.drawCircle(x, y, dp(SEGNO), tondo)
            tondo.color = context.getColor(R.color.blu_posizione)
            canvas.drawCircle(x, y, dp(SEGNO - 1.5f), tondo)
        } else {
            tondo.color = context.getColor(R.color.riquadro)
            canvas.drawCircle(x, y, dp(SEGNO), tondo)
            tratto.strokeWidth = dp(2f)
            canvas.drawCircle(x, y, dp(SEGNO - 2f), tratto)
        }
    }

    /** Un filo che fa ritrovare il punto anche dove il profilo è piatto. */
    fun filo(canvas: Canvas, x: Float, da: Float, a: Float) {
        tratto.strokeWidth = dp(1.6f)
        canvas.drawLine(x, da, x, a, tratto)
    }

    /**
     * Scrive quanta strada e quanto tempo mancano, con una freccia verso l'estremità di cui si parla, o che si è arrivati
     * o lontani dal percorso.
     *
     * @param riga dove poggiano le lettere
     */
    fun scrivi(canvas: Canvas, dove: DoveSono, sinistra: Float, destra: Float, riga: Float) {
        val messaggio = StatoUscita.senzaStrada(context, dove.situazione)
        testo.color = context.getColor(if (messaggio?.eAvviso == true) R.color.avviso else R.color.testo_pannello)
        if (messaggio == null) {
            scriviStrada(canvas, dove, sinistra, destra, riga)
            return
        }
        val largo = adatta(messaggio.testo, destra - sinistra)
        val allArrivo = dove.situazione.arrivato && dove.situazione.verso != Verso.PARTENZA
        canvas.drawText(messaggio.testo, if (allArrivo) destra - largo else minOf(sinistra, destra - largo), riga, testo)
    }

    /** Le lettere sono grandi, se ci stanno; altrimenti più piccole, poi larghe quanto la vista, e per ultimo senza il tempo. */
    private fun scriviStrada(canvas: Canvas, dove: DoveSono, sinistra: Float, destra: Float, riga: Float) {
        class Prova(val grandezza: Float, val da: Float, val conTempo: Boolean = true)

        val prove = listOf(Prova(grande, sinistra), Prova(piccola, sinistra), Prova(piccola, 0f), Prova(piccola, sinistra, false))
        val scelta = prove.firstOrNull { prova ->
            testo.textSize = prova.grandezza
            val larghe = dove.estremita.map { testo.measureText(quanto(dove, it, prova.conTempo)) + dp(FRECCIA + STACCO) }
            larghe.sum() + dp(TRA_LE_DUE) * (larghe.size - 1) <= destra - prova.da
        } ?: prove.last()

        testo.textSize = scelta.grandezza
        val mezzo = riga - scelta.grandezza * 0.35f
        for (estremita in dove.estremita) {
            val quanto = quanto(dove, estremita, scelta.conTempo)
            if (estremita == Verso.PARTENZA) {
                freccia(canvas, scelta.da, mezzo, versoDestra = false)
                canvas.drawText(quanto, scelta.da + dp(FRECCIA + STACCO), riga, testo)
            } else {
                freccia(canvas, destra, mezzo, versoDestra = true)
                canvas.drawText(quanto, destra - dp(FRECCIA + STACCO) - testo.measureText(quanto), riga, testo)
            }
        }
    }

    /** Quello che si vede, detto a parole a chi usa la lettura dello schermo. */
    fun descrivi(dove: DoveSono): String =
        StatoUscita.senzaStrada(context, dove.situazione)?.testo ?: dove.estremita.joinToString(". ") {
            val frase = if (it == Verso.PARTENZA) R.string.manca_alla_partenza else R.string.manca_all_arrivo
            context.getString(frase, strada(dove, it))
        }

    private fun quanto(dove: DoveSono, estremita: Verso, conTempo: Boolean): String {
        val strada = strada(dove, estremita, conTempo)
        return if (dove.verso == null) strada else context.getString(R.string.mancano, strada)
    }

    private fun strada(dove: DoveSono, estremita: Verso, conTempo: Boolean = true): String {
        val resto = dove.situazione.mancaA(estremita)
        val strada = Testi.distanza(resto.metri)
        return if (conTempo) context.getString(R.string.riepilogo, strada, Testi.tempo(resto.tempo)) else strada
    }

    /** Sceglie la grandezza più adatta allo spazio e risponde quanto è largo il testo. */
    private fun adatta(scritta: String, spazio: Float): Float {
        for (grandezza in listOf(grande, piccola)) {
            testo.textSize = grandezza
            if (testo.measureText(scritta) <= spazio) break
        }
        return testo.measureText(scritta)
    }

    private fun freccia(canvas: Canvas, punta: Float, y: Float, versoDestra: Boolean) {
        val indietro = if (versoDestra) -1 else 1
        // Le estremità sono tonde e sporgono di mezzo tratto.
        val x = punta + indietro * dp(1f)
        tratto.strokeWidth = dp(1.8f)
        canvas.drawLine(x, y, punta + indietro * dp(FRECCIA), y, tratto)
        canvas.drawLine(x, y, x + indietro * dp(4f), y - dp(4f), tratto)
        canvas.drawLine(x, y, x + indietro * dp(4f), y + dp(4f), tratto)
    }

    private fun dp(valore: Float) = valore * densita

    companion object {
        /** Il raggio del segno di dove si è, in dp, bordo compreso. */
        const val SEGNO = 6.5f

        /** Quanto posto resta sotto la riga dove poggiano le lettere, in dp. */
        const val SOTTO_LA_RIGA = 4f

        /** Quanto è lunga la freccia, quanto è staccata dal testo e quanto lo sono i due testi tra loro, in dp. */
        private const val FRECCIA = 13f
        private const val STACCO = 6f
        private const val TRA_LE_DUE = 24f
    }
}
