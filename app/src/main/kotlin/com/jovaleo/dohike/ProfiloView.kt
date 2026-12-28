package com.jovaleo.dohike

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.Testi

/** Il profilo altimetrico: la strada in orizzontale, la quota in verticale. */
class ProfiloView(context: Context, attributi: AttributeSet?) : View(context, attributi) {

    private class Quota(val distanzaM: Double, val quotaM: Double)

    private var quote: List<Quota> = emptyList()

    private val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeJoin = Paint.Join.ROUND
        color = context.getColor(R.color.percorso)
    }
    private val sotto = Paint().apply { color = context.getColor(R.color.sotto_profilo) }
    private val scritte = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = resources.getDimension(R.dimen.scritte_profilo)
        color = context.getColor(R.color.testo_secondario)
    }
    private val qui = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.blu_posizione) }
    private val bordoQui = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(android.R.color.white) }
    private val contorno = Path()
    private val area = Path()

    /** Con meno di due quote non c'è nulla da disegnare: lo nasconde chi lo usa. */
    fun mostra(percorso: Percorso?) {
        quote = percorso?.punti.orEmpty().mapNotNull { p -> p.quotaM?.let { Quota(p.distanzaM, it) } }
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
            else dp(2f)
        val destra = width - dp(2f)
        val alto = dp(4f)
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

        doveSono?.let { fatti ->
            val dopo = quote.indexOfFirst { it.distanzaM >= fatti }.let { if (it < 0) quote.lastIndex else it }
            val prima = maxOf(dopo - 1, 0)
            val lungo = quote[dopo].distanzaM - quote[prima].distanzaM
            val parte = if (lungo <= 0) 0.0 else ((fatti - quote[prima].distanzaM) / lungo).coerceIn(0.0, 1.0)
            val quota = quote[prima].quotaM + (quote[dopo].quotaM - quote[prima].quotaM) * parte
            val posto = x(Quota(fatti, quota))
            canvas.drawCircle(posto, y(quota), dp(6.5f), bordoQui)
            canvas.drawCircle(posto, y(quota), dp(5f), qui)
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

    private fun dp(valore: Float) = valore * resources.displayMetrics.density
}
