package com.jovaleo.dohike

import android.util.Log
import org.mapsforge.core.graphics.CorruptedInputStreamException
import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.core.model.Tile
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.download.DownloadJob
import org.mapsforge.map.layer.download.TileDownloadLayer
import org.mapsforge.map.layer.download.tilesource.OnlineTileSource
import org.mapsforge.map.layer.renderer.DatabaseRenderer
import org.mapsforge.map.layer.renderer.RendererJob
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.model.DisplayModel
import java.io.IOException
import java.net.HttpURLConnection
import java.util.zip.GZIPInputStream

/** Dà i quadrati della mappa in uso, per disegnarla fuori dallo schermo. */
interface FonteImmagini {

    /** La scritta con le fonti, che va messa anche sull'immagine. */
    val scritta: Int

    /** Quante richieste si possono fare insieme. */
    val insieme: Int

    /** Gli strati dal basso in alto. */
    val strati: List<StratoImmagini>

    fun chiudi() = Unit
}

/**
 * Uno strato della mappa.
 *
 * @param opacita quanto copre quello che ha sotto, da 0 a 1
 * @param quadrato dà un quadrato, o nulla se quello strato si può saltare. Chi lo riceve lo libera con
 * decrementRefCount
 */
class StratoImmagini(val opacita: Float = 1f, val quadrato: (Tile) -> TileBitmap?)

/** La mappa online: usa prima le immagini già sul telefono, e conserva quelle che scarica. */
class FonteOnline(base: TileDownloadLayer, sentieri: TileDownloadLayer) : FonteImmagini {

    override val scritta = R.string.fonti_mappa
    override val insieme = FontiMappa.RICHIESTE_INSIEME

    override val strati = listOf(
        StratoImmagini(base.alpha) { quadrato -> prendi(quadrato, base.tileCache, FontiMappa.base) },
        StratoImmagini(sentieri.alpha) { quadrato ->
            try {
                prendi(quadrato, sentieri.tileCache, FontiMappa.sentieriSegnati)
            } catch (e: IOException) {
                // Senza i segnavia la mappa si legge lo stesso.
                Log.w("DoHike", "Segnavia non scaricati", e)
                null
            }
        },
    )

    private fun prendi(quadrato: Tile, memoria: TileCache, fonte: OnlineTileSource): TileBitmap {
        val chiave = DownloadJob(quadrato, fonte)
        if (memoria.containsKey(chiave)) memoria.get(chiave)?.let { return it }
        return try {
            scarica(quadrato, fonte).also { memoria.put(chiave, it) }
        } catch (e: IOException) {
            // Meglio un'immagine vecchia di nessuna.
            memoria.get(chiave) ?: throw e
        }
    }

    private fun scarica(quadrato: Tile, fonte: OnlineTileSource): TileBitmap {
        val collegamento = fonte.getTileUrl(quadrato).openConnection() as HttpURLConnection
        try {
            collegamento.connectTimeout = fonte.timeoutConnect
            collegamento.readTimeout = fonte.timeoutRead
            collegamento.setRequestProperty("User-Agent", fonte.userAgent)
            val arrivo = collegamento.inputStream.let {
                if (collegamento.contentEncoding == "gzip") GZIPInputStream(it) else it
            }
            val immagine = arrivo.use { ImmaginiIntere.createTileBitmap(it, quadrato.tileSize, fonte.hasAlpha()) }
            immagine.scaleTo(quadrato.tileSize, quadrato.tileSize)
            immagine.setExpiration(collegamento.expiration)
            return immagine
        } catch (e: CorruptedInputStreamException) {
            throw IOException("Immagine rovinata", e)
        } finally {
            collegamento.disconnect()
        }
    }
}

/** La mappa salvata sul telefono, disegnata a parte per non togliere posto a quella sullo schermo. */
class FonteSalvata(private val strato: TileRendererLayer, private val schermo: DisplayModel) : FonteImmagini {

    override val scritta = R.string.fonti_mappa_salvata
    // Uno alla volta: i nomi a cavallo di due quadrati dipendono da quelli già disegnati.
    override val insieme = 1

    private val memoria = InMemoryTileCache(QUADRATI)
    private val tema = strato.renderThemeFuture.also { it.incrementRefCount() }
    private val pittore =
        DatabaseRenderer(strato.mapDataStore, AndroidGraphicFactory.INSTANCE, memoria, null, true, false, null)

    override val strati = listOf(
        StratoImmagini { quadrato ->
            pittore.executeJob(RendererJob(quadrato, strato.mapDataStore, tema, schermo, strato.textScale, false, false))
                ?: throw IOException("Mappa salvata non leggibile")
        },
    )

    override fun chiudi() {
        memoria.destroy()
        tema.decrementRefCount()
    }

    private companion object {
        const val QUADRATI = 64
    }
}
