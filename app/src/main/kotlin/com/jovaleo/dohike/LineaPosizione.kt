package com.jovaleo.dohike

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.jovaleo.dohike.core.Impegno
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.Punto
import com.jovaleo.dohike.core.Verso
import kotlin.math.ceil

/**
 * Dove si è lungo il percorso quando il profilo non si vede: una linea sottile con i punti scelti, e sotto quanto manca.
 * Così con il pannello chiuso la mappa resta libera.
 */
class LineaPosizione(context: Context, attributi: AttributeSet?) : View(context, attributi) {

    private val disegno = DisegnoPosizione(context)
    private val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = dp(4f)
        strokeCap = Paint.Cap.ROUND
        color = ColoriGradi(context).pieno(Impegno.STRADA)
    }
    private val tondo = Paint(Paint.ANTI_ALIAS_FLAG)

    private var lunghezzaM = 1.0

    /** Dove sono i punti scelti, in metri dalla partenza. */
    private var tappe: List<Double> = emptyList()

    /** @param scelti i punti scelti sulla mappa; nessuno se il percorso viene da un file */
    fun mostra(percorso: Percorso, scelti: List<Punto>) {
        lunghezzaM = maxOf(percorso.punti.last().distanzaM, 1.0)
        tappe = percorso.metriDelleTappe(scelti)
        invalidate()
    }

    var doveSono: DoveSono? = null
        set(valore) {
            if (valore == field) return
            val altraAltezza = (valore?.metri == null) != (field?.metri == null)
            field = valore
            contentDescription = valore?.let(disegno::descrivi)
            if (altraAltezza) requestLayout()
            invalidate()
        }

    /** Finché non si è mai saliti sul percorso c'è solo la scritta. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val alta = disegno.altezza + if (doveSono?.metri == null) 0f else dp(2 * DisegnoPosizione.SEGNO + SOPRA_LA_SCRITTA)
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(ceil(alta).toInt(), heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val dove = doveSono ?: return
        dove.metri?.let { metri ->
            val y = dp(DisegnoPosizione.SEGNO)
            fun x(metri: Double) = (y + (width - 2 * y) * metri / lunghezzaM).toFloat()
            val qui = x(metri)
            disegnaLinea(canvas, x(0.0), qui, y, accesa = dove.verso != Verso.ARRIVO)
            disegnaLinea(canvas, qui, x(lunghezzaM), y, accesa = dove.verso != Verso.PARTENZA)
            tappe.forEachIndexed { i, tappa ->
                tondo.color = context.getColor(R.color.riquadro)
                canvas.drawCircle(x(tappa), y, dp(TAPPA + 1f), tondo)
                tondo.color = context.getColor(
                    when (i) {
                        0 -> R.color.linea_partenza
                        tappe.lastIndex -> R.color.linea_arrivo
                        else -> R.color.linea_intermedio
                    },
                )
                canvas.drawCircle(x(tappa), y, dp(TAPPA), tondo)
            }
            disegno.segna(canvas, dove, qui, y)
        }
        disegno.scrivi(canvas, dove, 0f, width.toFloat(), height - dp(DisegnoPosizione.SOTTO_LA_RIGA))
    }

    private fun disegnaLinea(canvas: Canvas, da: Float, a: Float, y: Float, accesa: Boolean) {
        linea.alpha = ((if (accesa) 1f else SPENTA) * 255).toInt()
        canvas.drawLine(da, y, a, y, linea)
    }

    private fun dp(valore: Float) = valore * resources.displayMetrics.density

    private companion object {
        /** Il raggio dei punti scelti, in dp. */
        const val TAPPA = 4f

        /** Quanto spazio c'è tra il segno di dove si è e la scritta, in dp. */
        const val SOPRA_LA_SCRITTA = 9f

        /** Quanto si vede la parte che resta alle spalle. */
        const val SPENTA = 0.45f
    }
}
