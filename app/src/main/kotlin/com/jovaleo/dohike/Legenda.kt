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
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.PictureDrawable
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.caverock.androidsvg.SVG
import com.jovaleo.dohike.core.Impegno
import com.jovaleo.dohike.core.PuntoLinea
import com.jovaleo.dohike.core.ROSSO_ITINERARI
import com.jovaleo.dohike.core.StileMappa
import org.mapsforge.map.android.graphics.AndroidGraphicFactory

/**
 * Spiega i segni dell'app e quelli della mappa che si sta usando.
 *
 * Per la mappa online i significati vengono dalle legende di OpenTopoMap e Waymarked Trails. Per quella
 * salvata colori, misure e tratti sono gli stessi dello stile dell'app: vedi `sentieri.xml` in [StileMappa].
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
        val lati = Linea(activity.getColor(R.color.percorso), 5f)
        val dentro = Linea(activity.getColor(R.color.percorso_ignoto), 3f)
        voce(LayerDrawable(arrayOf(lati, dentro)), R.string.legenda_percorso_ignoto)
        voce(Linea(activity.getColor(R.color.blu_posizione), 5f), R.string.legenda_traccia)
        voce(immagine(R.drawable.segno_posizione), R.string.legenda_posizione)
        voce(immagine(R.drawable.segno_foto), R.string.legenda_foto)
        voce(immagine(R.drawable.segno_cercato), R.string.legenda_cercato)

        titolo(R.string.legenda_profilo)
        val colori = ColoriGradi(activity)
        voce(colori.campione(Impegno.FACILE), R.string.legenda_profilo_facile, sullaMappa = false)
        voce(colori.campione(Impegno.MEDIO), R.string.legenda_profilo_medio, sullaMappa = false)
        voce(colori.campione(Impegno.DIFFICILE), R.string.legenda_profilo_difficile, sullaMappa = false)
        voce(colori.campione(Impegno.IGNOTO), R.string.legenda_profilo_ignoto, sullaMappa = false)
        voce(colori.campione(Impegno.STRADA), R.string.legenda_profilo_strada, sullaMappa = false)
        nota(R.string.legenda_profilo_cai)

        titolo(R.string.legenda_impianti)
        voce(Linea(activity.getColor(R.color.impianti), 3f, freccia = true), R.string.legenda_fune)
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
        voce(Linea(ROSSO_ITINERARI, 4f), R.string.legenda_altri_itinerari)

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
        titolo(R.string.legenda_segnati)
        voce(Linea(ROSSO, 2.1f), R.string.legenda_facile)
        voce(Linea(ROSSO, 2.1f, 7f, 3f), R.string.legenda_segnato_t3)
        voce(Linea(ROSSO, 2.3f, 2.3f, 3f), R.string.legenda_segnato_t4)
        nota(R.string.legenda_numero)

        titolo(R.string.legenda_non_segnati)
        voce(Linea(GRIGIO, 0.9f, 4f, 2.5f), R.string.legenda_facile)
        voce(Linea(GRIGIO, 1.5f, 1.5f, 2.5f), R.string.legenda_non_segnato_t3)
        nota(R.string.legenda_scala)

        titolo(R.string.legenda_solo_strade)
        voce(strada(Linea(ROSSO, 4.6f, 6f, 3f), Linea(Color.WHITE, 2.6f)), R.string.legenda_strada_segnata)
        voce(strada(Linea(0xFFA08A4A.toInt(), 5.4f), Linea(0xFFF8D65E.toInt(), 4.2f)), R.string.legenda_strada_principale)
        voce(strada(Linea(BORDO_STRADA, 3.2f), Linea(Color.WHITE, 2.2f)), R.string.legenda_strada_minore)
        voce(strada(Linea(BORDO_STRADA, 2.8f, 6f, 2f), Linea(Color.WHITE, 1.7f)), R.string.legenda_sterrata)
        voce(strada(Linea(0xFFA8A098.toInt(), 3.6f, 2.5f, 2.5f), Linea(0xFFF6F4EC.toInt(), 2.4f)), R.string.legenda_galleria)

        titolo(R.string.legenda_simboli)
        voce(simbolo("rifugio.svg"), R.string.legenda_rifugio)
        voce(simbolo("riparo.svg"), R.string.legenda_riparo)
        voce(simbolo("cima.svg"), R.string.legenda_cima)
        voce(simbolo("valico.svg"), R.string.legenda_sella)
        voce(simbolo("acqua.svg"), R.string.legenda_acqua)
        voce(simbolo("parcheggio.svg"), R.string.legenda_parcheggio)
        voce(simbolo("stazione.svg"), R.string.legenda_stazione)
        nota(R.string.legenda_curve)
    }

    // Righe

    private fun LinearLayout.titolo(testo: Int) = scritta(testo).apply {
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(activity.getColor(R.color.accento))
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun LinearLayout.nota(testo: Int) = scritta(testo).setPadding(0, dp(4), 0, dp(4))

    private fun LinearLayout.scritta(testo: Int) = TextView(activity).apply {
        setText(testo)
        textSize = 14f
        setTextColor(activity.getColor(R.color.testo_pannello))
        this@scritta.addView(this)
    }

    /** @param sullaMappa falso per i segni che stanno in un riquadro, e ne hanno già i colori */
    private fun LinearLayout.voce(segno: Drawable, testo: Int, sullaMappa: Boolean = true) {
        val riga = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(36)
            // Altrimenti due voci lunghe, una sotto l'altra, sembrano una sola.
            setPadding(0, dp(4), 0, dp(4))
        }
        val disegno = ImageView(activity).apply {
            setImageDrawable(segno)
            if (sullaMappa) setBackgroundResource(R.drawable.fondo_segno)
            scaleType = if (segno is Linea) ImageView.ScaleType.FIT_XY else ImageView.ScaleType.FIT_CENTER
        }
        riga.addView(disegno, LinearLayout.LayoutParams(dp(56), dp(24)))
        riga.scritta(testo).layoutParams =
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(16) }
        addView(riga)
    }

    private fun immagine(quale: Int): Drawable = requireNotNull(activity.getDrawable(quale))

    private fun strada(bordo: Linea, dentro: Linea): Drawable = LayerDrawable(arrayOf(bordo, dentro))

    /** Un simbolo della mappa salvata, disegnato dallo stesso file. */
    private fun simbolo(file: String): Drawable =
        PictureDrawable(StileMappa.apri(file).use { SVG.getFromInputStream(it) }.renderToPicture())

    private fun dp(valore: Int) = (valore * densita).toInt()

    /**
     * Un pezzo di linea come sulla mappa. Le misure sono in dp.
     *
     * @param tratti lunghezza dei tratti e dei vuoti, alternati; nessuno per la linea continua
     */
    private inner class Linea(
        colore: Int,
        spessore: Float,
        vararg tratti: Float,
        tonda: Boolean = false,
        private val doppia: Boolean = false,
        private val freccia: Boolean = false,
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
                    moveTo(bounds.left + MARGINE * densita, mezzo + scarto)
                    lineTo(bounds.right - MARGINE * densita, mezzo + scarto)
                }
                canvas.drawPath(linea, pennello)
            }
            if (freccia) {
                val dove = PuntoLinea(bounds.exactCenterX().toDouble(), mezzo.toDouble(), versoX = 1.0, versoY = 0.0)
                FrecciaImpianto(activity).disegna(AndroidGraphicFactory.createGraphicContext(canvas), dove)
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

        // I colori dello stile della mappa salvata.
        const val ROSSO = 0xFFD2232A.toInt()
        const val GRIGIO = 0xFF6B6158.toInt()
        const val BORDO_STRADA = 0xFF8C837A.toInt()

        /** Quanto le linee restano lontane dai lati, in dp. */
        const val MARGINE = 5f
    }
}
