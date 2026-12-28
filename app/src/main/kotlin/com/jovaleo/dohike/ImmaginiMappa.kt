package com.jovaleo.dohike

import android.content.Context
import android.graphics.Color
import com.jovaleo.dohike.core.immagineIntera
import org.mapsforge.core.graphics.CorruptedInputStreamException
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.TileBitmap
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
 * Crea le immagini scaricate solo se sono intere: le altre Mapsforge le butta e le richiede.
 *
 * Quando la rete cade a metà, o l'app si chiude mentre ne salva una, Android disegna lo stesso quello che
 * c'è e lascia nero il resto. Un'immagine così resterebbe sulla mappa anche con la rete tornata.
 */
object ImmaginiIntere : GraphicFactory by AndroidGraphicFactory.INSTANCE {

    override fun createTileBitmap(inputStream: InputStream, tileSize: Int, isTransparent: Boolean): TileBitmap {
        val file = inputStream.readBytes()
        if (!immagineIntera(file)) throw aMeta()
        val immagine = AndroidGraphicFactory.INSTANCE.createTileBitmap(file.inputStream(), tileSize, isTransparent)
        if (!isTransparent && finisceNera(immagine)) throw aMeta()
        return immagine
    }

    /** Le versioni di prima salvavano anche le immagini arrivate a metà: il file è intero, ma sotto è nero. */
    private fun finisceNera(immagine: TileBitmap): Boolean {
        val disegno = AndroidGraphicFactory.getBitmap(immagine)
        val ultimaRiga = IntArray(disegno.width)
        disegno.getPixels(ultimaRiga, 0, disegno.width, 0, disegno.height - 1, disegno.width, 1)
        return ultimaRiga.all { it == Color.BLACK }
    }

    private fun aMeta() = CorruptedInputStreamException("Immagine arrivata a metà", null)
}
