package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Spiega i segni dell'app e quelli della mappa che si sta usando.
 *
 * I significati vengono dalle legende di OpenTopoMap e Waymarked Trails e dalle regole del tema Elevate.
 */
class Legenda(private val activity: Activity) {

    private val densita = activity.resources.displayMetrics.density

    fun apri(mappaSalvata: Boolean): AlertDialog {
        val elenco = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(8))
        }
        elenco.segniDellApp()
        if (mappaSalvata) elenco.mappaSalvata() else elenco.mappaOnline()
        return AlertDialog.Builder(activity)
            .setTitle(R.string.legenda)
            .setView(ScrollView(activity).apply { addView(elenco) })
            .setPositiveButton(R.string.chiudi, null)
            .show()
    }

    private fun LinearLayout.segniDellApp() {
        titolo(R.string.legenda_app)
        voce(immagine(R.drawable.segno_partenza), R.string.legenda_partenza)
        voce(immagine(R.drawable.segno_intermedio), R.string.legenda_intermedio)
        voce(immagine(R.drawable.segno_arrivo), R.string.legenda_arrivo)
        voce(Linea(activity.getColor(R.color.percorso), 5f), R.string.legenda_percorso)
        voce(Linea(activity.getColor(R.color.blu_posizione), 5f), R.string.legenda_traccia)
        voce(immagine(R.drawable.segno_posizione), R.string.legenda_posizione)
        voce(immagine(R.drawable.segno_foto), R.string.legenda_foto)
        voce(immagine(R.drawable.segno_cercato), R.string.legenda_cercato)

        titolo(R.string.legenda_impianti)
        voce(Linea(activity.getColor(R.color.impianti), 3f), R.string.legenda_fune)
        voce(immagine(R.drawable.segno_funivia), R.string.legenda_funivia)
        voce(immagine(R.drawable.segno_ovovia), R.string.legenda_ovovia)
        voce(immagine(R.drawable.segno_seggiovia), R.string.legenda_seggiovia)
        nota(R.string.legenda_orari_impianti)
    }

    private fun LinearLayout.mappaOnline() {
        titolo(R.string.legenda_cai)
        voce(Linea(ROSSO_CAI, 3f), R.string.legenda_cai_t)
        voce(Linea(ROSSO_CAI, 3f, 14f, 3f), R.string.legenda_cai_e)
        voce(Linea(ROSSO_CAI, 3f, 6f, 3f), R.string.legenda_cai_ee)
        voce(Linea(ROSSO_CAI, 3f, 0f, 5f, tonda = true), R.string.legenda_cai_eea)
        nota(R.string.legenda_altri_colori)

        titolo(R.string.legenda_strade)
        voce(Linea(Color.BLACK, 3f, 0f, 5f, tonda = true), R.string.legenda_sentiero)
        voce(Linea(Color.BLACK, 3f, 0f, 5f, 0f, 5f, 0f, 10f, tonda = true), R.string.legenda_sentiero_t3)
        voce(Linea(Color.BLACK, 3f, 0f, 5f, 0f, 12f, tonda = true), R.string.legenda_sentiero_t5)
        voce(Linea(Color.BLACK, 1.5f, doppia = true), R.string.legenda_strada_asfaltata)
        voce(Linea(Color.BLACK, 3f), R.string.legenda_strada_bianca)
        voce(Linea(Color.BLACK, 1.5f), R.string.legenda_carrareccia)
        voce(Linea(Color.BLACK, 1.5f, 7f, 5f), R.string.legenda_strada_sterrata)

        titolo(R.string.legenda_simboli)
        voce(immagine(R.drawable.legenda_rifugio), R.string.legenda_rifugio)
        voce(immagine(R.drawable.legenda_capanna), R.string.legenda_capanna)
        voce(immagine(R.drawable.legenda_cima), R.string.legenda_cima)
        voce(immagine(R.drawable.legenda_sella), R.string.legenda_sella)
        voce(immagine(R.drawable.legenda_sorgente), R.string.legenda_sorgente)
    }

    private fun LinearLayout.mappaSalvata() {
        titolo(R.string.legenda_difficolta)
        voce(Linea(0xFFFFAA00.toInt(), 3f), R.string.legenda_t1)
        voce(Linea(0xFF3052FF.toInt(), 3f), R.string.legenda_t2)
        voce(Linea(0xFFFF0000.toInt(), 3f), R.string.legenda_t3)
        voce(Linea(Color.BLACK, 3f), R.string.legenda_t4)
        voce(Linea(0xFF9C6800.toInt(), 3f), R.string.legenda_non_indicata)
    }

    // Righe

    private fun LinearLayout.titolo(testo: Int) = scritta(testo).apply {
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(activity.getColor(R.color.verde))
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun LinearLayout.nota(testo: Int) = scritta(testo).setPadding(0, dp(4), 0, dp(4))

    private fun LinearLayout.scritta(testo: Int) = TextView(activity).apply {
        setText(testo)
        textSize = 14f
        setTextColor(activity.getColor(R.color.testo_pannello))
        this@scritta.addView(this)
    }

    private fun LinearLayout.voce(segno: Drawable, testo: Int) {
        val riga = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(36)
        }
        val disegno = ImageView(activity).apply {
            setImageDrawable(segno)
            scaleType = if (segno is Linea) ImageView.ScaleType.FIT_XY else ImageView.ScaleType.FIT_CENTER
        }
        riga.addView(disegno, LinearLayout.LayoutParams(dp(56), dp(24)))
        riga.scritta(testo).layoutParams =
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(16) }
        addView(riga)
    }

    private fun immagine(quale: Int): Drawable = requireNotNull(activity.getDrawable(quale))

    private fun dp(valore: Int) = (valore * densita).toInt()

    /**
     * Un pezzo di linea come sulla mappa. Le misure sono in dp.
     *
     * @param tratti lunghezza dei tratti e dei vuoti, alternati; nessuno per la linea continua
     */
    private inner class Linea(
        colore: Int,
        private val spessore: Float,
        vararg tratti: Float,
        tonda: Boolean = false,
        private val doppia: Boolean = false,
    ) : Drawable() {

        private val pennello = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colore
            style = Paint.Style.STROKE
            strokeWidth = spessore * densita
            strokeCap = if (tonda) Paint.Cap.ROUND else Paint.Cap.BUTT
            // Con le punte tonde un tratto quasi nullo diventa un puntino.
            if (tratti.isNotEmpty()) {
                pathEffect = DashPathEffect(FloatArray(tratti.size) { maxOf(tratti[it], 0.01f) * densita }, 0f)
            }
        }

        override fun draw(canvas: Canvas) {
            val mezzo = bounds.exactCenterY()
            val scarti = if (doppia) listOf(-2 * densita, 2 * densita) else listOf(0f)
            for (scarto in scarti) {
                val linea = Path().apply {
                    moveTo(bounds.left + spessore * densita, mezzo + scarto)
                    lineTo(bounds.right - spessore * densita, mezzo + scarto)
                }
                canvas.drawPath(linea, pennello)
            }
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
        const val ROSSO_CAI = 0xFFD00000.toInt()
    }
}
