package com.jovaleo.dohike

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.jovaleo.dohike.core.coloraSentieri
import com.jovaleo.dohike.core.immagineIntera
import com.jovaleo.dohike.core.schiarisciBase
import org.mapsforge.core.graphics.CorruptedInputStreamException
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.map.android.graphics.AndroidBitmap
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.cache.FileSystemTileCache
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.cache.TwoLevelTileCache
import org.mapsforge.map.layer.queue.Job
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.sqrt

/** Quanto dura sul telefono un'immagine scaricata, in millisecondi: un mese. */
const val DURATA_IMMAGINI = 30L * 24 * 60 * 60 * 1000

/**
 * La memoria per le immagini di uno strato, abbastanza grande anche per la mappa girata.
 *
 * Mapsforge la misura sulla mappa dritta, ma di traverso il riquadro da coprire ha i lati più lunghi
 * fino a √2 volte: le immagini di troppo resterebbero grigie, perché risultano già scaricate.
 *
 * @param conserva vero per le immagini scaricate, che restano anche quando l'app si chiude
 */
fun MapView.memoriaImmagini(contesto: Context, nome: String, conserva: Boolean): TileCache {
    val lato = model.displayModel.tileSize
    val margine = model.frameBufferModel.overdrawFactor * sqrt(2.0)
    val quante = AndroidUtil.getMinimumCacheSize(contesto, lato, margine, 1f)
    val recenti = InMemoryTileCache(quante)

    // Senza spazio sul telefono si tengono solo quelle che si vedono.
    val cartella = File(contesto.externalCacheDir ?: return recenti, nome)
    if (!cartella.isDirectory && !cartella.mkdirs()) return recenti
    val salvate = AndroidUtil.estimateSizeOfFileSystemCache(cartella.path, quante, lato)
    if (salvate == 0) return recenti

    val fabbrica = if (conserva) ImmaginiIntere else AndroidGraphicFactory.INSTANCE
    return MemoriaImmagini(recenti, FileSystemTileCache(salvate, cartella, fabbrica, conserva))
}

/** Un'immagine vecchia si riscarica, ma resta sulla mappa finché non arriva quella nuova. */
private class MemoriaImmagini(
    private val recenti: TileCache,
    salvate: TileCache,
) : TwoLevelTileCache(recenti, salvate) {

    // Mapsforge non riscarica mai quello che risulta già in memoria.
    override fun containsKey(key: Job): Boolean = super.containsKey(key) && !vecchia(key)

    private fun vecchia(key: Job): Boolean {
        val immagine = recenti.get(key) ?: return false
        val scaricata = immagine.timestamp
        immagine.decrementRefCount()
        return scaricata + DURATA_IMMAGINI < System.currentTimeMillis()
    }
}

/**
 * Prepara le immagini scaricate: la mappa di base diventa più chiara, i sentieri prendono i colori della legenda.
 *
 * Quelle non intere Mapsforge le butta e le richiede. Quando la rete cade a metà, o l'app si chiude mentre ne
 * salva una, Android disegna lo stesso quello che c'è e lascia nero il resto. Un'immagine così resterebbe sulla
 * mappa anche con la rete tornata.
 */
object ImmaginiIntere : GraphicFactory by AndroidGraphicFactory.INSTANCE {

    override fun createTileBitmap(inputStream: InputStream, tileSize: Int, isTransparent: Boolean): TileBitmap {
        val file = inputStream.readBytes()
        val originale = (if (immagineIntera(file)) BitmapFactory.decodeByteArray(file, 0, file.size) else null) ?: throw aMeta()
        val punti = IntArray(originale.width * originale.height)
        originale.getPixels(punti, 0, originale.width, 0, 0, originale.width, originale.height)
        // Di trasparente ci sono solo i sentieri.
        if (isTransparent) {
            coloraSentieri(punti)
        } else {
            if (finisceNera(punti, originale.width)) throw aMeta()
            schiarisciBase(punti)
        }

        val colorata = Bitmap.createBitmap(punti, originale.width, originale.height, Bitmap.Config.ARGB_8888)
        val grande = AndroidGraphicFactory.getBitmap(createTileBitmap(tileSize, isTransparent))
        Canvas(grande).drawBitmap(colorata, null, Rect(0, 0, tileSize, tileSize), Paint(Paint.FILTER_BITMAP_FLAG))
        return ImmagineScaricata(grande, file)
    }

    /** Le versioni di prima salvavano anche le immagini arrivate a metà: il file è intero, ma sotto è nero. */
    private fun finisceNera(punti: IntArray, larghezza: Int): Boolean =
        (punti.size - larghezza until punti.size).all { punti[it] == Color.BLACK }

    private fun aMeta() = CorruptedInputStreamException("Immagine arrivata a metà", null)
}

/** Un'immagine con i colori cambiati, che però si salva sul telefono com'è arrivata. */
private class ImmagineScaricata(disegno: Bitmap, private val file: ByteArray) : AndroidBitmap(disegno), TileBitmap {

    private var scaricata = System.currentTimeMillis()
    private var scadenza = 0L

    override fun compress(outputStream: OutputStream) = outputStream.write(file)

    override fun getTimestamp() = scaricata

    override fun setTimestamp(timestamp: Long) {
        scaricata = timestamp
    }

    override fun isExpired() = scadenza in 1..System.currentTimeMillis()

    override fun setExpiration(expiration: Long) {
        scadenza = expiration
    }

    // Mapsforge la terrebbe da parte per disegnarci altro, ma non ne chiede mai di questa misura.
    override fun destroyBitmap() {
        bitmap?.recycle()
        bitmap = null
    }
}
