package com.jovaleo.dohike

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.jovaleo.dohike.core.Grado
import com.jovaleo.dohike.core.Impegno
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.PezzoPercorso
import com.jovaleo.dohike.core.Punto
import com.jovaleo.dohike.core.Testi
import com.jovaleo.dohike.core.Verso
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Il profilo altimetrico: la strada in orizzontale, la quota in verticale, con i punti scelti numerati come sulla mappa.
 * Il colore dice quanto è difficile, e dove c'è posto anche una scritta. Se si è sul percorso segna dove, e sotto scrive
 * quanto manca.
 */
class ProfiloView(context: Context, attributi: AttributeSet?) : View(context, attributi) {

    private class Quota(val distanzaM: Double, val quotaM: Double)

    private var percorso: Percorso? = null
    private var quote: List<Quota> = emptyList()

    /** I punti scelti, nell'ordine in cui si percorrono. */
    private var tappe: List<Quota> = emptyList()

    private val colori = ColoriGradi(context)
    private val pennelli = Impegno.entries.associateWith { colori.pennello(it) }
    private val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeJoin = Paint.Join.ROUND
    }
    private val sigle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = resources.getDimension(R.dimen.sigle_profilo)
        textAlign = Paint.Align.CENTER
        color = context.getColor(R.color.testo_pannello)
    }
    private val sottoSigla = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.riquadro) }
    private val scritte = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = resources.getDimension(R.dimen.scritte_profilo)
        color = context.getColor(R.color.testo_secondario)
    }
    private val posizione = DisegnoPosizione(context)
    private val velo = Paint().apply { color = context.getColor(R.color.riquadro).trasparente(VELO) }
    private val bordo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(android.R.color.white) }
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
        descrivi()
        invalidate()
    }

    /** Dove si è lungo il percorso, se lo si sa. */
    var doveSono: DoveSono? = null
        set(valore) {
            if (valore == field) return
            field = valore
            descrivi()
            invalidate()
        }

    private fun descrivi() {
        if (quote.isEmpty()) return
        val profilo = context.getString(
            R.string.profilo,
            Testi.quota(quote.minOf { it.quotaM }),
            Testi.quota(quote.maxOf { it.quotaM }),
        )
        contentDescription = listOfNotNull(profilo, doveSono?.let(posizione::descrivi)).joinToString(". ")
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val percorso = percorso
        if (percorso == null || quote.size < 2) return
        val dove = doveSono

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
            if (conQuote) maxOf(scritte.measureText(testoAlto), scritte.measureText(testoBasso)) + dp(TONDO + 3f)
            else dp(TONDO)
        // I tondi devono starci tutti anche in cima e all'arrivo.
        val destra = width - dp(TONDO)
        val alto = dp(TONDO)
        val fondo = height - (if (dove == null) riga else posizione.altezza) - dp(6f)
        // Anche dove si è più in basso, sotto la linea resta il posto per scrivere il grado.
        val basso = fondo - sigle.textSize * 1.35f

        fun x(metri: Double) = (sinistra + (destra - sinistra) * metri / lunghezzaM).toFloat()
        fun y(quotaM: Double) = (basso - (basso - alto) * (quotaM - minima) / altezzaM).toFloat()

        contorno.rewind()
        quote.forEachIndexed { i, q ->
            if (i == 0) contorno.moveTo(x(q.distanzaM), y(q.quotaM)) else contorno.lineTo(x(q.distanzaM), y(q.quotaM))
        }
        area.set(contorno)
        area.lineTo(destra, fondo)
        area.lineTo(sinistra, fondo)
        area.close()

        val posti = tappe.map { if (it.quotaM.isNaN()) null else x(it.distanzaM) to y(it.quotaM) }
        val qui = dove?.metri?.let(::x)
        for (fascia in percorso.fasce(minimoM = lunghezzaM * dp(FASCIA) / (destra - sinistra))) {
            // Uno stacco sottile: così si distinguono anche due gradi con lo stesso colore.
            val da = if (fascia.daM > 0) x(fascia.daM) + dp(STACCO) / 2 else 0f
            val a = if (fascia.aM < lunghezzaM) x(fascia.aM) - dp(STACCO) / 2 else width.toFloat()
            canvas.save()
            canvas.clipRect(da, 0f, a, fondo)
            canvas.drawPath(area, pennelli.getValue(fascia.grado.impegno))
            linea.color = colori.pieno(fascia.grado.impegno)
            canvas.drawPath(contorno, linea)
            canvas.restore()
            val (inizio, fine) = latoLibero(maxOf(da, sinistra), minOf(a, destra), qui, dove?.verso)
            scriviSigla(canvas, fascia, inizio, fine, fondo, posti)
        }
        val quota = dove?.metri?.let(percorso::quotaA)
        if (dove == null || qui == null || quota == null) {
            disegnaTappe(canvas, posti)
        } else {
            when (dove.verso) {
                Verso.ARRIVO -> canvas.drawRect(sinistra - dp(1f), 0f, qui, fondo, velo)
                Verso.PARTENZA -> canvas.drawRect(qui, 0f, width.toFloat(), fondo, velo)
                null -> Unit
            }
            if (dove.situazione.sulPercorso) posizione.filo(canvas, qui, maxOf(y(quota) - dp(FILO), 0f), fondo)
            disegnaTappe(canvas, posti)
            posizione.segna(canvas, dove, qui, y(quota))
        }

        // Con poco dislivello le due scritte si sovrapporrebbero: la più alta sale fin dove serve.
        if (conQuote) {
            canvas.drawText(testoAlto, 0f, minOf(y(massima) + riga * 0.8f, basso - riga * 1.2f), scritte)
            canvas.drawText(testoBasso, 0f, basso, scritte)
        }

        // Dove si legge quanto manca, le distanze dalla partenza non servono.
        if (dove != null) {
            posizione.scrivi(canvas, dove, sinistra, destra, height - dp(DisegnoPosizione.SOTTO_LA_RIGA))
            return
        }
        val sottoLinea = height - dp(2f)
        val fine = Testi.distanza(quote.last().distanzaM)
        canvas.drawText("0", sinistra, sottoLinea, scritte)
        canvas.drawText(fine, destra - scritte.measureText(fine), sottoLinea, scritte)
    }

    /**
     * Il filo di dove si è taglierebbe il grado scritto in mezzo alla fascia: lo si scrive dalla parte verso cui si va o,
     * se non si sa, nella più larga.
     */
    private fun latoLibero(da: Float, a: Float, qui: Float?, verso: Verso?): Pair<Float, Float> {
        if (qui == null || qui <= da || qui >= a) return da to a
        val prima = da to qui - dp(DisegnoPosizione.SEGNO)
        val dopo = qui + dp(DisegnoPosizione.SEGNO) to a
        return when (verso) {
            Verso.PARTENZA -> prima
            Verso.ARRIVO -> dopo
            null -> if (qui - da > a - qui) prima else dopo
        }
    }

    /** Scrive il grado in mezzo alla sua fascia, o di lato se lì un punto lo copre. Se non ci sta non lo scrive. */
    private fun scriviSigla(
        canvas: Canvas,
        fascia: PezzoPercorso,
        da: Float,
        a: Float,
        fondo: Float,
        tondi: List<Pair<Float, Float>?>,
    ) {
        val sigla = colori.sigla(fascia.grado)
        sigle.typeface = if (fascia.grado == Grado.STRADA) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
        val mezza = sigle.measureText(sigla) / 2 + dp(2f)
        if (a - da < 2 * mezza) return
        val riga = fondo - dp(3.5f)
        val sopra = riga - sigle.textSize * 0.8f
        fun coperta(x: Float) = tondi.any { tondo ->
            tondo != null && tondo.second + dp(TONDO) > sopra && abs(tondo.first - x) < mezza + dp(TONDO)
        }
        val x = listOf((da + a) / 2, da + mezza, a - mezza).firstOrNull { !coperta(it) } ?: return
        // Sulle righe non si leggerebbe.
        if (fascia.grado == Grado.IGNOTO) {
            canvas.drawRoundRect(x - mezza, sopra - dp(1f), x + mezza, riga + dp(2f), dp(2f), dp(2f), sottoSigla)
        }
        canvas.drawText(sigla, x, riga, sigle)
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
            canvas.drawCircle(x, y, dp(raggio), bordo)
            canvas.drawCircle(x, y, dp(raggio - 1f), tondo)
            if (i in conNumero) {
                canvas.drawText((i + 1).toString(), x, y - (numero.ascent() + numero.descent()) / 2, numero)
            }
        }
    }

    private fun dp(valore: Float) = valore * resources.displayMetrics.density

    private companion object {
        /** Quanto sale il filo sopra il punto dove si è, in dp. */
        const val FILO = 22f

        /** Quanto copre il velo sulla parte che resta alle spalle: da 0 a 1. */
        const val VELO = 0.62f

        /** Il raggio dei tondi con il numero e dei pallini senza, in dp, bordo compreso. */
        const val TONDO = 7.5f
        const val PALLINO = 3.5f

        /** Quanto dev'essere larga almeno una fascia di colore, e quanto è staccata dalla prossima, in dp. */
        const val FASCIA = 3f
        const val STACCO = 1f
    }
}
