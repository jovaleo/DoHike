package com.jovaleo.dohike

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.style.ImageSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.TextView
import com.jovaleo.dohike.core.COLORE_PROFILO
import com.jovaleo.dohike.core.Grado
import com.jovaleo.dohike.core.Impegno
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.Testi
import kotlin.math.sqrt

/** Lo stesso colore, che copre solo in parte quello che c'è sotto: da 0 a 1. */
fun Int.trasparente(quanto: Float): Int =
    Color.argb((quanto * 255).toInt(), Color.red(this), Color.green(this), Color.blue(this))

/**
 * I colori dei gradi di difficoltà: dal verde al rosso quelli che si conoscono, a righe dove non si sa, grigio sulle strade.
 * Sono scelti perché li distingua anche chi vede male il rosso e il verde.
 */
class ColoriGradi(private val context: Context) {

    private val densita = context.resources.displayMetrics.density

    /** Il colore pieno, per la linea del profilo e per i campioni. */
    fun pieno(impegno: Impegno): Int = context.getColor(
        when (impegno) {
            Impegno.FACILE -> R.color.grado_facile
            Impegno.MEDIO -> R.color.grado_medio
            Impegno.DIFFICILE -> R.color.grado_difficile
            Impegno.IGNOTO -> R.color.grado_ignoto
            Impegno.STRADA -> R.color.grado_strada
        },
    )

    /** Quello più leggero, sotto la linea del profilo. */
    fun leggero(impegno: Impegno): Int = pieno(impegno).trasparente(COLORE_PROFILO)

    /** Per riempire una forma. Dove la difficoltà non si sa disegna delle righe. */
    fun pennello(impegno: Impegno, colore: Int = leggero(impegno)) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        if (impegno == Impegno.IGNOTO) shader = righe() else color = colore
    }

    /** Inclinate di 45 gradi. */
    private fun righe(): Shader {
        val riga = pieno(Impegno.IGNOTO).trasparente(0.75f)
        val vuoto = pieno(Impegno.IGNOTO).trasparente(0.2f)
        val passo = PASSO * densita / sqrt(2f)
        return LinearGradient(
            0f, 0f, passo, passo,
            intArrayOf(riga, riga, vuoto, vuoto), floatArrayOf(0f, 0.4f, 0.4f, 1f), Shader.TileMode.REPEAT,
        )
    }

    /** Un quadratino con il colore, da mettere accanto al nome. */
    fun campione(impegno: Impegno): Drawable = Campione(pennello(impegno, pieno(impegno)))

    /** Che cosa si scrive nel profilo e accanto ai chilometri. */
    fun sigla(grado: Grado): String = when (grado) {
        Grado.IGNOTO -> "?"
        Grado.STRADA -> context.getString(R.string.strada)
        else -> grado.name
    }

    /** Scrive quanta strada c'è di ogni grado, con il suo colore davanti. */
    fun scriviChilometri(dove: TextView, percorso: Percorso) {
        val gradi = percorso.metriPerGrado.filterValues { it >= PianificaPercorso.MINIMO_DA_SEGNALARE_M }.toList()
        val lato = (dove.textSize * 0.8f).toInt()
        dove.text = SpannableStringBuilder().apply {
            for ((grado, metri) in gradi) {
                // Si va a capo solo tra un grado e l'altro.
                if (isNotEmpty()) append("    ")
                val campione = campione(grado.impegno).apply { setBounds(0, 0, lato, lato) }
                append("\uFFFC", ImageSpan(campione, ImageSpan.ALIGN_CENTER), SPAN_EXCLUSIVE_EXCLUSIVE)
                append("\u00A0\u00A0")
                append(sigla(grado), StyleSpan(Typeface.BOLD), SPAN_EXCLUSIVE_EXCLUSIVE)
                append('\u00A0').append(Testi.distanza(metri))
            }
        }
        // Chi usa la lettura dello schermo non sentirebbe il punto di domanda.
        dove.contentDescription = gradi.joinToString(", ") { (grado, metri) ->
            val nome = if (grado == Grado.IGNOTO) context.getString(R.string.difficolta_ignota) else sigla(grado)
            context.getString(R.string.grado_e_distanza, nome, Testi.distanza(metri))
        }
        dove.visibility = if (gradi.isEmpty()) View.GONE else View.VISIBLE
    }

    private inner class Campione(private val pennello: Paint) : Drawable() {

        override fun draw(canvas: Canvas) {
            val angolo = ANGOLO * densita
            canvas.drawRoundRect(
                bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat(),
                angolo, angolo, pennello,
            )
        }

        override fun setAlpha(alpha: Int) {
            pennello.alpha = alpha
        }

        override fun setColorFilter(filtro: ColorFilter?) {
            pennello.colorFilter = filtro
        }

        @Deprecated("Android non la usa più")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    private companion object {
        /** Quanto sono lontane le righe, in dp. */
        const val PASSO = 5f

        /** Quanto sono tondi gli angoli dei campioni, in dp. */
        const val ANGOLO = 2.5f
    }
}
