package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import com.jovaleo.dohike.core.Inquadratura
import com.jovaleo.dohike.core.Itinerario
import com.jovaleo.dohike.core.Percorso
import com.jovaleo.dohike.core.Punto
import com.jovaleo.dohike.core.Testi
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.labels.LabelStore
import org.mapsforge.map.model.DisplayModel
import java.io.File
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fa un'immagine del percorso da mandare ad altri: la mappa con tutto il tracciato, i numeri e il profilo.
 *
 * Si disegna a parte, più in dettaglio dello schermo, e la mappa che si sta guardando non si muove.
 */
class ImmaginePercorso(
    private val activity: Activity,
    private val schermo: DisplayModel,
    private val fonte: () -> FonteImmagini,
) {
    private val lavori = Executors.newSingleThreadExecutor()
    private var finestra: AlertDialog? = null
    private var inCorso: AtomicBoolean? = null

    /** @param segni i punti da numerare sulla mappa e sul profilo */
    fun condividi(percorso: Percorso, segni: List<Punto>) {
        val annullato = AtomicBoolean()
        inCorso?.set(true)
        inCorso = annullato
        val vista = Inquadratura.intorno(percorso.punti.map { it.punto } + segni)
        val fonte = fonte()
        val numeri = numeri(percorso, segni, vista.larghezza, fonte.scritta)

        finestra?.dismiss()
        val attesa = AlertDialog.Builder(activity)
            .setMessage(R.string.preparo_immagine)
            .setCancelable(false)
            .setNegativeButton(R.string.annulla) { _, _ -> annullato.set(true) }
            .show()
        attesa.window?.addFlags(FLAG_KEEP_SCREEN_ON)
        finestra = attesa
        lavori.execute {
            val esito = runCatching {
                try {
                    salva(disegna(vista, fonte, percorso, segni, numeri) { annullato.get() })
                } finally {
                    fonte.chiudi()
                }
            }
            activity.runOnUiThread {
                if (annullato.get() || activity.isDestroyed) return@runOnUiThread
                attesa.dismiss()
                esito.onSuccess(::manda).onFailure {
                    Log.w("DoHike", "Immagine non fatta", it)
                    Toast.makeText(activity, R.string.immagine_non_fatta, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun chiudi() {
        inCorso?.set(true)
        finestra?.dismiss()
        lavori.shutdown()
    }

    // Disegno

    private fun disegna(
        vista: Inquadratura,
        fonte: FonteImmagini,
        percorso: Percorso,
        segni: List<Punto>,
        numeri: Bitmap,
        annullato: () -> Boolean,
    ): Bitmap {
        val immagine = Bitmap.createBitmap(vista.larghezza, vista.altezza + numeri.height, Bitmap.Config.ARGB_8888)
        // Altrimenti Android ingrandisce o rimpicciolisce quello che ci si disegna sopra.
        immagine.density = Bitmap.DENSITY_NONE
        val tela = Canvas(immagine)
        tela.drawColor(android.graphics.Color.WHITE)
        tela.save()
        tela.clipRect(0, 0, vista.larghezza, vista.altezza)
        for (strato in fonte.strati) disegnaQuadrati(tela, vista, strato, fonte.insieme, annullato)
        disegnaStrati(tela, vista, fonte.nomi, percorso, segni)
        tela.restore()
        tela.drawBitmap(numeri, 0f, vista.altezza.toFloat(), null)
        return immagine
    }

    private fun disegnaQuadrati(
        tela: Canvas,
        vista: Inquadratura,
        strato: (Tile) -> org.mapsforge.core.graphics.TileBitmap?,
        insieme: Int,
        annullato: () -> Boolean,
    ) {
        val pennello = Paint(Paint.FILTER_BITMAP_FLAG)
        val mani = Executors.newFixedThreadPool(insieme)
        try {
            val lavori = vista.righe.flatMap { riga -> vista.colonne.map { colonna -> Tile(colonna, riga, vista.zoom.toByte(), schermo.tileSize) } }
                .map { quadrato ->
                    mani.submit(Callable {
                        if (annullato()) throw IOException("Annullato")
                        val disegno = strato(quadrato) ?: return@Callable
                        val x = quadrato.tileX * vista.lato - vista.sinistra
                        val y = quadrato.tileY * vista.lato - vista.alto
                        synchronized(tela) {
                            val dove = Rect(x, y, x + vista.lato, y + vista.lato)
                            tela.drawBitmap(AndroidGraphicFactory.getBitmap(disegno), null, dove, pennello)
                        }
                        disegno.decrementRefCount()
                    })
                }
            lavori.forEach { it.get() }
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        } finally {
            mani.shutdownNow()
        }
    }

    /** Impianti, percorso, nomi e punti, con gli stessi disegni della mappa sullo schermo. */
    private fun disegnaStrati(tela: Canvas, vista: Inquadratura, nomi: LabelStore?, percorso: Percorso, segni: List<Punto>) {
        val scala = vista.lato.toDouble() / schermo.tileSize
        val angolo = Point(vista.sinistra / scala, vista.alto / scala)
        val zoom = vista.zoom.toByte()
        val mondo = MercatorProjection.getMapSize(zoom, schermo.tileSize)
        val riquadro = BoundingBox(
            MercatorProjection.pixelYToLatitude(angolo.y + vista.altezza / scala, mondo),
            MercatorProjection.pixelXToLongitude(angolo.x, mondo),
            MercatorProjection.pixelYToLatitude(angolo.y, mondo),
            MercatorProjection.pixelXToLongitude(angolo.x + vista.larghezza / scala, mondo),
        )
        val strati = buildList<Layer> {
            add(StratoImpianti(activity))
            add(StratoPercorso(activity).also { it.mostra(percorso) })
            add(StratoNomi(activity, nomi))
            add(StratoTappe(activity, {}, {}, {}).also { it.mostra(Itinerario(segni)) })
        }
        tela.save()
        tela.scale(scala.toFloat(), scala.toFloat())
        val telaMappa = AndroidGraphicFactory.createGraphicContext(tela)
        for (strato in strati) {
            strato.setDisplayModel(schermo)
            strato.draw(riquadro, zoom, telaMappa, angolo, Rotation.NULL_ROTATION)
        }
        tela.restore()
    }

    private fun numeri(percorso: Percorso, segni: List<Punto>, larghezza: Int, fonti: Int): Bitmap {
        val vista = LayoutInflater.from(inChiaro()).inflate(R.layout.immagine_percorso, FrameLayout(activity), false)
        fun scrivi(dove: Int, testo: String) = vista.findViewById<TextView>(dove).run {
            text = testo
            visibility = if (testo.isEmpty()) View.GONE else View.VISIBLE
        }
        scrivi(
            R.id.immagine_riepilogo,
            activity.getString(R.string.riepilogo, Testi.distanza(percorso.distanzaM), Testi.tempo(percorso.tempo)),
        )
        scrivi(
            R.id.immagine_dettagli,
            listOfNotNull(
                if (!percorso.conQuote) null
                else activity.getString(R.string.dislivelli, Testi.quota(percorso.salitaM), Testi.quota(percorso.discesaM)),
                percorso.grado?.let { activity.getString(R.string.fino_a_difficolta, it.name) },
            ).joinToString(" · "),
        )
        val oltreIlLimite = (percorso.ignoti + percorso.perEsperti).sumOf { it.lungoM }
        scrivi(
            R.id.immagine_avviso,
            if (oltreIlLimite < PianificaPercorso.MINIMO_DA_SEGNALARE_M) ""
            else activity.getString(R.string.oltre_il_limite_immagine, Testi.distanza(oltreIlLimite)),
        )
        scrivi(R.id.immagine_fonti, activity.getString(fonti))
        vista.findViewById<ProfiloView>(R.id.immagine_profilo).run {
            mostra(percorso, segni)
            visibility = if (percorso.conQuote) View.VISIBLE else View.GONE
        }
        ColoriGradi(vista.context).scriviChilometri(vista.findViewById(R.id.immagine_chilometri), percorso)
        vista.measure(
            MeasureSpec.makeMeasureSpec(larghezza, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        vista.layout(0, 0, vista.measuredWidth, vista.measuredHeight)
        val immagine = Bitmap.createBitmap(vista.width, vista.height, Bitmap.Config.ARGB_8888)
        vista.draw(Canvas(immagine))
        immagine.density = Bitmap.DENSITY_NONE
        return immagine
    }

    /** I colori del tema chiaro: l'immagine ha il fondo bianco anche se il telefono usa quello scuro. */
    private fun inChiaro(): Context {
        val chiaro = Configuration(activity.resources.configuration)
        chiaro.uiMode = chiaro.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or Configuration.UI_MODE_NIGHT_NO
        return ContextThemeWrapper(activity.createConfigurationContext(chiaro), R.style.Tema_DoHike)
    }

    // Invio

    private fun salva(immagine: Bitmap): File {
        val cartella = CartellaCondivisa.cartella(activity)
        cartella.listFiles()?.forEach { it.delete() }
        if (!cartella.isDirectory && !cartella.mkdirs()) throw IOException("Cartella non creata")
        // Un nome sempre diverso: chi riceve non mostra per sbaglio l'immagine di prima.
        val file = File(cartella, "DoHike-${System.currentTimeMillis()}.jpg")
        val scritta = file.outputStream().use { immagine.compress(Bitmap.CompressFormat.JPEG, QUALITA, it) }
        if (!scritta) throw IOException("Immagine non salvata")
        return file
    }

    private fun manda(file: File) {
        val indirizzo = CartellaCondivisa.indirizzo(file)
        val invio = Intent(Intent.ACTION_SEND)
            .setType("image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, indirizzo)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Serve all'anteprima di Android e dà il permesso di leggere il file a chi lo riceve.
        invio.clipData = ClipData.newRawUri(null, indirizzo)
        activity.startActivity(Intent.createChooser(invio, activity.getString(R.string.condividi_percorso)))
    }

    private companion object {
        const val QUALITA = 92
    }
}
