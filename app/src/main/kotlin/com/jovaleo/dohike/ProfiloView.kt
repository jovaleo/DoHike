package com.jovaleo.dohike

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.Punto
import com.jovaleo.dohike.core.Testi
import kotlin.math.hypot

/** Il profilo altimetrico: la strada in orizzontale, la quota in verticale, con i punti scelti numerati come sulla mappa. */
class ProfiloView(context: Context, attributi: AttributeSet?) : View(context, attributi) {

    private class Quota(val distanzaM: Double, val quotaM: Double)

    private var percorso: Percorso? = null
    private var quote: List<Quota> = emptyList()

    /** I punti scelti, nell'ordine in cui si percorrono. */
    private var tappe: List<Quota> = emptyList()

    private val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeJoin = Paint.Join.ROUND
        color = context.getColor(R.color.profilo)
    }
    private val sotto = Paint().apply { color = context.getColor(R.color.sotto_profilo) }
    private val scritte = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = resources.getDimension(R.dimen.scritte_profilo)
        color = context.getColor(R.color.testo_secondario)
    }
    private val qui = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.blu_posizione) }
    private val bordoQui = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(android.R.color.white) }
    private val tondo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val numero = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(10f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        color = context.getColor(android.R.color.white)
    }
    private val contorno = Path()
    private val area = Path()

    /**
     * Con meno di due quote non c'è nulla da disegnare: lo nasconde chi lo usa.
     *
     * @param scelti i punti scelti sulla mappa; nessuno se il percorso viene da un file
     */
    fun mostra(percorso: Percorso?, scelti: List<Punto> = emptyList()) {
        this.percorso = percorso
        quote = percorso?.punti.orEmpty().mapNotNull { p -> p.quotaM?.let { Quota(p.distanzaM, it) } }
        tappe = percorso?.metriDelleTappe(scelti).orEmpty()
            .map { metri -> Quota(metri, percorso?.quotaA(metri) ?: Double.NaN) }
        if (quote.isNotEmpty()) {
            contentDescription = context.getString(
                R.string.profilo,
                Testi.quota(quote.minOf { it.quotaM }),
                Testi.quota(quote.maxOf { it.quotaM }),
            )
        }
        invalidate()
    }

    /** Dove si è lungo il percorso, in metri dalla partenza, mentre si cammina. */
    var doveSono: Double? = null
        set(valore) {
            if (valore != field) invalidate()
            field = valore
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (quote.size < 2) return

        val minima = quote.minOf { it.quotaM }
        val massima = quote.maxOf { it.quotaM }
        // Un percorso quasi piatto non deve sembrare una montagna.
        val altezzaM = maxOf(massima - minima, 100.0)
        val lunghezzaM = maxOf(quote.last().distanzaM, 1.0)

        val testoAlto = Testi.quota(massima)
        val testoBasso = Testi.quota(minima)
        val riga = scritte.textSize
        // Se lo spazio è poco conta di più la linea: le quote non si scrivono.
        val conQuote = width >= dp(130f)
        val sinistra =
            if (conQuote) maxOf(scritte.measureText(testoAlto), scritte.measureText(testoBasso)) + dp(8f)
            else dp(TONDO)
        // I tondi devono starci tutti anche in cima e all'arrivo.
        val destra = width - dp(TONDO)
        val alto = dp(TONDO)
        val basso = height - riga - dp(6f)

        fun x(q: Quota) = (sinistra + (destra - sinistra) * q.distanzaM / lunghezzaM).toFloat()
        fun y(quotaM: Double) = (basso - (basso - alto) * (quotaM - minima) / altezzaM).toFloat()

        contorno.rewind()
        quote.forEachIndexed { i, q ->
            if (i == 0) contorno.moveTo(x(q), y(q.quotaM)) else contorno.lineTo(x(q), y(q.quotaM))
        }
        area.set(contorno)
        area.lineTo(destra, basso)
        area.lineTo(sinistra, basso)
        area.close()
        canvas.drawPath(area, sotto)
        canvas.drawPath(contorno, linea)

        disegnaTappe(canvas, tappe.map { if (it.quotaM.isNaN()) null else x(it) to y(it.quotaM) })

        doveSono?.let { fatti ->
            val quota = percorso?.quotaA(fatti) ?: return@let
            val posto = x(Quota(fatti, quota))
            canvas.drawCircle(posto, y(quota), dp(SEGNO), bordoQui)
            canvas.drawCircle(posto, y(quota), dp(SEGNO - 1.5f), qui)
        }

        // Con poco dislivello le due scritte si sovrapporrebbero: la più alta sale fin dove serve.
        if (conQuote) {
            canvas.drawText(testoAlto, 0f, minOf(y(massima) + riga * 0.8f, basso - riga * 1.2f), scritte)
            canvas.drawText(testoBasso, 0f, basso, scritte)
        }

        val sottoLinea = height - dp(2f)
        val fine = Testi.distanza(quote.last().distanzaM)
        canvas.drawText("0", sinistra, sottoLinea, scritte)
        canvas.drawText(fine, destra - scritte.measureText(fine), sottoLinea, scritte)
    }

    /**
     * Dove sono così vicini da coprirsi, partenza e arrivo hanno la precedenza, poi vengono gli altri in
     * ordine: di quelli che non ci stanno resta un pallino, senza numero.
     */
    private fun disegnaTappe(canvas: Canvas, posti: List<Pair<Float, Float>?>) {
        val conNumero = mutableListOf<Int>()
        for (i in posti.indices.sortedBy { if (it == 0 || it == posti.lastIndex) 0 else 1 }) {
            val (x, y) = posti[i] ?: continue
            val libero = conNumero.all { altro ->
                posti[altro]?.let { hypot(it.first - x, it.second - y) >= dp(2 * TONDO) } ?: true
            }
            if (libero) conNumero += i
        }
        // Prima i pallini, così non coprono i numeri.
        for (i in posti.indices.sortedBy { it in conNumero }) {
            val (x, y) = posti[i] ?: continue
            val raggio = if (i in conNumero) TONDO else PALLINO
            tondo.color = context.getColor(
                when (i) {
                    0 -> R.color.partenza
                    posti.lastIndex -> R.color.arrivo
                    else -> R.color.percorso
                },
            )
            canvas.drawCircle(x, y, dp(raggio), bordoQui)
            canvas.drawCircle(x, y, dp(raggio - 1f), tondo)
            if (i in conNumero) {
                canvas.drawText((i + 1).toString(), x, y - (numero.ascent() + numero.descent()) / 2, numero)
            }
        }
    }

    private fun dp(valore: Float) = valore * resources.displayMetrics.density

    private companion object {
        /** Il raggio del segno di dove si è, in dp, bordo compreso. */
        const val SEGNO = 6.5f

        /** Il raggio dei tondi con il numero e dei pallini senza, in dp, bordo compreso. */
        const val TONDO = 7.5f
        const val PALLINO = 3.5f
    }
}
